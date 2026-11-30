package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Every menu the plugin shows.
 *
 * <p>Players get Play, Shootaround, Stats and a guide. Staff additionally see a row for building
 * courts, managing courts, match control and reloading. The menu is the primary way to use the
 * plugin; the commands are there for shortcuts and console use.
 */
public final class BasketballGui implements InventoryHolder {

    public enum View {
        MAIN, PLAY_TYPE, PLAY_SIZE, PLAY_TEAM, STAFF, BUILD_TYPE, COURTS, MATCH, GUIDE, CONFIRM_DELETE
    }

    private static final int[] SIZE_SLOTS = {11, 13, 15};

    private final Basketball plugin;
    private final View view;
    private final CourtType courtType;
    private final int teamSize;
    private final String courtName;
    private final List<String> courtNames = new ArrayList<>();
    private Inventory inventory;

    private BasketballGui(Basketball plugin, View view, CourtType courtType,
                          int teamSize, String courtName) {
        this.plugin = plugin;
        this.view = view;
        this.courtType = courtType;
        this.teamSize = teamSize;
        this.courtName = courtName;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    // ------------------------------------------------------------------ opening

    static void openMain(Basketball plugin, Player player) {
        BasketballGui gui = new BasketballGui(plugin, View.MAIN, null, 0, null);
        Inventory inv = gui.create(45, "Basketball · Menu");
        gui.fill(inv);

        inv.setItem(4, item(Material.MAGMA_CREAM, "Basketball", NamedTextColor.GOLD,
                line(plugin.matches().queueSummary(), NamedTextColor.YELLOW),
                line("Play a game, or shoot around on your own.", NamedTextColor.GRAY),
                line("Score, shot clock and ball are on the sidebar.", NamedTextColor.DARK_GRAY)));

        inv.setItem(20, item(Material.LIME_DYE, "Play a Game", NamedTextColor.GREEN,
                line("Pick a court, then a team size, then a team.", NamedTextColor.GRAY),
                line("Both teams fill up and the match starts.", NamedTextColor.GRAY),
                line("1v1 to 5v5, depending on the court.", NamedTextColor.DARK_GRAY)));

        inv.setItem(22, item(Material.ORANGE_DYE, "Shootaround", NamedTextColor.GOLD,
                line("Teleport to a halfcourt with a ball.", NamedTextColor.GRAY),
                line("No clock, no teams — just you and the rim.", NamedTextColor.GRAY)));

        inv.setItem(24, item(Material.PAPER, "My Stats", NamedTextColor.AQUA,
                line("Points scored: " + plugin.stats().points(player.getUniqueId()),
                        NamedTextColor.WHITE),
                line("Click for the top five scorers.", NamedTextColor.GRAY)));

        if (plugin.matches().isWaiting(player)) {
            inv.setItem(29, item(Material.BARRIER, "Leave the Lobby", NamedTextColor.RED,
                    line("You are queued.", NamedTextColor.GRAY),
                    line(plugin.matches().queueSummary(), NamedTextColor.YELLOW),
                    line("Click to leave.", NamedTextColor.RED)));
        } else {
            inv.setItem(29, item(Material.WHITE_BANNER, "Lobby", NamedTextColor.WHITE,
                    line(plugin.matches().queueSummary(), NamedTextColor.YELLOW),
                    line("Click to check the queue.", NamedTextColor.GRAY)));
        }

        inv.setItem(33, item(Material.BOOK, "How to Play · Commands", NamedTextColor.YELLOW,
                line("Shot meter, release timing, steals,", NamedTextColor.GRAY),
                line("court rules and the command list.", NamedTextColor.GRAY)));

        // Staff tools are only placed for staff: a normal player sees no trace of them.
        if (player.hasPermission("basketball.admin")) {
            inv.setItem(36, item(Material.BRICKS, "Staff · Build a Court", NamedTextColor.LIGHT_PURPLE,
                    line("Builds a real court at your feet.", NamedTextColor.GRAY),
                    line("Halfcourt (1 hoop) or full court (2 hoops).", NamedTextColor.GRAY),
                    line("Clears 10 blocks of headroom.", NamedTextColor.DARK_GRAY)));
            inv.setItem(38, item(Material.COMPARATOR, "Staff · Manage Courts", NamedTextColor.LIGHT_PURPLE,
                    line("See every built court.", NamedTextColor.GRAY),
                    line("Select one, or shift-click to delete it.", NamedTextColor.GRAY)));
            inv.setItem(40, item(Material.REDSTONE, "Staff · Match Control", NamedTextColor.LIGHT_PURPLE,
                    line("Start, stop or reset the lobby.", NamedTextColor.GRAY),
                    line("Also reloads the plugin.", NamedTextColor.GRAY)));
            inv.setItem(42, item(Material.CLOCK, "Staff · Reload", NamedTextColor.LIGHT_PURPLE,
                    line("Reloads config.yml, hoops and courts.", NamedTextColor.GRAY)));
        }

        player.openInventory(inv);
        click(player);
    }

    static void openPlayType(Basketball plugin, Player player) {
        BasketballGui gui = new BasketballGui(plugin, View.PLAY_TYPE, null, 0, null);
        Inventory inv = gui.create(27, "Play · Choose a Court");
        gui.fill(inv);

        inv.setItem(4, gui.lobbyStatus());

        inv.setItem(11, item(Material.OAK_PLANKS, "Halfcourt", NamedTextColor.GOLD,
                line("One hoop, 15 x 15 blocks.", NamedTextColor.GRAY),
                line("Shootaround and " + CourtType.HALFCOURT.modeSummary() + ".",
                        NamedTextColor.GREEN),
                line("Small court, quick games.", NamedTextColor.GRAY)));

        inv.setItem(15, item(Material.SMOOTH_STONE, "Full Court", NamedTextColor.AQUA,
                line("Two hoops, 15 x 29 blocks.", NamedTextColor.GRAY),
                line("Games: " + CourtType.FULLCOURT.modeSummary() + ".", NamedTextColor.GREEN),
                line("Run the floor end to end.", NamedTextColor.GRAY)));

        inv.setItem(22, item(Material.ARROW, "Back", NamedTextColor.WHITE,
                line("Return to the main menu.", NamedTextColor.GRAY)));

        player.openInventory(inv);
        click(player);
    }

    static void openPlaySize(Basketball plugin, Player player, CourtType type) {
        BasketballGui gui = new BasketballGui(plugin, View.PLAY_SIZE, type, 0, null);
        Inventory inv = gui.create(27, "Play · " + type.displayName() + " · Team Size");
        gui.fill(inv);

        inv.setItem(4, gui.lobbyStatus());

        List<Integer> sizes = type.teamSizes();
        for (int i = 0; i < sizes.size() && i < SIZE_SLOTS.length; i++) {
            int size = sizes.get(i);
            inv.setItem(SIZE_SLOTS[i], item(Material.PLAYER_HEAD,
                    size + "v" + size, NamedTextColor.YELLOW,
                    line(size + " player" + (size == 1 ? "" : "s") + " per team — "
                            + (size * 2) + " total.", NamedTextColor.GRAY),
                    line("Court: " + type.displayName() + ".", NamedTextColor.GRAY),
                    line("Queued: Red " + plugin.matches().queued(type, size, Team.RED)
                            + " · Blue " + plugin.matches().queued(type, size, Team.BLUE),
                            NamedTextColor.WHITE),
                    line("Click to choose a team.", NamedTextColor.GREEN)));
        }

        inv.setItem(22, item(Material.ARROW, "Back", NamedTextColor.WHITE,
                line("Choose a different court type.", NamedTextColor.GRAY)));

        player.openInventory(inv);
        click(player);
    }

    static void openPlayTeam(Basketball plugin, Player player, CourtType type, int teamSize) {
        BasketballGui gui = new BasketballGui(plugin, View.PLAY_TEAM, type, teamSize, null);
        Inventory inv = gui.create(27, "Play · " + teamSize + "v" + teamSize
                + " · " + type.displayName());
        gui.fill(inv);

        inv.setItem(4, gui.lobbyStatus());

        int red = plugin.matches().queued(type, teamSize, Team.RED);
        int blue = plugin.matches().queued(type, teamSize, Team.BLUE);
        boolean full = red >= teamSize && blue >= teamSize;

        inv.setItem(11, item(Material.RED_WOOL, "Join Red", NamedTextColor.RED,
                line("Red team: " + red + "/" + teamSize, NamedTextColor.WHITE),
                line("Click to take a red spot.", NamedTextColor.GRAY),
                line(full ? "The lobby is starting…" : "Match starts when both teams are full.",
                        NamedTextColor.GREEN)));

        inv.setItem(15, item(Material.BLUE_WOOL, "Join Blue", NamedTextColor.BLUE,
                line("Blue team: " + blue + "/" + teamSize, NamedTextColor.WHITE),
                line("Click to take a blue spot.", NamedTextColor.GRAY),
                line(full ? "The lobby is starting…" : "Match starts when both teams are full.",
                        NamedTextColor.GREEN)));

        if (plugin.matches().isWaiting(player)) {
            inv.setItem(13, item(Material.BARRIER, "Leave the Lobby", NamedTextColor.RED,
                    line("Click to leave the queue.", NamedTextColor.GRAY)));
        }

        inv.setItem(22, item(Material.ARROW, "Back", NamedTextColor.WHITE,
                line("Choose a different team size.", NamedTextColor.GRAY)));

        player.openInventory(inv);
        click(player);
    }

    static void openBuild(Basketball plugin, Player player) {
        BasketballGui gui = new BasketballGui(plugin, View.BUILD_TYPE, null, 0, null);
        Inventory inv = gui.create(27, "Staff · Build a Court");
        gui.fill(inv);

        inv.setItem(4, item(Material.BEACON, "Before you build", NamedTextColor.YELLOW,
                line("Stand at the exact centre of the court.", NamedTextColor.GRAY),
                line("Face the direction the court should run.", NamedTextColor.GRAY),
                line("The build replaces the floor and clears", NamedTextColor.DARK_GRAY),
                line("10 blocks of space above it.", NamedTextColor.DARK_GRAY)));

        inv.setItem(11, item(Material.OAK_PLANKS, "Build Halfcourt", NamedTextColor.GOLD,
                line("15 x 15, one hoop, backboard and pole.", NamedTextColor.GRAY),
                line("Modes: " + CourtType.HALFCOURT.modeSummary() + ".", NamedTextColor.GREEN),
                line("Click to build around you.", NamedTextColor.WHITE)));

        inv.setItem(15, item(Material.SMOOTH_STONE, "Build Full Court", NamedTextColor.AQUA,
                line("15 x 29, two hoops, backboards and poles.", NamedTextColor.GRAY),
                line("Modes: " + CourtType.FULLCOURT.modeSummary() + ".", NamedTextColor.GREEN),
                line("Click to build around you.", NamedTextColor.WHITE)));

        inv.setItem(22, item(Material.ARROW, "Back", NamedTextColor.WHITE,
                line("Return to the main menu.", NamedTextColor.GRAY)));

        player.openInventory(inv);
        click(player);
    }

    /** One place for every staff tool, reachable with /bb admin. */
    static void openStaff(Basketball plugin, Player player) {
        BasketballGui gui = new BasketballGui(plugin, View.STAFF, null, 0, null);
        Inventory inv = gui.create(27, "Staff · Tools");
        gui.fill(inv);

        inv.setItem(10, item(Material.BRICKS, "Build a Court", NamedTextColor.LIGHT_PURPLE,
                line("Builds a court where you stand.", NamedTextColor.GRAY),
                line("Halfcourt or full court.", NamedTextColor.GRAY)));
        inv.setItem(12, item(Material.COMPARATOR, "Manage Courts", NamedTextColor.LIGHT_PURPLE,
                line("List, select and delete courts.", NamedTextColor.GRAY)));
        inv.setItem(14, item(Material.REDSTONE, "Match Control", NamedTextColor.LIGHT_PURPLE,
                line("Start, stop or reset a match.", NamedTextColor.GRAY)));
        inv.setItem(16, item(Material.CLOCK, "Reload", NamedTextColor.LIGHT_PURPLE,
                line("Reload config.yml, hoops and courts.", NamedTextColor.GRAY)));

        inv.setItem(22, item(Material.ARROW, "Back", NamedTextColor.WHITE,
                line("Return to the main menu.", NamedTextColor.GRAY)));

        player.openInventory(inv);
        click(player);
    }

    static void openCourts(Basketball plugin, Player player) {
        BasketballGui gui = new BasketballGui(plugin, View.COURTS, null, 0, null);
        Inventory inv = gui.create(54, "Staff · Courts");
        gui.fill(inv);

        var courts = plugin.courts().all();
        int slot = 0;
        for (Court court : courts) {
            if (slot >= 45) break;
            gui.courtNames.add(court.name());

            boolean active = court.name().equals(plugin.courts().activeName());
            Material material = court.type() == CourtType.HALFCOURT
                    ? Material.OAK_PLANKS : Material.SMOOTH_STONE;
            inv.setItem(slot++, item(material,
                    court.name() + " · " + court.type().displayName(),
                    active ? NamedTextColor.GREEN : NamedTextColor.YELLOW,
                    line("World: " + court.worldName(), NamedTextColor.GRAY),
                    line("Modes: " + court.type().modeSummary(), NamedTextColor.GRAY),
                    line(active ? "ACTIVE COURT" : "Not the active court",
                            active ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY),
                    line("Left-click: make active", NamedTextColor.WHITE),
                    line("Shift-click: delete", NamedTextColor.RED)));
        }

        if (courts.isEmpty()) {
            inv.setItem(22, item(Material.BARRIER, "No courts built yet", NamedTextColor.RED,
                    line("Use Staff · Build a Court to make one.", NamedTextColor.GRAY)));
        }

        inv.setItem(45, item(Material.PAPER, "Courts: " + courts.size(), NamedTextColor.WHITE,
                line("Active: " + (plugin.courts().activeName() == null ? "none"
                        : plugin.courts().activeName()), NamedTextColor.GRAY)));

        inv.setItem(49, item(Material.BRICKS, "Build a New Court", NamedTextColor.LIGHT_PURPLE,
                line("Open the court builder.", NamedTextColor.GRAY)));

        inv.setItem(53, item(Material.ARROW, "Back", NamedTextColor.WHITE,
                line("Return to the main menu.", NamedTextColor.GRAY)));

        player.openInventory(inv);
        click(player);
    }

    static void openDeleteConfirm(Basketball plugin, Player player, String name) {
        BasketballGui gui = new BasketballGui(plugin, View.CONFIRM_DELETE, null, 0, name);
        Inventory inv = gui.create(27, "Staff · Delete " + name);
        gui.fill(inv);

        inv.setItem(4, item(Material.BARRIER, "Delete court '" + name + "'?", NamedTextColor.RED,
                line("The court and its hoops are removed.", NamedTextColor.GRAY),
                line("The built blocks stay in the world.", NamedTextColor.DARK_GRAY)));

        inv.setItem(11, item(Material.RED_CONCRETE, "Yes, delete it", NamedTextColor.RED,
                line("Removes the court and hoops.", NamedTextColor.GRAY)));
        inv.setItem(15, item(Material.LIME_CONCRETE, "Cancel", NamedTextColor.GREEN,
                line("Keep the court.", NamedTextColor.GRAY)));
        inv.setItem(22, item(Material.ARROW, "Back to Courts", NamedTextColor.WHITE));

        player.openInventory(inv);
        click(player);
    }

    static void openMatch(Basketball plugin, Player player) {
        BasketballGui gui = new BasketballGui(plugin, View.MATCH, null, 0, null);
        Inventory inv = gui.create(27, "Staff · Match Control");
        gui.fill(inv);

        inv.setItem(4, gui.lobbyStatus());

        inv.setItem(10, item(Material.LIME_CONCRETE, "Start Match", NamedTextColor.GREEN,
                line("Starts the current lobby now.", NamedTextColor.GRAY),
                line("Needs at least one player on each team.", NamedTextColor.GRAY)));

        inv.setItem(12, item(Material.RED_CONCRETE, "End Match", NamedTextColor.RED,
                line("Ends the running match immediately.", NamedTextColor.GRAY)));

        inv.setItem(14, item(Material.BARRIER, "Reset Lobby", NamedTextColor.YELLOW,
                line("Ends the match and clears the waiting list.", NamedTextColor.GRAY)));

        inv.setItem(16, item(Material.CLOCK, "Reload", NamedTextColor.AQUA,
                line("Reloads config.yml, hoops and courts.", NamedTextColor.GRAY)));

        inv.setItem(22, item(Material.ARROW, "Back", NamedTextColor.WHITE,
                line("Return to the main menu.", NamedTextColor.GRAY)));

        player.openInventory(inv);
        click(player);
    }

    static void openGuide(Basketball plugin, Player player) {
        BasketballGui gui = new BasketballGui(plugin, View.GUIDE, null, 0, null);
        Inventory inv = gui.create(27, "How to Play");
        gui.fill(inv);

        inv.setItem(10, item(Material.MAGMA_CREAM, "Shot Controls", NamedTextColor.GOLD,
                line("Right-click a basketball to start the meter.", NamedTextColor.GRAY),
                line("Release while the white marker is in the green.", NamedTextColor.GREEN),
                line("Sneak (or sneak + click) to pump fake.", NamedTextColor.GRAY)));

        inv.setItem(11, item(Material.SHIELD, "Defense", NamedTextColor.RED,
                line("Only one player has the ball at a time.", NamedTextColor.GRAY),
                line("Right-click with empty hands near them to steal.", NamedTextColor.RED),
                line("Stand close and their shot becomes contested.", NamedTextColor.GRAY)));

        inv.setItem(12, item(Material.CLOCK, "Release Timing", NamedTextColor.YELLOW,
                line("GREEN: perfect release, straight through.", NamedTextColor.GREEN),
                line("YELLOW: slightly early or late, still a look.", NamedTextColor.YELLOW),
                line("RED: way off, likely a miss.", NamedTextColor.RED)));

        inv.setItem(14, item(Material.OAK_SIGN, "Court Rules", NamedTextColor.AQUA,
                line("Halfcourt: shootaround, 1v1, 2v2, 3v3.", NamedTextColor.GRAY),
                line("Full court: 3v3, 4v4, 5v5.", NamedTextColor.GRAY),
                line("1v1/2v2 are halfcourt only; 4v4/5v5 full only.", NamedTextColor.DARK_GRAY)));

        inv.setItem(16, item(Material.LIME_DYE, "Shootaround", NamedTextColor.GREEN,
                line("Opens a halfcourt with a ball.", NamedTextColor.GRAY),
                line("Face a hoop and time a shot.", NamedTextColor.GRAY)));

        inv.setItem(22, item(Material.ARROW, "Back", NamedTextColor.WHITE,
                line("Return to the main menu.", NamedTextColor.GRAY)));

        player.openInventory(inv);
        click(player);
    }

    // ------------------------------------------------------------------ clicks

    void onClick(Player player, int slot, ClickType click) {
        switch (view) {
            case MAIN -> mainClick(player, slot);
            case PLAY_TYPE -> playTypeClick(player, slot);
            case PLAY_SIZE -> playSizeClick(player, slot);
            case PLAY_TEAM -> playTeamClick(player, slot);
            case BUILD_TYPE -> buildClick(player, slot);
            case COURTS -> courtsClick(player, slot, click);
            case CONFIRM_DELETE -> confirmClick(player, slot);
            case MATCH -> matchClick(player, slot);
            case STAFF -> staffClick(player, slot);
            case GUIDE -> guideClick(player, slot);
        }
    }

    private void mainClick(Player player, int slot) {
        switch (slot) {
            case 20 -> openPlayType(plugin, player);
            case 22 -> shootaround(plugin, player);
            case 29 -> {
                if (plugin.matches().isWaiting(player)) {
                    plugin.matches().leave(player);
                    player.closeInventory();
                    player.sendMessage(Basketball.prefix().append(Component.text(
                            "You left the lobby.", NamedTextColor.GRAY)));
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.8f);
                } else {
                    player.sendMessage(Basketball.prefix().append(Component.text(
                            plugin.matches().queueSummary(), NamedTextColor.YELLOW)));
                }
            }
            case 24 -> {
                player.closeInventory();
                sendStats(player);
            }
            case 33 -> openGuide(plugin, player);
            case 36 -> {
                if (requireAdmin(player)) openBuild(plugin, player);
            }
            case 38 -> {
                if (requireAdmin(player)) openCourts(plugin, player);
            }
            case 40 -> {
                if (requireAdmin(player)) openMatch(plugin, player);
            }
            case 42 -> {
                if (requireAdmin(player)) reload(player);
            }
            default -> {
            }
        }
    }

