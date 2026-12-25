package org.cloudxmc.fishing.model;

/** 书页与 26.3 GUI 共用世界游戏刻，不受 /time set 修改昼夜时间的影响。 */
public final class TutorialPlayback {
    public static final int PAGES = 10;
    public static final int TICKS_PER_PAGE = 160;
    public static final int STAMPS = 2400;
    private static final int QUANTUM = 10;
    private static final int CYCLE = STAMPS * QUANTUM;

    private TutorialPlayback() {}

    /** 每半秒一个标记。留出几刻的客户端插值偏差，切换后仍有接近完整的阅读时间。 */
    public static int stamp(long now, int page) {
        if (page < 0 || page >= PAGES) throw new IllegalArgumentException("page");
        return Math.floorMod(now - 4 - (long)page * TICKS_PER_PAGE, CYCLE) / QUANTUM;
    }

    public static int page(long now, int stamp) {
        if (stamp < 0 || stamp >= STAMPS) throw new IllegalArgumentException("stamp");
        int elapsed = Math.floorMod(now - (long)stamp * QUANTUM, CYCLE);
        if (elapsed > CYCLE - 40) return 0;
        return Math.min(PAGES - 1, elapsed / TICKS_PER_PAGE);
    }

    /** 第四课以前的自动书到练习页停住，书页按钮携带同一限制。 */
    public static int controlPage(long now, int token) {
        if (token < 0 || token >= 2 * STAMPS) throw new IllegalArgumentException("control");
        int page = page(now, token % STAMPS);
        return token >= STAMPS ? Math.min(TutorialPractice.PAGE, page) : page;
    }

    /** 低两字节同时携带图层编号与时间。上限 27 个图层，限定在教程书页指定行首。 */
    public static int tint(int slot, int stamp) {
        if (slot < 0 || slot > 26 || stamp < 0 || stamp >= STAMPS) throw new IllegalArgumentException("layer");
        return 0x1a0000 | (slot * STAMPS + stamp);
    }
}
