package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws a permanent rim and net with particles.
 *
 * <p>The scoring ring is intentionally not made of blocks: a solid rim would stop the ball before
 * it could fall through. Instead each hoop gets a small repeating task on its own region thread
 * which draws an orange ring and a short white net. Tasks only run while the hoop's region is
 * ticking, so unloaded courts cost nothing.
 */
final class HoopVisuals {

    private static final Particle.DustOptions RIM =
            new Particle.DustOptions(Color.fromRGB(255, 122, 24), 0.9f);
    private static final Particle.DustOptions NET =
            new Particle.DustOptions(Color.fromRGB(235, 235, 235), 0.6f);

    private final Basketball plugin;
    private final Map<String, ScheduledTask> tasks = new ConcurrentHashMap<>();

    HoopVisuals(Basketball plugin) {
        this.plugin = plugin;
    }

    void restart() {
        stop();
        for (Hoop hoop : plugin.hoops().all()) {
            tasks.put(hoop.name(), Sched.repeatRegion(plugin, hoop.centre(),
                    () -> render(hoop), 20L, 12L));
        }
    }

    void stop() {
        for (ScheduledTask task : tasks.values()) task.cancel();
        tasks.clear();
    }

    private void render(Hoop hoop) {
        World world = hoop.world();
        Location centre = hoop.centre();
        double radius = hoop.radius();

        int points = 14;
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2 / points) * i;
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            world.spawnParticle(Particle.DUST,
                    centre.getX() + x, centre.getY(), centre.getZ() + z,
                    1, 0, 0, 0, 0, RIM);
        }

        int strands = 8;
        for (int i = 0; i < strands; i++) {
            double angle = (Math.PI * 2 / strands) * i;
            for (int step = 1; step <= 3; step++) {
                double taper = radius * (1.0 - step * 0.22);
                double y = centre.getY() - step * 0.22;
                world.spawnParticle(Particle.DUST,
                        centre.getX() + Math.cos(angle) * taper,
                        y,
                        centre.getZ() + Math.sin(angle) * taper,
                        1, 0, 0, 0, 0, NET);
            }
        }
    }
}