    private void playTypeClick(Player player, int slot) {
        switch (slot) {
            case 11 -> openPlaySize(plugin, player, CourtType.HALFCOURT);
            case 15 -> openPlaySize(plugin, player, CourtType.FULLCOURT);
            case 22 -> openMain(plugin, player);
            default -> {
            }
        }
    }

    private void playSizeClick(Player player, int slot) {
        for (int i = 0; i < SIZE_SLOTS.length; i++) {
            if (SIZE_SLOTS[i] != slot) continue;
            List<Integer> sizes = courtType.teamSizes();
            if (i < sizes.size()) openPlayTeam(plugin, player, courtType, sizes.get(i));
            return;
        }
        if (slot == 22) openPlayType(plugin, player);
    }

    private void playTeamClick(Player player, int slot) {
        if (slot == 11) {
            join(player, Team.RED);
        } else if (slot == 15) {
            join(player, Team.BLUE);
        } else if (slot == 13 && plugin.matches().isWaiting(player)) {
            plugin.matches().leave(player);
            player.sendMessage(Basketball.prefix().append(Component.text(
                    "You left the lobby.", NamedTextColor.GRAY)));
            openMain(plugin, player);
        } else if (slot == 22) {
            openPlaySize(plugin, player, courtType);
        }
    }

