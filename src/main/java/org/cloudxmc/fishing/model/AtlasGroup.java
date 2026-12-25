package org.cloudxmc.fishing.model;

import java.util.Locale;

/** 仅用于目录展示。保留鱼池的配置顺序及原有图鉴编号。 */
public enum AtlasGroup {
    RIVER, FOREST, PLAINS, SNOW, OCEAN;

    public String key() { return "group." + name().toLowerCase(Locale.ROOT); }

    public static AtlasGroup of(String area) {
        return switch (area.substring(area.indexOf(':') + 1)) {
            case "forest", "cherry_grove", "jungle", "flower_forest", "birch_forest", "dark_forest",
                 "old_growth_birch_forest", "bamboo_jungle", "sparse_jungle" -> FOREST;
            case "plains", "sunflower_plains", "meadow", "desert", "savanna", "savanna_plateau",
                 "mushroom_fields" -> PLAINS;
            case "taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga", "snowy_taiga",
                 "snowy_plains", "ice_spikes", "grove" -> SNOW;
            case "ocean", "warm_ocean", "lukewarm_ocean", "cold_ocean", "deep_ocean", "frozen_ocean",
                 "deep_cold_ocean", "deep_lukewarm_ocean", "beach", "snowy_beach", "stony_shore" -> OCEAN;
            // 河流、湿地、地下水和自定义水域始终保留浏览入口。
            default -> RIVER;
        };
    }
}
