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
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Builds a playable court in the world.
 *
 * <p>The admin stands at the centre and faces the direction the court should run. The builder
 * snaps that facing to a cardinal direction, lays a flat wooden floor with painted lines, clears
 * six blocks of headroom, adds a backboard and pole at each end and registers the scoring hoops.
 *
 * <p>Everything is built one row at a time on the region thread that owns the centre, so the
 * build is safe on Folia and visibly sweeps down the court.
 */
final class CourtBuilder {

    private record Layout(World world, int cx, int cz, int floorY,
                          int fx, int fz, int rx, int rz,
                          int halfW, int halfL, CourtType type) {

        int x(int u, int v) {
            return cx + u * rx + v * fx;
        }

        int z(int u, int v) {
            return cz + u * rz + v * fz;
        }
    }

    private CourtBuilder() {
    }

    static String normaliseName(String raw) {
        String name = raw == null ? "" : raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_-]", "-")
                .replaceAll("-{2,}", "-")
                .replaceAll("^-|-$", "");
        return name.isEmpty() ? "court" : name;
    }

    /**
     * Starts an animated build centred on the player. Must be called from the player's thread;
     * the actual block work is moved to the region thread that owns the anchor.
     */
    static void buildAtPlayer(Basketball plugin, Player player, String rawName, CourtType type) {
        String name = normaliseName(rawName);
        if (plugin.courts().byName(name) != null) {
            player.sendMessage(Basketball.prefix().append(Component.text(
                    "A court called '" + name + "' already exists. Pick another name.",
                    NamedTextColor.RED)));
            return;
        }

        Location anchor = player.getLocation().clone();
        if (anchor.getWorld() == null) return;

        player.closeInventory();
        player.sendMessage(Basketball.prefix().append(Component.text(
                "Building " + type.displayName().toLowerCase(Locale.ROOT) + " '" + name
                        + "' around you — stand still for a moment.",
                NamedTextColor.GRAY)));

        Sched.region(plugin, anchor, () -> animateBuild(plugin, player, name, type, anchor));
    }

    private static void animateBuild(Basketball plugin, Player player, String name,
                                     CourtType type, Location anchor) {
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
        int rx = -fz;
        int rz = fx;

        Layout layout = new Layout(world,
                anchor.getBlockX(), anchor.getBlockZ(), anchor.getBlockY() - 1,
                fx, fz, rx, rz,
                type.width() / 2, type.length() / 2, type);

        AtomicInteger nextRow = new AtomicInteger(-layout.halfL());
        ScheduledTask[] task = new ScheduledTask[1];

        task[0] = Sched.repeatRegion(plugin, anchor, () -> {
            int row = nextRow.getAndAdd(2);
            if (row > layout.halfL()) {
                task[0].cancel();
                finish(plugin, player, name, layout);
                return;
            }

            for (int offset = 0; offset < 2 && row + offset <= layout.halfL(); offset++) {
                buildRow(layout, row + offset);
            }

            int leading = Math.min(layout.halfL(), row + 1);
            Location spark = new Location(world,
                    layout.x(0, leading) + 0.5,
                    layout.floorY() + 1.4,
                    layout.z(0, leading) + 0.5);
            world.spawnParticle(Particle.END_ROD, spark, 14,
                    layout.halfW() * 0.5, 0.25, 0.25, 0.015);
            if ((leading & 1) == 0) {
                world.playSound(spark, Sound.BLOCK_WOOD_PLACE, 0.8f, 1.15f);
            }
        }, 0L, 1L);
    }

    private static void buildRow(Layout layout, int v) {
        for (int u = -layout.halfW(); u <= layout.halfW(); u++) {
            int x = layout.x(u, v);
            int z = layout.z(u, v);

            for (int dy = 1; dy <= 10; dy++) {
                Block above = layout.world().getBlockAt(x, layout.floorY() + dy, z);
                if (!above.getType().isAir()) above.setType(Material.AIR, false);
            }

            layout.world().getBlockAt(x, layout.floorY(), z)
                    .setType(surface(u, v, layout), false);
        }
    }

    /**
     * Picks the floor material for one grid cell: white paint on lines, light blue in the key,
     * oak planks everywhere else.
     */
    private static Material surface(int u, int v, Layout layout) {
        int halfW = layout.halfW();
        int halfL = layout.halfL();

        if (Math.abs(u) == halfW || Math.abs(v) == halfL) return Material.WHITE_CONCRETE;

        if (layout.type() == CourtType.FULLCOURT) {
            if (v == 0) return Material.WHITE_CONCRETE;
            if (Math.abs(Math.hypot(u, v) - 3.0) <= 0.55) return Material.WHITE_CONCRETE;
        }

        for (int end : ends(layout)) {
            int direction = end > 0 ? -1 : 1;
            int hoopV = end + direction;
            int keyTop = end + direction * 6;

            if (between(v, end, keyTop) && Math.abs(u) <= 3) {
                if (Math.abs(u) == 3 || v == keyTop) return Material.WHITE_CONCRETE;
                return Material.LIGHT_BLUE_CONCRETE;
            }

            if (Math.abs(Math.hypot(u, v - keyTop) - 2.5) <= 0.55) return Material.WHITE_CONCRETE;

            boolean courtSide = direction < 0 ? v <= hoopV : v >= hoopV;
            double fromHoop = Math.hypot(u, v - hoopV);
            if (courtSide && Math.abs(fromHoop - 6.0) <= 0.55) return Material.WHITE_CONCRETE;
            if (Math.abs(u) == 6 && between(v, end, end + direction * 4)) return Material.WHITE_CONCRETE;
        }

        return Material.OAK_PLANKS;
    }

    private static List<Integer> ends(Layout layout) {
        int halfL = layout.halfL();
        return layout.type() == CourtType.HALFCOURT ? List.of(halfL) : List.of(-halfL, halfL);
    }

    private static boolean between(int value, int a, int b) {
        return value >= Math.min(a, b) && value <= Math.max(a, b);
    }

    private static void finish(Basketball plugin, Player player, String name, Layout layout) {
        World world = layout.world();
        int floorY = layout.floorY();
        int halfW = layout.halfW();
        int halfL = layout.halfL();

        List<Hoop> hoops = new ArrayList<>();
        double rimY = floorY + 4.0;
        double radius = plugin.settings().hoopRadius();
        double height = plugin.settings().hoopHeight();

        int rimNumber = 0;
        for (int end : ends(layout)) {
            int direction = end > 0 ? -1 : 1;

            // Pole from the floor up to the backboard.
            for (int y = 1; y <= 3; y++) {
                block(layout, 0, end, y).setType(Material.GRAY_CONCRETE, false);
            }
            // Backboard: three wide, two tall, centred on the pole.
            for (int u = -1; u <= 1; u++) {
                for (int y = 4; y <= 5; y++) {
                    block(layout, u, end, y).setType(Material.WHITE_CONCRETE, false);
                }
            }
            // A small black target square in the middle of the glass.
            block(layout, 0, end, 4).setType(Material.BLACK_CONCRETE, false);

            int hoopV = end + direction;
            int hx = layout.x(0, hoopV);
            int hz = layout.z(0, hoopV);
            String hoopName = name + "-rim-" + (++rimNumber);
            hoops.add(Hoop.of(hoopName, world, hx + 0.5, rimY, hz + 0.5, radius, height));
        }

        Location redSpawn;
        Location blueSpawn;
        if (layout.type() == CourtType.HALFCOURT) {
            redSpawn = spawn(layout, -3, -3, layout.fx(), layout.fz());
            blueSpawn = spawn(layout, 3, -3, layout.fx(), layout.fz());
        } else {
            redSpawn = spawn(layout, 0, -11, layout.fx(), layout.fz());
            blueSpawn = spawn(layout, 0, 11, -layout.fx(), -layout.fz());
        }

        int minX = Math.min(Math.min(layout.x(-halfW, -halfL), layout.x(halfW, -halfL)),
                Math.min(layout.x(-halfW, halfL), layout.x(halfW, halfL)));
        int maxX = Math.max(Math.max(layout.x(-halfW, -halfL), layout.x(halfW, -halfL)),
                Math.max(layout.x(-halfW, halfL), layout.x(halfW, halfL)));
        int minZ = Math.min(Math.min(layout.z(-halfW, -halfL), layout.z(halfW, -halfL)),
                Math.min(layout.z(-halfW, halfL), layout.z(halfW, halfL)));
        int maxZ = Math.max(Math.max(layout.z(-halfW, -halfL), layout.z(halfW, -halfL)),
                Math.max(layout.z(-halfW, halfL), layout.z(halfW, halfL)));

        Court court = new Court(name, layout.type(), world.getName(),
                minX, floorY, minZ, maxX, floorY + 10, maxZ,
                redSpawn, blueSpawn);

        // Celebration at floor level.
        Location centre = new Location(world,
                layout.x(0, 0) + 0.5, floorY + 1.0, layout.z(0, 0) + 0.5);
        world.spawnParticle(Particle.END_ROD, centre, 90,
                halfW * 0.55, 0.6, halfL * 0.55, 0.03);
        world.spawnParticle(Particle.CLOUD, centre, 30, halfW * 0.4, 0.3, halfL * 0.4, 0.05);
        world.playSound(centre, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 0.8f);
        world.playSound(centre, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);

        Sched.global(plugin, () -> {
            plugin.hoops().removeByPrefix(name + "-");
            plugin.hoops().putAll(hoops);
            plugin.courts().put(court);
            plugin.visuals().restart();

            plugin.getLogger().info("Built " + layout.type().displayName() + " court '" + name
                    + "' at " + court.describe());

            if (player.isOnline()) {
                Sched.onEntity(plugin, player, () -> {
                    player.showTitle(Title.title(
                            Component.text("COURT READY", NamedTextColor.GOLD),
                            Component.text(name + " · " + layout.type().displayName(),
                                    NamedTextColor.GRAY),
                            Title.Times.times(Duration.ofMillis(250),
                                    Duration.ofMillis(1800), Duration.ofMillis(400))));
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.1f);
                    player.sendMessage(Basketball.prefix().append(Component.text(
                            "Built " + layout.type().displayName().toLowerCase(Locale.ROOT)
                                    + " '" + name + "' with " + hoops.size() + " hoop(s). "
                                    + "It is now the active court.",
                            NamedTextColor.GREEN)));
                    player.sendMessage(Component.text(
                            "  Players can open /bb and pick " + layout.type().displayName()
                                    + " to play " + layout.type().modeSummary() + ".",
                            NamedTextColor.GRAY));
                });
            }
        });
    }

    private static Block block(Layout layout, int u, int v, int aboveFloor) {
        return layout.world().getBlockAt(layout.x(u, v), layout.floorY() + aboveFloor, layout.z(u, v));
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
