package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.RodMotion;
import org.joml.Vector3f;

/** 以模型握点及套节底端作独立参照，覆盖转头、潜行、出线前取消及完整回收。 */
final class GripChecks {
    private GripChecks() {}

    private record Rod(String id, float length, float seat, float base, float guideX, float end) {}
    private static final Rod[] RODS = {
        new Rod("lure",2.10f,.1148f,.18312f,-.010206f,-.00364f),
        new Rod("fly",2.74f,.108f,.16281f,.009746325f,-.00351f),
        new Rod("surf",3.90f,.1455f,.2283f,.0140421f,-.0039f),
        new Rod("pole",4.50f,.0897f,.16302f,0,.00156f),
        new Rod("iso",5.30f,.12236f,.19404f,.010535f,-.00364f)
    };

    private static CastPose sample(Rod r, boolean left, float pitch, boolean crouched, RodMotion motion) {
        float home = motion.rest();
        var eye = new Vector3f(-2.2f,1.52f,1.08f);
        var pose = CastPose.held(eye,-173,pitch,125,crouched,left,r.id,motion);
        var at = pose.handleOrigin(r.id,home);
        var q = pose.rotation();
        var scale = pose.shaftScale(r.id,home).div(pose.scale());
        var palm = new Vector3f(r.guideX,r.seat-r.length-r.end,0).rotate(q).add(at);
        var local = new Vector3f(palm).sub(eye).rotateY((float)Math.toRadians(125));
        if (local.y>-.695 || local.y<-.83 || (local.x>0)!=left || Math.abs(Math.abs(local.x)-.36f)>.03
                || local.z< (crouched ? -.065 : .124) || local.z> (crouched ? .030 : .218) || !local.isFinite()) throw new AssertionError("grip "+local);
        var joint = new Vector3f(r.guideX,r.base-r.length-r.end,0);
        var armEnd = new Vector3f(joint).rotate(q).add(at);
        var shaftStart = new Vector3f(joint).mul(scale).rotate(q).add(pose.tip());
        if (armEnd.distance(shaftStart)>.00002f || Math.abs(scale.x-1)>.000001 || Math.abs(scale.z-1)>.000001 || Math.abs(scale.y-1)>.000001)
            throw new AssertionError("seam "+r.id+" gap="+armEnd.distance(shaftStart)+" "+scale);
        double expected = Math.hypot(r.length-r.seat+r.end,r.guideX);
        if (!at.equals(pose.tip()) || Math.abs(palm.distance(pose.tip())-expected)>.00002
                || Math.abs(pose.scale()*26/16-r.length)>.00001)
            throw new AssertionError("rod length "+r.id+" "+home);
        return pose;
    }

    /** 以客户端对平移和旋转的不同插值方式还原中间帧，检查转身时握把仍在手心。 */
    private static float checkTurns(Rod r, boolean left, boolean crouched) {
        float worst = 0;
        var motion = new RodMotion(r.id);
        var eye = new Vector3f(0,crouched ? 1.27f : 1.62f,0);
        CastPose last = null;
        for (int t = 0; t < 92; t++) {
            if (t == 56) motion.retrieve();
            if (t >= 56) motion.wind();
            else motion.advance(t,0,0,false,false,false,false,false);
            float yaw = t<39 ? 179 : t<40 ? -179 : t<55 ? -89 : t<70 ? 91 : -55;
            float pitch = t<55 ? 0 : t<70 ? 55 : -45;
            var target = CastPose.held(eye,yaw,pitch,yaw,crouched,left,r.id,motion);
            var current = target.follow(last,r.id);
            if ((t<=39 || t==54 || t==69 || t==91) && !current.equals(target))
                throw new AssertionError("normal motion delayed or turn did not settle " + r.id + " " + t);
            if (current.palm(r.id).distance(target.palm(r.id)) > .00001)
                throw new AssertionError("turn changed palm");
            if (last != null) {
                for (int step=1;step<8;step++) {
                    float f=step/8f;
                    var q=last.rotation().slerp(current.rotation(),f);
                    var interpolated=last.tip().lerp(current.tip(),f);
                    var palm=new Vector3f(r.guideX,r.seat-r.length-r.end,0).rotate(q).add(interpolated);
                    float error=palm.distance(last.palm(r.id).lerp(target.palm(r.id),f));
                    if (!(error<.044f)) throw new AssertionError("palm drift " + r.id + " " + error);
                    worst=Math.max(worst,error);
                }
            }
            last=current;
        }
        return worst;
    }

    static void run() {
        float worst = 0;
        for (var r : RODS) for (boolean left : new boolean[]{false,true})
            for (boolean crouched : new boolean[]{false,true})
                worst=Math.max(worst,checkTurns(r,left,crouched));
        System.out.println("CLOUDFISHING_TURNS PASS maxPalmOffset="+worst);
        int count=0;
        for (var r:RODS) for(boolean left:new boolean[]{false,true})
        for(boolean crouched:new boolean[]{false,true}) for(int pitch:new int[]{-90,-36,0,37,90})
        for(int end=0;end<=RodMotion.CAST_TICKS+1;end++) {
            var motion=new RodMotion(r.id);
            var start = sample(r,left,pitch,crouched,motion);
            for(int t=1;t<=end;t++){
                motion.advance(t,0,0,false,false,false,false,false);
                sample(r,left,pitch,crouched,motion);
            }
            var before=sample(r,left,pitch,crouched,motion);
            int shape = motion.tip();
            boolean released = motion.payout() > 0;
            motion.retrieve();
            if (motion.tip()!=shape || motion.primingLine()) throw new AssertionError("reel first model");
            if(!sample(r,left,pitch,crouched,motion).equals(before)) throw new AssertionError("reel first pose");
            float angle=motion.lift();
            for(int t=1;t<=RodMotion.RETRIEVE_TICKS;t++){
                if(!motion.wind() || motion.rest()<0 || motion.rest()>1 || (!released && motion.payout()!=0))
                    throw new AssertionError("early cancel");
                if (end>=RodMotion.CAST_TICKS && Math.abs(motion.lift()-angle)>4.9f) throw new AssertionError("wrist speed");
                angle=motion.lift();
                sample(r,left,pitch,crouched,motion);
                count++;
            }
            if (!sample(r,left,pitch,crouched,motion).equals(start) || motion.wind() || motion.rest()!=1)
                throw new AssertionError("reel last pose");
        }
        System.out.println("CLOUDFISHING_GRIP PASS frames="+count);
    }
}
