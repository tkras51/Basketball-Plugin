package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A live game: two teams, two scores, a game clock, a shot clock and one ball.
 *
 * <p>Only one player has the ball at a time. The opening possession is handed to a random player
 * ("check"), and from there possession moves on a make, a steal, a rebound or a shot clock
 * violation, so a match is two players competing for the ball rather than two people shooting at
 * the same rim at once.
 *
 * <p>Construction, the clocks and every score change happen on the global region thread, so the
 * counters are only ever touched from one thread. Everything that touches a player is handed to
 * that player's scheduler.
 */
public final class Match {

    private final Basketball plugin;
    private final Court court;
    private final CourtType type;
    private final int teamSize;
    private final String label;
    private final Map<UUID, Team> players;
    private final AtomicInteger red = new AtomicInteger();
    private final AtomicInteger blue = new AtomicInteger();
    private final AtomicBoolean ended = new AtomicBoolean();
    private final Map<UUID, Sidebar> sidebars = new ConcurrentHashMap<>();
    private final Map<UUID, Long> stealCooldowns = new ConcurrentHashMap<>();
    private final long endsAt;
    private final CourtLock lock;

    private volatile Team possession;
    private volatile UUID holder;
    private volatile long shotClockEndsAt;
    private volatile boolean started;
    private ScheduledTask clockTask;

    Match(Basketball plugin, Court court, Map<UUID, Team> players, int seconds,
          CourtType type, int teamSize) {
        this.plugin = plugin;
        this.court = court;
        this.type = type;
        this.teamSize = teamSize;
        this.label = teamSize + "v" + teamSize + " · " + type.displayName();
        this.players = new ConcurrentHashMap<>(players);
        this.endsAt = System.currentTimeMillis() + seconds * 1000L;
        this.lock = court == null ? null : new CourtLock(plugin, court);
    }

    // ------------------------------------------------------------------ start

    /** Must run on the global region thread. */
    void begin() {
        if (court == null || lock == null || !plugin.settings().sealCourt()) {
            tipOff();
            return;
        }
        ejectIntruders();
        lock.apply(() -> Sched.global(plugin, this::tipOff));
    }

    /** Anyone standing on the court who is not in the game gets moved off it. */
    private void ejectIntruders() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (players.containsKey(online.getUniqueId())) continue;
            if (!court.contains(online.getLocation())) continue;

