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
 * <p>The boss bar is the meter: the bar itself is red outside the window and turns green while the
 * shot is good, and the title above it is a ruler of the same length with a white marker that drags
 * across it. Release while the white marker is over the green part of the ruler.
 *
 * <p>A defender inside {@code defense.contest-radius} shrinks the green window and widens the miss,
 * so a contested shot is genuinely harder than an open one.
 *
 * <p>The meter runs on the player's entity scheduler. Starting, ticking, releasing and hiding the
 * bar all happen on that player's thread.
 */
public final class ShotManager {

    /** Glyphs in the ruler; the marker steps across all of them. */
    private static final int METER_SLOTS = 21;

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
            if (meter != null) finish(meter, meter.elapsedFraction());
            return;
        }
        start(player);
    }

    private void start(Player player) {
        Match match = plugin.matches().matchOf(player);
        if (match != null) {
            if (!match.isHandler(player)) {
                player.sendActionBar(Component.text(
                        "You do not have the ball — get it back first", NamedTextColor.RED));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
                return;
            }
            Court court = match.court();
            if (court != null && !court.contains(player.getLocation())) {
                player.sendActionBar(Component.text("Stay inside the court to shoot",
                        NamedTextColor.RED));
                return;
            }
        }

        long duration = plugin.settings().shotMeterMillis();
        BossBar bar = BossBar.bossBar(
                ruler(0.0, plugin.settings().greenStart(), plugin.settings().greenEnd(), 0.0),
                0f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        player.showBossBar(bar);

        Meter meter = new Meter(player, bar, duration);
        meters.put(player.getUniqueId(), meter);
        meter.task = Sched.repeatOnEntity(plugin, player, () -> tick(meter), 1L, 1L);

        plugin.animations().charge(player);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.45f, 1.8f);
        player.sendActionBar(Component.text(
                "Shot started — release while the white marker is in the green",
                NamedTextColor.GRAY));
    }

    private void tick(Meter meter) {
        Player player = meter.player;
        if (!player.isOnline()) {
            cancelMeter(meter);
            return;
        }

        double t = meter.elapsedFraction();
        if (t >= 1.0) {
            finish(meter, 1.0);
            return;
        }

        double contest = contest(meter);
        double greenStart = greenStart(contest);
        double greenEnd = greenEnd(contest);
        boolean green = t >= greenStart && t <= greenEnd;

        // The bar itself is the shot: red before and after the window, green inside it.
        meter.bar.progress((float) Math.min(0.999, t));
        meter.bar.color(green ? BossBar.Color.GREEN : BossBar.Color.RED);
        meter.bar.name(ruler(t, greenStart, greenEnd, contest));
    }

    /**
     * The ruler above the bar: dark red outside the window, green inside it, and one white marker
     * that drags from left to right with the meter.
     */
    private Component ruler(double t, double greenStart, double greenEnd, double contest) {
        int marker = (int) Math.round(t * (METER_SLOTS - 1));
        int from = (int) Math.round(greenStart * (METER_SLOTS - 1));
        int to = (int) Math.round(greenEnd * (METER_SLOTS - 1));

        boolean inGreen = marker >= from && marker <= to;
        Component out = Component.text(inGreen ? "RELEASE  " : "SHOT  ",
                inGreen ? NamedTextColor.GREEN : NamedTextColor.YELLOW);

        for (int i = 0; i < METER_SLOTS; i++) {
            if (i == marker) {
                // The white line that drags across the bar.
                out = out.append(Component.text("|", NamedTextColor.WHITE));
            } else if (i >= from && i <= to) {
                out = out.append(Component.text("|", NamedTextColor.GREEN));
            } else {
                out = out.append(Component.text("|", NamedTextColor.DARK_RED));
            }
        }

        if (contest > 0.05) {
            out = out.append(Component.text("  CONTESTED " + Math.round(contest * 100) + "%",
                    NamedTextColor.RED));
        }
        return out;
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

    // ------------------------------------------------------------------ contest

    private double contest(Meter meter) {
        Match match = plugin.matches().matchOf(meter.player);
        return match == null ? 0.0 : match.contest(meter.player);
    }

    /** A defender closes the window from both ends, down to a minimum of two percent. */
    private double greenStart(double contest) {
        double start = plugin.settings().greenStart() + contest * 0.05;
        double end = greenEnd(contest);
        return Math.min(start, end - 0.02);
    }

    private double greenEnd(double contest) {
        double end = plugin.settings().greenEnd() - contest * 0.05;
        return Math.max(end, plugin.settings().greenStart() + 0.04);
    }

    // ------------------------------------------------------------------ release

    private void finish(Meter meter, double t) {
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

        double contest = contest(meter);
        double greenStart = greenStart(contest);
        double greenEnd = greenEnd(contest);
        double slack = 0.13 * (1.0 - 0.35 * contest);

        boolean perfect = t >= greenStart && t <= greenEnd;
        boolean good = t >= greenStart - slack && t <= greenEnd + slack;

        double missRadius;
        if (perfect) {
            missRadius = contest > 0.75 ? Math.random() * 0.12 : 0.0;
        } else if (good) {
            missRadius = Math.random() * 0.28 * (1.0 + contest);
        } else {
            missRadius = (1.15 + Math.random() * 0.9) * (1.0 + 0.45 * contest);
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

        Match match = plugin.matches().matchOf(player);
        if (match != null) match.onShotReleased(player);

        Component contestNote = contest > 0.05
                ? Component.text(" (contested " + Math.round(contest * 100) + "%)", NamedTextColor.RED)
                : Component.empty();

        Location handLocation = player.getEyeLocation().clone().add(0, -0.25, 0);
        if (perfect) {
            player.sendActionBar(Component.text("GREEN RELEASE — perfect!", NamedTextColor.GREEN)
                    .append(contestNote));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 2f);
            player.getWorld().spawnParticle(Particle.DUST, handLocation,
                    22, 0.3, 0.3, 0.3, 0, GREEN);
        } else if (good) {
            boolean early = t < greenStart;
            player.sendActionBar(Component.text(
                    (early ? "Slightly early" : "Slightly late") + " — good look",
                    NamedTextColor.YELLOW).append(contestNote));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
            player.getWorld().spawnParticle(Particle.DUST, handLocation,
                    14, 0.25, 0.25, 0.25, 0, ORANGE);
        } else {
            boolean early = t < greenStart;
            player.sendActionBar(Component.text(
                    "BAD RELEASE — way " + (early ? "early" : "late"), NamedTextColor.RED)
                    .append(contestNote));
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.35f, 1.8f);
            player.getWorld().spawnParticle(Particle.DUST, handLocation,
                    14, 0.25, 0.25, 0.25, 0, RED);
        }

        if (hoop == null) {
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
