package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;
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
    private final Map<UUID, Team> players;
    private final AtomicInteger red = new AtomicInteger();
    private final AtomicInteger blue = new AtomicInteger();
    private final AtomicBoolean ended = new AtomicBoolean();
    private final Map<UUID, Sidebar> sidebars = new ConcurrentHashMap<>();
    private final Map<UUID, ScheduledTask> renderTasks = new ConcurrentHashMap<>();
    private final long endsAt;
    private ScheduledTask clockTask;

    Match(Basketball plugin, Court court, Map<UUID, Team> players, int seconds) {
        this.plugin = plugin;
        this.court = court;
        this.players = new ConcurrentHashMap<>(players);
        this.endsAt = System.currentTimeMillis() + seconds * 1000L;
    }

    /** Must run on the global region thread. */
    void begin() {
        for (Map.Entry<UUID, Team> entry : players.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) continue;

            Location spawn = court == null ? null : court.spawn(entry.getValue());
            Sched.onEntity(plugin, player, () -> {
                // teleportAsync is the region-safe path: the player may cross region borders.
                if (spawn != null && spawn.getWorld() != null) player.teleportAsync(spawn);
                giveBall(player);
                startSidebar(player);
            });
        }

        clockTask = Sched.repeatGlobal(plugin, this::tickClock, 20L, 20L);
    }

    private void giveBall(Player player) {
        for (var stack : player.getInventory().getContents()) {
            if (plugin.ballItems().isBall(stack)) return;
        }
        player.getInventory().addItem(plugin.ballItems().create());
    }

    private void startSidebar(Player player) {
        Sidebar sidebar = new Sidebar(plugin, player, plugin.settings().scoreboardTitle());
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
