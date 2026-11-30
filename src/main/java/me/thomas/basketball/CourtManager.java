package me.thomas.basketball;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CourtManager {

    private final Basketball plugin;
    private final Map<String, Court> courts = new ConcurrentHashMap<>();
    private volatile String activeName;

    CourtManager(Basketball plugin) {
        this.plugin = plugin;
    }

    /** Must run on the global region thread. */
    void load() {
        courts.clear();
        activeName = plugin.getConfig().getString("active-court", null);

        ConfigurationSection root = plugin.getConfig().getConfigurationSection("courts");
        if (root == null) return;

        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            if (section == null) continue;
            String worldName = section.getString("world");
            if (worldName == null) continue;

            String name = key.toLowerCase(Locale.ROOT);
            CourtType type = CourtType.byIdOrDefault(section.getString("type"), CourtType.FULLCOURT);
            courts.put(name, new Court(name, type, worldName,
                    section.getInt("min.x"), section.getInt("min.y"), section.getInt("min.z"),
                    section.getInt("max.x"), section.getInt("max.y"), section.getInt("max.z"),
                    readSpawn(section.getConfigurationSection("spawns.red")),
                    readSpawn(section.getConfigurationSection("spawns.blue"))));
        }

        if (activeName != null && !courts.containsKey(activeName)) activeName = null;
    }

    private Location readSpawn(ConfigurationSection section) {
        if (section == null) return null;
        World world = Bukkit.getWorld(section.getString("world", ""));
        if (world == null) return null;
        return new Location(world,
                section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
                (float) section.getDouble("yaw"), (float) section.getDouble("pitch"));
    }

    void save() {
        FileConfiguration config = plugin.getConfig();
        config.set("courts", null);
        config.set("active-court", activeName);

        for (Court court : courts.values()) {
            String base = "courts." + court.name();
            config.set(base + ".type", court.type().id());
            config.set(base + ".world", court.worldName());
            config.set(base + ".min.x", court.minX());
            config.set(base + ".min.y", court.minY());
            config.set(base + ".min.z", court.minZ());
            config.set(base + ".max.x", court.maxX());
            config.set(base + ".max.y", court.maxY());
            config.set(base + ".max.z", court.maxZ());
            writeSpawn(config, base + ".spawns.red", court.spawn(Team.RED));
            writeSpawn(config, base + ".spawns.blue", court.spawn(Team.BLUE));
        }
        plugin.saveConfig();
    }

    private void writeSpawn(FileConfiguration config, String path, Location location) {
        if (location == null || location.getWorld() == null) return;
        config.set(path + ".world", location.getWorld().getName());
        config.set(path + ".x", location.getX());
        config.set(path + ".y", location.getY());
        config.set(path + ".z", location.getZ());
        config.set(path + ".yaw", (double) location.getYaw());
        config.set(path + ".pitch", (double) location.getPitch());
    }

    void put(Court court) {
        courts.put(court.name(), court);
        activeName = court.name();
        save();
    }

    boolean remove(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (courts.remove(key) == null) return false;
        if (key.equals(activeName)) activeName = null;
        save();
        return true;
    }

    Court byName(String name) {
        return name == null ? null : courts.get(name.toLowerCase(Locale.ROOT));
    }

    Court active() {
        String name = activeName;
        return name == null ? null : courts.get(name);
    }

    /** The active court when it matches, otherwise the first court of the requested type. */
    Court forType(CourtType type) {
        Court active = active();
        if (active != null && active.type() == type) return active;
        for (Court court : courts.values()) {
            if (court.type() == type) return court;
        }
        return null;
    }

    boolean select(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (!courts.containsKey(key)) return false;
        activeName = key;
        save();
        return true;
    }

    String activeName() {
        return activeName;
    }

    Collection<Court> all() {
        List<Court> snapshot = new java.util.ArrayList<>(courts.values());
        snapshot.sort((a, b) -> a.name().compareTo(b.name()));
        return snapshot;
    }
}
