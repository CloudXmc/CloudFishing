package org.cloudxmc.fishing.model;

/** 每次抛投独立保存手腕朝向。仅在玩家实体任务内使用。 */
public final class CastAim {
    private boolean initialized;
    private float yaw, pitch, body;

    public void update(float viewYaw, float viewPitch, float bodyYaw) {
        if (!initialized) {
            yaw = viewYaw;
            pitch = viewPitch;
            body = bodyYaw;
            initialized = true;
            return;
        }
        // 允许小幅环顾。越过余量后只跟随超出的部分，停下时不会再弹回视线中心。
        yaw = follow(yaw,viewYaw,2.5f,12f);
        pitch = follow(pitch,viewPitch,1.5f,9f);
        // 攻击或挥手可能令身体瞬间转正，握把不能跟着单刻跳到另一侧。
        body = follow(body,bodyYaw,.5f,10f);
    }

    private static float follow(float current, float target, float slack, float speed) {
        float delta = (target-current) % 360f;
        if (delta > 180) delta -= 360;
        if (delta < -180) delta += 360;
        float remaining = Math.abs(delta)-slack;
        if (remaining <= 0) return current;
        // 小幅动作在两三刻内缓停，大角度转向约束每刻行程。最后的微量修正一次完成。
        float step = remaining < .06f ? remaining : Math.min(speed,remaining*.58f);
        return (current + Math.copySign(step,delta)) % 360f;
    }

    public float yaw() { return yaw; }
    public float pitch() { return pitch; }
    public float body() { return body; }
}
