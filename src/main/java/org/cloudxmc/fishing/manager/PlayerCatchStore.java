package org.cloudxmc.fishing.manager;

import org.cloudxmc.fishing.model.CatchProgress;
import org.cloudxmc.fishing.model.FishRecord;
import java.io.IOException;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

/** 仅在同一条纪录 IO 队列内执行。总计、里程碑和图鉴用同一个文件提交。 */
final class PlayerCatchStore {
    private static final String PREFIX = "fish.";
    private final Path directory;

    PlayerCatchStore(Path directory) { this.directory = directory; }

    Properties read(UUID player) throws IOException {
        var saved = new Properties();
        try (var reader = Files.newBufferedReader(directory.resolve(player + ".dat"), StandardCharsets.UTF_8)) {
            saved.load(reader);
        } catch (NoSuchFileException ignored) {
            // 新玩家没有历史记录。
        }
        return saved;
    }

    private static FishRecord decode(String value) {
        var fields = value.split(",", -1);
        if (fields.length != 4) throw new IllegalArgumentException("fish record");
        return new FishRecord(LocalDate.parse(fields[0]), Long.parseLong(fields[1]),
                Double.parseDouble(fields[2]), Double.parseDouble(fields[3]));
    }

    Map<String, FishRecord> album(UUID player) throws IOException {
        var saved = read(player);
        Map<String, FishRecord> result = new HashMap<>();
        for (String key : saved.stringPropertyNames()) {
            if (key.startsWith(PREFIX)) result.put(key.substring(PREFIX.length()), decode(saved.getProperty(key)));
        }
        return Map.copyOf(result);
    }

    CatchProgress.Advance record(UUID player, String id, LocalDate date, double kg, double cm,
                                 List<Integer> thresholds) throws IOException {
        return record(player,id,date,kg,cm,thresholds,null,null);
    }

    CatchProgress.Advance record(UUID player,String id,LocalDate date,double kg,double cm,
                                 List<Integer> thresholds,String name,String tier) throws IOException {
        var saved = read(player);
        if (name != null) saved.setProperty("player-name",name);
        if (tier != null) saved.setProperty("caught-tier."+tier,"true");
        // 旧档只有总数或首次标记，保留里程碑，不从全服纪录猜测玩家首钓日期。
        String legacy = Boolean.parseBoolean(saved.getProperty("first-catch")) ? "1" : "0";
        var advance = new CatchProgress(Long.parseLong(saved.getProperty("catches", legacy)),
                Integer.parseInt(saved.getProperty("announced", "0"))).next(thresholds);
        String key = PREFIX + id;
        String old = saved.getProperty(key);
        FishRecord entry = old == null ? new FishRecord(date, 1, kg, cm) : decode(old).add(kg, cm);
        saved.setProperty(key, entry.first() + "," + entry.count() + "," + entry.maxKg() + "," + entry.maxCm());
        saved.setProperty("catches", Long.toString(advance.progress().count()));
        saved.setProperty("announced", Integer.toString(advance.progress().announced()));
        Path file = directory.resolve(player + ".dat"), temporary = directory.resolve(player + ".tmp");
        try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
            saved.store(writer, "CloudFishing | fish = 首次日期,次数,最大重量kg,最大长度cm");
        }
        try {
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
        return advance;
    }
}
