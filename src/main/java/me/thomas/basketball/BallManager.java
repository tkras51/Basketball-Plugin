package me.thomas.basketball;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks every ball in flight.
 *
 * <p>Each shot gets its own repeating task on the <em>ball entity's</em> scheduler, so the tick that
 * reads the ball's position and velocity runs on the thread that owns it. There is deliberately no
 * global loop walking entities: on Folia that would be a cross-region access.
 */
public final class BallManager {

    private static final class Shot {
        private final Snowball ball;
        private final UUID playerId;
        private final String playerName;
        private final Location origin;
        private double lastY;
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

    /** Runs on the thrower's region thread. */
    void throwBall(Player player, ItemStack hand, boolean lob) {
        Settings settings = plugin.settings();

        Vector direction = player.getEyeLocation().getDirection().clone();
        double power = settings.throwPower() * (lob ? 0.75 : 1.0);
        if (lob) direction.setY(direction.getY() + 0.35);
        if (direction.lengthSquared() < 0.001) direction = new Vector(0, 0.4, 0);
        direction.normalize().multiply(power);

        Snowball ball = player.launchProjectile(Snowball.class, direction);
        ball.getPersistentDataContainer().set(plugin.ballItems().ballKey(), PersistentDataType.BYTE, (byte) 1);
        ball.getPersistentDataContainer().set(plugin.ballItems().shooterKey(),
                PersistentDataType.STRING, player.getUniqueId().toString());

        // One physical ball leaves the hand and comes back as a pickup on landing.
        hand.setAmount(hand.getAmount() - 1);

        Shot shot = new Shot(ball, player);
        shots.put(ball.getUniqueId(), shot);
        shot.task = Sched.repeatOnEntity(plugin, ball, () -> tick(shot), 1L, 1L);

        player.playSound(player.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1f, 1.15f);
    }

    private void tick(Shot shot) {
        Snowball ball = shot.ball;
        if (!ball.isValid()) {
            untrack(shot);
            return;
        }

        Location location = ball.getLocation();
        double previousY = shot.lastY;
        shot.lastY = location.getY();

        if (location.getY() < location.getWorld().getMinHeight() - 10) {
            untrack(shot);
            ball.remove();
            return;
        }

        if (shot.scored) return;
        if (ball.getVelocity().getY() >= -0.01) return;

        Court court = plugin.courts().active();
        for (Hoop hoop : plugin.hoops().inWorld(location.getWorld())) {
            if (court != null && !court.contains(hoop.centre())) continue;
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

        Location centre = hoop.centre();
        Sched.region(plugin, centre, () -> {
            centre.getWorld().spawnParticle(Particle.END_ROD, centre, 50,
                    settings.hoopRadius() * 0.7, 0.4, settings.hoopRadius() * 0.7, 0.06);
            centre.getWorld().playSound(centre, Sound.ENTITY_PLAYER_LEVELUP, 1f, three ? 1.5f : 1.2f);
        });

        plugin.matches().recordScore(shot.playerId, shot.playerName, points, three);
    }

    /** Runs on the ball's region thread when it hits anything. */
    void land(Snowball ball, Location at) {
        Shot shot = shots.get(ball.getUniqueId());
        if (shot != null) untrack(shot);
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