    private void join(Player player, Team team) {
        if (!player.hasPermission("basketball.use")) {
            player.sendMessage(Basketball.prefix().append(Component.text(
                    "You do not have permission to play.", NamedTextColor.RED)));
            return;
        }
        MatchManager.JoinResult result = plugin.matches().join(player, courtType, teamSize, team);

        switch (result) {
            case OK -> {
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.4f);
                player.sendMessage(Basketball.prefix()
                        .append(Component.text("Queued as ", NamedTextColor.GRAY))
                        .append(team.component())
                        .append(Component.text(" for " + teamSize + "v" + teamSize + " on the "
                                + courtType.displayName().toLowerCase(java.util.Locale.ROOT)
                                + ".", NamedTextColor.GRAY)));
                player.sendMessage(Component.text("  " + plugin.matches().queueSummary(),
                        NamedTextColor.YELLOW));
            }
            case MATCH_RUNNING -> player.sendMessage(Basketball.prefix().append(Component.text(
                    "A match is already running. Finish it first, or use Shootaround.",
                    NamedTextColor.RED)));
            case INVALID_FORMAT -> player.sendMessage(Basketball.prefix().append(Component.text(
                    teamSize + "v" + teamSize + " is not allowed on a "
                            + courtType.displayName().toLowerCase(java.util.Locale.ROOT)
                            + ". Allowed: " + courtType.modeSummary() + ".",
                    NamedTextColor.RED)));
            case NO_COURT -> player.sendMessage(Basketball.prefix().append(Component.text(
                    "No " + courtType.displayName().toLowerCase(java.util.Locale.ROOT)
                            + " has been built yet. Ask staff to build one with /bb court build.",
                    NamedTextColor.RED)));
            case DIFFERENT_FORMAT -> player.sendMessage(Basketball.prefix().append(Component.text(
                    "The lobby is already set to " + plugin.matches().queueLabel()
                            + ". Join that format, or wait for it to start.",
                    NamedTextColor.RED)));
            case TEAM_FULL -> player.sendMessage(Basketball.prefix().append(Component.text(
                    "That team is full. Try the other colour.", NamedTextColor.RED)));
        }
    }

    private void buildClick(Player player, int slot) {
        switch (slot) {
            case 11 -> {
                CourtBuilder.buildAtPlayer(plugin, player, nextCourtName(CourtType.HALFCOURT),
                        CourtType.HALFCOURT);
            }
            case 15 -> {
                CourtBuilder.buildAtPlayer(plugin, player, nextCourtName(CourtType.FULLCOURT),
                        CourtType.FULLCOURT);
            }
            case 22 -> openMain(plugin, player);
            default -> {
            }
        }
    }

    private void courtsClick(Player player, int slot, ClickType click) {
        if (slot == 53) {
            openMain(plugin, player);
            return;
        }
        if (slot == 49) {
            openBuild(plugin, player);
            return;
        }

        if (slot < 0 || slot >= courtNames.size()) return;
        String name = courtNames.get(slot);
        Court court = plugin.courts().byName(name);
        if (court == null) {
            openCourts(plugin, player);
            return;
        }

        if (click.isShiftClick()) {
            openDeleteConfirm(plugin, player, name);
            return;
        }

        Sched.global(plugin, () -> {
            plugin.courts().select(name);
            Sched.onEntity(plugin, player, () -> {
                player.sendMessage(Basketball.prefix().append(Component.text(
                        "'" + name + "' is now the active court.", NamedTextColor.GREEN)));
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
            });
        });
        player.closeInventory();
    }

    private void confirmClick(Player player, int slot) {
        if (slot == 11) {
            String name = courtName;
            player.closeInventory();
            Sched.global(plugin, () -> {
                int hoops = plugin.hoops().removeByPrefix(name + "-");
                boolean removed = plugin.courts().remove(name);
                plugin.visuals().restart();
                Sched.onEntity(plugin, player, () -> {
                    if (removed) {
                        player.sendMessage(Basketball.prefix().append(Component.text(
                                "Deleted court '" + name + "' and " + hoops
                                        + " hoop(s). The blocks were left in the world.",
                                NamedTextColor.GREEN)));
                    } else {
                        player.sendMessage(Basketball.prefix().append(Component.text(
                                "That court no longer exists.", NamedTextColor.RED)));
                    }
                });
            });
        } else if (slot == 15 || slot == 22) {
            openCourts(plugin, player);
        }
    }

    private void matchClick(Player player, int slot) {
        switch (slot) {
            case 10 -> {
                boolean started = plugin.matches().startQueued(0);
                player.closeInventory();
                player.sendMessage(Basketball.prefix().append(Component.text(
                        started ? "Starting the match now."
                                : "Could not start: the lobby needs at least one player per team.",
                        started ? NamedTextColor.GREEN : NamedTextColor.RED)));
            }
            case 12 -> {
                if (plugin.matches().current() == null) {
                    player.sendMessage(Basketball.prefix().append(Component.text(
                            "No match is running.", NamedTextColor.RED)));
                } else {
                    plugin.matches().end();
                    player.closeInventory();
                    player.sendMessage(Basketball.prefix().append(Component.text(
                            "Ending the match.", NamedTextColor.GRAY)));
                }
            }
            case 14 -> {
                plugin.matches().end();
                plugin.matches().clearWaiting();
                player.closeInventory();
                player.sendMessage(Basketball.prefix().append(Component.text(
                        "Match stopped and the lobby cleared.", NamedTextColor.GREEN)));
            }
            case 16 -> reload(player);
            case 22 -> openMain(plugin, player);
            default -> {
            }
        }
    }

    private void staffClick(Player player, int slot) {
        if (!requireAdmin(player)) return;
        switch (slot) {
            case 10 -> openBuild(plugin, player);
            case 12 -> openCourts(plugin, player);
            case 14 -> openMatch(plugin, player);
            case 16 -> reload(player);
            case 22 -> openMain(plugin, player);
            default -> {
            }
        }
    }

    private void guideClick(Player player, int slot) {
        switch (slot) {
            case 10 -> {
                player.closeInventory();
                player.sendMessage(Component.text("Shot controls", NamedTextColor.GOLD));
                player.sendMessage(Component.text("  1. Hold a basketball.", NamedTextColor.GRAY));
                player.sendMessage(Component.text("  2. Right-click once to start the meter.",
                        NamedTextColor.GRAY));
                player.sendMessage(Component.text("  3. Right-click again in the green window.",
                        NamedTextColor.GREEN));
                player.sendMessage(Component.text("  Sneak + right-click cancels with a pump fake.",
                        NamedTextColor.DARK_GRAY));
            }
            case 11 -> {
                player.closeInventory();
                player.sendMessage(Component.text("Defense", NamedTextColor.GOLD));
                player.sendMessage(Component.text("  One ball, one handler: only they can shoot.",
                        NamedTextColor.GRAY));
                player.sendMessage(Component.text("  Right-click empty-handed near them to steal.",
                        NamedTextColor.RED));
                player.sendMessage(Component.text("  Standing within " + plugin.settings().contestRadius()
                        + " blocks contests the shot.", NamedTextColor.GRAY));
            }
            case 12 -> {
                player.closeInventory();
                player.sendMessage(Component.text("Release timing", NamedTextColor.GOLD));
                player.sendMessage(Component.text("  The boss bar is red until the shot is good.",
                        NamedTextColor.RED));
                player.sendMessage(Component.text("  Release while it is green and the white marker",
                        NamedTextColor.GREEN));
                player.sendMessage(Component.text("  is inside the green part of the ruler.",
                        NamedTextColor.GREEN));
                player.sendMessage(Component.text("  A contested shot has a smaller green window.",
                        NamedTextColor.DARK_GRAY));
            }
            case 14 -> {
                player.closeInventory();
                player.sendMessage(Component.text("Match rules", NamedTextColor.GOLD));
                player.sendMessage(Component.text("  The court is sealed for the whole match.",
                        NamedTextColor.GRAY));
                player.sendMessage(Component.text("  " + plugin.settings().shotClockSeconds()
                        + "s shot clock per possession.", NamedTextColor.GRAY));
                player.sendMessage(Component.text("  First possession goes to a random player.",
                        NamedTextColor.GRAY));
                player.sendMessage(Component.text("  Halfcourt: shootaround, 1v1, 2v2, 3v3.",
                        NamedTextColor.GRAY));
                player.sendMessage(Component.text("  Full court: 3v3, 4v4, 5v5.",
                        NamedTextColor.GRAY));
                player.sendMessage(Component.text("  1v1/2v2 cannot be played on a full court;",
                        NamedTextColor.DARK_GRAY));
                player.sendMessage(Component.text("  4v4/5v5 cannot be played on a halfcourt.",
                        NamedTextColor.DARK_GRAY));
            }
            case 16 -> shootaround(plugin, player);
            case 22 -> openMain(plugin, player);
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ actions

    static void shootaround(Basketball plugin, Player player) {
        if (!player.hasPermission("basketball.use")) {
            player.sendMessage(Basketball.prefix().append(Component.text(
                    "You do not have permission to play.", NamedTextColor.RED)));
            return;
        }
        Court court = plugin.courts().forType(CourtType.HALFCOURT);
        if (court == null) {
            player.closeInventory();
            player.sendMessage(Basketball.prefix().append(Component.text(
                    "No halfcourt has been built yet. Ask staff to build one with /bb court build.",
                    NamedTextColor.RED)));
            return;
        }

        Location spawn = court.spawn(Team.RED);
        if (spawn == null) {
            player.closeInventory();
            player.sendMessage(Basketball.prefix().append(Component.text(
                    "That halfcourt's spawn is missing. Use /bb court list to check it.",
                    NamedTextColor.RED)));
            return;
        }

        player.closeInventory();
        player.teleportAsync(spawn);
        giveBall(plugin, player);
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.3f);
        player.sendMessage(Basketball.prefix().append(Component.text(
                "Shootaround on '" + court.name() + "'. Face the hoop and time your release.",
                NamedTextColor.GREEN)));
        player.sendActionBar(Component.text("Right-click to start · right-click in the GREEN",
                NamedTextColor.GOLD));
    }

    private static void giveBall(Basketball plugin, Player player) {
        for (var stack : player.getInventory().getContents()) {
            if (plugin.ballItems().isBall(stack)) return;
        }
        player.getInventory().addItem(plugin.ballItems().create());
    }

    private void reload(Player player) {
        player.closeInventory();
        Sched.global(plugin, () -> {
            plugin.reloadAll();
            Sched.onEntity(plugin, player, () -> {
                player.sendMessage(Basketball.prefix().append(Component.text(
                        "Configuration, hoops and courts reloaded.", NamedTextColor.GREEN)));
            });
        });
    }

    private void sendStats(Player player) {
        player.sendMessage(Basketball.prefix().append(Component.text(
                "You have scored " + plugin.stats().points(player.getUniqueId()) + " points.",
                NamedTextColor.GOLD)));

        var top = plugin.stats().top(5);
        if (top.isEmpty()) {
            player.sendMessage(Component.text("No scored baskets yet.", NamedTextColor.GRAY));
            return;
        }
        player.sendMessage(Component.text("Top scorers:", NamedTextColor.GOLD));
        int position = 1;
        for (var entry : top) {
            player.sendMessage(Component.text("  " + position++ + ". " + entry.getKey()
                    + " — " + entry.getValue(), NamedTextColor.YELLOW));
        }
    }

    private boolean requireAdmin(Player player) {
        if (player.hasPermission("basketball.admin")) return true;
        player.sendMessage(Basketball.prefix().append(Component.text(
                "That is a staff option.", NamedTextColor.RED)));
        return false;
    }

    private String nextCourtName(CourtType type) {
        String base = type.id();
        String name = base;
        int counter = 2;
        while (plugin.courts().byName(name) != null) {
            name = base + "-" + counter++;
        }
        return name;
    }

    private ItemStack lobbyStatus() {
        return item(Material.PAPER, "Lobby Status", NamedTextColor.WHITE,
                line(plugin.matches().queueSummary(), NamedTextColor.YELLOW),
                line("Everyone waiting shares one format.", NamedTextColor.GRAY),
                line("Both teams fill up, then the match starts.", NamedTextColor.DARK_GRAY));
    }

    // ------------------------------------------------------------------ helpers

    private Inventory create(int size, String title) {
        inventory = Bukkit.createInventory(this, size, Component.text(title));
        return inventory;
    }

    private void fill(Inventory inv) {
        ItemStack filler = item(Material.BLACK_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) inv.setItem(i, filler);
        }
    }

    private static void click(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.4f);
    }

    private static Component line(String text, NamedTextColor colour) {
        return Component.text(text, colour).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack item(Material material, String name, NamedTextColor colour,
                                  Component... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(name, colour).decoration(TextDecoration.ITALIC, false));
            if (lore.length > 0) meta.lore(List.of(lore));
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
