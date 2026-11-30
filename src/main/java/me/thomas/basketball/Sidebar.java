package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.List;

/**
 * The in-game scoreboard: score, game clock, shot clock, who has the ball and whether the shot is
 * contested.
 *
 * <p>One sidebar per player, created and updated only from that player's scheduler. Sharing a
 * single {@link Scoreboard} would mean mutating it from whichever thread last scored, which is
 * exactly the kind of cross-region write Folia rejects.
 */
final class Sidebar {

    /** Unique, invisible entries — one per line. Nine lines is all a match needs. */
    private static final String ENTRIES = "0123456789abcdef";

    private final Player player;
    private final String title;
    private Scoreboard board;
    private Objective objective;
    private org.bukkit.scoreboard.Team[] lines;

    Sidebar(Player player, String title) {
        this.player = player;
        this.title = title;
    }

    /** Must be called on the owning player's thread. */
    void render(List<Component> content) {
        ensureBoard(Math.max(1, Math.min(ENTRIES.length(), content.size())));
        objective.displayName(Component.text(title, NamedTextColor.GOLD));

        for (int i = 0; i < lines.length; i++) {
            Component text = i < content.size() ? content.get(i) : Component.empty();
            lines[i].prefix(text);
        }
    }

    private void ensureBoard(int lineCount) {
        if (board != null) return;

        board = Bukkit.getScoreboardManager().getNewScoreboard();
        objective = board.registerNewObjective("basketball", Criteria.DUMMY,
                Component.text(title, NamedTextColor.GOLD));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);

        lines = new org.bukkit.scoreboard.Team[lineCount];
        for (int i = 0; i < lineCount; i++) {
            org.bukkit.scoreboard.Team line = board.registerNewTeam("basketball_line_" + i);
            // Entries must be unique; a colour code renders as nothing on its own.
            line.addEntry("\u00A7" + ENTRIES.charAt(i));
            objective.getScore("\u00A7" + ENTRIES.charAt(i)).setScore(lineCount - i);
            lines[i] = line;
        }

        player.setScoreboard(board);
    }

    /** Must be called on the owning player's thread. */
    void hide() {
        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }
}
