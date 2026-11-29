package me.thomas.basketball;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Immutable snapshot of config.yml.
 *
 * <p>Region threads must not read {@code getConfig()} concurrently while another thread reloads it,
 * so everything they need lives in this record, replaced wholesale on reload.
 */
public record Settings(
        Material ballMaterial,
        double throwPower,
        long throwCooldownTicks,
        long ballDespawnSeconds,
        double hoopRadius,
        double hoopHeight,
        double rimOffset,
        int points,
        int threePointPoints,
        double threePointDistance,
        int defaultDurationSeconds,
        String scoreboardTitle
) {

    static Settings read(FileConfiguration config) {
        return new Settings(
                material(config.getString("ball.material", "MAGMA_CREAM")),
                clamp(config.getDouble("ball.throw-power", 1.6), 0.2, 4.0),
                Math.max(0L, config.getLong("ball.cooldown-ticks", 8L)),
                Math.max(0L, config.getLong("ball.despawn-seconds", 120L)),
                clamp(config.getDouble("hoop.radius", 0.8), 0.3, 3.0),
                clamp(config.getDouble("hoop.height", 1.5), 0.3, 5.0),
                clamp(config.getDouble("hoop.rim-offset", 0.5), 0.0, 3.0),
                Math.max(1, config.getInt("hoop.points", 2)),
                Math.max(1, config.getInt("hoop.three-point-points", 3)),
                Math.max(0.0, config.getDouble("hoop.three-point-distance", 6.5)),
                Math.max(30, config.getInt("match.default-duration-seconds", 300)),
                config.getString("match.scoreboard-title", "Basketball")
        );
    }

    private static Material material(String name) {
        if (name != null) {
            try {
                Material material = Material.matchMaterial(name);
                if (material != null && !material.isAir()) return material;
            } catch (IllegalArgumentException ignored) {
                // Fall through to the default below.
            }
        }
        return Material.MAGMA_CREAM;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
