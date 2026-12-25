package org.cloudxmc.fishing.model;

import java.util.SplittableRandom;

/** 品级决定游法，配置系数微调速度、张力与窗口。单程规划一次，逐刻采样无需分配对象。 */
enum SwimPattern {
    COMMON(1.00, .12, 0, 0, 0),
    ADVANCED(1.05, .16, .15, 7, 0),
    RARE(1.11, .21, .34, 9, 0),
    MYTHIC(1.18, .25, .55, 11, 0),
    LEGENDARY(1.25, .30, 1, 15, 1),
    HIDDEN(1.30, .33, 1, 17, 1);

    private final double pace, variation, turnChance;
    private final int retreat;
    final int shrink;

    SwimPattern(double pace, double variation, double turnChance, int retreat, int shrink) {
        this.pace = pace;
        this.variation = variation;
        this.turnChance = turnChance;
        this.retreat = retreat;
        this.shrink = shrink;
    }

    static SwimPattern of(String rarity) {
        return switch (rarity) {
            case "common" -> COMMON;
            case "advanced" -> ADVANCED;
            case "rare" -> RARE;
            case "mythic" -> MYTHIC;
            case "legendary" -> LEGENDARY;
            case "hidden" -> HIDDEN;
            default -> throw new IllegalArgumentException("rarity");
        };
    }

    Leg plan(SplittableRandom random, int span, double baseSpeed) {
        double speed = baseSpeed * pace * random.nextDouble(.89, 1.11);
        double swing = random.nextBoolean() ? variation : -variation;
        if (random.nextDouble() >= turnChance) {
            return new Leg(span, span, 0, ticks(span, speed), 0, 0, swing);
        }
        // 途中急转只改变轨迹，不触碰两端或重置本轮。折返后重新加速穿过剩余距离。
        int back = retreat + random.nextInt(-2, 3);
        int pivot = random.nextInt(Math.max(back + 5, span / 3), span * 4 / 5);
        int first = ticks(pivot, speed);
        int reverse = ticks(back, speed * 1.13);
        int last = ticks(span - pivot + back, speed * random.nextDouble(.91, 1.13));
        return new Leg(span, pivot, back, first, reverse, last, swing);
    }

    private static int ticks(int length, double speed) {
        return Math.max(2, (int) Math.round(length / speed));
    }

    record Leg(int span, int pivot, int back, int first, int reverse, int last, double swing) {
        int duration() { return first + reverse + last; }
        boolean turning(int tick) { return tick >= first && tick < first + reverse; }

        double distance(int tick) {
            if (tick <= first) return glide(tick, first, swing) * pivot;
            if (tick <= first + reverse) return pivot - (tick - first) * (double) back / reverse;
            return pivot - back + glide(tick - first - reverse, last, -swing) * (span - pivot + back);
        }

        // 速度在巡游和冲刺之间连续变化，整段位移严格等于目标距离。
        private static double glide(int tick, int duration, double swing) {
            double t = tick / (double) duration;
            return t + swing * Math.sin(2 * Math.PI * t) / (2 * Math.PI);
        }
    }
}
