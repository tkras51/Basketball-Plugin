package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

/**
 * One sidebar per player, created and updated only from that player's scheduler.
 *
 * <p>Sharing a single {@link Scoreboard} would mean mutating it from whichever thread last scored,
 * which is exactly the kind of cross-region write Folia rejects.
 */
final class Sidebar {

    private static final String ENTRIES = "123456";

    private final Player player;
    private final String title;
    private final String mode;
    private Scoreboard board;
    private Objective objective;
    private org.bukkit.scoreboard.Team[] lines;

    Sidebar(Player player, String title, String mode) {
        this.player = player;
        this.title = title;
        this.mode = mode;
    }

    /** Must be called on the owning player's thread. */
    void render(int red, int blue, int secondsLeft, boolean running) {
        ensureBoard();
        setLine(6, Component.empty());
        setLine(5, Component.text(mode, NamedTextColor.AQUA));
        setLine(4, Component.text("Red: ", NamedTextColor.RED)
                .append(Component.text(red, NamedTextColor.WHITE)));
        setLine(3, Component.text("Blue: ", NamedTextColor.BLUE)
                .append(Component.text(blue, NamedTextColor.WHITE)));
        setLine(2, Component.empty());
        setLine(1, Component.text(running ? "Time: " : "Full time", NamedTextColor.GRAY)
                .append(running
                        ? Component.text(format(secondsLeft), NamedTextColor.WHITE)
                        : Component.empty()));
    }

    private void ensureBoard() {
        if (board != null) return;

        board = Bukkit.getScoreboardManager().getNewScoreboard();
        objective = board.registerNewObjective("basketball", Criteria.DUMMY, Component.text(title));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);

        lines = new org.bukkit.scoreboard.Team[6];
        for (int i = 0; i < lines.length; i++) {
            org.bukkit.scoreboard.Team line = board.registerNewTeam("basketball_line_" + i);
            // Entries must be unique; colour codes render as invisible text.
            line.addEntry("\u00A7" + ENTRIES.charAt(i));
            lines[i] = line;
        }

        player.setScoreboard(board);
    }

    private void setLine(int score, Component text) {
        org.bukkit.scoreboard.Team line = lines[lines.length - score];
        if (line != null) line.prefix(text);
    }

    /** Must be called on the owning player's thread. */
    void hide() {
        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    private static String format(int seconds) {
        int minutes = seconds / 60;
        int remainder = seconds % 60;
        return minutes + ":" + (remainder < 10 ? "0" : "") + remainder;
    }
}
