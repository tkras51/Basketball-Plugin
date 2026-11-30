package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The lobby.
 *
 * <p>Everyone waiting shares one format: a court type and a team size. Players pick a team, and as
 * soon as both teams are full the match starts automatically. The format rules are enforced here,
 * not just hidden in the menu: 1v1/2v2 only on a halfcourt, 4v4/5v5 only on a full court, 3v3 on
 * either.
 */
public final class MatchManager {

    public enum JoinResult {
        OK,
        MATCH_RUNNING,
        INVALID_FORMAT,
        NO_COURT,
        DIFFERENT_FORMAT,
        TEAM_FULL
    }

    private record Waiting(CourtType type, int teamSize, Team team) {
    }

    private final Basketball plugin;
    private final Map<UUID, Waiting> waiting = new ConcurrentHashMap<>();
    private volatile Match match;
    private volatile CourtType queueType;
    private volatile int queueTeamSize;
    private volatile boolean starting;

    MatchManager(Basketball plugin) {
        this.plugin = plugin;
    }

    boolean running() {
        return match != null || starting;
    }

    Match current() {
        return match;
    }

    /** The running match a player is part of, or null. */
    Match matchOf(Player player) {
        Match current = match;
        if (current == null || player == null) return null;
        return current.inMatch(player) ? current : null;
    }

    /** A player picked a loose ball up; the running match takes ownership of it. */
    void onPickup(Player player) {
        Match current = match;
        if (current != null) current.onPickup(player);
    }

    int waitingCount() {
        return waiting.size();
    }

    Map<UUID, Team> waiting() {
        Map<UUID, Team> teams = new LinkedHashMap<>();
        for (Map.Entry<UUID, Waiting> entry : waiting.entrySet()) {
            teams.put(entry.getKey(), entry.getValue().team());
        }
        return Map.copyOf(teams);
    }

    boolean isWaiting(Player player) {
        return waiting.containsKey(player.getUniqueId());
    }

    CourtType queueType() {
        return queueType;
    }

    int queueTeamSize() {
        return queueTeamSize;
    }

    int queued(CourtType type, int teamSize, Team team) {
        int count = 0;
        for (Waiting entry : waiting.values()) {
            if (entry.type() == type && entry.teamSize() == teamSize && entry.team() == team) count++;
        }
        return count;
    }

    String queueSummary() {
        Match current = match;
        if (current != null) return "Match in progress: " + current.label();
        if (starting) return "A match is starting…";
        CourtType type = queueType;
        if (type == null || waiting.isEmpty()) return "Nobody is waiting. Pick a format!";

        int size = queueTeamSize;
        return queueLabel() + " — Red " + queued(type, size, Team.RED) + "/" + size
                + ", Blue " + queued(type, size, Team.BLUE) + "/" + size;
    }

    String queueLabel() {
        CourtType type = queueType;
        if (type == null) return "Open lobby";
        return queueTeamSize + "v" + queueTeamSize + " · " + type.displayName();
    }

    JoinResult join(Player player, CourtType type, int teamSize, Team team) {
        if (match != null || starting) return JoinResult.MATCH_RUNNING;
        if (!type.supports(teamSize)) return JoinResult.INVALID_FORMAT;
        if (plugin.courts().forType(type) == null) return JoinResult.NO_COURT;

        synchronized (this) {
            if (!waiting.isEmpty() && (queueType != type || queueTeamSize != teamSize)) {
                return JoinResult.DIFFERENT_FORMAT;
            }
            if (queued(type, teamSize, team) >= teamSize) return JoinResult.TEAM_FULL;

            waiting.put(player.getUniqueId(), new Waiting(type, teamSize, team));
            queueType = type;
            queueTeamSize = teamSize;
        }

        tryStart();
        return JoinResult.OK;
    }

    boolean leave(Player player) {
        synchronized (this) {
            boolean removed = waiting.remove(player.getUniqueId()) != null;
            if (removed && waiting.isEmpty()) {
                queueType = null;
                queueTeamSize = 0;
            }
            return removed;
        }
    }

