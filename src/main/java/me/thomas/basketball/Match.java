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
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A match is a set of players on two teams, two scores and a deadline.
 *
 * <p>Construction, the clock and every score change happen on the global region thread, so the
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
    private final Map<UUID, ScheduledTask> renderTasks = new ConcurrentHashMap<>();
    private final long endsAt;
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
    }

    /** Must run on the global region thread. */
    void begin() {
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
                giveBall(player);
                startSidebar(player);
                player.showTitle(Title.title(
                        Component.text("TIP OFF", NamedTextColor.GOLD),
                        Component.text(label, NamedTextColor.GRAY),
                        Title.Times.times(Duration.ofMillis(200),
                                Duration.ofMillis(1400), Duration.ofMillis(400))));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
            });
        }

        celebrateStart();
        clockTask = Sched.repeatGlobal(plugin, this::tickClock, 20L, 20L);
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

    private void giveBall(Player player) {
        for (var stack : player.getInventory().getContents()) {
            if (plugin.ballItems().isBall(stack)) return;
        }
        player.getInventory().addItem(plugin.ballItems().create());
    }

    private void startSidebar(Player player) {
        Sidebar sidebar = new Sidebar(player, plugin.settings().scoreboardTitle(), label);
        sidebars.put(player.getUniqueId(), sidebar);
        ScheduledTask task = Sched.repeatOnEntity(plugin, player,
                () -> sidebar.render(red.get(), blue.get(), secondsLeft(), !ended.get()), 1L, 20L);
        renderTasks.put(player.getUniqueId(), task);
    }

    private void tickClock() {
        if (ended.get()) return;
        if (System.currentTimeMillis() >= endsAt) plugin.matches().end();
    }

    int secondsLeft() {
        return (int) Math.max(0L, Math.ceil((endsAt - System.currentTimeMillis()) / 1000.0));
    }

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

    /** Must run on the global region thread. */
    void end() {
        if (!ended.compareAndSet(false, true)) return;

        if (clockTask != null) clockTask.cancel();
        for (ScheduledTask task : renderTasks.values()) task.cancel();
        renderTasks.clear();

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
                player.showTitle(Title.title(
                        Component.text("Full time", NamedTextColor.GOLD),
                        result,
                        Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(500))));
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            });
        }

        plugin.matches().clear(this);
    }
}
