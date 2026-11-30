package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tracks every ball in flight.
 *
 * <p>Each shot gets its own repeating task on the <em>ball entity's</em> scheduler, so the tick that
 * reads the ball's position and velocity runs on the thread that owns it. There is deliberately no
 * global loop walking entities: on Folia that would be a cross-region access.
 *
 * <p>The projectile is given the real basketball item, so the arc is drawn by a spinning orange
 * ball rather than a snowball, and a dust trail follows it through the air.
 */
public final class BallManager {

    private static final Particle.DustOptions BALL_TRAIL =
            new Particle.DustOptions(Color.fromRGB(255, 122, 24), 0.85f);
    private static final Particle.DustOptions RIM_SPARK =
            new Particle.DustOptions(Color.fromRGB(255, 190, 80), 1.0f);
    private static final Particle.DustOptions NET_SPARK =
            new Particle.DustOptions(Color.fromRGB(245, 245, 245), 0.7f);

    private static final class Shot {
        private final Snowball ball;
        private final UUID playerId;
        private final String playerName;
        private final Location origin;
        private double lastY;
        private int ticks;
        private boolean scored;
        private ScheduledTask task;

        private Shot(Snowball ball, Player player) {
            this.ball = ball;
            this.playerId = player.getUniqueId();
            this.playerName = player.getName();
            this.origin = player.getLocation().clone();
            this.lastY = ball.getLocation().getY();
        }
    }

    private final Basketball plugin;
    private final Map<UUID, Shot> shots = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();

    BallManager(Basketball plugin) {
        this.plugin = plugin;
    }

