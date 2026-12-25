package org.cloudxmc.fishing.model;

import static org.cloudxmc.fishing.model.StrokeProfile.*;

/** 各竿型的后摆、出手与随动。角度为相对水平的仰角，时间为服务器刻。 */
enum CastStroke {
    // 后摆时长、前送至最低点、中途出线、回正时长、峰值、随动下压、外展、重抛比重、收线提角、垂线长度。
    LURE( 7,12, 6, 6, 97,13, 6,.08f,12,.38f),
    FLY ( 9,14, 7, 8, 98,12, 8,.04f,14,.29f),
    SURF(10,16, 8, 8,100,17, 7,.36f,16,.44f),
    POLE( 9,13, 6, 7, 73, 9, 4,   0,10,.47f),
    ISO (11,17, 8, 9, 98,13, 6,.24f,13,.46f);

    final int apex, release, stop, finish;
    final float pump, drop;
    private final float peak, follow, sweep, power;

    CastStroke(int apex, int duration, int throwAt, int recovery, float peak, float follow, float sweep,
               float power, float pump, float drop) {
        this.apex = apex;
        this.release = apex + throwAt;
        this.stop = apex + duration;
        this.finish = stop + recovery;
        this.peak = peak;
        this.follow = follow;
        this.sweep = sweep;
        this.power = power;
        this.pump = pump;
        this.drop = drop;
    }

    static CastStroke of(String kind) {
        return switch (kind) {
            case "lure" -> LURE;
            case "fly" -> FLY;
            case "surf" -> SURF;
            case "pole" -> POLE;
            case "iso" -> ISO;
            default -> throw new IllegalArgumentException(kind);
        };
    }

    static float ease(float progress) {
        float t = Math.clamp(progress, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private float forward(float age) { return (age - apex) / (stop - apex); }
    private float recovery(float age) { return (age - stop) / (finish - stop); }

    // 手先回到肩侧，竿尖后到。随后握点先冲出再退回，竿尖依惯性继续走。
    float draw(float age) {
        if (age <= apex-1) return ease(age / (apex-1));
        if (age <= stop) return 1f - 1.83f * REACH.at((age-apex+1)/(stop-apex+1));
        return (1f - 1.83f * REACH.at(1)) * (1f - ease(recovery(age)));
    }

    float hand(float age) {
        if (age < apex) return .037f * ease(age / apex);
        if (age < stop) return .037f + .093f * HAND.at(forward(age));
        return (.037f + .093f * HAND.at(1)) * (1 - ease(recovery(age)));
    }

    // 过肩前延后少量行程，过肩后提早送出。端点位置和速度都不变，避免顶点滞留。
    private static float shoulder(float time) {
        if (time <= 0 || time >= 1) return 0;
        float arc = 4f * time * (1f - time);
        return arc * arc;
    }

    float drive(float age) {
        float time = forward(age);
        float scan = DRIVE.at(time);
        float progress = scan + power * (POWER.at(time) - scan);
        if (this != POLE) progress += .061f * shoulder((age-apex)/(release-apex));
        // 最后几刻逐步刹住前甩，20 TPS 下让竿尖先慢下来再回弹。
        return progress + .46f * (1-progress) * ease((age-stop+4.5f)/4.5f);
    }

    float aim(float age) {
        return ease((age - apex + 1) / (release - apex + 2));
    }

    float sweep(float age) {
        // 竿尖过肩时把抛投平面收回手侧，过顶后再对准落点。
        return sweep * (ease(age / (apex * .55f)) - 2 * ease((age/apex-.55f)/.45f) + aim(age));
    }

    float elevation(float age, float held, float target, float floor) {
        if (age <= apex) {
            float t = age / apex;
            float back = ease(t) - (this == POLE ? 0 : Math.min(.085f, .021f * (apex - 5)) * shoulder(t));
            return held + (peak - held) * back;
        }
        float bottom = Math.max(floor, target - follow);
        if (age < stop) return peak + (bottom - peak) * drive(age);
        return bottom + (target - bottom) * SETTLE.at(recovery(age));
    }

    /** 起竿的反弯在手腕换向时卸掉，前送中段受力最大，放线后竿尖再反向回弹一次。 */
    int flex(int age) {
        if (age <= 0 || age >= finish) return 0;
        if (age < apex) {
            if (age == apex - 1) return 0;
            return age == 1 || age == apex - 2 ? -1 : -2;
        }
        if (age < release) return Math.min(3, Math.min(age - apex + 1, release - age + 1));
        if (age == release) return 1;
        if (age < release+2) return 0;
        if (age < stop-1) return age == release+2 ? -1 : -2;
        if (age < stop+2) return -1;
        return age < stop+4 && this != LURE ? 1 : 0;
    }
}
