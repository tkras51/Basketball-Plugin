package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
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

    private static final List<String> SUBCOMMANDS = List.of(
            "help", "ball", "hoop", "court", "join", "leave", "start", "stop", "reset", "score", "stats", "reload");

    private final Basketball plugin;
    private final Map<UUID, Location> firstCorner = new ConcurrentHashMap<>();
    private final Map<UUID, Location> secondCorner = new ConcurrentHashMap<>();

    BasketballCommand(Basketball plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            help(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "ball" -> ball(sender, args);
            case "hoop" -> hoop(sender, args);
            case "court" -> court(sender, args);
            case "join" -> join(sender, args);
            case "leave" -> leave(sender);
            case "start" -> start(sender, args);
            case "stop" -> stop(sender);
            case "reset" -> reset(sender);
            case "score" -> score(sender);
            case "stats" -> stats(sender, args);
            case "reload" -> reload(sender);
            default -> sender.sendMessage(Basketball.prefix()
                    .append(Component.text("Unknown subcommand '" + args[0] + "'. Try /bb help",
                            NamedTextColor.RED)));
        }
        return true;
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

        ItemStack ball = plugin.ballItems().create();
        Map<Integer, ItemStack> leftover = target.getInventory().addItem(ball);
        for (ItemStack drop : leftover.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), drop);
        }

        target.sendMessage(Basketball.prefix()
                .append(Component.text("You got a basketball. Right-click to shoot.", NamedTextColor.GRAY)));
        if (!target.equals(sender)) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("Gave a basketball to " + target.getName(),
                            NamedTextColor.GRAY)));
        }
    }

    // ------------------------------------------------------------------ hoop

    private void hoop(CommandSender sender, String[] args) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("/bb hoop <create|remove|list> [name]", NamedTextColor.RED)));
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
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb hoop create <name> while looking at a block",
                                    NamedTextColor.RED)));
                    return;
                }
                Block block = player.getTargetBlockExact(6);
                if (block == null) {
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("Look at a block within 6 blocks, then run the command.",
                                    NamedTextColor.RED)));
                    return;
                }
                if (!plugin.hoops().create(args[2], block)) {
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("A hoop called '" + args[2] + "' already exists.",
                                    NamedTextColor.RED)));
                    return;
                }
                Hoop hoop = plugin.hoops().byName(args[2]);
                if (hoop != null) ring(hoop);
                player.sendMessage(Basketball.prefix()
                        .append(Component.text("Created hoop '" + args[2]
                                + "'. The rim floats above that block.", NamedTextColor.GREEN)));
            }
            case "remove" -> {
                if (args.length < 3) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb hoop remove <name>", NamedTextColor.RED)));
                    return;
                }
                if (!plugin.hoops().remove(args[2])) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("No hoop called '" + args[2] + "'.", NamedTextColor.RED)));
                    return;
                }
                sender.sendMessage(Basketball.prefix()
                        .append(Component.text("Removed hoop '" + args[2] + "'.", NamedTextColor.GREEN)));
            }
            case "list" -> {
                var hoops = plugin.hoops().all();
                if (hoops.isEmpty()) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("No hoops yet. Use /bb hoop create <name>.",
                                    NamedTextColor.GRAY)));
                    return;
                }
                sender.sendMessage(Basketball.prefix()
                        .append(Component.text(hoops.size() + " hoop(s):", NamedTextColor.GOLD)));
                for (Hoop hoop : hoops) {
                    sender.sendMessage(Component.text("  " + hoop.name() + " — "
                            + hoop.world().getName() + " "
                            + String.format(Locale.ROOT, "%.1f, %.1f, %.1f", hoop.x(), hoop.y(), hoop.z()),
                            NamedTextColor.YELLOW));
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
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "/bb court <pos1|pos2|create|delete|select|setspawn|list> [name] [red|blue]",
                    NamedTextColor.RED)));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "pos1" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("Only a player can set a corner.", NamedTextColor.RED)));
                    return;
                }
                firstCorner.put(player.getUniqueId(), player.getLocation().clone());
                player.sendMessage(Basketball.prefix()
                        .append(Component.text("Corner 1 set to " + shortLocation(player.getLocation()),
                                NamedTextColor.GREEN)));
            }
            case "pos2" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("Only a player can set a corner.", NamedTextColor.RED)));
                    return;
                }
                secondCorner.put(player.getUniqueId(), player.getLocation().clone());
                player.sendMessage(Basketball.prefix()
                        .append(Component.text("Corner 2 set to " + shortLocation(player.getLocation()),
                                NamedTextColor.GREEN)));
            }
            case "create" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("Only a player can create a court.", NamedTextColor.RED)));
                    return;
                }
                if (args.length < 3) {
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb court create <name>", NamedTextColor.RED)));
                    return;
                }
                Location first = firstCorner.get(player.getUniqueId());
                Location second = secondCorner.get(player.getUniqueId());
                if (first == null || second == null) {
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("Set both corners first with /bb court pos1 and pos2.",
                                    NamedTextColor.RED)));
                    return;
                }
                if (first.getWorld() == null || second.getWorld() == null
                        || !first.getWorld().equals(second.getWorld())) {
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("Both corners must be in the same world.", NamedTextColor.RED)));
                    return;
                }
                plugin.courts().put(Court.from(args[2].toLowerCase(Locale.ROOT), first, second));
                player.sendMessage(Basketball.prefix()
                        .append(Component.text("Created and selected court '" + args[2]
                                + "'. Set spawns with /bb court setspawn " + args[2] + " red", NamedTextColor.GREEN)));
            }
            case "delete" -> {
                if (args.length < 3) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb court delete <name>", NamedTextColor.RED)));
                    return;
                }
                if (!plugin.courts().remove(args[2])) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("No court called '" + args[2] + "'.", NamedTextColor.RED)));
                    return;
                }
                sender.sendMessage(Basketball.prefix()
                        .append(Component.text("Deleted court '" + args[2] + "'.", NamedTextColor.GREEN)));
            }
            case "select" -> {
                if (args.length < 3) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb court select <name>", NamedTextColor.RED)));
                    return;
                }
                if (!plugin.courts().select(args[2])) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("No court called '" + args[2] + "'.", NamedTextColor.RED)));
                    return;
                }
                sender.sendMessage(Basketball.prefix()
                        .append(Component.text("Active court is now '" + args[2] + "'.", NamedTextColor.GREEN)));
            }
            case "setspawn" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("Only a player can set a spawn.", NamedTextColor.RED)));
                    return;
                }
                if (args.length < 4) {
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("/bb court setspawn <name> <red|blue>", NamedTextColor.RED)));
                    return;
                }
                Court court = plugin.courts().byName(args[2]);
                if (court == null) {
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("No court called '" + args[2] + "'.", NamedTextColor.RED)));
                    return;
                }
                Team team = Team.byId(args[3]);
                if (team == null) {
                    player.sendMessage(Basketball.prefix()
                            .append(Component.text("Team must be red or blue.", NamedTextColor.RED)));
                    return;
                }
                court.setSpawn(team, player.getLocation().clone());
                plugin.courts().save();
                player.sendMessage(Basketball.prefix()
                        .append(Component.text("Set the " + team.displayName() + " spawn for '"
                                + court.name() + "'.", NamedTextColor.GREEN)));
            }
            case "list" -> {
                var courts = plugin.courts().all();
                if (courts.isEmpty()) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text("No courts yet. Use /bb court pos1, pos2, create <name>.",
                                    NamedTextColor.GRAY)));
                    return;
                }
                sender.sendMessage(Basketball.prefix()
                        .append(Component.text(courts.size() + " court(s):", NamedTextColor.GOLD)));
                for (Court court : courts) {
                    boolean active = court.name().equals(plugin.courts().activeName());
                    sender.sendMessage(Component.text("  " + court.describe() + (active ? " [active]" : ""),
                            active ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
                }
            }
            default -> sender.sendMessage(Basketball.prefix()
                    .append(Component.text("/bb court <pos1|pos2|create|delete|select|setspawn|list>",
                            NamedTextColor.RED)));
        }
    }

    // ------------------------------------------------------------------ match

    private void join(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("Only players can join a match.", NamedTextColor.RED)));
            return;
        }
        if (!player.hasPermission("basketball.use")) {
            deny(sender);
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Basketball.prefix()
                    .append(Component.text("/bb join <red|blue>", NamedTextColor.RED)));
            return;
        }
        if (plugin.matches().running()) {
            player.sendMessage(Basketball.prefix()
                    .append(Component.text("A match is already running. Wait for the next one.",
                            NamedTextColor.RED)));
            return;
        }
        Team team = Team.byId(args[1]);
        if (team == null) {
            player.sendMessage(Basketball.prefix()
                    .append(Component.text("Team must be red or blue.", NamedTextColor.RED)));
            return;
        }
        plugin.matches().join(player, team);
        player.sendMessage(Basketball.prefix()
                .append(Component.text("You joined ", NamedTextColor.GRAY))
                .append(team.component())
                .append(Component.text(" (" + plugin.matches().waitingCount() + " waiting)",
                        NamedTextColor.GRAY)));
    }

    private void leave(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("Only players can leave a match.", NamedTextColor.RED)));
            return;
        }
        if (!plugin.matches().leave(player)) {
            player.sendMessage(Basketball.prefix()
                    .append(Component.text("You were not waiting for a match.", NamedTextColor.RED)));
            return;
        }
        player.sendMessage(Basketball.prefix()
                .append(Component.text("You left the waiting list.", NamedTextColor.GRAY)));
    }

    private void start(CommandSender sender, String[] args) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        if (plugin.matches().running()) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("A match is already running. Use /bb stop first.",
                            NamedTextColor.RED)));
            return;
        }
        if (plugin.matches().waitingCount() == 0) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("Nobody has joined yet: players need /bb join red|blue.",
                            NamedTextColor.RED)));
            return;
        }

        int seconds = 0;
        if (args.length >= 2) {
            try {
                seconds = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                sender.sendMessage(Basketball.prefix()
                        .append(Component.text("Duration must be a number of seconds.", NamedTextColor.RED)));
                return;
            }
            seconds = Math.max(10, seconds);
        }

        Court court = plugin.courts().active();
        if (court == null) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("No court selected, so players stay where they are. "
                            + "Use /bb court select <name> to fix that.", NamedTextColor.YELLOW)));
        }

        plugin.matches().start(court, seconds);
    }

    private void stop(CommandSender sender) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        if (!plugin.matches().running()) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("No match is running.", NamedTextColor.RED)));
            return;
        }
        plugin.matches().end();
        sender.sendMessage(Basketball.prefix().append(Component.text("Ending the match.", NamedTextColor.GRAY)));
    }

    private void reset(CommandSender sender) {
        if (!sender.hasPermission("basketball.admin")) {
            deny(sender);
            return;
        }
        plugin.matches().end();
        plugin.matches().clearWaiting();
        sender.sendMessage(Basketball.prefix()
                .append(Component.text("Match stopped and the waiting list cleared.", NamedTextColor.GREEN)));
    }

    private void score(CommandSender sender) {
        Match match = plugin.matches().current();
        if (match == null) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("No match is running. " + plugin.matches().waitingCount()
                            + " player(s) waiting.", NamedTextColor.GRAY)));
            return;
        }
        sender.sendMessage(Basketball.prefix()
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
                sender.sendMessage(Basketball.prefix()
                        .append(Component.text(target.getName() + " has scored "
                                + plugin.stats().points(target.getUniqueId()) + " points.",
                                NamedTextColor.GOLD)));
                return;
            }
            for (Map.Entry<String, Integer> entry : plugin.stats().top(Integer.MAX_VALUE)) {
                if (entry.getKey().equalsIgnoreCase(args[1])) {
                    sender.sendMessage(Basketball.prefix()
                            .append(Component.text(entry.getKey() + " has scored " + entry.getValue()
                                    + " points.", NamedTextColor.GOLD)));
                    return;
                }
            }
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("No statistics for '" + args[1] + "'.", NamedTextColor.RED)));
            return;
        }

        if (sender instanceof Player player) {
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("You have scored " + plugin.stats().points(player.getUniqueId())
                            + " points.", NamedTextColor.GOLD)));
        }

        var top = plugin.stats().top(5);
        if (top.isEmpty()) return;

        sender.sendMessage(Component.text("Top scorers:", NamedTextColor.GOLD));
        int position = 1;
        for (Map.Entry<String, Integer> entry : top) {
            sender.sendMessage(Component.text("  " + position++ + ". " + entry.getKey()
                    + " - " + entry.getValue(), NamedTextColor.YELLOW));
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
            sender.sendMessage(Basketball.prefix()
                    .append(Component.text("Configuration, hoops and courts reloaded.",
                            NamedTextColor.GREEN)));
        });
    }

    private void help(CommandSender sender) {
        sender.sendMessage(Component.text("Basketball commands", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("  /bb ball [player] — get a basketball", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /bb join <red|blue> | /bb leave — queue for a match",
                NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /bb score | /bb stats [player] — scores and statistics",
                NamedTextColor.YELLOW));
        if (sender.hasPermission("basketball.admin")) {
            sender.sendMessage(Component.text("  /bb hoop create <name> | remove <name> | list",
                    NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("  /bb court pos1 | pos2 | create <name> | delete <name> | "
                    + "select <name> | setspawn <name> <red|blue> | list", NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("  /bb start [seconds] | /bb stop | /bb reset",
                    NamedTextColor.YELLOW));
            sender.sendMessage(Component.text("  /bb reload", NamedTextColor.YELLOW));
        }
    }

    private void deny(CommandSender sender) {
        sender.sendMessage(Component.text("You do not have permission to do that.", NamedTextColor.RED));
    }

    private static String shortLocation(Location location) {
        return String.format(Locale.ROOT, "%.1f, %.1f, %.1f", location.getX(), location.getY(), location.getZ());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> suggestions = new ArrayList<>();

        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String subcommand : SUBCOMMANDS) {
                if (subcommand.startsWith(prefix)) suggestions.add(subcommand);
            }
            return suggestions;
        }

        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "join" -> {
                for (Team team : Team.values()) {
                    if (team.id().startsWith(prefix)) suggestions.add(team.id());
                }
            }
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
                    for (String option : List.of("pos1", "pos2", "create", "delete", "select", "setspawn", "list")) {
                        if (option.startsWith(prefix)) suggestions.add(option);
                    }
                } else if (args.length == 3) {
                    for (Court court : plugin.courts().all()) {
                        if (court.name().startsWith(prefix)) suggestions.add(court.name());
                    }
                } else if (args.length == 4 && args[1].equalsIgnoreCase("setspawn")) {
                    for (Team team : Team.values()) {
                        if (team.id().startsWith(prefix)) suggestions.add(team.id());
                    }
                }
            }
            default -> {
            }
        }

        return suggestions;
    }
}
