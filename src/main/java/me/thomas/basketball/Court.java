package me.thomas.basketball;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** A cuboid region plus the two team spawns. Hoops inside it belong to the court. */
public final class Court {

    private final String name;
    private final String worldName;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;
    private volatile Location redSpawn;
    private volatile Location blueSpawn;

    Court(String name, String worldName,
          int x1, int y1, int z1, int x2, int y2, int z2,
          Location redSpawn, Location blueSpawn) {
        this.name = name;
        this.worldName = worldName;
        this.minX = Math.min(x1, x2);
        this.minY = Math.min(y1, y2);
        this.minZ = Math.min(z1, z2);
        this.maxX = Math.max(x1, x2);
        this.maxY = Math.max(y1, y2);
        this.maxZ = Math.max(z1, z2);
        this.redSpawn = redSpawn != null ? redSpawn : defaultSpawn(minX, minZ);
        this.blueSpawn = blueSpawn != null ? blueSpawn : defaultSpawn(maxX, maxZ);
    }

    static Court from(String name, Location first, Location second) {
        return new Court(name, first.getWorld().getName(),
                first.getBlockX(), first.getBlockY(), first.getBlockZ(),
                second.getBlockX(), second.getBlockY(), second.getBlockZ(),
                null, null);
    }

    private Location defaultSpawn(int x, int z) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, x + 0.5, minY + 1.0, z + 0.5);
    }

    public String name() {
        return name;
    }

    public String worldName() {
        return worldName;
    }

    public int minX() {
        return minX;
    }

    public int minY() {
        return minY;
    }

    public int minZ() {
        return minZ;
    }

    public int maxX() {
        return maxX;
    }

    public int maxY() {
        return maxY;
    }

    public int maxZ() {
        return maxZ;
    }

    public Location spawn(Team team) {
        return team == Team.RED ? redSpawn : blueSpawn;
    }

    void setSpawn(Team team, Location location) {
        if (team == Team.RED) redSpawn = location;
        else blueSpawn = location;
    }

    boolean contains(Location location) {
        World world = location.getWorld();
        if (world == null || !world.getName().equals(worldName)) return false;
        return location.getX() >= minX && location.getX() <= maxX + 1.0
                && location.getY() >= minY && location.getY() <= maxY + 1.0
                && location.getZ() >= minZ && location.getZ() <= maxZ + 1.0;
    }

    String describe() {
        return name + " (" + worldName + " " + minX + "," + minY + "," + minZ
                + " -> " + maxX + "," + maxY + "," + maxZ + ")";
    }
}
