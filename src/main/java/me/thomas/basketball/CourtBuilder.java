package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Builds a playable court in the world.
 *
 * <p>The admin stands at the centre and faces the direction the court should run, or passes a world
 * and coordinates from the console. The builder snaps that facing to a cardinal direction, lays a
 * wooden floor with painted lines, clears the space above it, raises a pole and a backboard at each
 * end and registers the scoring hoop that goes with each backboard.
 *
 * <p>Everything is built one row at a time on the region thread that owns the centre. Hoops are
 * registered as part of the same build, so a court never appears without its hoops (or with hoops
 * from a previous build) and the two are always saved together.
 */
final class CourtBuilder {

    /** Blocks of air cleared above the floor, enough for a backboard and a high arc. */
    private static final int CLEAR_HEIGHT = 12;

    /** Radius of the painted three-point arc, measured from the hoop. */
    private static final double ARC_RADIUS = 6.5;

    /** Depth of the painted key, measured from the baseline. */
    private static final int KEY_DEPTH = 5;

    /** A grid: u runs across the court, v runs down it, and f points at the hoop end. */
    private record Layout(World world, int cx, int cz, int floorY,
                          int fx, int fz, int rx, int rz,
                          int halfW, int halfL, CourtType type) {

        int x(int u, int v) {
            return cx + u * rx + v * fx;
        }

        int z(int u, int v) {
            return cz + u * rz + v * fz;
        }

        Location centre() {
            return new Location(world, x(0, 0) + 0.5, floorY + 1.0, z(0, 0) + 0.5);
        }
    }

    private CourtBuilder() {
    }

