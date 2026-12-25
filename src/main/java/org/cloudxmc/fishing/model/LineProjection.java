package org.cloudxmc.fishing.model;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 以竿尖为原点，沿局部 Y 正向延伸到浮漂。坐标均相对展示实体出生点。 */
public final class LineProjection {
    private LineProjection() {}

    public record Pose(float x, float y, float z, float qx, float qy, float qz, float qw,
                       float sagScale, float length, float thickness, boolean taut) {
        public Quaternionf rotation() { return new Quaternionf(qx, qy, qz, qw); }
        public Vector3f offset() { return new Vector3f(x, y, z); }
        public Pose stowed() { return new Pose(x,y,z,qx,qy,qz,qw,0,0,0,taut); }
    }

    /** 出线时起点为发射瞬间的末环快照，收线时起点为当前竿尖、目标为冻结的最后漂位。 */
    public static Vector3f travel(Vector3f origin, Vector3f target, float fraction, boolean retrieving) {
        float t = Math.clamp(fraction, 0f, 1f);
        if (t == 0 || t == 1) return new Vector3f(t == 0 ? origin : target);
        float span = (float)Math.hypot(target.x - origin.x, target.z - origin.z);
        // 抛出时有向上的初速度。回收时向末环拉近，水平跨度越小，弧高越低。
        float arc = retrieving ? -Math.min(.14f, span * .015f) : Math.min(1.15f, span * .12f);
        return new Vector3f(origin).lerp(target,t).add(0,4 * t * (1 - t) * arc,0);
    }

    public static Pose connect(Vector3f tip, Vector3f bobber, int tension) {
        Vector3f axis = new Vector3f(bobber).sub(tip);
        float length = axis.length();
        if (!Float.isFinite(length) || length < .001f || length > 80) return null;
        axis.div(length);
        // 26.3 展示物自带 Y 轴半周，资源里弧线的负 X 会成为此处的正 X。
        // 正 X 对准重力在垂直于线轴平面内的投影，竖直时不归一化零向量。
        Vector3f normal = new Vector3f(-axis.z, 0, axis.x);
        float horizontal = normal.length();
        if (horizontal == 0f) normal.set(0, 0, 1);
        else normal.div(horizontal);
        Vector3f down = new Vector3f(axis).cross(normal).normalize();
        Quaternionf q = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(down, axis, normal)).normalize();
        boolean taut = tension >= 45;
        float sag = Math.clamp(length * .021f, .052f, .27f) * (1 - Math.clamp(tension,0,100) * .007f);
        // 垂线不应侧弯。接近竖直时平滑缩小弧高，保持足够的横截面。
        float scale = Math.max(.10f, Math.max(taut ? .56f : 1.05f, 16 * sag) * horizontal);
        return new Pose(tip.x, tip.y, tip.z, q.x, q.y, q.z, q.w,
                Math.min(scale, length * .85f), length, .145f, taut);
    }
}
