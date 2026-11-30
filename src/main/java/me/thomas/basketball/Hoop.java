package me.thomas.basketball;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * A hoop is a rim centre in the world plus a radius and a height.
 *
 * <p>Built courts place the rim exactly three blocks above the floor surface. Manually created
 * hoops aim at a block and float the rim above it, which keeps the scoring plane in open air.
 */
public final class Hoop {

    private final String name;
    private final World world;
    private final double x;
    private final double y;
    private final double z;
    private final double radius;
    private final double height;

    Hoop(String name, World world, double x, double y, double z, double radius, double height) {
        this.name = name;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = radius;
        this.height = height;
    }

    static Hoop at(String name, Block block, double rimOffset, double radius, double height) {
        return new Hoop(name, block.getWorld(),
                block.getX() + 0.5,
                block.getY() + 1.0 + rimOffset,
                block.getZ() + 0.5,
                radius, height);
    }

    static Hoop of(String name, World world, double x, double y, double z,
                   double radius, double height) {
        return new Hoop(name, world, x, y, z, radius, height);
    }

    public String name() {
        return name;
    }

    public World world() {
        return world;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    public double radius() {
        return radius;
    }

    public double height() {
        return height;
    }

    public Location centre() {
        return new Location(world, x, y, z);
    }

    /** True when the location is inside the ring when seen from above. */
    boolean overRim(Location location) {
        double dx = location.getX() - x;
        double dz = location.getZ() - z;
        return dx * dx + dz * dz <= radius * radius;
    }

    /** True when the ball fell through the rim plane between the two ticks. */
    boolean crossedRim(double previousY, double currentY) {
        return previousY > y && currentY <= y;
    }

    /** True when the location is inside the vertical column above the rim. */
    boolean withinColumn(Location location) {
        return overRim(location) && location.getY() >= y && location.getY() <= y + height;
    }

    boolean isIn(World other) {
        return world.equals(other);
    }
}
