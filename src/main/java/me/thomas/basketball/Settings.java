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
        long throwCooldownTicks,
        long ballDespawnSeconds,
        double hoopRadius,
        double hoopHeight,
        double rimOffset,
        int points,
        int threePointPoints,
        double threePointDistance,
        int defaultDurationSeconds,
        String scoreboardTitle,
        long shotMeterMillis,
        double greenStart,
        double greenEnd,
        double shotArc,
        boolean shotTrail,
        int ballCustomModelData,
        String ballItemModel,
        int shotClockSeconds,
        double contestRadius,
        double stealChance,
        boolean handlerSlowness,
        boolean sealCourt,
        String resourcePackUrl,
        boolean resourcePackForce
) {

    static Settings read(FileConfiguration config) {
        long meter = Math.max(600L, Math.min(3000L,
                config.getLong("shooting.meter-ms", 1150L)));
        double greenStart = clamp(config.getDouble("shooting.green-start", 0.70), 0.30, 0.94);
        double greenEnd = clamp(config.getDouble("shooting.green-end", 0.86), greenStart + 0.03, 0.98);

        return new Settings(
                material(config.getString("ball.material", "MAGMA_CREAM")),
                Math.max(0L, config.getLong("ball.cooldown-ticks", 8L)),
                Math.max(0L, config.getLong("ball.despawn-seconds", 120L)),
                clamp(config.getDouble("hoop.radius", 0.9), 0.3, 3.0),
                clamp(config.getDouble("hoop.height", 1.5), 0.3, 5.0),
                clamp(config.getDouble("hoop.rim-offset", 0.5), 0.0, 3.0),
                Math.max(1, config.getInt("hoop.points", 2)),
                Math.max(1, config.getInt("hoop.three-point-points", 3)),
                Math.max(0.0, config.getDouble("hoop.three-point-distance", 6.5)),
                Math.max(30, config.getInt("match.default-duration-seconds", 300)),
                config.getString("match.scoreboard-title", "Basketball"),
                meter,
                greenStart,
                greenEnd,
                clamp(config.getDouble("shooting.arc", 1.0), 0.6, 1.8),
                config.getBoolean("shooting.trail", true),
                Math.max(0, config.getInt("ball.custom-model-data", 0)),
                config.getString("ball.item-model", ""),
                Math.max(5, Math.min(60, config.getInt("match.shot-clock-seconds", 24))),
                clamp(config.getDouble("defense.contest-radius", 3.5), 1.0, 8.0),
                clamp(config.getDouble("defense.steal-chance", 0.35), 0.0, 1.0),
                config.getBoolean("possession.handler-slowness", true),
                config.getBoolean("match.seal-court", true),
                config.getString("resource-pack.url", ""),
                config.getBoolean("resource-pack.force", true)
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
