package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

/**
 * Small wrapper around Folia's regionised schedulers.
 *
 * <p>{@code Bukkit.getScheduler()} does not exist on Folia, so every task goes through one of
 * these instead. The important part is choosing the right one:
 * <ul>
 *   <li>{@link #global} — cross-world state: match results, broadcasts, config reloads.</li>
 *   <li>{@link #region} — a point in a world: building a court or particles at a hoop.</li>
 *   <li>{@link #onEntity} / {@link #repeatOnEntity} — anything owned by an entity.</li>
 * </ul>
 */
public final class Sched {

    private Sched() {
    }

    public static void global(Plugin plugin, Runnable action) {
        Bukkit.getGlobalRegionScheduler().execute(plugin, action);
    }

    public static void region(Plugin plugin, Location location, Runnable action) {
        Bukkit.getRegionScheduler().execute(plugin, location, action);
    }

    public static void onEntity(Plugin plugin, Entity entity, Runnable action) {
        entity.getScheduler().run(plugin, task -> action.run(), null);
    }

    public static ScheduledTask repeatOnEntity(Plugin plugin, Entity entity, Runnable action,
                                               long delayTicks, long periodTicks) {
        return entity.getScheduler().runAtFixedRate(plugin, task -> action.run(), null,
                delayTicks, periodTicks);
    }

    public static ScheduledTask delayGlobal(Plugin plugin, Runnable action, long delayTicks) {
        return Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> action.run(),
                delayTicks);
    }

    public static ScheduledTask repeatGlobal(Plugin plugin, Runnable action,
                                             long delayTicks, long periodTicks) {
        return Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> action.run(),
                delayTicks, periodTicks);
    }

    public static ScheduledTask repeatRegion(Plugin plugin, Location location, Runnable action,
                                             long delayTicks, long periodTicks) {
        return Bukkit.getRegionScheduler().runAtFixedRate(plugin, location, task -> action.run(),
                delayTicks, periodTicks);
    }

    public static void async(Plugin plugin, Runnable action) {
        Bukkit.getAsyncScheduler().runNow(plugin, task -> action.run());
    }
}
