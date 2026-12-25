package org.cloudxmc.fishing.model;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 固定每次抛投的局部坐标轴，线头和线尾分别跟随末环和钓组的平移插值。 */
public final class WireProjection {
    // 与 tools/line_assets.py 的模型宽度分档一致。普通线和绷紧线共享两端的位置。
    private static final float[] WIDTHS = {.36f,.54f,.81f,1.22f,1.83f,2.75f,4.12f,6.18f,9.27f,13.9f,20.85f,31.28f,46.92f,70.38f};
    private final Quaternionf basis;
    private final Vector3f forward;

    public WireProjection(float yaw) {
        float turn = (float)Math.toRadians(-yaw);
        forward = new Vector3f(0,0,1).rotateY(turn);
        // 绕 Y 将对角线转到正前方，再绕 X 放平，三个分量等长，悬垂时各轴也都有厚度。
        basis = new Quaternionf().rotationY(turn).rotateX((float)Math.asin(1 / Math.sqrt(3)))
                .rotateY((float)(-Math.PI/4)).normalize();
    }

    public Quaternionf rotation() { return new Quaternionf(basis); }

    public record Span(float x, float y, float z, float dx, float dy, float dz,
                       float length, int gauge, boolean taut) {
        public Vector3f offset() { return new Vector3f(x,y,z); }
        public Vector3f scale() { return new Vector3f(dx,dy,dz); }
    }

    public Span project(Vector3f tip, Vector3f marker, int tension) {
        var delta = new Vector3f(marker).sub(tip);
        float length = delta.length();
        if (!tip.isFinite() || !Float.isFinite(length) || length > 80) return null;
        int band = 0;
        while (band < WIDTHS.length-1 && length > WIDTHS[band]*1.225f) band++;
        // 挂钩、近距离和反向收线使用直线，防止重力弧转到上方。
        boolean straight = band < 4 || delta.dot(forward) < length*.72f;
        boolean taut = !straight && tension >= 45;
        int gauge = band + (straight && band >= 4 ? WIDTHS.length : 0);
        // 客户端物品先绕 Y 旋转半周，模型的对角线变成 (1,1,1)。
        // 两次更新间只插值平移和三个有符号的缩放量，末端恰好等于浮漂的插值位置。
        basis.transformInverse(delta);
        return new Span(tip.x,tip.y,tip.z,axis(delta.x),axis(delta.y),axis(delta.z),length,gauge,taut);
    }

    // 保留极小横截面，避免零分量在渲染法线的逆缩放中产生无穷值。
    private static float axis(float v) { return Math.abs(v) < .000001f ? Math.copySign(.000001f,v) : v; }
}
