package org.cloudxmc.fishing.model;

import static org.cloudxmc.fishing.model.CastStroke.ease;

/** 单次动作的数值状态。与咬钩时钟、鱼获和实际耐久完全分开。 */
public final class RodMotion {
    private static final int PAYOUT_TICKS = 11;
    public static final int CAST_TICKS = CastStroke.ISO.finish;
    public static final int RETRIEVE_TICKS = 16;

    private final CastStroke stroke;
    private final boolean telescopic, reel;
    private int tip, wheel, lastStep, pullUntil, previousProgress, previousAge, nextSound;
    private int releasedAt = -1, lastPull = -100, windTicks = -1;
    private int initialWheel, initialTip, initialFlex, turns;
    private float initialPayout, pullAngle;
    private int pendingBend, bendSince, lastMotionAge;

    public RodMotion(String kind) {
        stroke = CastStroke.of(kind);
        telescopic = telescopic(kind);
        reel = !kind.equals("pole");
    }

    /** 取消或钓获都只接管一次。已经转动过的轮组沿收线方向回到静止模型的相位。 */
    public void retrieve() {
        if (windTicks >= 0) return;
        initialPayout = payout();
        initialWheel = wheel;
        initialTip = tip;
        initialFlex = flex();
        turns = Math.round(12 * initialPayout);
        int residual = Math.floorMod(-initialWheel - turns + 6, 12) - 6;
        turns += residual;
        windTicks = 0;
    }

    private float windTime() { return Math.max(windTicks,0) / (float)RETRIEVE_TICKS; }

    /** 先提竿绷紧线，再在放低竿尖的同时收紧余线。尾段减速，保留竿尖下的垂线。 */
    public float wound() {
        float t = windTime();
        return ease(t * (.60f + .40f*t));
    }

    private float returnGrip() {
        if (windTicks <= 0) return 0;
        return ease((windTicks - (releasedAt < 0 ? 0f : 1f)) / (releasedAt < 0 ? RETRIEVE_TICKS : RETRIEVE_TICKS-1f));
    }

    private float pump() {
        return windTicks <= 0 || releasedAt < 0 ? 0 : StrokeProfile.PUMP.at(windTime()) * initialPayout;
    }

    /** 只控制待机外展角与出手外展角的过渡，竿身始终等长。 */
    public float rest() {
        return 1f - stroke.aim(strokeAge()) * (1f - returnGrip());
    }

    public boolean wind() {
        if (windTicks < 0 || windTicks >= RETRIEVE_TICKS) return false;
        windTicks++;
        if (reel) wheel = Math.floorMod(initialWheel + Math.round(turns * wound()), 12);
        tip = Math.round(initialTip * (1 - ease(windTicks / 7f)));
        return true;
    }

    // 已出手时先完成前送。出手前中断时只保留短暂惯性，不能突然反向或继续放线。
    private float strokeAge() {
        if (windTicks <= 0 || previousAge == 0) return previousAge;
        if (releasedAt >= 0) return previousAge + windTicks;
        float t = Math.min(1,windTicks / 4f);
        float age = previousAge + 2*t*(2-t);
        return previousAge <= stroke.apex ? Math.min(age,stroke.apex) : age;
    }

    /** 只在起竿前几刻和收竿末段衔接手持模型，避免把瞄准补偿叠到整个后摆上。 */
    float handoff() {
        float start = 1 - ease(strokeAge() / (stroke.apex * .75f));
        float end = ease((windTicks - (RETRIEVE_TICKS - 6)) / 6f);
        return start + (1-start)*end;
    }

    public float drawBack() {
        return stroke.draw(strokeAge()) * (1 - returnGrip()) + .32f * pump();
    }

    float handRise() { return stroke.hand(strokeAge()) * (1 - returnGrip()) + .054f * pump(); }

    float sweep() { return stroke.sweep(strokeAge()) * (1 - returnGrip()) + 1.8f * pump(); }

    public boolean primingLine() {
        return windTicks < 0 && previousAge == stroke.release - 1;
    }

    /** 从实际放线刻开始，前送中着力，落水前收速。线轮与漂用相同的放线进度。 */
    public float payout() {
        if (releasedAt < 0) return 0;
        if (windTicks >= 0) return initialPayout * (1 - wound());
        float t = (float)(previousAge - releasedAt + 1) / PAYOUT_TICKS;
        return t >= 1f ? 1f : t * (.88f + t * (1.24f - 1.12f * t));
    }

    public float drop() { return stroke.drop; }

    private float pull() {
        return pullAngle;
    }

    public float lift() { return elevation(0,0,-90); }

