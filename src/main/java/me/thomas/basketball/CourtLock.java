package me.thomas.basketball;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Walls a court in for the length of a match.
 *
 * <p>A game is two players and nobody else: the perimeter of the court is filled with invisible
 * barrier blocks, from the playing surface up four blocks, so a passer-by cannot walk, jump or
 * drop into a live game and the players cannot wander out of it. Every block that is changed is
 * remembered, and the wall is taken down again the moment the match ends.
 *
 * <p>All block work is dispatched to the region that owns the court, because Folia only allows
 * edits from that thread. If the scheduler is already gone (plugin disable), the restore runs
 * inline so a reload can never leave a sealed court behind.
 */
final class CourtLock {

    private static final int WALL_HEIGHT = 4;

    private final Basketball plugin;
    private final Court court;
    private final List<BlockState> saved = new ArrayList<>();
    private volatile boolean sealed;

    CourtLock(Basketball plugin, Court court) {
        this.plugin = plugin;
        this.court = court;
    }

    boolean sealed() {
        return sealed;
    }

    /** Builds the wall, then runs {@code then} — on the court's region thread. */
    void apply(Runnable then) {
        Location centre = court.centre();
        if (centre == null) {
            then.run();
            return;
        }
        Sched.region(plugin, centre, () -> {
            seal();
            then.run();
        });
    }

    private void seal() {
        World world = Bukkit.getWorld(court.worldName());
        if (world == null) return;

        saved.clear();
        int floor = court.minY() + 1;
        int top = floor + WALL_HEIGHT - 1;

        for (int y = floor; y <= top; y++) {
            for (int x = court.minX(); x <= court.maxX(); x++) {
                for (int z = court.minZ(); z <= court.maxZ(); z++) {
                    boolean edge = x == court.minX() || x == court.maxX()
                            || z == court.minZ() || z == court.maxZ();
                    if (edge) wall(world, x, y, z);
                }
            }
        }

        sealed = true;
        plugin.getLogger().info("Sealed court '" + court.name() + "' for a match ("
                + saved.size() + " block(s)).");
    }

    private void wall(World world, int x, int y, int z) {
        Block block = world.getBlockAt(x, y, z);
        if (block.getType() == Material.BARRIER) return; // Already ours or already blocked.
        saved.add(block.getState());
        block.setType(Material.BARRIER, false);
    }

    /** Takes the wall down. Safe to call twice, and safe during plugin disable. */
    void release() {
        if (!sealed && saved.isEmpty()) return;
        try {
            Location centre = court.centre();
            if (centre == null) {
                restore();
                return;
            }
            Sched.region(plugin, centre, this::restore);
        } catch (RuntimeException schedulerUnavailable) {
            restore();
        }
    }

    private void restore() {
        for (BlockState state : saved) {
            state.update(true, false);
        }
        saved.clear();
        sealed = false;
    }

    /**
     * Clears barrier walls left behind by a crash or a hard stop.
     *
     * <p>Only the perimeter ring of a registered court is touched, and only inside the four blocks
     * the lock itself uses, so a normal build is never damaged.
     */
    static void cleanStale(Basketball plugin, Court court) {
        Location centre = court.centre();
        if (centre == null) return;

        Sched.region(plugin, centre, () -> {
            World world = Bukkit.getWorld(court.worldName());
            if (world == null) return;

            int floor = court.minY() + 1;
            int top = floor + WALL_HEIGHT - 1;
            int removed = 0;

            for (int y = floor; y <= top; y++) {
                for (int x = court.minX(); x <= court.maxX(); x++) {
                    for (int z = court.minZ(); z <= court.maxZ(); z++) {
                        boolean edge = x == court.minX() || x == court.maxX()
                                || z == court.minZ() || z == court.maxZ();
                        if (!edge) continue;

                        Block block = world.getBlockAt(x, y, z);
                        if (block.getType() == Material.BARRIER) {
                            block.setType(Material.AIR, false);
                            removed++;
                        }
                    }
                }
            }

            if (removed > 0) {
                plugin.getLogger().info("Cleared " + removed + " stale barrier block(s) from court '"
                        + court.name() + "'.");
            }
        });
    }
}
