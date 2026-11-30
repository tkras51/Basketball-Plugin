package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The player-side shooting animation.
 *
 * <p>Minecraft has no "raise the ball" pose, so the animation is built from the pieces that do
 * exist: the vanilla arm swing, plus a short-lived {@link ItemDisplay} holding a copy of the
 * basketball that rises out of the player's hands. A jump shot swings the arm and throws the real
 * ball, a pump fake swings the arm, lifts the ball and pulls it back down without releasing.
 *
 * <p>Everything here runs on the player's own region thread: the display is spawned at the player's
 * location and ticked by the display's entity scheduler, so no Folia region is touched from
 * outside. Displays are non-persistent and removed after a fraction of a second, so a crash or
 * reload can never leave one behind.
 */
final class Animations {

    private static final Particle.DustOptions BALL_TRAIL =
            new Particle.DustOptions(Color.fromRGB(255, 122, 24), 0.8f);
    private static final Particle.DustOptions FAKE_TRAIL =
            new Particle.DustOptions(Color.fromRGB(220, 220, 220), 0.7f);

    private final Basketball plugin;

    Animations(Basketball plugin) {
        this.plugin = plugin;
    }

    /** Ball gathered into the shooting pocket — the moment the meter starts. */
    void charge(Player player) {
        lift(player, 0.35, 5, 0.45f);
    }

    /** Jump shot: arm swing, ball leaves the hands, release burst. */
    void shoot(Player player) {
        player.swingHand(EquipmentSlot.HAND);
        Location hand = hand(player);
        player.getWorld().spawnParticle(Particle.DUST, hand, 12, 0.16, 0.16, 0.16, 0, BALL_TRAIL);
        player.getWorld().spawnParticle(Particle.CLOUD, hand, 5, 0.1, 0.05, 0.1, 0.01);
        lift(player, 0.7, 4, 0.55f);
    }

    /** Pump fake: the ball comes up, hangs for a moment and drops back into the hands. */
    void pumpFake(Player player) {
        player.swingHand(EquipmentSlot.HAND);
        Location hand = hand(player);
        player.getWorld().spawnParticle(Particle.DUST, hand, 10, 0.18, 0.1, 0.18, 0, FAKE_TRAIL);
        player.getWorld().spawnParticle(Particle.CLOUD, hand, 7, 0.14, 0.05, 0.14, 0.01);
        player.playSound(player.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.4f, 0.6f);
        lift(player, 1.15, 8, 0.55f);
    }

    /** Roughly where the ball sits when it is held at chest height. */
    private Location hand(Player player) {
        Location eye = player.getEyeLocation();
        return eye.clone()
                .add(eye.getDirection().multiply(0.45))
                .add(0, -0.4, 0);
    }

    /** Raises a display copy of the ball from the hands to {@code peak} blocks and back. */
    private void lift(Player player, double peak, int ticks, float scale) {
        Location origin = hand(player);

        ItemDisplay display = player.getWorld().spawn(origin, ItemDisplay.class, entity -> {
            entity.setItemStack(plugin.ballItems().create());
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setGravity(false);
            entity.setInvulnerable(true);
            entity.setSilent(true);
            entity.setPersistent(false);
            entity.setTeleportDuration(1);
            entity.setTransformation(new Transformation(
                    new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale),
                    new AxisAngle4f()));
        });

        AtomicInteger step = new AtomicInteger();
        ScheduledTask[] task = new ScheduledTask[1];
        task[0] = Sched.repeatOnEntity(plugin, display, () -> {
            int i = step.incrementAndGet();
            if (i > ticks || !display.isValid()) {
                if (display.isValid()) display.remove();
                task[0].cancel();
                return;
            }
            // sin gives the rise and the fall, so the ball ends where it started.
            double progress = i / (double) ticks;
            display.teleport(origin.clone().add(0, Math.sin(progress * Math.PI) * peak, 0));
        }, 1L, 1L);
    }
}
