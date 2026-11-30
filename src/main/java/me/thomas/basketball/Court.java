package me.thomas.basketball;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** A cuboid region, a court type and the two team spawns. Built hoops live inside it. */
public final class Court {

    private final String name;
    private final CourtType type;
    private final String worldName;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;
    private volatile Location redSpawn;
    private volatile Location blueSpawn;

    Court(String name, CourtType type, String worldName,
          int x1, int y1, int z1, int x2, int y2, int z2,
          Location redSpawn, Location blueSpawn) {
        this.name = name;
        this.type = type == null ? CourtType.FULLCOURT : type;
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

    private Location defaultSpawn(int x, int z) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, x + 0.5, minY + 1.0, z + 0.5);
    }

    public String name() {
        return name;
    }

    public CourtType type() {
        return type;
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
        Location spawn = team == Team.RED ? redSpawn : blueSpawn;
        return spawn == null ? null : spawn.clone();
    }

    void setSpawn(Team team, Location location) {
        if (team == Team.RED) redSpawn = location;
        else blueSpawn = location;
    }

    public Location centre() {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world,
                (minX + maxX) / 2.0 + 0.5,
                minY + 1.0,
                (minZ + maxZ) / 2.0 + 0.5);
    }

    public boolean contains(Location location) {
        World world = location.getWorld();
        if (world == null || !world.getName().equals(worldName)) return false;
        return location.getX() >= minX && location.getX() <= maxX + 1.0
                && location.getY() >= minY && location.getY() <= maxY + 1.0
                && location.getZ() >= minZ && location.getZ() <= maxZ + 1.0;
    }

    public String describe() {
        return name + " [" + type.displayName() + "] (" + worldName + " "
                + minX + "," + minY + "," + minZ + " -> " + maxX + "," + maxY + "," + maxZ + ")";
    }
}
