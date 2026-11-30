package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * NBA 2K-style shot timing.
 *
 * <p>Right-click a basketball to start the meter. The boss bar fills once; releasing inside the
 * green window is a green release and drops the shot straight through the rim. Releasing early or
 * late sends the ball off target by an amount that grows with the timing error.
 *
 * <p>The meter runs on the player's entity scheduler. Starting, ticking, releasing and hiding the
 * bar all happen on that player's thread.
 */
public final class ShotManager {

    private static final Particle.DustOptions GREEN =
            new Particle.DustOptions(Color.fromRGB(80, 255, 120), 0.9f);
    private static final Particle.DustOptions ORANGE =
            new Particle.DustOptions(Color.fromRGB(255, 122, 24), 0.9f);
    private static final Particle.DustOptions RED =
            new Particle.DustOptions(Color.fromRGB(255, 70, 70), 0.9f);

    private static final class Meter {
        private final Player player;
        private final BossBar bar;
        private final long startedAt;
        private final long duration;
        private ScheduledTask task;

        private Meter(Player player, BossBar bar, long duration) {
            this.player = player;
            this.bar = bar;
            this.startedAt = System.currentTimeMillis();
            this.duration = duration;
        }

        private double elapsedFraction() {
            return (System.currentTimeMillis() - startedAt) / (double) duration;
        }
    }

    private final Basketball plugin;
    private final Map<UUID, Meter> meters = new ConcurrentHashMap<>();

    ShotManager(Basketball plugin) {
        this.plugin = plugin;
    }

    public boolean isMetering(Player player) {
        return meters.containsKey(player.getUniqueId());
    }

    /** Right-click or left-click with a ball: start the meter, or release it if it is running. */
    public void click(Player player) {
        if (isMetering(player)) {
            Meter meter = meters.get(player.getUniqueId());
            if (meter != null) finish(meter, meter.elapsedFraction(), false);
            return;
        }
        start(player);
    }

