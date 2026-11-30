package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** {@code /basketball} (alias {@code /bb}). */
public final class BasketballCommand implements CommandExecutor, TabCompleter {

    /** Everything a normal player can run. */
    private static final List<String> PLAYER_COMMANDS = List.of(
            "menu", "play", "shootaround", "leave", "score", "stats", "pack", "help");

    /** Staff-only commands: never listed or suggested to anyone without the permission. */
    private static final List<String> STAFF_COMMANDS = List.of(
            "admin", "ball", "hoop", "court", "start", "stop", "reset", "reload");

    private final Basketball plugin;

    BasketballCommand(Basketball plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            if (args.length == 0 && sender instanceof Player player) {
                if (!player.hasPermission("basketball.use")) {
                    deny(sender);
                    return true;
                }
                BasketballGui.openMain(plugin, player);
            } else {
                help(sender);
            }
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "menu", "play" -> menu(sender);
            case "shootaround" -> shootaround(sender);
            case "ball" -> ball(sender, args);
            case "hoop" -> hoop(sender, args);
            case "court" -> court(sender, args);
            case "leave" -> leave(sender);
            case "start" -> start(sender, args);
            case "stop" -> stop(sender);
            case "reset" -> reset(sender);
            case "score" -> score(sender);
            case "stats" -> stats(sender, args);
            case "pack", "resourcepack", "resource" -> pack(sender);
            case "admin", "staff" -> admin(sender);
            case "reload" -> reload(sender);
            default -> sender.sendMessage(Basketball.prefix()
                    .append(Component.text("Unknown subcommand '" + args[0] + "'. Try /bb help",
                            NamedTextColor.RED)));
        }
        return true;
    }

    // ------------------------------------------------------------------ menus

    private void menu(CommandSender sender) {
        if (sender instanceof Player player) {
            if (!player.hasPermission("basketball.use")) {
                deny(sender);
                return;
            }
            BasketballGui.openMain(plugin, player);
        } else {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "The menu is for players. Use /bb help for console commands.",
                    NamedTextColor.RED)));
        }
    }

    private void shootaround(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "Only players can use shootaround.", NamedTextColor.RED)));
            return;
        }
        if (!player.hasPermission("basketball.use")) {
            deny(sender);
            return;
        }
        BasketballGui.shootaround(plugin, player);
    }

    // ------------------------------------------------------------------ ball

    private void ball(CommandSender sender, String[] args) {
        if (!sender.hasPermission("basketball.give")) {
            deny(sender);
            return;
        }

        Player target;
        if (args.length >= 2) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(Basketball.prefix()
                        .append(Component.text("Player not found: " + args[1], NamedTextColor.RED)));
                return;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("Console must name a player: /bb ball <player>",
                            NamedTextColor.RED)));
            return;
        }

        Sched.onEntity(plugin, target, () -> {
            ItemStack ball = plugin.ballItems().create();
            Map<Integer, ItemStack> leftover = target.getInventory().addItem(ball);
            for (ItemStack drop : leftover.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), drop);
            }
            target.sendMessage(Basketball.prefix().append(Component.text(
                    "You got a basketball. Right-click to start the shot meter.",
                    NamedTextColor.GRAY)));
        });

        if (!target.equals(sender)) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "Gave a basketball to " + target.getName(), NamedTextColor.GRAY)));
        }
    }

    // ------------------------------------------------------------------ hoop (advanced)

    private void hoop(CommandSender sender, String[] args) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "/bb hoop <create|remove|list> [name]  (built courts add their own hoops)",
                    NamedTextColor.RED)));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("Only a player can create a hoop.", NamedTextColor.RED)));
                    return;
                }
                if (args.length < 3) {
                    player.sendMessage(Basketball.prefix().append(Component.text(
                            "/bb hoop create <name> while looking at a block", NamedTextColor.RED)));
                    return;
                }
                Block block = player.getTargetBlockExact(6);
                if (block == null) {
                    player.sendMessage(Basketball.prefix().append(Component.text(
                            "Look at a block within 6 blocks, then run the command.",
                            NamedTextColor.RED)));
                    return;
                }

                String name = args[2].toLowerCase(Locale.ROOT);
                double x = block.getX() + 0.5;
                double y = block.getY() + 1.0 + plugin.settings().rimOffset();
                double z = block.getZ() + 0.5;
                var world = block.getWorld();

                Sched.global(plugin, () -> {
                    if (!plugin.hoops().create(name, world, x, y, z)) {
                        player.sendMessage(Basketball.prefix().append(Component.text(
                                "A hoop called '" + name + "' already exists.", NamedTextColor.RED)));
                        return;
                    }
                    plugin.visuals().restart();
                    Hoop hoop = plugin.hoops().byName(name);
                    if (hoop != null) {
                        Hoop created = hoop;
                        Sched.region(plugin, created.centre(), () -> ring(created));
                    }
                    player.sendMessage(Basketball.prefix().append(Component.text(
                            "Created hoop '" + name + "' — the rim floats above that block.",
                            NamedTextColor.GREEN)));
                });
            }
            case "remove" -> {
                if (args.length < 3) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb hoop remove <name>", NamedTextColor.RED)));
                    return;
                }
                String name = args[2].toLowerCase(Locale.ROOT);
                Sched.global(plugin, () -> {
                    boolean removed = plugin.hoops().remove(name);
                    if (removed) plugin.visuals().restart();
                    sender.sendMessage(Basketball.prefix().append(Component.text(
                            removed ? "Removed hoop '" + name + "'." : "No hoop called '" + name + "'.",
                            removed ? NamedTextColor.GREEN : NamedTextColor.RED)));
                });
            }
            case "list" -> {
                var hoops = plugin.hoops().all();
                if (hoops.isEmpty()) {
                    sender.sendMessage(Basketball.prefix().append(Component.text(
                            "No hoops yet. Build a court, or use /bb hoop create <name>.",
                            NamedTextColor.GRAY)));
                    return;
                }
                sender.sendMessage(Basketball.prefix().append(Component.text(
                        hoops.size() + " hoop(s):", NamedTextColor.GOLD)));
                for (Hoop hoop : hoops) {
                    sender.sendMessage(Component.text("  " + hoop.name() + " — "
                            + hoop.world().getName() + " "
                            + String.format(Locale.ROOT, "%.1f, %.1f, %.1f",
                            hoop.x(), hoop.y(), hoop.z()), NamedTextColor.YELLOW));
                }
            }
            default -> sender.sendMessage(Basketball.prefix()
                    .append(Component.text("/bb hoop <create|remove|list>", NamedTextColor.RED)));
        }
    }

    private void ring(Hoop hoop) {
        Location centre = hoop.centre();
        double radius = hoop.radius();
        hoop.world().spawnParticle(Particle.END_ROD, centre, 1, 0, 0, 0, 0);
        for (int i = 0; i < 40; i++) {
            double angle = (Math.PI * 2 / 40) * i;
            Location point = centre.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            hoop.world().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
        }
        hoop.world().playSound(centre, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);
    }

    // ------------------------------------------------------------------ court

    private void court(CommandSender sender, String[] args) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        if (args.length < 2) {
            usage(sender);
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "build" -> {
                if (args.length < 4) {
                    usage(sender);
                    return;
                }
                CourtType type = CourtType.byId(args[3]);
                if (type == null) {
                    sender.sendMessage(Basketball.prefix().append(Component.text(
                            "Court type must be 'halfcourt' or 'fullcourt'.", NamedTextColor.RED)));
                    return;
                }

                // /bb court build <name> <type> <world> <x> <y> <z> [facing] — console or exact spot.
                if (args.length >= 8) {
                    World world = Bukkit.getWorld(args[4]);
                    if (world == null) {
                        sender.sendMessage(Basketball.prefix().append(Component.text(
                                "No world called '" + args[4] + "'.", NamedTextColor.RED)));
                        return;
                    }
                    int x;
                    int y;
                    int z;
                    try {
                        x = Integer.parseInt(args[5]);
                        y = Integer.parseInt(args[6]);
                        z = Integer.parseInt(args[7]);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(Basketball.prefix().append(Component.text(
                                "x, y and z must be whole numbers.", NamedTextColor.RED)));
                        return;
                    }
                    String facing = args.length >= 9 ? args[8] : "south";
                    if (!CourtBuilder.buildAt(plugin, sender, args[2], type, world, x, y, z, facing)) {
                        sender.sendMessage(Basketball.prefix().append(Component.text(
                                "Facing must be north, south, east or west.", NamedTextColor.RED)));
                    }
                    return;
                }

                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Basketball.prefix().append(Component.text(
                            "Console builds with coordinates: /bb court build <name> <type> "
                                    + "<world> <x> <y> <z> [north|south|east|west]",
                            NamedTextColor.RED)));
                    return;
                }
                CourtBuilder.buildAtPlayer(plugin, player, args[2], type);
            }
            case "list" -> {
                var courts = plugin.courts().all();
                if (courts.isEmpty()) {
                    sender.sendMessage(Basketball.prefix().append(Component.text(
                            "No courts yet. Stand at the centre and use "
                                    + "/bb court build <name> halfcourt|fullcourt.",
                            NamedTextColor.GRAY)));
                    return;
                }
                sender.sendMessage(Basketball.prefix().append(Component.text(
                        courts.size() + " court(s):", NamedTextColor.GOLD)));
                for (Court court : courts) {
                    boolean active = court.name().equals(plugin.courts().activeName());
                    sender.sendMessage(Component.text("  " + court.name() + " — "
                            + court.type().displayName() + " (" + court.type().modeSummary() + ")"
                            + (active ? " [ACTIVE]" : "") + " — " + court.worldName(),
                            active ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
                }
            }
            case "select" -> {
                if (args.length < 3) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb court select <name>", NamedTextColor.RED)));
                    return;
                }
                String name = args[2].toLowerCase(Locale.ROOT);
                Sched.global(plugin, () -> {
                    boolean selected = plugin.courts().select(name);
                    sender.sendMessage(Basketball.prefix().append(Component.text(
                            selected ? "Active court is now '" + name + "'."
                                    : "No court called '" + name + "'.",
                            selected ? NamedTextColor.GREEN : NamedTextColor.RED)));
                });
            }
            case "delete" -> {
                if (args.length < 3) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb court delete <name>", NamedTextColor.RED)));
                    return;
                }
                Court court = plugin.courts().byName(args[2]);
                if (court == null) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("No court called '" + args[2] + "'.",
                                    NamedTextColor.RED)));
                    return;
                }
                String name = court.name();
                Sched.global(plugin, () -> {
                    int hoops = plugin.hoops().removeByPrefix(name + "-");
                    boolean removed = plugin.courts().remove(name);
                    plugin.visuals().restart();
                    sender.sendMessage(Basketball.prefix().append(Component.text(
                            removed ? "Deleted court '" + name + "' and " + hoops
                                    + " hoop(s). The blocks were left in the world."
                                    : "No court called '" + name + "'.",
                            removed ? NamedTextColor.GREEN : NamedTextColor.RED)));
                });
            }
            default -> usage(sender);
        }
    }

    private void usage(CommandSender sender) {
        sender.sendMessage(Basketball.prefix().append(Component.text(
                "/bb court build <name> <halfcourt|fullcourt>", NamedTextColor.RED)));
        sender.sendMessage(Basketball.prefix().append(Component.text(
                "/bb court build <name> <type> <world> <x> <y> <z> [facing]  — exact spot or console",
                NamedTextColor.GRAY)));
        sender.sendMessage(Basketball.prefix().append(Component.text(
                "/bb court list | select <name> | delete <name>", NamedTextColor.RED)));
    }

    // ------------------------------------------------------------------ match

    private void leave(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "Only players can leave a lobby.", NamedTextColor.RED)));
            return;
        }
        if (!plugin.matches().leave(player)) {
            player.sendMessage(Basketball.prefix().append(Component.text(
                    "You were not waiting in the lobby.", NamedTextColor.RED)));
            return;
        }
        player.sendMessage(Basketball.prefix().append(Component.text(
                "You left the lobby.", NamedTextColor.GRAY)));
    }

    private void start(CommandSender sender, String[] args) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        if (plugin.matches().running()) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "A match is already running. Use /bb stop first.", NamedTextColor.RED)));
            return;
        }

        int seconds = 0;
        if (args.length >= 2) {
            try {
                seconds = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                sender.sendMessage(Basketball.prefix().append(Component.text(
                        "Duration must be a number of seconds.", NamedTextColor.RED)));
                return;
            }
            seconds = Math.max(10, seconds);
        }

        if (!plugin.matches().startQueued(seconds)) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "Could not start: players need to queue through /bb, with at least one "
                            + "player on each team.", NamedTextColor.RED)));
            return;
        }
        sender.sendMessage(Basketball.prefix().append(Component.text(
                "Starting the match now.", NamedTextColor.GREEN)));
    }

    private void stop(CommandSender sender) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        if (plugin.matches().current() == null) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("No match is running.", NamedTextColor.RED)));
            return;
        }
        plugin.matches().end();
        sender.sendMessage(Basketball.prefix().append(Component.text("Ending the match.",
                NamedTextColor.GRAY)));
    }

    private void reset(CommandSender sender) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        plugin.matches().end();
        plugin.matches().clearWaiting();
        sender.sendMessage(Basketball.prefix().append(Component.text(
                "Match stopped and the lobby cleared.", NamedTextColor.GREEN)));
    }

    private void score(CommandSender sender) {
        Match match = plugin.matches().current();
        if (match == null) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    plugin.matches().queueSummary(), NamedTextColor.GRAY)));
            return;
        }
        sender.sendMessage(Basketball.prefix()
                .append(Component.text(match.label() + " — ", NamedTextColor.AQUA))
                .append(Component.text("Red ", NamedTextColor.RED))
                .append(Component.text(match.score(Team.RED) + " - " + match.score(Team.BLUE),
                        NamedTextColor.WHITE))
                .append(Component.text(" Blue ", NamedTextColor.BLUE))
                .append(Component.text("(" + match.secondsLeft() + "s left)", NamedTextColor.GRAY)));
    }

    // ------------------------------------------------------------------ stats

    private void stats(CommandSender sender, String[] args) {
        if (!sender.hasPermission("basketball.stats")) {
            deny(sender);
            return;
        }

        if (args.length >= 2) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target != null) {
                sender.sendMessage(Basketball.prefix().append(Component.text(
                        target.getName() + " has scored " + plugin.stats().points(target.getUniqueId())
                                + " points.", NamedTextColor.GOLD)));
                return;
            }
            for (Map.Entry<String, Integer> entry : plugin.stats().top(Integer.MAX_VALUE)) {
                if (entry.getKey().equalsIgnoreCase(args[1])) {
                    sender.sendMessage(Basketball.prefix().append(Component.text(
                            entry.getKey() + " has scored " + entry.getValue() + " points.",
                            NamedTextColor.GOLD)));
                    return;
                }
            }
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "No statistics for '" + args[1] + "'.", NamedTextColor.RED)));
            return;
        }

        if (sender instanceof Player player) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "You have scored " + plugin.stats().points(player.getUniqueId()) + " points.",
                    NamedTextColor.GOLD)));
        }

        var top = plugin.stats().top(5);
        if (top.isEmpty()) return;

        sender.sendMessage(Component.text("Top scorers:", NamedTextColor.GOLD));
        int position = 1;
        for (Map.Entry<String, Integer> entry : top) {
            sender.sendMessage(Component.text("  " + position++ + ". " + entry.getKey()
                    + " — " + entry.getValue(), NamedTextColor.YELLOW));
        }
    }

    // ------------------------------------------------------------------ misc

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        Sched.global(plugin, () -> {
            plugin.reloadAll();
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "Configuration, hoops and courts reloaded.", NamedTextColor.GREEN)));
        });
    }

    /** The resource pack that turns the ball from a magma cube into a basketball. */
    private void pack(CommandSender sender) {
        String url = plugin.resourcePacks() == null
                ? Basketball.RESOURCE_PACK_URL : plugin.resourcePacks().url();

        sender.sendMessage(Component.text("Basketball resource pack", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("  Download it from GitHub and drop it in ",
                NamedTextColor.GRAY)
                .append(Component.text("resourcepacks", NamedTextColor.WHITE))
                .append(Component.text(", or click here:", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text("  " + url, NamedTextColor.AQUA)
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.openUrl(url))
                .decoration(net.kyori.adventure.text.format.TextDecoration.UNDERLINED, true));
        sender.sendMessage(Component.text("  Without it the ball is drawn as a magma cube.",
                NamedTextColor.DARK_GRAY));
    }

    /** Opens the staff menu. */
    private void admin(CommandSender sender) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "The staff menu is for players. Use /bb court and /bb hoop from console.",
                    NamedTextColor.RED)));
            return;
        }
        BasketballGui.openStaff(plugin, player);
    }

    private void help(CommandSender sender) {
        sender.sendMessage(Component.text("Basketball commands", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Playing", NamedTextColor.GREEN));
        sender.sendMessage(Component.text("  /bb — open the menu", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /bb shootaround — halfcourt with a ball",
                NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /bb leave — leave the lobby", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /bb score — score, clocks and possession",
                NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /bb stats [player] — points and top five",
                NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /bb pack — download the basketball resource pack",
                NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("On the court: right-click to shoot, release in the "
                + "green, sneak to pump fake.", NamedTextColor.DARK_GRAY));
        sender.sendMessage(Component.text("Defense: right-click empty-handed near the handler "
                + "to steal.", NamedTextColor.DARK_GRAY));

        // Staff help only exists for staff.
        if (sender.hasPermission("basketball.admin")) {
            sender.sendMessage(Component.text("Staff", NamedTextColor.LIGHT_PURPLE));
            sender.sendMessage(Component.text("  /bb admin — open the staff menu",
                    NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("  /bb court build <name> <halfcourt|fullcourt>",
                    NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("  /bb court list | select <name> | delete <name>",
                    NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("  /bb start [seconds] | /bb stop | /bb reset",
                    NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("  /bb hoop create|remove|list [name]",
                    NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("  /bb reload", NamedTextColor.YELLOW));
        }
    }

    private void deny(CommandSender sender) {
        sender.sendMessage(Component.text("You do not have permission to do that.",
                NamedTextColor.RED));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> suggestions = new ArrayList<>();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);

        if (args.length == 1) {
            for (String subcommand : PLAYER_COMMANDS) {
                if (subcommand.startsWith(prefix)) suggestions.add(subcommand);
            }
            if (sender.hasPermission("basketball.admin")) {
                for (String subcommand : STAFF_COMMANDS) {
                    if (subcommand.startsWith(prefix)) suggestions.add(subcommand);
                }
            }
            return suggestions;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "ball", "stats" -> {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        suggestions.add(player.getName());
                    }
                }
            }
            case "hoop" -> {
                if (args.length == 2) {
                    for (String option : List.of("create", "remove", "list")) {
                        if (option.startsWith(prefix)) suggestions.add(option);
                    }
                } else if (args.length == 3 && args[1].equalsIgnoreCase("remove")) {
                    for (Hoop hoop : plugin.hoops().all()) {
                        if (hoop.name().startsWith(prefix)) suggestions.add(hoop.name());
                    }
                }
            }
            case "court" -> {
                if (args.length == 2) {
                    for (String option : List.of("build", "list", "select", "delete")) {
                        if (option.startsWith(prefix)) suggestions.add(option);
                    }
                } else if (args.length == 3 && args[1].equalsIgnoreCase("build")) {
                    suggestions.add("new-court");
                } else if (args.length == 4 && args[1].equalsIgnoreCase("build")) {
                    for (CourtType type : CourtType.values()) {
                        if (type.id().startsWith(prefix)) suggestions.add(type.id());
                    }
                } else if (args.length == 5 && args[1].equalsIgnoreCase("build")) {
                    for (World world : Bukkit.getWorlds()) {
                        if (world.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                            suggestions.add(world.getName());
                        }
                    }
                } else if (args.length == 9 && args[1].equalsIgnoreCase("build")) {
                    for (String facing : List.of("north", "south", "east", "west")) {
                        if (facing.startsWith(prefix)) suggestions.add(facing);
                    }
                } else if (args.length == 3
                        && (args[1].equalsIgnoreCase("select") || args[1].equalsIgnoreCase("delete"))) {
                    for (Court court : plugin.courts().all()) {
                        if (court.name().startsWith(prefix)) suggestions.add(court.name());
                    }
                }
            }
            case "start" -> suggestions.add("300");
            default -> {
            }
        }

        return suggestions;
    }
}
