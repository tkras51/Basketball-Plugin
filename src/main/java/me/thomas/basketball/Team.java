package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

public enum Team {

    RED("red", "Red", NamedTextColor.RED),
    BLUE("blue", "Blue", NamedTextColor.BLUE);

    private final String id;
    private final String displayName;
    private final NamedTextColor colour;

    Team(String id, String displayName, NamedTextColor colour) {
        this.id = id;
        this.displayName = displayName;
        this.colour = colour;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public NamedTextColor colour() {
        return colour;
    }

    public Component component() {
        return Component.text(displayName, colour);
    }

    public static Team byId(String id) {
        for (Team team : values()) {
            if (team.id.equalsIgnoreCase(id)) return team;
        }
        return null;
    }
}
