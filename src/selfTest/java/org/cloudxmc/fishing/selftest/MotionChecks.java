package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.model.LineMotion;

import java.util.List;
import org.cloudxmc.fishing.model.GameState;
import org.cloudxmc.fishing.config.FishingSettings;

/** 按每 tick 采样，覆盖奇偶长度周期、两个折返点以及跨轮绿区。 */
final class MotionChecks {
    private MotionChecks() {}

    static void run() {
        int cycles = 0;
        for (String rod : List.of("iso", "lure", "fly", "pole", "surf")) {
            double previousSpeed = 0;
            for (String rarity : FishingSettings.RARITIES) {
                long distance = 0;
                for (int seed = 0; seed < 100; seed++) {
                    // 相同系数下也必须按鱼品级区分，不能依赖配置阈值。
                    var line = new GameState(rod, 1.36, seed, rarity).line();
                    for (int tick = 0; tick < 800; tick++) {
                        int before = line.fish();
                        line.advance(false);
                        distance += Math.abs(line.fish() - before);
                    }
                    for (double level : new double[]{.5, 1.56, 3}) {
                        cycles += trace(new GameState(rod, level, seed, rarity).line(), rarity);
                    }
                }
                double speed = distance / 80000.0;
                if (speed <= previousSpeed) throw new AssertionError("speed " + rod + " " + rarity);
                previousSpeed = speed;
                System.out.printf("swim %s %s %.3f px/t%n", rod, rarity, speed);
            }
        }
        System.out.println("CLOUDFISHING_MOTION PASS cycles=" + cycles);
    }

    private static int trace(LineMotion line, String rarity) {
        int start = line.fish();
        int end = LineMotion.LENGTH - start;
        int turns = 0, direction = 1, reversals = 0;
        boolean reachedEnd = false;
        line.lock();
        for (int tick = 0; tick < 900; tick++) {
            int fish = line.fish();
            int center = line.center();
            line.advance(fish > center);
            if (line.fish() < start || line.fish() > end || line.center() < 0 || line.center() > LineMotion.LENGTH) {
                throw new AssertionError("out of line");
            }
            if (!line.tracking() && Math.abs(line.center() - center) > 3) {
                throw new AssertionError("target jumped");
            }
            if (line.inside() != (Math.abs(line.fish() - line.center()) <= line.radius())) {
                throw new AssertionError("visible range and hit differ");
            }
            if ((fish == start || fish == end) && line.fish() == fish) {
                throw new AssertionError("stationary turnaround");
            }
            int change = line.fish() - fish;
            if (Math.abs(change) > (line.tracking() ? 5 : 9)) throw new AssertionError("jump");
            if (change != 0 && Integer.signum(change) != direction) {
                direction = -direction;
                if (fish != start && fish != end) reversals++;
            }
            if (line.fish() == end || line.fish() == start) {
                if ((rarity.equals("common") && reversals != 0)
                        || (rarity.equals("legendary") && reversals != 2)) {
                    throw new AssertionError("unexpected turns " + rarity);
                }
                reversals = 0;
            }
            if (line.fish() == end) reachedEnd = true;
            if (!line.used()) {
                if (!reachedEnd || line.fish() != start) throw new AssertionError("early reset");
                turns++;
                line.lock();
                reachedEnd = false;
            } else if (line.fish() == start) {
                throw new AssertionError("round still locked");
            }
        }
        return turns;
    }
}