    float elevation(float held, float target, float floor) {
        if (windTicks >= RETRIEVE_TICKS) return held;
        // 前送没有结束时，先随原动作走到最低点。只在这个区间逐渐收掉下压幅度。
        int followTicks = Math.max(0,stroke.stop-previousAge);
        if (releasedAt < 0 || windTicks <= followTicks) {
            float angle = stroke.elevation(strokeAge(),held,target,floor) + pull();
            return held + (angle-held)*(1-returnGrip());
        }
        float blend = ease((followTicks-1f)/(RETRIEVE_TICKS-1));
        float start = stroke.elevation(previousAge+followTicks,held,target,floor) + pull();
        start += (held-start)*blend;

        // 近岸的低角度需要较长上升段。以一个峰值连接提竿和卸力，避免回正与提竿彼此抵消。
        float near = ease((held-start)/25f);
        float crest = Math.max(start + stroke.pump, held + .55f*stroke.pump);
        float peakTime = .395f + .13f*near;
        float t = (windTicks-followTicks)/(float)(RETRIEVE_TICKS-followTicks);
        float lifted;
        if (t <= peakTime) lifted = start + (crest-start)*StrokeProfile.PUMP.at(.375f*t/peakTime);
        else lifted = held + (crest-held)*StrokeProfile.PUMP.at(.375f+.625f*(t-peakTime)/(1-peakTime));

        // 刚出手时还没有足够张力，直接平滑收回。落水后才使用完整提竿曲线。
        float strength = ease((previousAge-stroke.stop+4f)/5f)*initialPayout;
        float rest = start+(held-start)*ease(t);
        return rest+(lifted-rest)*strength;
    }

    private int flex() {
        if (windTicks >= 0) {
            if (releasedAt < 0) return Math.round(initialFlex * (1f - ease(windTicks / 4f)));
            if (previousAge >= stroke.finish && tip == 0) {
                // 拉起时末节先受线的牵制，卸力过程中回直。搏鱼帧优先自然释放。
                return -Math.round(1.7f * pump());
            }
        }
        return stroke.flex((int)strokeAge());
    }

    // 0～5 为搏鱼帧，分体长竿保留 6～10 的旧索引。其后是三档正弯与两档反弯。
    public int tip() {
        int bend = flex();
        return bend == 0 ? tip : (telescopic ? 10 : 5) + (bend > 0 ? bend : 3 - bend);
    }

    public int wheel() { return wheel; }
    public boolean telescopic() { return telescopic; }
    public static boolean telescopic(String kind) {
        return kind.equals("pole") || kind.equals("iso") || kind.equals("surf");
    }

    public String advance(int age, int progress, int tension, boolean surge, boolean fighting,
                          boolean interrupted, boolean landing, boolean tracking) {
        if (windTicks >= 0 || age < previousAge) return null;
        previousAge = age;
        if (progress > previousProgress && !interrupted) {
            lastPull = age;
            pullUntil = age + (tracking ? 4 : 12);
        }
        // 连续进度只延长受力时间。以当前抬角为起点，逐刻提竿与卸力。
        if (age > lastMotionAge) {
            float goal = age-lastPull < 4 ? 1.65f : 0;
            pullAngle += Math.clamp((goal-pullAngle)*.32f,-.26f,.42f);
            if (Math.abs(goal-pullAngle)<.015f) pullAngle = goal;
            lastMotionAge = age;
        }
        previousProgress = progress;
        boolean release = releasedAt < 0 && age >= stroke.release;
        if (release) releasedAt = age;
        if (releasedAt >= 0 && age - releasedAt < PAYOUT_TICKS) {
            if (reel) wheel = Math.floorMod(-Math.round(payout() * 12), 12);
            return release ? "cast" : null;
        }
        if (age - lastStep < 2) return null;
        lastStep = age;
        boolean drag = fighting && !landing && !interrupted && surge;
        boolean pull = fighting && !interrupted && (age < pullUntil || landing);
        int bend = !fighting ? 0 : landing ? 1 : Math.min(5, 1 + tension / 27 + (drag ? 2 : pull ? 1 : 0));
        // 张力在分档边缘来回跳动时，等同一档持续两次采样再切换。
        // 明显受力或卸力仍逐档跟进。
        if (pendingBend != bend) {
            pendingBend = bend;
            bendSince = age;
        }
        if (Math.abs(bend-tip)>1 || age-bendSince>=2 || drag || landing)
            tip += Integer.compare(bend, tip);
        if (!reel || !(drag || pull)) return null;
        wheel = Math.floorMod(wheel + (drag ? -2 : 1), 12);
        if (age < nextSound) return null;
        nextSound = age + (drag ? 10 : 12);
        return drag ? "wheel_fast" : "reel";
    }
}
