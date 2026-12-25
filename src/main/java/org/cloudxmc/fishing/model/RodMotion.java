package org.cloudxmc.fishing.model;

/** 单次抛竿的外观状态，独立于咬钩计时、进度与耐久。 */
public final class RodMotion {
    private final boolean telescopic, reel;
    private int tip, wheel, lastStep, pullUntil, previousProgress, previousAge;
    private int nextSound;
    private boolean locked;
    private int releasedAt = -1;
    private static final int PAYOUT_TICKS = 10;
    public static final int CAST_TICKS = 8 + PAYOUT_TICKS - 1;
    public static final int RETRIEVE_TICKS = 12;
    private int windTicks = -1;
    private int initialWheel, initialTip;
    private float initialLift, initialDraw, initialPayout, initialRest;

    /** 从当前放线帧接手，快速收竿也不会跳到满线。 */
    public void retrieve() {
        if (windTicks >= 0) return;
        initialLift = lift();
        initialDraw = drawBack();
        initialPayout = payout();
        initialRest = rest();
        initialWheel = wheel;
        initialTip = tip;
        windTicks = 0;
    }

    public float wound() {
        return ease((float)windTicks / RETRIEVE_TICKS);
    }

    // 四次曲线的首尾速度为零，抬腕与放平连续衔接，收回时不额外停一刻。
    private float raising() {
        float t = (float) windTicks / RETRIEVE_TICKS;
        float pulse = 4f * t * (1f - t);
        return pulse * pulse;
    }

    /** 0 为伸展持竿，1 对应资源包的静止握姿。提前取消时沿当前姿势返回。 */
    public float rest() {
        if (windTicks < 0) return 1f - ease(previousAge / 6f);
        return initialRest + (1f - initialRest) * ease((windTicks - 2f) / (RETRIEVE_TICKS - 2));
    }

    public boolean wind() {
        if (windTicks < 0 || windTicks >= RETRIEVE_TICKS) return false;
        windTicks++;
        if (reel) wheel = Math.floorMod(initialWheel + Math.round(12 * initialPayout * wound()), 12);
        // 锁节前取消时按套节逆序缩回，不经过搏鱼的弯曲帧。
        tip = initialTip>=6 ? 6+Math.round((initialTip-6)*(1-wound()))
                : Math.round(initialTip*(1-wound()));
        return true;
    }
    private final float backswing;
    // 起手、回拉蓄力、甩出、微过冲与衰减回弹。以游戏刻为时间轴，前甩经过竿身中线后才出线。
    private float castAngle() {
        int t = previousAge;
        if (t <= 5) return backswing * ease(t / 5f);
        if (t <= 9) return backswing - (backswing + 7f) * ease((t - 5) / 4f);
        if (t <= 12) return -7f + 9f * ease((t - 9) / 3f);
        return 2f * (1 - ease((t - 12) / 4f));
    }

    public float drawBack() {
        if (windTicks >= 0) return initialDraw * (1 - wound()) + .18f * raising();
        return previousAge <= 5 ? ease(previousAge / 5f) : 1f - ease((previousAge - 5) / 4f);
    }
    private int lastPull = -100;

    /** 伸缩竿先锁节，前甩到达出线点才开始放线。 */
    public float payout() {
        if (releasedAt < 0) return 0;
        // 首帧只伸出一小段，随后平滑加速并跟上物理钩。
        if (windTicks >= 0) return initialPayout * (1 - wound());
        return ease((float)(previousAge - releasedAt + 1) / PAYOUT_TICKS);
    }

    private static float ease(float progress) {
        float t = Math.clamp(progress, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    public float lift() {
        if (windTicks >= 0) return initialLift * (1 - wound()) + 4.5f * raising();
        float cast = castAngle();
        float pull = Math.max(0f, 1f - (previousAge - lastPull) / 5f);
        return cast + pull * 2.8f;
    }

    public RodMotion(String kind) {
        telescopic = telescopic(kind);
        backswing = telescopic ? 31f : 35f;
        reel = !kind.equals("pole");
        tip = telescopic ? 6 : 0;
    }

    public int tip() { return tip; }
    public int wheel() { return wheel; }
    public boolean telescopic() { return telescopic; }
    public static boolean telescopic(String kind) {
        return kind.equals("pole") || kind.equals("iso") || kind.equals("surf");
    }

    // 返回当帧的声音事件；每次最多触发一次。轮轴停止后保持原角度。
    public String advance(int age, int progress, int tension, boolean surge, boolean fighting,
                          boolean interrupted, boolean landing, boolean tracking) {
        if (windTicks >= 0 || age < previousAge) return null;
        previousAge = age;
        if (releasedAt < 0 && age >= 8 && (!telescopic || locked)) {
            releasedAt = age;
            return "cast";
        }
        if (progress > previousProgress && !interrupted) lastPull = age;
        if (progress > previousProgress && !interrupted) pullUntil = age + (tracking ? 4 : 12);
        previousProgress = progress;
        // 套节逐刻展开，轮组及受力帧仍按两刻更新。
        if (telescopic && !locked) {
            lastStep = age;
            if (age < 5) {
                tip = 6 + age;
                return null;
            }
            locked = true;
            tip = 0;
            return "rod_lock";
        }
        // 轮轴和浮漂共用同一放线曲线。手竿只放线，无轮组模型。
        if (releasedAt >= 0 && age - releasedAt < PAYOUT_TICKS) {
            if (reel) wheel = Math.floorMod(-Math.round(payout() * 12), 12);
            return null;
        }
        if (age - lastStep < 2) return null;
        lastStep = age;
        boolean drag = fighting && !landing && !interrupted && surge;
        boolean pull = fighting && !interrupted && (age < pullUntil || landing);
        int bend = !fighting ? 0 : landing ? 1 : Math.min(5, 1 + tension / 27 + (drag ? 2 : pull ? 1 : 0));
        tip += Integer.compare(bend, tip);
        if (!reel || !(drag || pull)) return null;
        wheel = Math.floorMod(wheel + (drag ? -2 : 1), 12);
        if (age < nextSound) return null;
        nextSound = age + (drag ? 10 : 12);
        return drag ? "wheel_fast" : "reel";
    }
}