            Location out = online.getWorld().getSpawnLocation();
            Sched.onEntity(plugin, online, () -> {
                online.teleportAsync(out);
                online.sendMessage(Basketball.prefix().append(Component.text(
                        "A match is starting on this court, so the court is being cleared.",
                        NamedTextColor.RED)));
            });
        }
    }

    private void tipOff() {
        if (ended.get()) return;
        started = true;

        Map<Team, Integer> index = new EnumMap<>(Team.class);
        for (Map.Entry<UUID, Team> entry : players.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) continue;

            Team team = entry.getValue();
            int position = index.merge(team, 1, Integer::sum) - 1;
            Location spawn = court == null ? null : court.spawn(team);
            if (spawn != null) {
                double offset = (position - (teamSize - 1) / 2.0) * 1.8;
                Vector right = rightVector(spawn.getYaw());
                spawn.add(right.multiply(offset));
            }
            Location destination = spawn;

            Sched.onEntity(plugin, player, () -> {
                if (destination != null && destination.getWorld() != null) {
                    player.teleportAsync(destination);
                }
                clearBalls(player);
                startSidebar(player);
                player.showTitle(Title.title(
                        Component.text("TIP OFF", NamedTextColor.GOLD),
                        Component.text(label, NamedTextColor.GRAY),
                        Title.Times.times(Duration.ofMillis(200),
                                Duration.ofMillis(1400), Duration.ofMillis(400))));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
            });
        }

        // The opening check goes to a random player, not always the same side.
        Team first = randomTeam();
        Player handler = first == null ? null : randomPlayer(first);
        possession = first;
        holder = handler == null ? null : handler.getUniqueId();
        shotClockEndsAt = System.currentTimeMillis() + plugin.settings().shotClockSeconds() * 1000L;

        if (handler != null) giveBall(handler);

        celebrateStart();
        announce(Component.text(handler == null
                ? "Tip off — nobody is holding the ball."
                : handler.getName() + " checks the ball for " + first.displayName() + ".",
                NamedTextColor.YELLOW));

        clockTask = Sched.repeatGlobal(plugin, this::tick, 20L, 20L);
    }

    private void celebrateStart() {
        if (court == null) return;
        Location centre = court.centre();
        if (centre == null) return;

        Sched.region(plugin, centre, () -> {
            centre.getWorld().spawnParticle(Particle.FIREWORK, centre.clone().add(0, 1.5, 0),
                    70, 2.5, 1.0, 2.5, 0.12);
            centre.getWorld().spawnParticle(Particle.END_ROD, centre.clone().add(0, 1.0, 0),
                    40, 2.0, 0.6, 2.0, 0.06);
            centre.getWorld().playSound(centre, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.8f, 1.1f);
        });
    }

    private static Vector rightVector(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vector(-Math.cos(radians), 0, -Math.sin(radians));
    }

    // ------------------------------------------------------------------ clock

    /** Once a second, on the global region thread. */
    private void tick() {
        if (ended.get()) return;

        if (System.currentTimeMillis() >= endsAt) {
            plugin.matches().end();
            return;
        }

        if (shotClockEndsAt > 0 && System.currentTimeMillis() >= shotClockEndsAt) {
            turnover(opposite(possession), "Shot clock violation");
            return;
        }

        for (UUID id : players.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;

            Sched.onEntity(plugin, player, () -> {
                Sidebar sidebar = sidebars.get(player.getUniqueId());
                if (sidebar != null) sidebar.render(lines(player));
            });
        }

        Player handler = holderPlayer();
        if (handler != null && plugin.settings().handlerSlowness()) {
            Sched.onEntity(plugin, handler, () -> handler.addPotionEffect(
                    new PotionEffect(PotionEffectType.SLOWNESS, 40, 0, false, false)));
        }
    }

    // ------------------------------------------------------------------ possession

    Team possession() {
        return possession;
    }

    boolean inMatch(Player player) {
        return players.containsKey(player.getUniqueId());
    }

    boolean isHandler(Player player) {
        return player != null && player.getUniqueId().equals(holder);
    }

    Player holderPlayer() {
        UUID id = holder;
        return id == null ? null : Bukkit.getPlayer(id);
    }

    String handlerName() {
        Player handler = holderPlayer();
        return handler == null ? "loose" : handler.getName();
    }

    int shotClockSeconds() {
        if (!started || ended.get() || shotClockEndsAt <= 0) return 0;
        return (int) Math.max(0L, Math.ceil((shotClockEndsAt - System.currentTimeMillis()) / 1000.0));
    }

    /**
     * How closely the shooter is guarded, from 0 (wide open) to 1 (smothered).
     *
     * <p>Called from the shooter's own thread; the players in a match share one court and
     * therefore one region, so reading their positions here is a same-region read.
     */
    double contest(Player shooter) {
        if (!started || ended.get()) return 0.0;
        Team mine = players.get(shooter.getUniqueId());
        if (mine == null) return 0.0;

        double nearest = Double.MAX_VALUE;
        for (Map.Entry<UUID, Team> entry : players.entrySet()) {
            if (entry.getValue() == mine) continue;
            Player other = Bukkit.getPlayer(entry.getKey());
            if (other == null || !other.getWorld().equals(shooter.getWorld())) continue;
            nearest = Math.min(nearest, other.getLocation().distance(shooter.getLocation()));
        }

        double radius = plugin.settings().contestRadius();
        if (nearest > radius) return 0.0;
        return Math.max(0.0, Math.min(1.0, 1.0 - (nearest - 0.8) / radius));
    }

    private void giveBall(Player player) {
        if (player == null) return;
        Sched.onEntity(plugin, player, () -> {
            clearBalls(player);
            player.getInventory().addItem(plugin.ballItems().create());
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.3f);
            player.sendActionBar(Component.text(
                    "Your ball — shoot, or drive past your defender", NamedTextColor.GOLD));
        });
    }

    private void setPossession(Team team, Player next, String reason) {
        possession = team;
        holder = next == null ? null : next.getUniqueId();
        shotClockEndsAt = System.currentTimeMillis() + plugin.settings().shotClockSeconds() * 1000L;

        for (UUID id : players.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;
            boolean keeper = next != null && id.equals(next.getUniqueId());
            if (keeper) continue;
            Sched.onEntity(plugin, player, () -> {
                clearBalls(player);
                player.removePotionEffect(PotionEffectType.SLOWNESS);
            });
        }

        if (next != null) {
            giveBall(next);
        } else {
            announce(Component.text(reason, NamedTextColor.GRAY));
        }
    }

    private void turnover(Team to, String reason) {
        if (ended.get()) return;
        Player next = randomPlayer(to);
        setPossession(to, next, reason);
        if (next != null) {
            announce(Component.text(reason + " — " + next.getName() + " gets the ball.",
                    NamedTextColor.YELLOW));
            next.playSound(next.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.8f);
        }
    }

    /** Called on the global thread when a basket is scored. */
    void onScore(Team scoring) {
        if (ended.get() || !started) return;
        Team next = opposite(scoring);
        Sched.delayGlobal(plugin, () -> {
            if (!ended.get()) turnover(next, "Basket — ball goes the other way");
        }, 25L);
    }

    /**
     * A shot left the handler's hands. The clock gets a short grace so a ball in the air is never a
     * shot clock violation; a miss that nobody collects still becomes a turnover.
     */
    void onShotReleased(Player player) {
        if (!started || ended.get() || !isHandler(player)) return;
        long grace = System.currentTimeMillis() + 3000L;
        if (shotClockEndsAt < grace) shotClockEndsAt = grace;
    }

    /** A ball was picked up off the floor; whoever has it now has possession. */
    void onPickup(Player player) {
        if (ended.get() || !started) return;
        Team team = players.get(player.getUniqueId());
        if (team == null) return;

        Team previous = possession;
        possession = team;
        holder = player.getUniqueId();
        shotClockEndsAt = System.currentTimeMillis()
                + (team == previous ? plugin.settings().shotClockSeconds() : 14) * 1000L;

        for (UUID id : players.keySet()) {
            if (id.equals(player.getUniqueId())) continue;
            Player other = Bukkit.getPlayer(id);
            if (other == null) continue;
            Sched.onEntity(plugin, other, () -> clearBalls(other));
        }

        if (team != previous) {
            announce(Component.text(player.getName() + " comes up with the ball.",
                    NamedTextColor.YELLOW));
        }
    }

    /**
     * A defender reaching in. Only works when they are close to the handler, and only some of the
     * time, so stealing is a risk rather than a free button.
     *
     * @return true when a steal was actually attempted (successful or not)
     */
    boolean trySteal(Player thief) {
        if (!started || ended.get()) return false;

        Player handler = holderPlayer();
        if (handler == null || handler.equals(thief)) return false;

        Team thiefTeam = players.get(thief.getUniqueId());
        if (thiefTeam == null || thiefTeam == possession) return false;
        if (!thief.getWorld().equals(handler.getWorld())) return false;

        double reach = plugin.settings().contestRadius() + 0.8;
        if (thief.getLocation().distanceSquared(handler.getLocation()) > reach * reach) {
            return false;
        }

        long now = System.currentTimeMillis();
        Long readyAt = stealCooldowns.get(thief.getUniqueId());
        if (readyAt != null && now < readyAt) return false;
        stealCooldowns.put(thief.getUniqueId(), now + 1200L);

        if (Math.random() >= plugin.settings().stealChance()) {
            thief.sendActionBar(Component.text("Steal attempt — no good", NamedTextColor.RED));
            thief.playSound(thief.getLocation(), Sound.ENTITY_PLAYER_ATTACK_WEAK, 0.7f, 0.8f);
            handler.playSound(handler.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.6f, 1.4f);
            return true;
        }

        possession = thiefTeam;
        holder = thief.getUniqueId();
        shotClockEndsAt = now + 14 * 1000L;

        Sched.onEntity(plugin, handler, () -> clearBalls(handler));
        giveBall(thief);

        thief.playSound(thief.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1.2f);
        thief.sendActionBar(Component.text("STEAL!", NamedTextColor.GREEN));
        announce(Component.text(thief.getName() + " steals the ball from " + handler.getName() + "!",
                NamedTextColor.GREEN));
        return true;
    }

    // ------------------------------------------------------------------ scores

    Team teamOf(UUID playerId) {
        return players.get(playerId);
    }

    void addScore(Team team, int points) {
        if (team == null) return;
        (team == Team.RED ? red : blue).addAndGet(points);
    }

    int score(Team team) {
        return team == Team.RED ? red.get() : blue.get();
    }

    Map<UUID, Team> players() {
        return Map.copyOf(players);
    }

    Court court() {
        return court;
    }

    CourtType type() {
        return type;
    }

    String label() {
        return label;
    }

    int secondsLeft() {
        return (int) Math.max(0L, Math.ceil((endsAt - System.currentTimeMillis()) / 1000.0));
    }

    // ------------------------------------------------------------------ sidebar

    private void startSidebar(Player player) {
        Sidebar sidebar = new Sidebar(player, plugin.settings().scoreboardTitle());
        sidebars.put(player.getUniqueId(), sidebar);
        sidebar.render(lines(player));
    }

    /** Must be called on the viewer's own thread. */
    private List<Component> lines(Player viewer) {
        List<Component> out = new ArrayList<>(9);
        out.add(Component.text(label, NamedTextColor.AQUA));
        out.add(Component.empty());
        out.add(Component.text("RED   ", NamedTextColor.RED)
                .append(Component.text(red.get(), NamedTextColor.WHITE)));
        out.add(Component.text("BLUE  ", NamedTextColor.BLUE)
                .append(Component.text(blue.get(), NamedTextColor.WHITE)));
        out.add(Component.empty());

        int shot = shotClockSeconds();
        out.add(Component.text("Shot clock ", NamedTextColor.GRAY)
                .append(Component.text(shot + "s",
                        shot <= 5 ? NamedTextColor.RED : NamedTextColor.WHITE)));
        out.add(Component.text("Game ", NamedTextColor.GRAY)
                .append(Component.text(format(secondsLeft()), NamedTextColor.WHITE)));
        out.add(Component.text("Ball: ", NamedTextColor.GRAY)
                .append(Component.text(handlerName(), NamedTextColor.WHITE)));

        double contest = contest(viewer);
        out.add(Component.text(contest > 0.05 ? "Contested shot" : "Open look",
                contest > 0.05 ? NamedTextColor.RED : NamedTextColor.GREEN));
        return out;
    }

    // ------------------------------------------------------------------ end

    /** Must run on the global region thread. */
    void end() {
        if (!ended.compareAndSet(false, true)) return;

        if (clockTask != null) clockTask.cancel();
        if (lock != null) lock.release();

        int redScore = red.get();
        int blueScore = blue.get();
        Component result;
        if (redScore == blueScore) {
            result = Component.text("Draw! " + redScore + " - " + blueScore, NamedTextColor.YELLOW);
        } else {
            boolean redWins = redScore > blueScore;
            result = Component.text((redWins ? "Red" : "Blue") + " wins "
                            + Math.max(redScore, blueScore) + " - " + Math.min(redScore, blueScore) + "!",
                    redWins ? NamedTextColor.RED : NamedTextColor.BLUE);
        }

        Bukkit.getServer().broadcast(Basketball.prefix()
                .append(Component.text("Full time: ", NamedTextColor.GOLD))
                .append(result));

        for (UUID id : players.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;

            Sched.onEntity(plugin, player, () -> {
                Sidebar sidebar = sidebars.remove(player.getUniqueId());
                if (sidebar != null) sidebar.hide();
                clearBalls(player);
                player.removePotionEffect(PotionEffectType.SLOWNESS);
                player.showTitle(Title.title(
                        Component.text("Full time", NamedTextColor.GOLD),
                        result,
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(500))));
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            });
        }

        sidebars.clear();
        stealCooldowns.clear();
        plugin.matches().clear(this);
    }

    // ------------------------------------------------------------------ helpers

    private void clearBalls(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (plugin.ballItems().isBall(contents[i])) player.getInventory().setItem(i, null);
        }
        if (plugin.ballItems().isBall(player.getInventory().getItemInOffHand())) {
            player.getInventory().setItemInOffHand(null);
        }
    }

    private Team randomTeam() {
        List<Team> present = new ArrayList<>();
        for (Team team : players.values()) {
            if (!present.contains(team)) present.add(team);
        }
        if (present.isEmpty()) return null;
        return present.get((int) (Math.random() * present.size()));
    }

    private Player randomPlayer(Team team) {
        List<Player> online = new ArrayList<>();
        for (Map.Entry<UUID, Team> entry : players.entrySet()) {
            if (entry.getValue() != team) continue;
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) online.add(player);
        }
        if (online.isEmpty()) return null;
        return online.get((int) (Math.random() * online.size()));
    }

    private static Team opposite(Team team) {
        return team == Team.RED ? Team.BLUE : Team.RED;
    }

    private void announce(Component message) {
        for (UUID id : players.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;
            Sched.onEntity(plugin, player, () -> player.sendMessage(Basketball.prefix().append(message)));
        }
    }

    private static String format(int seconds) {
        int minutes = seconds / 60;
        int remainder = seconds % 60;
        return minutes + ":" + (remainder < 10 ? "0" : "") + remainder;
    }
}
