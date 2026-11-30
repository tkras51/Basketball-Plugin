package me.thomas.basketball;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Hoops live in config.yml so they survive restarts and are easy to back up. */
public final class HoopManager {

    private final Basketball plugin;
    private final Map<String, Hoop> hoops = new ConcurrentHashMap<>();

    HoopManager(Basketball plugin) {
        this.plugin = plugin;
    }

    /** Must run on the global region thread. */
    void load() {
        hoops.clear();
        for (Map<?, ?> raw : plugin.getConfig().getMapList("hoops")) {
            Object rawName = raw.get("name");
            Object rawWorld = raw.get("world");
            if (rawName == null || rawWorld == null) continue;

            World world = Bukkit.getWorld(String.valueOf(rawWorld));
            String name = String.valueOf(rawName).toLowerCase(Locale.ROOT);
            if (world == null) {
                plugin.getLogger().warning("Hoop '" + name + "' is in world '" + rawWorld
                        + "', which is not loaded; skipping it.");
                continue;
            }

            Settings settings = plugin.settings();
            hoops.put(name, new Hoop(name, world,
                    number(raw.get("x")), number(raw.get("y")), number(raw.get("z")),
                    settings.hoopRadius(), settings.hoopHeight()));
        }
    }

    void save() {
        List<Map<String, Object>> serialised = new ArrayList<>();
        for (Hoop hoop : hoops.values()) {
            Map<String, Object> raw = new LinkedHashMap<>();
            raw.put("name", hoop.name());
            raw.put("world", hoop.world().getName());
            raw.put("x", hoop.x());
            raw.put("y", hoop.y());
            raw.put("z", hoop.z());
            serialised.add(raw);
        }
        plugin.getConfig().set("hoops", serialised);
        plugin.saveConfig();
    }

    boolean create(String name, Block block) {
        String key = name.toLowerCase(Locale.ROOT);
        if (hoops.containsKey(key)) return false;
        Settings settings = plugin.settings();
        hoops.put(key, Hoop.at(key, block, settings.rimOffset(), settings.hoopRadius(), settings.hoopHeight()));
        save();
        return true;
    }

    /** Adds a hoop at exact world coordinates, used by the court builder. */
    boolean create(String name, World world, double x, double y, double z) {
        String key = name.toLowerCase(Locale.ROOT);
        if (hoops.containsKey(key)) return false;
        Settings settings = plugin.settings();
        hoops.put(key, Hoop.of(key, world, x, y, z, settings.hoopRadius(), settings.hoopHeight()));
        save();
        return true;
    }

    void putAll(Collection<Hoop> added) {
        for (Hoop hoop : added) hoops.put(hoop.name(), hoop);
        save();
    }

    int removeByPrefix(String prefix) {
        int removed = 0;
        for (String name : new ArrayList<>(hoops.keySet())) {
            if (name.startsWith(prefix) && hoops.remove(name) != null) removed++;
        }
        if (removed > 0) save();
        return removed;
    }

    boolean remove(String name) {
        if (hoops.remove(name.toLowerCase(Locale.ROOT)) == null) return false;
        save();
        return true;
    }

    Hoop byName(String name) {
        return hoops.get(name.toLowerCase(Locale.ROOT));
    }

    Collection<Hoop> all() {
        return List.copyOf(hoops.values());
    }

    Collection<Hoop> inWorld(World world) {
        List<Hoop> matching = new ArrayList<>();
        for (Hoop hoop : hoops.values()) {
            if (hoop.isIn(world)) matching.add(hoop);
        }
        return matching;
    }

    private static double number(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0.0;
    }
}