    private void start(Player player) {
        Settings settings = plugin.settings();
        long duration = settings.shotMeterMillis();

        BossBar bar = BossBar.bossBar(
                Component.text("SHOT METER  ·  release in the GREEN", NamedTextColor.YELLOW),
                0f, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10);
        player.showBossBar(bar);

        Meter meter = new Meter(player, bar, duration);
        meters.put(player.getUniqueId(), meter);
        meter.task = Sched.repeatOnEntity(plugin, player, () -> tick(meter), 1L, 1L);

        plugin.animations().charge(player);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.45f, 1.8f);
        player.sendActionBar(Component.text(
                "Shot started — right-click or left-click in the green", NamedTextColor.GRAY));
    }

    private void tick(Meter meter) {
        Player player = meter.player;
        if (!player.isOnline()) {
            cancelMeter(meter);
            return;
        }

        double t = meter.elapsedFraction();
        if (t >= 1.0) {
            finish(meter, 1.0, false);
            return;
        }

        Settings settings = plugin.settings();
        meter.bar.progress((float) Math.min(0.995, t));

        if (t >= settings.greenStart() && t <= settings.greenEnd()) {
            meter.bar.color(BossBar.Color.GREEN);
            meter.bar.name(Component.text("SHOT METER  ·  RELEASE NOW",
                    NamedTextColor.GREEN));
        } else if (t < settings.greenStart()) {
            meter.bar.color(BossBar.Color.YELLOW);
            meter.bar.name(Component.text("SHOT METER  ·  hold…", NamedTextColor.YELLOW));
        } else {
            meter.bar.color(BossBar.Color.RED);
            meter.bar.name(Component.text("SHOT METER  ·  too late", NamedTextColor.RED));
        }
    }

    /**
     * Cancels the meter without a shot and plays the fake-shot animation: the arm swings, the ball
     * comes up out of the hands and drops back without being released.
     */
    public void pumpFake(Player player) {
        if (!holdsBall(player)) {
            player.sendActionBar(Component.text("Hold a basketball to pump fake",
                    NamedTextColor.GRAY));
            return;
        }

        Meter meter = meters.get(player.getUniqueId());
        if (meter != null) cancelMeter(meter);

        plugin.animations().pumpFake(player);
        player.sendActionBar(Component.text("Pump fake", NamedTextColor.GRAY));
    }

    /** Called when a player disconnects or the plugin disables. */
    public void cancel(Player player) {
        Meter meter = meters.get(player.getUniqueId());
        if (meter != null) cancelMeter(meter);
    }

    public void stop() {
        for (Meter meter : meters.values()) cancelMeter(meter);
        meters.clear();
    }

    private void cancelMeter(Meter meter) {
        meters.remove(meter.player.getUniqueId());
        if (meter.task != null) meter.task.cancel();
        meter.player.hideBossBar(meter.bar);
    }

    private boolean holdsBall(Player player) {
        ItemStack main = player.getInventory().getItemInMainHand();
        if (plugin.ballItems().isBall(main)) return true;
        return plugin.ballItems().isBall(player.getInventory().getItemInOffHand());
    }

    private void finish(Meter meter, double t, boolean quiet) {
        Player player = meter.player;
        meters.remove(player.getUniqueId());
        if (meter.task != null) meter.task.cancel();
        player.hideBossBar(meter.bar);

        if (!player.isOnline()) return;

        if (!holdsBall(player)) {
            player.sendActionBar(Component.text("You are not holding a basketball",
                    NamedTextColor.RED));
            return;
        }

        double greenStart = plugin.settings().greenStart();
        double greenEnd = plugin.settings().greenEnd();
        double slack = 0.13;

        boolean perfect = t >= greenStart && t <= greenEnd;
        boolean good = t >= greenStart - slack && t <= greenEnd + slack;

        double missRadius;
        if (perfect) {
            missRadius = 0.0;
        } else if (good) {
            missRadius = Math.random() * 0.28;
        } else {
            missRadius = 1.15 + Math.random() * 0.9;
        }

        Hoop hoop = findHoop(player);
        Location target;
        if (hoop != null) {
            double angle = Math.random() * Math.PI * 2;
            target = hoop.centre().clone().add(
                    Math.cos(angle) * missRadius,
                    0.15,
                    Math.sin(angle) * missRadius);
        } else {
            Vector look = player.getEyeLocation().getDirection().clone();
            look.setY(0);
            if (look.lengthSquared() < 0.001) look = new Vector(0, 0, 1);
            look.normalize().multiply(9);
            target = player.getEyeLocation().clone().add(look).add(0, 0.7, 0);
        }

        plugin.animations().shoot(player);
        boolean launched = plugin.balls().shoot(player, target);
        if (!launched) return;

        Location handLocation = player.getEyeLocation().clone().add(0, -0.25, 0);
        if (perfect) {
            player.sendActionBar(Component.text("GREEN RELEASE — perfect!", NamedTextColor.GREEN));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 2f);
            player.getWorld().spawnParticle(Particle.DUST, handLocation,
                    22, 0.3, 0.3, 0.3, 0, GREEN);
        } else if (good) {
            boolean early = t < greenStart;
            player.sendActionBar(Component.text(
                    (early ? "Slightly early" : "Slightly late") + " — good look",
                    NamedTextColor.YELLOW));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
            player.getWorld().spawnParticle(Particle.DUST, handLocation,
                    14, 0.25, 0.25, 0.25, 0, ORANGE);
        } else {
            boolean early = t < greenStart;
            player.sendActionBar(Component.text(
                    "BAD RELEASE — way " + (early ? "early" : "late"), NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.35f, 1.8f);
            player.getWorld().spawnParticle(Particle.DUST, handLocation,
                    14, 0.25, 0.25, 0.25, 0, RED);
        }

        if (hoop == null && !quiet) {
            player.sendActionBar(Component.text(
                    "No hoop within range — that one was an air ball",
                    NamedTextColor.GRAY));
        }
    }

    /**
     * Nearest hoop roughly in front of the player's crosshair.
     *
     * <p>If the crosshair is not on a hoop — aiming at the sky, at the floor, at a wall — the shot
     * still goes at the closest hoop on the court, so a shot is never wasted just because the
     * view was pointing somewhere else.
     */
    private Hoop findHoop(Player player) {
        Location eye = player.getEyeLocation();
        Vector look = eye.getDirection();
        Hoop best = null;
        double bestDot = 0.42;
        Hoop nearest = null;
        double nearestDistance = Double.MAX_VALUE;

        for (Hoop hoop : plugin.hoops().all()) {
            if (hoop.world() != eye.getWorld()) continue;
            double distance = hoop.centre().distance(eye);
            if (distance > 36) continue;

            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = hoop;
            }

            Vector to = hoop.centre().toVector().subtract(eye.toVector());
            if (to.lengthSquared() < 0.001) continue;
            double dot = to.normalize().dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = hoop;
            }
        }

        if (best != null) return best;
        return nearestDistance <= 24 ? nearest : null;
    }
}
