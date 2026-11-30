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
 * exist: the vanilla arm swing, a ball that is bigger than the held item so it reads at a distance,
 * and particles that spell out the motion. A jump shot swings the arm and fires the real ball
 * upward out of the hands; a pump fake swings the arm, lifts the ball above the head and pulls it
 * back down without releasing.
 *
 * <p>Everything here runs on the player's own region thread: the display is spawned at the player's
 * location and ticked by the display's entity scheduler, so no Folia region is touched from
 * outside. Displays are non-persistent, glow so they are visible in a crowded paint, and are
 * removed after a fraction of a second, so a crash or reload can never leave one behind.
 */
final class Animations {

    private static final Particle.DustOptions BALL_TRAIL =
            new Particle.DustOptions(Color.fromRGB(255, 122, 24), 0.9f);
    private static final Particle.DustOptions FAKE_TRAIL =
            new Particle.DustOptions(Color.fromRGB(235, 235, 235), 0.8f);

    private final Basketball plugin;

    Animations(Basketball plugin) {
        this.plugin = plugin;
    }

    /** Ball gathered into the shooting pocket — the moment the meter starts. */
    void charge(Player player) {
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.5f, 1.5f);
        spin(player, 0.55, 7, 1.15f, 0.6f, BALL_TRAIL);
    }

    /** Jump shot: arm swing, ball rises out of the hands, release burst, landing ring. */
    void shoot(Player player) {
        player.swingHand(EquipmentSlot.HAND);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 1.3f);

        Location hand = hand(player);
        Location feet = player.getLocation();
        player.getWorld().spawnParticle(Particle.DUST, hand, 16, 0.2, 0.2, 0.2, 0, BALL_TRAIL);
        player.getWorld().spawnParticle(Particle.CLOUD, hand, 6, 0.1, 0.05, 0.1, 0.02);

        // A ring at the feet makes the jump read even when the camera is behind the player.
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2 * i / 16;
            player.getWorld().spawnParticle(Particle.DUST,
                    feet.clone().add(Math.cos(angle) * 0.45, 0.1, Math.sin(angle) * 0.45),
                    1, 0, 0, 0, 0, BALL_TRAIL);
        }

        spin(player, 0.95, 5, 1.3f, 2.4f, BALL_TRAIL);
    }

    /** Pump fake: the ball comes up over the head, hangs, and drops back into the hands. */
    void pumpFake(Player player) {
        player.swingHand(EquipmentSlot.HAND);
        player.playSound(player.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.55f, 0.55f);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.1f);

        Location hand = hand(player);
        player.getWorld().spawnParticle(Particle.DUST, hand, 12, 0.22, 0.12, 0.22, 0, FAKE_TRAIL);
        player.getWorld().spawnParticle(Particle.CLOUD, hand, 8, 0.16, 0.05, 0.16, 0.02);

        spin(player, 1.35, 11, 1.25f, 0.9f, FAKE_TRAIL);
    }

    /** Roughly where the ball sits when it is held at chest height. */
    private Location hand(Player player) {
        Location eye = player.getEyeLocation();
        return eye.clone()
                .add(eye.getDirection().multiply(0.45))
                .add(0, -0.4, 0);
    }

    /**
     * Lifts a display copy of the ball from the hands to {@code peak} blocks, spinning it, and
     * brings it back down.
     */
    private void spin(Player player, double peak, int ticks, float scale, float turns,
                      Particle.DustOptions trail) {
        Location origin = hand(player);

        ItemDisplay display = player.getWorld().spawn(origin, ItemDisplay.class, entity -> {
            entity.setItemStack(plugin.ballItems().create());
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setGravity(false);
            entity.setInvulnerable(true);
            entity.setSilent(true);
            entity.setPersistent(false);
            entity.setGlowing(true);
            entity.setTeleportDuration(1);
            entity.setInterpolationDuration(1);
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

            double progress = i / (double) ticks;
            Location at = origin.clone().add(0, Math.sin(progress * Math.PI) * peak, 0);
            display.teleport(at);

            // Spin around the vertical axis so the ball is obviously a ball in motion.
            float angle = (float) (progress * Math.PI * 2 * turns);
            display.setTransformation(new Transformation(
                    new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale),
                    new AxisAngle4f(angle, 0f, 1f, 0f)));

            display.getWorld().spawnParticle(Particle.DUST, at, 2,
                    0.08, 0.08, 0.08, 0, trail);
        }, 1L, 1L);
    }
}
