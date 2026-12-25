package org.cloudxmc.fishing.model;

import java.time.LocalDate;
import java.util.Objects;

/** 每个玩家、每个鱼种独立统计。最长和最重可以来自不同的鱼。 */
public record FishRecord(LocalDate first, long count, double maxKg, double maxCm) {
    public FishRecord {
        Objects.requireNonNull(first);
        if (count <= 0 || !Double.isFinite(maxKg) || !Double.isFinite(maxCm)
                || maxKg <= 0 || maxCm <= 0) throw new IllegalArgumentException("fish record");
    }

    public FishRecord add(double kg, double cm) {
        return new FishRecord(first, Math.incrementExact(count), Math.max(maxKg, kg), Math.max(maxCm, cm));
    }
}
