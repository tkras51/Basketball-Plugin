package me.thomas.basketball;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Lifetime points per player, in stats.yml. */
public final class StatsStore {

    private final Basketball plugin;
    private final File file;
    private final Map<UUID, Integer> points = new ConcurrentHashMap<>();
    private final Map<UUID, String> names = new ConcurrentHashMap<>();

    StatsStore(Basketball plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
    }

    void load() {
        points.clear();
        names.clear();
        if (!file.exists()) return;

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) return;

        for (String key : players.getKeys(false)) {
            UUID id;
            try {
                id = UUID.fromString(key);
            } catch (IllegalArgumentException notAUuid) {
                continue;
            }
            ConfigurationSection entry = players.getConfigurationSection(key);
            if (entry == null) continue;
            points.put(id, entry.getInt("points", 0));
            names.put(id, entry.getString("name", key));
        }
    }

    void add(UUID id, String name, int amount) {
        points.merge(id, amount, Integer::sum);
        names.put(id, name);
    }

    int points(UUID id) {
        return points.getOrDefault(id, 0);
    }

    String name(UUID id) {
        return names.getOrDefault(id, id.toString());
    }

    /** Leaderboard, highest first. */
    List<Map.Entry<String, Integer>> top(int limit) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : points.entrySet()) {
            entries.add(Map.entry(names.getOrDefault(entry.getKey(), entry.getKey().toString()),
                    entry.getValue()));
        }
        entries.sort(Comparator.comparingInt((Map.Entry<String, Integer> e) -> e.getValue()).reversed());
        return List.copyOf(entries.subList(0, Math.min(limit, entries.size())));
    }

    /** Safe to call from any thread: it writes from a copy. */
    void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Integer> entry : points.entrySet()) {
            String path = "players." + entry.getKey();
            yaml.set(path + ".name", names.getOrDefault(entry.getKey(), "unknown"));
            yaml.set(path + ".points", entry.getValue());
        }

        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
                plugin.getLogger().warning("Could not create the plugin data folder.");
                return;
            }
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save stats.yml: " + e.getMessage());
        }
    }
}
