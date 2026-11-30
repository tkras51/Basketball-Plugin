package me.thomas.basketball;

import net.kyori.adventure.text.format.NamedTextColor;

import java.util.List;
import java.util.Locale;

/**
 * The two courts the plugin can build.
 *
 * <p>The size rules are the ones the lobby enforces: 1v1 and 2v2 only make sense on a halfcourt,
 * and 4v4/5v5 need the full length. 3v3 is the one format that works on both.
 */
public enum CourtType {

    HALFCOURT("halfcourt", "Halfcourt", "One hoop, 15 x 15", 15, 15,
            List.of(1, 2, 3), NamedTextColor.GOLD),

    FULLCOURT("fullcourt", "Full Court", "Two hoops, 15 x 29", 15, 29,
            List.of(3, 4, 5), NamedTextColor.AQUA);

    private final String id;
    private final String displayName;
    private final String sizeDescription;
    private final int width;
    private final int length;
    private final List<Integer> teamSizes;
    private final NamedTextColor colour;

    CourtType(String id, String displayName, String sizeDescription, int width, int length,
              List<Integer> teamSizes, NamedTextColor colour) {
        this.id = id;
        this.displayName = displayName;
        this.sizeDescription = sizeDescription;
        this.width = width;
        this.length = length;
        this.teamSizes = teamSizes;
        this.colour = colour;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String sizeDescription() {
        return sizeDescription;
    }

    /** Width across the court in blocks, including both boundary lines. */
    public int width() {
        return width;
    }

    /** Length down the court in blocks, including both boundary lines. */
    public int length() {
        return length;
    }

    public NamedTextColor colour() {
        return colour;
    }

    public boolean supports(int teamSize) {
        return teamSizes.contains(teamSize);
    }

    public List<Integer> teamSizes() {
        return teamSizes;
    }

    public String modeSummary() {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < teamSizes.size(); i++) {
            if (i > 0) builder.append(i == teamSizes.size() - 1 ? " or " : ", ");
            builder.append(teamSizes.get(i)).append("v").append(teamSizes.get(i));
        }
        return builder.toString();
    }

    public static CourtType byId(String id) {
        if (id == null) return null;
        for (CourtType type : values()) {
            if (type.id.equalsIgnoreCase(id) || type.displayName.equalsIgnoreCase(id)) return type;
        }
        return null;
    }

    public static CourtType byIdOrDefault(String id, CourtType fallback) {
        CourtType parsed = byId(id);
        return parsed == null ? fallback : parsed;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public String idLower() {
        return id.toLowerCase(Locale.ROOT);
    }
}
