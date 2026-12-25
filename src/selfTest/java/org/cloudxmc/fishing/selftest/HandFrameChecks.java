package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.RodMotion;
import org.joml.Vector3f;

/** 对实际写入手持物品的两组角度及世界线头做回归，兼顾乘坐与中途取消。 */
final class HandFrameChecks {
    private HandFrameChecks() {}

    private record Rod(String id, int home, int apex, int peak, float guide, float reach) {}

    private static final Rod[] RODS = {
        new Rod("lure",35,7,97,-.010206f,2.10f-.1148f-.00364f),
        new Rod("fly",31,9,98,.009746325f,2.74f-.108f-.00351f),
        new Rod("surf",27,10,100,.0140421f,3.90f-.1455f-.0039f),
        new Rod("pole",25,9,73,0,4.5f-.0897f+.00156f),
        new Rod("iso",24,11,98,.010535f,5.30f-.12236f-.00364f)
    };

    static void run() {
        int count = 0;
        for (var rod : RODS) for (boolean left : new boolean[]{false,true})
            for (int pitch : new int[]{-90,-25,0,25,90})
                for (int end=0; end<=RodMotion.CAST_TICKS+1; end++) {
                    var motion = new RodMotion(rod.id);
                    for (int tick=0; tick<=end; tick++) {
                        motion.advance(tick,0,0,false,false,false,false,false);
                        count += orientations(rod,left,pitch,tick,motion,tick==0,tick==rod.apex);
                    }
                    var before = CastPose.handFrame(new Vector3f(),-179,pitch,true,false,left,rod.id,motion);
                    motion.retrieve();
                    if (!before.equals(CastPose.handFrame(new Vector3f(),-179,pitch,true,false,left,rod.id,motion)))
                        throw new AssertionError("retrieval changed hand frame " + rod.id);
                    for (int tick=1; tick<=RodMotion.RETRIEVE_TICKS; tick++) {
                        if (!motion.wind()) throw new AssertionError("short recovery");
                        count += orientations(rod,left,pitch,end+tick,motion,tick==RodMotion.RETRIEVE_TICKS,false);
                    }
                }
        System.out.println("CLOUDFISHING_HAND_FRAME PASS samples=" + count);
    }

    private static int orientations(Rod rod, boolean left, int pitch, int tick, RodMotion motion,
                                    boolean home, boolean peak) {
        var feet = new Vector3f(.03125f*tick,-.4125f,.1f*tick);
        int yaw = (tick * 37 + 171) % 360 - 180;
        var standing = CastPose.handFrame(feet,yaw,pitch,false,false,left,rod.id,motion);
        var seated = CastPose.handFrame(feet,yaw,pitch,true,false,left,rod.id,motion);
        var sneaking = CastPose.handFrame(feet,yaw,pitch,false,true,left,rod.id,motion);
        if (!seated.equals(CastPose.handFrame(feet,yaw,pitch,true,true,left,rod.id,motion))
                || seated.first()!=standing.first() || seated.third()!=standing.third()-18)
            throw new AssertionError("mount transition " + rod.id);
        if (home && (standing.first()!=0 || standing.third()!=0 || seated.third()!=-18
                || sneaking.first()!=0 || sneaking.third()!=23))
            throw new AssertionError("idle handoff " + rod.id);
        if (peak && standing.third()!=rod.peak-rod.home)
            throw new AssertionError("overhead direction " + rod.id);
        verifyGuide(standing,rod,feet,yaw,left,0,false);
        verifyGuide(seated,rod,feet,yaw,left,-Math.PI/10,false);
        verifyGuide(sneaking,rod,feet,yaw,left,.4,true);
        return 3;
    }

    // 用分量计算替代被测的向量旋转。参考点取 26.3 两种手臂宽度和自然外摆的中位。
    private static void verifyGuide(CastPose.HandFrame frame, Rod rod, Vector3f feet, int yaw,
                                    boolean left, double correction, boolean crouching) {
        if (frame.first()<CastPose.FIRST_MIN || frame.first()>CastPose.FIRST_MAX
                || frame.third()<CastPose.THIRD_MIN || frame.third()>CastPose.THIRD_MAX)
            throw new AssertionError("angle outside model " + frame);
        double unit=.9375/16, side=left?1:-1;
        double arm=Math.PI/10-correction;
        double shoulder=(1.501-(crouching?5.2:2)/16)*.9375-(crouching?.125:0);
        double roll=side*.05;
        double x=side*unit, y=-8.5*unit*Math.cos(arm);
        var palm=new Vector3f((float)(side*4.75*unit+x*Math.cos(roll)-y*Math.sin(roll)),
                (float)(shoulder+x*Math.sin(roll)+y*Math.cos(roll)),(float)(8.5*unit*Math.sin(arm)));
        var local=new Vector3f(frame.tip()).sub(feet).rotateY((float)Math.toRadians(yaw)).sub(palm);
        double reach=Math.hypot(rod.reach,rod.guide);
        if (!local.isFinite() || Math.abs(local.length()-reach)>.00002)
            throw new AssertionError("guide separated " + rod.id + " " + local);
        // 直接从线头反推手持模型的带符号俯仰角，防止前后摆方向倒置。
        local.rotateZ((float)-roll).rotateX((float)-correction);
        double angle=Math.toRadians(rod.home+frame.third());
        if (Math.abs(local.y-rod.reach*Math.sin(angle))>.00002)
            throw new AssertionError("hand angle mismatch " + rod.id);
        if (Math.abs(Math.cos(angle))>.05 && Math.signum(local.z)!=Math.signum(Math.cos(angle)))
            throw new AssertionError("reverse arc " + rod.id);
    }
}
