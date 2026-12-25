package org.cloudxmc.fishing.model;

import org.cloudxmc.fishing.config.FishingSettings;
import java.util.*;

/** 一次打开使用固定的鱼池和个人记录快照，同一鱼种分布在多处时只算一次。 */
public final class AtlasIndex {
    public static final int PAGE_SIZE = 28;
    public enum Filter { ALL, CAUGHT, MISSING }
    public record Species(int number, String id, String rarity, List<String> areas) {}
    public record Progress(int caught, int total) {}
    public final List<String> waters;
    private final Map<AtlasGroup,List<String>> groups;
    public List<String> waters(AtlasGroup group) { return groups.getOrDefault(group, List.of()); }
    public final List<Species> all;
    public final Map<String, FishRecord> records;
    private final Map<String, List<Species>> local;
    private final Map<String, Progress> progress;
    public final Progress total;

    public AtlasIndex(FishingSettings cfg, Map<String, FishRecord> records) {
        this.records = Map.copyOf(records);
        waters = List.copyOf(cfg.pools().keySet());
        var grouped = new EnumMap<AtlasGroup,List<String>>(AtlasGroup.class);
        for (var key : waters) {
            String override = cfg.text().get("atlas.waters." + key);
            var group = override == null ? AtlasGroup.of(key) : AtlasGroup.valueOf(override.toUpperCase(Locale.ROOT));
            grouped.computeIfAbsent(group, g -> new ArrayList<>()).add(key);
        }
        grouped.replaceAll((group, list) -> List.copyOf(list));
        groups = Map.copyOf(grouped);
        Map<String, List<String>> habitats = new LinkedHashMap<>();
        Map<String, String> rarity = new HashMap<>();
        cfg.pools().forEach((area, pool) -> pool.forEach(fish -> {
            habitats.computeIfAbsent(fish.id(), key -> new ArrayList<>()).add(area);
            rarity.putIfAbsent(fish.id(), fish.rarity());
        }));
        Map<String, Species> entries = new LinkedHashMap<>();
        habitats.forEach((id, areas) -> entries.put(id,
                new Species(entries.size() + 1, id, rarity.get(id), List.copyOf(areas))));
        for (var fish : FishingSettings.HIDDEN) {
            entries.put(fish.id(),new Species(entries.size()+1,fish.id(),fish.rarity(),List.of()));
        }
        all = List.copyOf(entries.values());
        total = count(all);
        Map<String, List<Species>> groups = new HashMap<>();
        Map<String, Progress> stats = new HashMap<>();
        cfg.pools().forEach((area, pool) -> {
            var list = pool.stream().map(f -> entries.get(f.id()))
                    .sorted(Comparator.comparingInt(f -> FishingSettings.RARITIES.indexOf(f.rarity()))).toList();
            groups.put(area, list);
            stats.put(area, count(list));
        });
        local = Map.copyOf(groups);
        progress = Map.copyOf(stats);
    }

    private Progress count(List<Species> species) {
        return new Progress((int)species.stream().filter(f -> records.containsKey(f.id())).count(), species.size());
    }

    public Progress progress(String area) { return area == null ? total : progress.get(area); }

    public List<Species> select(String area, String rarity, Filter filter) {
        var source = area == null ? all : local.get(area);
        if (rarity == null && filter == Filter.ALL) return source;
        return source.stream().filter(f -> rarity == null || rarity.equals(f.rarity()))
                .filter(f -> filter == Filter.ALL || (filter == Filter.CAUGHT) == records.containsKey(f.id())).toList();
    }
}