    void clearWaiting() {
        synchronized (this) {
            waiting.clear();
            queueType = null;
            queueTeamSize = 0;
        }
    }

    private void tryStart() {
        Court court;
        CourtType type;
        int teamSize;
        Map<UUID, Team> players = new LinkedHashMap<>();

        synchronized (this) {
            if (match != null || starting || queueType == null) return;

            type = queueType;
            teamSize = queueTeamSize;
            if (queued(type, teamSize, Team.RED) < teamSize
                    || queued(type, teamSize, Team.BLUE) < teamSize) {
                return;
            }

            court = plugin.courts().forType(type);
            if (court == null) return;

            for (Map.Entry<UUID, Waiting> entry : waiting.entrySet()) {
                Waiting entryValue = entry.getValue();
                if (entryValue.type() == type && entryValue.teamSize() == teamSize) {
                    players.put(entry.getKey(), entryValue.team());
                }
            }

            waiting.clear();
            queueType = null;
            queueTeamSize = 0;
            starting = true;
        }

        startMatch(court, players, type, teamSize, plugin.settings().defaultDurationSeconds());
    }

    /** Admin override: start whatever is in the lobby, even with uneven teams. */
    boolean startQueued(int seconds) {
        if (match != null || starting) return false;

        Court court;
        CourtType type;
        int teamSize;
        Map<UUID, Team> players = new LinkedHashMap<>();

        synchronized (this) {
            if (waiting.isEmpty() || queueType == null) return false;
            if (queued(queueType, queueTeamSize, Team.RED) == 0
                    || queued(queueType, queueTeamSize, Team.BLUE) == 0) {
                return false;
            }

            type = queueType;
            teamSize = queueTeamSize;
            court = plugin.courts().forType(type);
            if (court == null) court = plugin.courts().active();
            if (court == null) return false;

            for (Map.Entry<UUID, Waiting> entry : waiting.entrySet()) {
                players.put(entry.getKey(), entry.getValue().team());
            }
            waiting.clear();
            queueType = null;
            queueTeamSize = 0;
            starting = true;
        }

        startMatch(court, players, type, teamSize,
                seconds > 0 ? seconds : plugin.settings().defaultDurationSeconds());
        return true;
    }

    private void startMatch(Court court, Map<UUID, Team> players, CourtType type,
                            int teamSize, int seconds) {
        Sched.global(plugin, () -> {
            Match started = new Match(plugin, court, players, seconds, type, teamSize);
            match = started;
            starting = false;
            started.begin();

            Bukkit.getServer().broadcast(Basketball.prefix()
                    .append(Component.text("A " + teamSize + "v" + teamSize + " game on the "
                            + type.displayName().toLowerCase(java.util.Locale.ROOT)
                            + " has started! " + started.secondsLeft() + "s on the clock.",
                            NamedTextColor.GREEN)));
        });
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
        starting = false;
        waiting.clear();
        queueType = null;
        queueTeamSize = 0;
        if (current != null) current.end();
    }

    /** Runs on the global region thread, dispatched by the scoring ball. */
    void recordScore(UUID shooterId, String shooterName, int points, boolean three) {
        Sched.global(plugin, () -> {
            Match current = match;
            Team team = current == null ? null : current.teamOf(shooterId);
            if (current != null && team != null) {
                current.addScore(team, points);
                // A make hands the ball to the other team, like a real check ball.
                current.onScore(team);
            }

            plugin.stats().add(shooterId, shooterName, points);

            Component message = Basketball.prefix()
                    .append(Component.text(shooterName, NamedTextColor.WHITE))
                    .append(Component.text(" scored ", NamedTextColor.GRAY))
                    .append(Component.text(points + (three ? " points (three!)" : " points"),
                            NamedTextColor.GOLD));
            if (team != null) {
                message = message.append(Component.text(" for ", NamedTextColor.GRAY))
                        .append(team.component());
            } else {
                message = message.append(Component.text(" in shootaround", NamedTextColor.GRAY));
            }
            Bukkit.getServer().broadcast(message);
        });
    }
}