    static String normaliseName(String raw) {
        String name = raw == null ? "" : raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_-]", "-")
                .replaceAll("-{2,}", "-")
                .replaceAll("^-|-+$", "");
        return name.isEmpty() ? "court" : name;
    }

    // ------------------------------------------------------------------ entry points

    /** Builds centred on a player, running in the direction they are facing. */
    static void buildAtPlayer(Basketball plugin, Player player, String rawName, CourtType type) {
        Location anchor = player.getLocation();
        World world = anchor.getWorld();
        if (world == null) return;

        int quadrant = Math.round(anchor.getYaw() / 90.0f) & 3;
        int fx;
        int fz;
        switch (quadrant) {
            case 0 -> { fx = 0; fz = 1; }        // south (+Z)
            case 1 -> { fx = -1; fz = 0; }       // west (-X)
            case 2 -> { fx = 0; fz = -1; }       // north (-Z)
            default -> { fx = 1; fz = 0; }       // east (+X)
        }

        start(plugin, player, rawName, type, world,
                anchor.getBlockX(), anchor.getBlockZ(), anchor.getBlockY() - 1, fx, fz);
    }

    /**
     * Builds at exact coordinates, which is how the console builds a court.
     *
     * @param floorY the floor block's Y — the court surface the players stand on is one above it
     * @param facing the direction the court runs: north, south, east or west
     * @return false when the facing is not a cardinal direction
     */
    static boolean buildAt(Basketball plugin, CommandSender sender, String rawName, CourtType type,
                           World world, int x, int floorY, int z, String facing) {
        int fx;
        int fz;
        switch (facing == null ? "south" : facing.toLowerCase(Locale.ROOT)) {
            case "north" -> { fx = 0; fz = -1; }
            case "east" -> { fx = 1; fz = 0; }
            case "west" -> { fx = -1; fz = 0; }
            case "south" -> { fx = 0; fz = 1; }
            default -> {
                return false;
            }
        }
        start(plugin, sender, rawName, type, world, x, z, floorY, fx, fz);
        return true;
    }

    private static void start(Basketball plugin, CommandSender sender, String rawName, CourtType type,
                              World world, int cx, int cz, int floorY, int fx, int fz) {
        String name = normaliseName(rawName);
        if (plugin.courts().byName(name) != null) {
            sender.sendMessage(Basketball.prefix().append(Component.text(
                    "A court called '" + name + "' already exists. Delete it first or pick another name.",
                    NamedTextColor.RED)));
            return;
        }

        int rx = -fz;
        int rz = fx;
        Layout layout = new Layout(world, cx, cz, floorY, fx, fz, rx, rz,
                type.width() / 2, type.length() / 2, type);

        if (sender instanceof Player player) player.closeInventory();

        sender.sendMessage(Basketball.prefix().append(Component.text(
                "Building " + type.displayName().toLowerCase(Locale.ROOT) + " '" + name + "' at "
                        + world.getName() + " " + cx + ", " + floorY + ", " + cz + " — stand still.",
                NamedTextColor.GRAY)));

        Location anchor = layout.centre();
        Sched.region(plugin, anchor, () -> {
            try {
                animate(plugin, sender, name, layout);
            } catch (RuntimeException failure) {
                plugin.getLogger().severe("Court build for '" + name + "' failed: " + failure);
                failure.printStackTrace();
                sender.sendMessage(Basketball.prefix().append(Component.text(
                        "The court build failed — check the server console for the reason.",
                        NamedTextColor.RED)));
            }
        });
    }

    // ------------------------------------------------------------------ floor

    /** Sweeps two rows of floor per tick so a build never blocks a region tick. */
    private static void animate(Basketball plugin, CommandSender sender, String name, Layout layout) {
        AtomicInteger nextRow = new AtomicInteger(-layout.halfL());
        AtomicInteger placed = new AtomicInteger();
        ScheduledTask[] task = new ScheduledTask[1];

        task[0] = Sched.repeatRegion(plugin, layout.centre(), () -> {
            int row = nextRow.getAndAdd(2);
            if (row > layout.halfL()) {
                task[0].cancel();
                finish(plugin, sender, name, layout, placed.get());
                return;
            }

            for (int offset = 0; offset < 2 && row + offset <= layout.halfL(); offset++) {
                placed.addAndGet(buildRow(layout, row + offset));
            }

            int leading = Math.min(layout.halfL(), row + 1);
            Location spark = new Location(layout.world(),
                    layout.x(0, leading) + 0.5,
                    layout.floorY() + 1.4,
                    layout.z(0, leading) + 0.5);
            layout.world().spawnParticle(Particle.END_ROD, spark, 12,
                    layout.halfW() * 0.5, 0.2, 0.2, 0.01);
            if ((leading & 1) == 0) {
                layout.world().playSound(spark, Sound.BLOCK_WOOD_PLACE, 0.8f, 1.15f);
            }
        }, 1L, 1L);
    }

    /** Lays one full row: cleared headroom, foundation and a painted floor block per column. */
    private static int buildRow(Layout layout, int v) {
        int changed = 0;
        for (int u = -layout.halfW(); u <= layout.halfW(); u++) {
            int x = layout.x(u, v);
            int z = layout.z(u, v);

            Material surface = surface(u, v, layout);
            Block floor = layout.world().getBlockAt(x, layout.floorY(), z);
            if (floor.getType() != surface) {
                floor.setType(surface, false);
                changed++;
            }

            for (int dy = 1; dy <= CLEAR_HEIGHT; dy++) {
                Block above = layout.world().getBlockAt(x, layout.floorY() + dy, z);
                if (!above.getType().isAir()) {
                    above.setType(Material.AIR, false);
                    changed++;
                }
            }

            // A floor in the air gets a foundation so the court is never a paper-thin slab.
            Block below = layout.world().getBlockAt(x, layout.floorY() - 1, z);
            if (below.getType().isAir()) {
                below.setType(Material.SMOOTH_STONE, false);
                changed++;
            }
        }
        return changed;
    }

    /**
     * Picks the floor material for one grid cell: white paint on every line, light blue in the key,
     * oak planks for the playing surface.
     */
    private static Material surface(int u, int v, Layout layout) {
        int halfW = layout.halfW();
        int halfL = layout.halfL();

        // Sidelines and baselines.
        if (Math.abs(u) == halfW || Math.abs(v) == halfL) return Material.WHITE_CONCRETE;

        if (layout.type() == CourtType.FULLCOURT) {
            if (v == 0) return Material.WHITE_CONCRETE;
            if (ring(u, v, 0, 3.0)) return Material.WHITE_CONCRETE;
        }

        for (int end : ends(layout)) {
            int sign = end > 0 ? 1 : -1;
            int hoopV = end - sign;
            int keyBottom = end - sign * KEY_DEPTH;

            // The key, painted light blue inside a white outline.
            if (between(v, keyBottom, end) && Math.abs(u) <= 3) {
                if (Math.abs(u) == 3 || v == keyBottom) return Material.WHITE_CONCRETE;
                return Material.LIGHT_BLUE_CONCRETE;
            }

            // Free-throw circle, drawn on the court side of the key only.
            if (sign * (keyBottom - v) > 0 && ring(u, v, keyBottom, 2.5)) {
                return Material.WHITE_CONCRETE;
            }

            // Three-point arc, then the straight lines that run back to the baseline.
            if (sign * (hoopV - v) >= 0 && ring(u, v, hoopV, ARC_RADIUS)) {
                return Material.WHITE_CONCRETE;
            }
            if (Math.abs(u) == 6 && between(v, hoopV, end)) return Material.WHITE_CONCRETE;
        }

        return Material.OAK_PLANKS;
    }

    private static boolean ring(int u, int v, int centreV, double radius) {
        return Math.abs(Math.hypot(u, v - centreV) - radius) <= 0.55;
    }

    /** The baseline of each end that has a hoop, in grid coordinates. */
    private static List<Integer> ends(Layout layout) {
        int halfL = layout.halfL();
        return layout.type() == CourtType.HALFCOURT ? List.of(halfL) : List.of(-halfL, halfL);
    }

    private static boolean between(int value, int a, int b) {
        return value >= Math.min(a, b) && value <= Math.max(a, b);
    }

    // ------------------------------------------------------------------ hoop structures

    /** Raises the pole and backboard at every end and registers the rim that belongs to it. */
    private static void finish(Basketball plugin, CommandSender sender, String name, Layout layout,
                               int placed) {
        World world = layout.world();
        int floorY = layout.floorY();
        double radius = plugin.settings().hoopRadius();
        double height = plugin.settings().hoopHeight();

        // The rim sits three blocks above the playing surface, the height of a real hoop.
        double rimY = floorY + 4.0;

        List<Hoop> hoops = new ArrayList<>();
        int rimNumber = 0;

        for (int end : ends(layout)) {
            int sign = end > 0 ? 1 : -1;
            int pole = end + sign;

            // Pole behind the baseline, from the floor up to the backboard.
            for (int dy = 0; dy <= 4; dy++) {
                place(layout, 0, pole, dy, Material.GRAY_CONCRETE);
            }
            for (int du = -1; du <= 1; du++) {
                Block foot = layout.world().getBlockAt(
                        layout.x(du, pole), floorY - 1, layout.z(du, pole));
                if (foot.getType().isAir()) foot.setType(Material.SMOOTH_STONE, false);
            }

            // Backboard on the baseline: three wide and two tall, with a black target square.
            for (int du = -1; du <= 1; du++) {
                for (int dy = 4; dy <= 5; dy++) {
                    place(layout, du, end, dy, Material.WHITE_CONCRETE);
                }
            }
            place(layout, 0, end, 4, Material.BLACK_CONCRETE);

            int hoopV = end - sign;
            hoops.add(Hoop.of(name + "-rim-" + (++rimNumber), world,
                    layout.x(0, hoopV) + 0.5, rimY, layout.z(0, hoopV) + 0.5,
                    radius, height));
        }

        Location redSpawn;
        Location blueSpawn;
        if (layout.type() == CourtType.HALFCOURT) {
            redSpawn = spawn(layout, -3, -2, layout.fx(), layout.fz());
            blueSpawn = spawn(layout, 3, -2, layout.fx(), layout.fz());
        } else {
            redSpawn = spawn(layout, 0, -layout.halfL() + 3, layout.fx(), layout.fz());
            blueSpawn = spawn(layout, 0, layout.halfL() - 3, -layout.fx(), -layout.fz());
        }

        // Bounds cover the painted floor, the backboards and the poles behind them.
        int halfW = layout.halfW();
        int halfL = layout.halfL();
        int minX = Math.min(Math.min(layout.x(-halfW, -halfL), layout.x(halfW, -halfL)),
                Math.min(layout.x(-halfW, halfL), layout.x(halfW, halfL))) - 1;
        int maxX = Math.max(Math.max(layout.x(-halfW, -halfL), layout.x(halfW, -halfL)),
                Math.max(layout.x(-halfW, halfL), layout.x(halfW, halfL))) + 1;
        int minZ = Math.min(Math.min(layout.z(-halfW, -halfL), layout.z(halfW, -halfL)),
                Math.min(layout.z(-halfW, halfL), layout.z(halfW, halfL))) - 1;
        int maxZ = Math.max(Math.max(layout.z(-halfW, -halfL), layout.z(halfW, -halfL)),
                Math.max(layout.z(-halfW, halfL), layout.z(halfW, halfL))) + 1;

        Court court = new Court(name, layout.type(), world.getName(),
                minX, floorY, minZ, maxX, floorY + 6, maxZ,
                redSpawn, blueSpawn);

        Location centre = layout.centre();
        world.spawnParticle(Particle.END_ROD, centre, 90,
                halfW * 0.55, 0.6, halfL * 0.55, 0.03);
        world.spawnParticle(Particle.CLOUD, centre, 30, halfW * 0.4, 0.3, halfL * 0.4, 0.05);
        world.playSound(centre, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 0.8f);
        world.playSound(centre, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);

        int rimCount = hoops.size();
        Sched.global(plugin, () -> {
            // A rebuild must not leave hoops from an earlier court of the same name behind.
            plugin.hoops().removeByPrefix(name + "-");
            plugin.hoops().putAll(hoops);
            plugin.courts().put(court);
            plugin.visuals().restart();

            plugin.getLogger().info("Built " + layout.type().displayName() + " court '" + name
                    + "' with " + rimCount + " hoop(s), " + placed + " block(s), at "
                    + court.describe());

            if (!(sender instanceof Player player) || !player.isOnline()) {
                sender.sendMessage(Basketball.prefix().append(Component.text(
                        "Built " + layout.type().displayName().toLowerCase(Locale.ROOT) + " '"
                                + name + "' with " + rimCount + " hoop(s). It is now the active court.",
                        NamedTextColor.GREEN)));
                return;
            }

            Sched.onEntity(plugin, player, () -> {
                player.showTitle(Title.title(
                        Component.text("COURT READY", NamedTextColor.GOLD),
                        Component.text(name + " · " + layout.type().displayName(), NamedTextColor.GRAY),
                        Title.Times.times(Duration.ofMillis(250),
                                Duration.ofMillis(1800), Duration.ofMillis(400))));
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.1f);
                player.sendMessage(Basketball.prefix().append(Component.text(
                        "Built " + layout.type().displayName().toLowerCase(Locale.ROOT) + " '"
                                + name + "' — floor, lines, " + rimCount + " backboard(s) and "
                                + rimCount + " hoop(s). It is now the active court.",
                        NamedTextColor.GREEN)));
                player.sendMessage(Component.text(
                        "  Players can open /bb and pick " + layout.type().displayName()
                                + " to play " + layout.type().modeSummary() + ".",
                        NamedTextColor.GRAY));
            });
        });
    }

    private static void place(Layout layout, int u, int v, int aboveFloor, Material material) {
        layout.world().getBlockAt(layout.x(u, v), layout.floorY() + aboveFloor, layout.z(u, v))
                .setType(material, false);
    }

    private static Location spawn(Layout layout, int u, int v, int fx, int fz) {
        float yaw = (float) Math.toDegrees(Math.atan2(-fx, fz));
        return new Location(layout.world(),
                layout.x(u, v) + 0.5,
                layout.floorY() + 1.0,
                layout.z(u, v) + 0.5,
                yaw, 0f);
    }
}
