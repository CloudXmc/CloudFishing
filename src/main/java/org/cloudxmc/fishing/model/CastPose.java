package org.cloudxmc.fishing.model;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 展示原点为导环，持竿的旋转支点在手心。长度、握点和导环偏移与 rod_geometry 同步。 */
public record CastPose(float x, float y, float z, float qx, float qy, float qz, float qw, float scale) {
    private static final float RAD = (float)(Math.PI / 180);
    private record Mount(float length, float folded, float seat, float guideX, float guideEnd,
                         float base, float openPitch, float openSide, float heldPitch, float heldSide) {}
    private static final java.util.Map<String, Mount> MOUNTS = java.util.Map.of(
        "lure", new Mount(2.10f,2.10f,.1148f,-.010206f,-.00364f,.18312f,30,6,35,10),
        "pole", new Mount(4.50f,1.28f,.08970f,0,.00156f,.16302f,17,11,51,4),
        "iso",  new Mount(5.30f,1.38f,.12236f,.010535f,-.00364f,.19404f,15,12,49,5),
        "surf", new Mount(3.90f,1.48f,.14550f,.0140421f,-.00390f,.22830f,19,10,47,5),
        "fly",  new Mount(2.74f,2.74f,.10800f,.009746325f,-.00351f,.16281f,24,8,31,12));

    public Vector3f tip() { return new Vector3f(x,y,z); }
    public Quaternionf rotation() { return new Quaternionf(qx,qy,qz,qw); }

    public static CastPose at(Vector3f eye, float yaw, float pitch, boolean left, String kind, float lift) {
        return at(eye,yaw,pitch,left,kind,lift,0);
    }

    public static CastPose at(Vector3f eye, float yaw, float pitch, boolean left, String kind, float lift, float drawBack) {
        return held(eye,yaw,pitch,yaw,false,left,kind,lift,drawBack,0);
    }

    public static CastPose held(Vector3f eye, float yaw, float pitch, float bodyYaw, boolean crouched,
                                boolean left, String kind, float lift, float drawBack, float rest) {
        Mount m = MOUNTS.get(kind);
        float sign = left ? -1 : 1;
        // 角色手臂由躯干方向控制，头部俯仰仅作用在手腕前面的竿。潜行时手臂更靠近身体。
        float handYaw = -bodyYaw * RAD;
        var grip = new Vector3f(-sign*(.356f+.018f*drawBack), -.805f+.045f*drawBack,
                (crouched ? .10f : .286f) - .075f*drawBack).rotateY(handYaw).add(eye);
        float home = Math.clamp(rest,0f,1f);
        float incline = m.openPitch + home*(m.heldPitch-m.openPitch);
        float side = m.openSide + home*(m.heldSide-m.openSide);
        float turn = (float)Math.IEEEremainder(yaw-bodyYaw,360.0);
        float aim = handYaw - turn*(1-home)*RAD;
        // 保留向前的分量，避免仰头蓄力时长竿翻到头后。回手逐渐对齐静止持物角。
        float elevation = Math.clamp(incline+lift-pitch*(1-home),-78f,81f);
        var q = new Quaternionf().rotationY(aim-sign*side*RAD).rotateX((90f-elevation)*RAD);
        // 物品渲染的 Y 轴半周已将局部导环 X 取反。
        var axis = new Vector3f(0,1,0).rotate(q);
        float reach = m.length-m.seat + home*(m.folded-m.length);

        var tip = axis.mul(reach+m.guideEnd).add(new Vector3f(-m.guideX,0,0).rotate(q)).add(grip);
        return new CastPose(tip.x,tip.y,tip.z,q.x,q.y,q.z,q.w,m.length*16/26);
    }

    /** 伸缩竿只改变竿身的轴向长度，握把以完整模型的原点定位。 */
    public Vector3f handleOrigin(String kind, float rest) {
        Mount m = MOUNTS.get(kind);
        return new Vector3f(0,(m.length-m.folded)*rest,0).rotate(rotation()).add(tip());
    }

    public Vector3f shaftScale(String kind, float rest) {
        Mount m = MOUNTS.get(kind);
        float fraction = 1f-(m.length-m.folded)*rest/(m.length+m.guideEnd-m.base);
        return new Vector3f(scale,scale*fraction,scale);
    }
}
