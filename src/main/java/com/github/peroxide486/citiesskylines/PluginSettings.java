package com.github.peroxide486.citiesskylines;

import org.bukkit.configuration.file.FileConfiguration;

/**
 * 从 config.yml 读取并夹紧运行参数，避免错误配置把主线程或后台队列推到不可控的规模。
 */
public record PluginSettings(
        int maxCityChunks,
        double pathTeleportDistance,
        double pathSpeed,
        int pathMaxActive,
        int pathMaxExpansions,
        int pathThreads,
        int pathHorizontalPadding,
        int pathVerticalPadding,
        int pathMaxVolume,
        int workScheduleIntervalTicks,
        int workActionIntervalTicks,
        int workdayStart,
        int workdayEnd,
        double workReach,
        int defaultFarmRadius,
        int maxFarmRadius,
        int autosaveIntervalTicks,
        boolean requireMayorOnline
) {
    public static PluginSettings from(FileConfiguration config) {
        int maxFarmRadius = clamp(config.getInt("work.max-farm-radius", 8), 1, 16);
        return new PluginSettings(
                clamp(config.getInt("city.max-chunks", 64), 9, 4096),
                clamp(config.getDouble("path.teleport-distance", 48.0), 4.0, 256.0),
                clamp(config.getDouble("path.speed", 0.22), 0.02, 2.0),
                clamp(config.getInt("path.max-active", 32), 1, 1024),
                clamp(config.getInt("path.max-expansions", 12000), 256, 200000),
                clamp(config.getInt("path.threads", 1), 1, 8),
                clamp(config.getInt("path.horizontal-padding", 6), 1, 24),
                clamp(config.getInt("path.vertical-padding", 3), 1, 12),
                clamp(config.getInt("path.max-volume", 180000), 1000, 1000000),
                clamp(config.getInt("work.schedule-interval-ticks", 10), 1, 200),
                clamp(config.getInt("work.action-interval-ticks", 20), 1, 1200),
                clamp(config.getInt("work.day-start", 0), 0, 23999),
                clamp(config.getInt("work.day-end", 13000), 0, 23999),
                clamp(config.getDouble("work.reach", 2.5), 0.5, 16.0),
                clamp(config.getInt("work.default-farm-radius", 4), 1, maxFarmRadius),
                maxFarmRadius,
                clamp(config.getInt("persistence.autosave-ticks", 6000), 20, 72000),
                config.getBoolean("city.require-mayor-online", true)
        );
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
