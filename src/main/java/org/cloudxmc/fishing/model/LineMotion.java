package org.cloudxmc.fishing.model;

import java.util.SplittableRandom;

/** 仅在玩家实体上下文推进。鱼与绿区使用同一根 76 像素刻度，显示与判定不再二次取整。 */
public final class LineMotion {
    public static final int LENGTH = 76;
    private final SplittableRandom random;
    private final boolean tracking;
    private final double rank;
    private final SwimPattern pattern;
    private final int reach;
    private final double baseSpeed;
    private final int radius;
    // 只保留相邻三轮的不可变参数，用于换轮前后的绿区过渡。
    private record Round(SwimPattern.Leg out, SwimPattern.Leg back, double aim, int direction) {
        int period() { return out.duration() + back.duration(); }

        double target(int tick, double amplitude) {
            return aim + direction * amplitude * Math.sin(2 * Math.PI * tick / period());
        }
    }

    private static final int BLEND = 8;
    private Round previous, current, next;
    private int elapsed, fish, center;
    private double position = 38, velocity;
    private boolean used, surge;

    public LineMotion(String type, double difficulty, SplittableRandom random) {
        this(type, difficulty, random, SwimPattern.COMMON);
    }

    LineMotion(String type, double difficulty, SplittableRandom random, SwimPattern pattern) {
        this.pattern = pattern;
        this.random = random;
        // 限制极端自定义系数对速度和窗口的影响，给高价值鱼保留反应时间。
        rank = Math.clamp((difficulty - 1) * 2, -.5, 1.25);
        tracking = type.equals("pole") || type.equals("surf");
        int basePeriod = switch (type) {
            case "pole" -> 96;
            case "surf" -> 88;
            case "fly" -> 54;
            case "lure" -> 46;
            default -> 57;
        };
        int width = switch (type) {
            case "pole" -> 16;
            case "surf" -> 15;
            case "lure" -> 14;
            case "fly" -> 12;
            default -> 11;
        };
        reach = tracking ? 26 : 34;
        baseSpeed = 4.0 * reach / (basePeriod - 5 * rank);
        radius = width - (int) Math.round(3 * rank) - (tracking ? pattern.shrink : 0);
        current = roll();
        next = roll();
        sample();
    }

    private Round roll() {
        return new Round(pattern.plan(random, 2 * reach, baseSpeed),
                pattern.plan(random, 2 * reach, baseSpeed), random.nextDouble(27, 49),
                random.nextBoolean() ? 1 : -1);
    }

    private void begin() {
        used = false;
        elapsed = 0;
        previous = current;
        current = next;
        next = roll();
    }

    private double automaticCenter() {
        int remaining = current.period() - elapsed;
        if (remaining < BLEND) return blend(current, next, -remaining);
        if (previous != null && elapsed < BLEND) return blend(previous, current, elapsed);
        return current.target(elapsed, 4 + 2 * rank);
    }

    // 两侧均以换轮时刻为零点。平滑权重在衔接处的导数为零，保留原本的漂移速度。
    private double blend(Round from, Round to, int offset) {
        double t = (offset + BLEND) / (2.0 * BLEND);
        double weight = t * t * (3 - 2 * t);
        double amplitude = 4 + 2 * rank;
        double start = from.target(offset, amplitude);
        return start + (to.target(offset, amplitude) - start) * weight;
    }

    private void sample() {
        boolean returning = elapsed >= current.out.duration();
        var leg = returning ? current.back : current.out;
        int tick = returning ? elapsed - current.out.duration() : elapsed;
        int distance = (int) Math.round(leg.distance(tick));
        if (tick > 0) distance = Math.clamp(distance, 1, 2 * reach - 1);
        fish = LENGTH / 2 + (returning ? reach - distance : distance - reach);
        surge = leg.turning(tick) || (tracking && returning && tick < leg.duration() * .64);
        center = (int) Math.round(tracking ? position : automaticCenter());
    }

    public void advance(boolean sneak) {
        if (++elapsed >= current.period()) begin();
        if (tracking) {
            // 潜行向右、松开向左，留少量惯性。极限位置不能一直覆盖鱼。
            velocity = velocity * .64 + (sneak ? 1.09 : -1.09);
            position += velocity;
            if (position < 0 || position > LENGTH) {
                position = Math.clamp(position, 0, LENGTH);
                velocity *= -.18;
            }
        }
        sample();
    }

    public boolean inside() { return Math.abs(fish - center) <= radius; }
    public int fish() { return fish; }
    public int center() { return center; }
    public int radius() { return radius; }
    public boolean tracking() { return tracking; }
    public boolean used() { return used; }
    public boolean surge() { return surge; }
    public void lock() { used = true; }
}
