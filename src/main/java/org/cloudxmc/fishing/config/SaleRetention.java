package org.cloudxmc.fishing.config;

import org.bukkit.configuration.file.YamlConfiguration;

/** 清理只减少已支付明细，不改变任何鱼获的可兑付状态。 */
public record SaleRetention(boolean enabled, int intervalMinutes, int keepDays, int batchSize) {
    public static SaleRetention defaults() { return new SaleRetention(true,30,7,2000); }
    public static SaleRetention parse(YamlConfiguration config) {
        String base = "valuation.cleanup.";
        if (config.contains(base+"enabled") && !config.isBoolean(base+"enabled"))
            throw new IllegalArgumentException(base+"enabled");
        var defaults = defaults();
        return new SaleRetention(config.getBoolean(base+"enabled",defaults.enabled()),
                number(config,base+"interval-minutes",defaults.intervalMinutes(),1,1440),
                number(config,base+"keep-days",defaults.keepDays(),1,365),
                number(config,base+"batch-size",defaults.batchSize(),10,10000));
    }

    private static int number(YamlConfiguration config, String key, int fallback, int min, int max) {
        if (!config.contains(key)) return fallback;
        int value = config.getInt(key);
        if (!config.isInt(key) || value < min || value > max) throw new IllegalArgumentException(key);
        return value;
    }
}
