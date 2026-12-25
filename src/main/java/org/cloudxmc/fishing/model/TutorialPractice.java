package org.cloudxmc.fishing.model;

/** 第四课的独立练习。与资源包使用同一 80 刻周期和 76 格刻度，不运行实际钓鱼流程。 */
public final class TutorialPractice {
    public static final int PAGE = 3;
    public static final int PERIOD = 80;
    public static final int LIMIT = 1200;
    public static final int TARGET = 2;
    private static final int CLOCK = 4000;
    public enum Feedback { READY, EARLY, LATE, HIT, FINISHED, RIGHT_ONLY }

    private TutorialPractice() {}

    public static int stamp(long tick) { return Math.floorMod(tick, CLOCK); }

    public static int tint(int layer, int stamp) {
        if (layer < 0 || layer > 15 || stamp < 0 || stamp >= CLOCK) throw new IllegalArgumentException("layer");
        return 0x1c0000 | layer * CLOCK + stamp;
    }

    public static double position(long age) {
        return 38.0 - 34.0 * Math.cos(2.0 * Math.PI * Math.floorMod(age, PERIOD) / PERIOD);
    }

    public static boolean inside(long age) { return Math.abs(position(age) - 38) <= 14; }

    /** 鱼往返都能命中。只对已越过窗口的输入提供有限延迟补偿，绝不提前判中。 */
    public static Feedback judge(long age, int ping, int hits) {
        int tolerance = Math.clamp((ping + 49L) / 50L, 1, 4);
        for (int i = 0; i <= tolerance; i++) {
            if (inside(age - i)) return hits + 1 >= TARGET ? Feedback.FINISHED : Feedback.HIT;
        }
        return Math.floorMod(age, PERIOD / 2) < PERIOD / 4 ? Feedback.EARLY : Feedback.LATE;
    }
}
