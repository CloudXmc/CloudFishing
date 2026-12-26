package org.cloudxmc.fishing.model;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 展示原点为导环，持竿的旋转支点在手心。长度、握点和导环偏移与 rod_geometry 同步。 */
public record CastPose(float x, float y, float z, float qx, float qy, float qz, float qw, float scale) {
    // 与 tools/rod_hand.py 生成的角度档位一致，包含过顶、极端俯仰、坐姿和潜行。
    public static final int FIRST_MIN = -95, FIRST_MAX = 125, THIRD_MIN = -65, THIRD_MAX = 100;
    private static final float RAD = (float)(Math.PI / 180);
    private record Mount(float length, float seat, float guideX, float guideEnd,
                         float openPitch, float openSide, float heldPitch, float heldSide) {}
    private static final java.util.Map<String, Mount> MOUNTS = java.util.Map.of(
        "lure", new Mount(2.10f,.1148f,-.010206f,-.00364f,30,6,35,10),
        "pole", new Mount(4.50f,.08970f,0,.00156f,17,11,25,8),
        "iso",  new Mount(5.30f,.12236f,.010535f,-.00364f,15,12,24,9),
        "surf", new Mount(3.90f,.14550f,.0140421f,-.00390f,19,10,27,9),
        "fly",  new Mount(2.74f,.10800f,.009746325f,-.00351f,24,8,31,12));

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
        float home = Math.clamp(rest,0f,1f);
        float incline = m.openPitch + home*(m.heldPitch-m.openPitch);
        return pose(eye,yaw,bodyYaw,crouched,left,m,drawBack,.045f*drawBack,home,0,
                Math.clamp(incline+lift-pitch*(1-home),-78f,81f));
    }

    public static CastPose held(Vector3f eye, float yaw, float pitch, float bodyYaw, boolean crouched,
                                boolean left, String kind, RodMotion motion) {
        Mount m = MOUNTS.get(kind);
        return pose(eye,yaw,bodyYaw,crouched,left,m,motion.drawBack(),motion.handRise(),
                motion.rest(),motion.sweep(),elevation(m,pitch,crouched,motion));
    }

    private static float elevation(Mount m, float pitch, boolean crouched, RodMotion motion) {
        float floor = (crouched ? -8f : -16f) / m.length;
        float target = Math.clamp(m.openPitch - pitch, floor + 5f, 55f);
        return motion.elevation(m.heldPitch,target,floor);
    }

    /** 抛收时只保留世界投影。握点以躯干为基准，竿轴随视线转动，坐船时两者可以独立。 */
    public static CastPose casting(Vector3f feet, float yaw, float pitch, float bodyYaw, boolean seated,
                                   boolean crouched, boolean left, String kind, RodMotion motion) {
        Mount m = MOUNTS.get(kind);
        crouched &= !seated;
        var grip = palmAt(feet,bodyYaw,seated,crouched,left);
        float sign = left ? -1 : 1;
        float side = m.openSide + motion.rest()*(m.heldSide-m.openSide) + motion.sweep();
        float angle = elevation(m,pitch,crouched,motion);
        // 待机模型相对镜头抬起，转入世界模型时逐渐交给抛投轨迹。
        // 手腕仍在躯干上，补偿有限制，防止极端俯仰把竿柄翻到脸前。
        float handoff = motion.handoff();
        angle -= Math.clamp(pitch,-32f,32f) * handoff;
        float turn = (bodyYaw-yaw) % 360f;
        if (turn > 180) turn -= 360;
        if (turn < -180) turn += 360;
        float heading = yaw + Math.clamp(turn,-24f,24f) * handoff;
        var q = new Quaternionf().rotationY((-heading-sign*side)*RAD).rotateX((90-angle)*RAD);
        return fromPalm(grip,q,m);
    }

    private static CastPose fromPalm(Vector3f grip, Quaternionf q, Mount m) {
        var guide = new Vector3f(-m.guideX,m.length-m.seat+m.guideEnd,0).rotate(q).add(grip);
        return new CastPose(guide.x,guide.y,guide.z,q.x,q.y,q.z,q.w,m.length*16/26);
    }

    private static Vector3f palmAt(Vector3f feet,float bodyYaw,boolean seated,boolean crouched,boolean left) {
        float sign = left ? -1 : 1;
        float unit = .9375f / 16;
        float shoulder = (1.501f - (crouched ? 5.2f : 2f)/16) * .9375f - (crouched ? .125f : 0f);
        float correction = seated ? -18*RAD : crouched ? .4f : 0;
        return new Vector3f(-sign*unit,-8.5f*unit,0).rotateX(correction-18*RAD)
                .rotateZ(-sign*.05f).add(-sign*4.75f*unit,shoulder,0).rotateY(-bodyYaw*RAD).add(feet);
    }

    /** 与原生手持模型同步的一帧。保留有符号的过顶角，不能用 asin 从竿轴倒推。 */
    public record HandFrame(Vector3f tip, int first, int third) {}

    public static HandFrame handFrame(Vector3f feet, float bodyYaw, float pitch, boolean seated,
                                      boolean crouched, boolean left, String kind, RodMotion motion) {
        Mount m = MOUNTS.get(kind);
        int sign = left ? -1 : 1;
        crouched &= !seated;
        float angle = elevation(m,pitch,crouched,motion);
        // 26.3 乘坐使手臂先转 -36°，ITEM 姿势把它减半后再转 -18°。潜行最后加 0.4 弧度。
        float correction = seated ? -18f : crouched ? .4f / RAD : 0;
        int third = Math.clamp(Math.round(angle - m.heldPitch + correction), THIRD_MIN, THIRD_MAX);
        // 手部投影随相机转动。在后摆初段和收竿末段平滑接回待机帧，起止均为零。
        float aim = 1 - motion.rest();
        int first = Math.clamp(Math.round(angle - m.heldPitch + pitch * aim), FIRST_MIN, FIRST_MAX);

        // 只投影世界线头。物品始终由客户端的手掌承载，游戏不会同步每个观察者的摆臂相位。
        // 26.3 两种手臂宽度的肩轴相差半像素，取中点。自然外摆范围 0～0.1 弧度。
        float unit = .9375f / 16;
        float shoulder = (1.501f - (crouched ? 5.2f : 2f)/16) * .9375f - (crouched ? .125f : 0f);
        float roll = -sign * .05f;
        float body = -bodyYaw * RAD;
        // 先在手臂坐标内求腕部和末环，再一起绕肩关节旋转。先转躯干或重复镜像都会使左手错位。
        var grip = new Vector3f(-sign*unit,-8.5f*unit,0).rotateX((correction-18)*RAD);
        var tip = new Vector3f(-m.guideX,m.length-m.seat+m.guideEnd,0)
                .rotateX((90-m.heldPitch-third)*RAD).rotateY(-sign*m.heldSide*RAD)
                .rotateX(correction*RAD).add(grip).rotateZ(roll)
                .add(-sign*4.75f*unit,shoulder,0).rotateY(body).add(feet);
        return new HandFrame(tip,first,third);
    }

    private static CastPose pose(Vector3f eye, float yaw, float bodyYaw, boolean crouched, boolean left,
                                 Mount m, float drawBack, float handRise, float home, float sweep, float angle) {
        float sign = left ? -1 : 1;
        // 角色手臂由躯干方向控制，头部俯仰仅作用在手腕前面的竿。潜行时手臂更靠近身体。
        float handYaw = -bodyYaw * RAD;
        // 26.3 手掌距肩约 8.5 像素。握点落在掌心内，扣掉物品层额外的 2 像素前移。
        var grip = new Vector3f(-sign*(.366f+.012f*drawBack), -.805f+.72f*handRise,
                (crouched ? -.014f : .175f) - .047f*drawBack).rotateY(handYaw).add(eye);
        // 末环跟随瞄准方向，手心留在躯干旁。抬竿时先略向外带，再沿弧线送回。
        float side = m.openSide + home*(m.heldSide-m.openSide) + sweep;
        // 原地转头时躯干可与视线相差 50°。只让握点跟躯干走，竿轴全程跟随水平视线。
        float aim = -yaw * RAD;
        var q = new Quaternionf().rotationY(aim-sign*side*RAD).rotateX((90f-angle)*RAD);
        // 物品渲染的 Y 轴半周已将局部导环 X 取反。
        return fromPalm(grip,q,m);
    }

    /**
     * 客户端在两刻之间对末环位置做直线插值，对朝向做球面插值。急转时二者的差值
     * 会把长竿握把带离掌心。限制弧与弦在中点的偏差，并以本刻掌心重建末环。
     * 普通抛投直接返回目标姿态，转向追上目标后无需继续发帧。
     */
    public CastPose follow(CastPose previous, String kind) {
        if (previous == null || equals(previous)) return this;
        Mount m = MOUNTS.get(kind);
        float cosine = Math.abs(qx*previous.qx + qy*previous.qy + qz*previous.qz + qw*previous.qw);
        float limit = 1f - .043f / m.length;
        if (cosine >= limit) return this;
        float ratio = (float)(Math.acos(limit) / Math.acos(cosine));
        var next = previous.rotation().slerp(rotation(), ratio).normalize();
        return fromPalm(palm(kind),next,m);
    }

    /** 同一个竿尖原点反推当前掌心，包含握柄留在掌心之后的部分。 */
    public Vector3f palm(String kind) {
        Mount m = MOUNTS.get(kind);
        return new Vector3f(m.guideX, m.seat - m.length - m.guideEnd, 0).rotate(rotation()).add(tip());
    }

    /** 兼容已有调用。分体竿的两件共用末环原点和相同的等比变换。 */
    public Vector3f handleOrigin(String kind, float rest) { return tip(); }

    public Vector3f shaftScale(String kind, float rest) { return new Vector3f(scale); }
}
