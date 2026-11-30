package me.thomas.basketball;

import org.bukkit.Location;
import org.bukkit.util.Vector;

/**
 * Works out the launch velocity for a shot that arcs into a target.
 *
 * <p>Snowballs in Minecraft lose 1% of their speed each tick and fall 0.03 blocks per tick, so a
 * straight line at the hoop looks like a rocket. This solver picks a flight time that leaves room
 * for the ball to rise and come back down, then binary-searches the upward speed until the ball is
 * exactly at the target height when it has covered the horizontal distance. The result is a real
 * jump-shot arc: up, over the defender, down through the rim.
 */
final class ShotSolver {

    private static final double DRAG = 0.99;
    private static final double GRAVITY = 0.03;

    private ShotSolver() {
    }

    /**
     * @param start  where the ball leaves the player's hand
     * @param target where the arc should pass through
     * @param arc    config multiplier; higher values give a slower, higher shot
     */
    static Vector solve(Location start, Location target, double arc) {
        double dx = target.getX() - start.getX();
        double dz = target.getZ() - start.getZ();
        double distance = Math.hypot(dx, dz);

        if (distance < 0.35) {
            // Looking almost straight up or down: keep the shot in front of the player.
            Vector flat = start.getDirection().clone();
            flat.setY(0);
            if (flat.lengthSquared() < 0.001) flat = new Vector(0, 0, 1);
            flat.normalize();
            dx = flat.getX();
            dz = flat.getZ();
            distance = 0.35;
        }

        double ux = dx / distance;
        double uz = dz / distance;
        double deltaY = target.getY() - start.getY();

        double flightTicks = Math.max(10.0, Math.min(70.0, (16.0 + distance * 0.7) * arc));

        for (int attempt = 0; attempt < 10; attempt++) {
            double horizontalSpeed = distance / Math.max(0.001, dragDistance(flightTicks));
            double verticalSpeed = solveVertical(horizontalSpeed, flightTicks, distance, deltaY);

            if (descending(verticalSpeed, flightTicks) || attempt == 9) {
                return new Vector(ux * horizontalSpeed, verticalSpeed, uz * horizontalSpeed);
            }
            // The ball was still rising when it reached the target: give it more hang time.
            flightTicks = Math.min(90.0, flightTicks + 3.0);
        }

        return new Vector(ux * 0.7, 0.55, uz * 0.7);
    }

    private static double dragDistance(double ticks) {
        int whole = (int) Math.floor(ticks);
        double sum = 0;
        for (int i = 1; i <= whole; i++) sum += Math.pow(DRAG, i);
        return sum;
    }

    private static double solveVertical(double horizontalSpeed, double flightTicks,
                                        double distance, double deltaY) {
        double low = -3.0;
        double high = 4.0;
        for (int i = 0; i < 60; i++) {
            double mid = (low + high) / 2.0;
            double height = heightAt(mid, horizontalSpeed, distance);
            if (height < deltaY) low = mid;
            else high = mid;
        }
        return (low + high) / 2.0;
    }

    /** Height after covering {@code distance} blocks horizontally, using Minecraft projectile physics. */
    private static double heightAt(double verticalSpeed, double horizontalSpeed, double distance) {
        double travelled = 0;
        double y = 0;
        double vx = horizontalSpeed;
        double vy = verticalSpeed;

        for (int tick = 0; tick < 240; tick++) {
            vx *= DRAG;
            vy *= DRAG;
            travelled += vx;
            y += vy;
            vy -= GRAVITY;
            if (travelled >= distance) return y;
        }
        return y;
    }

    private static boolean descending(double verticalSpeed, double flightTicks) {
        double vy = verticalSpeed * Math.pow(DRAG, flightTicks) - GRAVITY * flightTicks;
        return vy < -0.02;
    }
}
