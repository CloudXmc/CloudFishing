package org.cloudxmc.fishing.model;

/** 真人侧拍按动作阶段归一化的样本，所有曲线共用单调三次插值，避免在极值附近过冲。 */
final class StrokeProfile {
    // 海边侧拍 62～134 帧，按每 4 帧取样。角度、握点前移和上移分开计时。
    static final StrokeProfile DRIVE = new StrokeProfile(
        0,.018f,.049f,.100f,.177f,.278f,.385f,.494f,.585f,.657f,.703f,.738f,.764f,.786f,.822f,.865f,.921f,.973f,1);
    static final StrokeProfile REACH = new StrokeProfile(
        0,.008f,.084f,.160f,.305f,.529f,.697f,.817f,.913f,.975f,1,.992f,.977f,.953f,.910f,.867f,.827f,.779f,.748f);
    static final StrokeProfile HAND = new StrokeProfile(
        0,.034f,.103f,.251f,.445f,.673f,.681f,.593f,.449f,.281f,.148f,.080f,.023f,-.014f,-.071f,-.148f,-.230f,-.285f,-.319f);
    // 码头侧拍 524～558 帧，后段发力集中，海竿与矶钓竿用它调节蓄力时长。
    static final StrokeProfile POWER = new StrokeProfile(
        0,.010f,.024f,.043f,.068f,.097f,.138f,.188f,.239f,.299f,.381f,.480f,.590f,.708f,.801f,.876f,.960f,.994f,1);
    // 竿尖下压后回正。收线近景先提竿再降竿，末段回到手持角。
    static final StrokeProfile SETTLE = new StrokeProfile(0,.158f,.452f,.667f,.762f,.835f,.910f,.984f,1);
    static final StrokeProfile PUMP = new StrokeProfile(
        0,.086f,.269f,.487f,.726f,.919f,1,.958f,.858f,.704f,.512f,.332f,.194f,.103f,.047f,.012f,0);

    private final float[] values, slopes;

    private StrokeProfile(float... samples) {
        values = samples;
        slopes = new float[samples.length];
        for (int i = 1; i < samples.length - 1; i++) {
            float a = samples[i] - samples[i-1], b = samples[i+1] - samples[i];
            if (a*b > 0) slopes[i] = 2*a*b / (a+b);
        }
    }

    float at(float time) {
        if (time <= 0) return values[0];
        if (time >= 1) return values[values.length-1];
        float x = time * (values.length-1);
        int i = (int)x;
        float t = x-i, u = 1-t;
        return values[i] + (values[i+1]-values[i])*t*t*(3-2*t)
            + t*u*(u*slopes[i]-t*slopes[i+1]);
    }
}
