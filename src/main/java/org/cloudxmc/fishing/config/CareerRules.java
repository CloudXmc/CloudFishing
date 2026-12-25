package org.cloudxmc.fishing.config;

import org.bukkit.configuration.file.YamlConfiguration;
import java.util.*;

/** 以鱼种门槛或首钓品级作为稳定领取编号，修改金额不重置记录。 */
public record CareerRules(List<Reward> rewards, Map<String,String> tiers) {
    public record Reward(String key, int target, String tier, long coins) {
        public boolean species() { return target > 0; }
    }

    public static CareerRules load(YamlConfiguration config, Map<String,List<FishingSettings.Fish>> pools) {
        var species = new TreeMap<Integer,Reward>();
        for (var row : config.getMapList("career.species")) {
            int target = Integer.parseInt(String.valueOf(row.get("count")));
            long coins = Long.parseLong(String.valueOf(row.get("coins")));
            if (target < 1 || target > 1000000 || coins < 1 || coins > 1000000000L
                    || species.put(target,new Reward("species-"+target,target,"",coins)) != null)
                throw new IllegalArgumentException("career.species");
        }
        if (species.isEmpty() || species.size() > 21) throw new IllegalArgumentException("career.species");
        var rewards = new ArrayList<>(species.values());
        for (String tier : FishingSettings.RARITIES) {
            if (tier.equals("common")) continue;
            long coins = Long.parseLong(config.getString("career.first."+tier,"0"));
            if (coins < 0 || coins > 1000000000L) throw new IllegalArgumentException("career.first."+tier);
            if (coins > 0) rewards.add(new Reward("first-"+tier,0,tier,coins));
        }
        var tiers = new HashMap<String,String>();
        pools.values().forEach(pool -> pool.forEach(f -> tiers.putIfAbsent(f.id(),f.rarity())));
        FishingSettings.HIDDEN.forEach(f -> tiers.put(f.id(), f.rarity()));
        return new CareerRules(List.copyOf(rewards), Map.copyOf(tiers));
    }
}
