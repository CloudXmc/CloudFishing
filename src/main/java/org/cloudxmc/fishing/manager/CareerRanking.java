package org.cloudxmc.fishing.manager;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** 只由生涯 IO 队列访问。按流遍历存档，每榜仅保留前十，缓存三十秒。 */
public final class CareerRanking {
    public record Entry(UUID id,String name,int species,long total,double kg) {}
    private final Path players;
    private final Path userCache;
    private final PlayerCatchStore store;
    private List<List<Entry>> cached;
    private long timestamp;
    private static final List<Comparator<Entry>> ORDER = List.of(
            Comparator.comparingInt(Entry::species), Comparator.comparingLong(Entry::total),
            Comparator.comparingDouble(Entry::kg));

    CareerRanking(Path history) {
        players = history.resolve("players");
        userCache = history.toAbsolutePath().getParent().getParent().getParent().resolve("usercache.json");
        store = new PlayerCatchStore(players);
    }

    List<List<Entry>> top() throws IOException {
        if (cached != null && System.nanoTime()-timestamp < 30000000000L) return cached;
        List<List<Entry>> boards = List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        try (var files = Files.newDirectoryStream(players,"*.dat")) {
            for (Path file : files) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("closed");
                String filename = file.getFileName().toString();
                UUID id;
                try { id = UUID.fromString(filename.substring(0,filename.length()-4)); }
                catch (IllegalArgumentException ignored) { continue; }
                var saved = store.read(id);
                int species = 0;
                double kg = 0;
                for (String key : saved.stringPropertyNames()) {
                    if (!key.startsWith("fish.")) continue;
                    species++;
                    kg = Math.max(kg,Double.parseDouble(saved.getProperty(key).split(",")[2]));
                }
                var entry = new Entry(id,saved.getProperty("player-name",id.toString().substring(0,8)),
                        species,Long.parseLong(saved.getProperty("catches","0")),kg);
                for (int i=0;i<boards.size();i++) {
                    if ((i==0 && species==0) || (i==1 && entry.total()==0) || (i==2 && kg<=0)) continue;
                    var board = boards.get(i);
                    board.add(entry);
                    board.sort(ORDER.get(i).reversed().thenComparing(Entry::id));
                    if (board.size()>10) board.removeLast();
                }
            }
        }
        // 旧版档案没有姓名，仅用服务器本地名称缓存补全榜上玩家。
        var missing = new HashSet<UUID>();
        for (var board:boards) for (var e:board)
            if (e.name().equals(e.id().toString().substring(0,8))) missing.add(e.id());
        if (!missing.isEmpty() && Files.isRegularFile(userCache)) {
            Map<UUID,String> names = new HashMap<>();
            try {
                var cache = new org.bukkit.configuration.file.YamlConfiguration();
                if (Files.size(userCache) <= 2000000) cache.loadFromString("players: "+Files.readString(userCache));
                for (var row:cache.getMapList("players")) {
                    var uuid=UUID.fromString(String.valueOf(row.get("uuid")));
                    if (missing.contains(uuid)) names.put(uuid,String.valueOf(row.get("name")));
                }
            } catch (RuntimeException | IOException | org.bukkit.configuration.InvalidConfigurationException ignored) { /* 缓存不可用时沿用短编号。 */ }
            for (var board:boards) board.replaceAll(e -> new Entry(e.id(),names.getOrDefault(e.id(),e.name()),e.species(),e.total(),e.kg()));
        }
        cached = boards.stream().map(List::copyOf).toList();
        timestamp = System.nanoTime();
        return cached;
    }
}
