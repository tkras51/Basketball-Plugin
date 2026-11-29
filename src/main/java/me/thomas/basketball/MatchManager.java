package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MatchManager {

    private final Basketball plugin;
    private final Map<UUID, Team> waiting = new ConcurrentHashMap<>();
    private volatile Match match;

    MatchManager(Basketball plugin) {
        this.plugin = plugin;
    }

    boolean running() {
        return match != null;
    }

    Match current() {
        return match;
    }

    int waitingCount() {
        return waiting.size();
    }

    Map<UUID, Team> waiting() {
        return Map.copyOf(waiting);
    }

    boolean join(Player player, Team team) {
        if (match != null) return false;
        waiting.put(player.getUniqueId(), team);
        return true;
    }

    boolean leave(Player player) {
        return waiting.remove(player.getUniqueId()) != null;
    }

    void clearWaiting() {
        waiting.clear();
    }

    /**
     * Starts a match with everyone currently waiting.
     *
     * @return false when a match is already running or nobody has joined.
     */
    boolean start(Court court, int seconds) {
        if (match != null || waiting.isEmpty()) return false;

        Map<UUID, Team> participants = new ConcurrentHashMap<>(waiting);
        waiting.clear();
        int duration = seconds > 0 ? seconds : plugin.settings().defaultDurationSeconds();

        Sched.global(plugin, () -> {
            Match started = new Match(plugin, court, participants, duration);
            match = started;
            started.begin();
            Bukkit.getServer().broadcast(Basketball.prefix()
                    .append(Component.text("A match has started! Duration: "
                            + duration + "s.", NamedTextColor.GREEN)));
        });
        return true;
    }

    void end() {
        Match current = match;
        if (current != null) Sched.global(plugin, current::end);
    }

    void clear(Match finished) {
        if (match == finished) match = null;
    }

    /** Called from onDisable; scheduling is no longer available, so run inline. */
    void shutdown() {
        Match current = match;
        match = null;
        waiting.clear();
        if (current != null) current.end();
    }

    /** Runs on the global region thread, dispatched by the scoring ball. */
    void recordScore(UUID shooterId, String shooterName, int points, boolean three) {
        Sched.global(plugin, () -> {
            Match current = match;
            Team team = current == null ? null : current.teamOf(shooterId);
            if (current != null && team != null) current.addScore(team, points);

            plugin.stats().add(shooterId, shooterName, points);

            Component message = Basketball.prefix()
                    .append(Component.text(shooterName, NamedTextColor.WHITE))
                    .append(Component.text(" scored ", NamedTextColor.GRAY))
                    .append(Component.text(points + (three ? " points (three!)" : " points"),
                            NamedTextColor.GOLD));
            if (team != null) {
                message = message.append(Component.text(" for ", NamedTextColor.GRAY))
                        .append(team.component());
            }
            Bukkit.getServer().broadcast(message);
        });
    }
}