    /** Returns false when the player is still on cooldown. */
    boolean ready(Player player) {
        long now = System.currentTimeMillis();
        long readyAt = cooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now < readyAt) return false;
        cooldowns.put(player.getUniqueId(), now + plugin.settings().throwCooldownTicks() * 50L);
        return true;
    }

    /**
     * Launches a shot at a target point.
     *
     * @return false when the player is no longer holding a basketball
     */
    boolean shoot(Player player, Location target) {
        EquipmentSlot slot = ballSlot(player);
        if (slot == null) return false;
        ItemStack hand = slot == EquipmentSlot.HAND
                ? player.getInventory().getItemInMainHand()
                : player.getInventory().getItemInOffHand();

        Settings settings = plugin.settings();
        Location start = player.getEyeLocation().clone();
        Vector velocity = ShotSolver.solve(start, target, settings.shotArc());

        Snowball ball = player.launchProjectile(Snowball.class, velocity);
        ball.setItem(plugin.ballItems().create());
        ball.getPersistentDataContainer().set(plugin.ballItems().ballKey(),
                PersistentDataType.BYTE, (byte) 1);
        ball.getPersistentDataContainer().set(plugin.ballItems().shooterKey(),
                PersistentDataType.STRING, player.getUniqueId().toString());

        // One physical ball leaves the hand and comes back as a pickup on landing.
        ItemStack updated = hand.clone();
        updated.setAmount(hand.getAmount() - 1);
        ItemStack left = updated.getAmount() <= 0 ? null : updated;
        if (slot == EquipmentSlot.HAND) {
            player.getInventory().setItemInMainHand(left);
        } else {
            player.getInventory().setItemInOffHand(left);
        }

        Shot shot = new Shot(ball, player);
        shots.put(ball.getUniqueId(), shot);
        shot.task = Sched.repeatOnEntity(plugin, ball, () -> tick(shot), 1L, 1L);

        player.playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 0.9f, 1.15f);
        player.getWorld().spawnParticle(Particle.DUST, start, 14, 0.18, 0.18, 0.18, 0, BALL_TRAIL);
        player.getWorld().spawnParticle(Particle.CLOUD,
                player.getLocation().add(0, 0.1, 0), 8, 0.22, 0.04, 0.22, 0.01);
        return true;
    }

    /** The hand a basketball is held in, main hand first. */
    private EquipmentSlot ballSlot(Player player) {
        if (plugin.ballItems().isBall(player.getInventory().getItemInMainHand())) {
            return EquipmentSlot.HAND;
        }
        if (plugin.ballItems().isBall(player.getInventory().getItemInOffHand())) {
            return EquipmentSlot.OFF_HAND;
        }
        return null;
    }

    private void tick(Shot shot) {
        Snowball ball = shot.ball;
        if (!ball.isValid()) {
            untrack(shot);
            return;
        }

        Location location = ball.getLocation();
        if (location.getY() < location.getWorld().getMinHeight() - 10) {
            untrack(shot);
            ball.remove();
            return;
        }

        shot.ticks++;
        if (plugin.settings().shotTrail()) {
            location.getWorld().spawnParticle(Particle.DUST, location, 1,
                    0.02, 0.02, 0.02, 0, BALL_TRAIL);
            if (shot.ticks % 4 == 0) {
                location.getWorld().spawnParticle(Particle.END_ROD, location, 1,
                        0.03, 0.03, 0.03, 0);
            }
        }

        if (shot.scored) return;

        double previousY = shot.lastY;
        shot.lastY = location.getY();

        if (ball.getVelocity().getY() >= -0.01) return;

        for (Hoop hoop : plugin.hoops().inWorld(location.getWorld())) {
            if (!hoop.crossedRim(previousY, location.getY())) continue;
            if (!hoop.overRim(location)) continue;
            score(shot, hoop);
            break;
        }
    }

    private void score(Shot shot, Hoop hoop) {
        shot.scored = true;
        Settings settings = plugin.settings();

        double distance = Math.hypot(shot.origin.getX() - hoop.x(), shot.origin.getZ() - hoop.z());
        boolean three = distance >= settings.threePointDistance();
        int points = three ? settings.threePointPoints() : settings.points();

        animateNet(hoop, three);
        plugin.matches().recordScore(shot.playerId, shot.playerName, points, three);
    }

    /** Net swirl + rim burst, ticked on the hoop's own region thread. */
    private void animateNet(Hoop hoop, boolean three) {
        Location centre = hoop.centre();
        AtomicInteger step = new AtomicInteger();
        ScheduledTask[] task = new ScheduledTask[1];

        task[0] = Sched.repeatRegion(plugin, centre, () -> {
            int i = step.getAndIncrement();
            if (i > 11) {
                task[0].cancel();
                return;
            }

            for (int k = 0; k < 4; k++) {
                double angle = i * 0.55 + k * (Math.PI / 2);
                double radius = Math.max(0.04, hoop.radius() * (1.0 - i * 0.065));
                double y = centre.getY() - i * 0.11;
                centre.getWorld().spawnParticle(Particle.DUST,
                        centre.getX() + Math.cos(angle) * radius,
                        y,
                        centre.getZ() + Math.sin(angle) * radius,
                        1, 0, 0, 0, 0, i % 2 == 0 ? RIM_SPARK : NET_SPARK);
            }

            if (i == 0) {
                centre.getWorld().spawnParticle(Particle.END_ROD, centre, 26,
                        hoop.radius() * 0.8, 0.15, hoop.radius() * 0.8, 0.03);
                centre.getWorld().playSound(centre, Sound.ENTITY_PLAYER_LEVELUP, 1f,
                        three ? 1.55f : 1.2f);
                centre.getWorld().playSound(centre, Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.7f);
            }
        }, 1L, 1L);
    }

    /** Runs on the ball's region thread when it hits anything. */
    void land(Snowball ball, Location at) {
        Shot shot = shots.get(ball.getUniqueId());
        if (shot != null) {
            untrack(shot);
            for (Hoop hoop : plugin.hoops().inWorld(at.getWorld())) {
                if (hoop.centre().distanceSquared(at) <= 5.0) {
                    at.getWorld().playSound(at, Sound.BLOCK_ANVIL_LAND, 0.35f, 1.9f);
                    at.getWorld().spawnParticle(Particle.CRIT, at, 6, 0.15, 0.15, 0.15, 0.01);
                    break;
                }
            }
        }
        dropBall(at);
    }

    private void untrack(Shot shot) {
        shots.remove(shot.ball.getUniqueId());
        if (shot.task != null) shot.task.cancel();
    }

    void dropBall(Location at) {
        Item item = at.getWorld().dropItem(at.clone().add(0, 0.2, 0), plugin.ballItems().create());
        item.setPickupDelay(8);

        long seconds = plugin.settings().ballDespawnSeconds();
        if (seconds > 0) {
            // Items vanish 6000 ticks after spawning, so back-dating the clock gives the ball
            // exactly the configured lifetime on the floor.
            item.setTicksLived((int) Math.max(1L, 6000L - Math.min(6000L, seconds * 20L)));
        } else {
            item.setUnlimitedLifetime(true);
        }
        at.getWorld().spawnParticle(Particle.CLOUD, at, 5, 0.12, 0.05, 0.12, 0.01);
        at.getWorld().playSound(at, Sound.BLOCK_SLIME_BLOCK_STEP, 0.8f, 0.7f);
    }

    /** Called from onDisable, on the shutdown thread. */
    void stop() {
        for (Shot shot : shots.values()) {
            if (shot.task != null) shot.task.cancel();
        }
        shots.clear();
        cooldowns.clear();
    }
}
