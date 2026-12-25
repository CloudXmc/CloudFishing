package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.RodMotion;
import org.joml.Vector3f;

/** 以模型握点及套节底端作独立参照，覆盖转头、潜行、出线前取消及完整回收。 */
final class GripChecks {
    private GripChecks() {}

    private record Rod(String id, float length, float folded, float seat, float base, float guideX, float end) {}
    private static final Rod[] RODS = {
        new Rod("lure",2.10f,2.10f,.1148f,.18312f,-.010206f,-.00364f),
        new Rod("fly",2.74f,2.74f,.108f,.16281f,.009746325f,-.00351f),
        new Rod("surf",3.90f,1.48f,.1455f,.2283f,.0140421f,-.0039f),
        new Rod("pole",4.50f,1.28f,.0897f,.16302f,0,.00156f),
        new Rod("iso",5.30f,1.38f,.12236f,.19404f,.010535f,-.00364f)
    };

    private static CastPose sample(Rod r, boolean left, float pitch, boolean crouched, RodMotion motion) {
        float home = motion.rest();
        var eye = new Vector3f(-2.2f,1.52f,1.08f);
        var pose = CastPose.held(eye,-173,pitch,125,crouched,left,r.id,motion.lift(),motion.drawBack(),home);
        var at = pose.handleOrigin(r.id,home);
        var q = pose.rotation();
        var scale = pose.shaftScale(r.id,home).div(pose.scale());
        var palm = new Vector3f(r.guideX,r.seat-r.length-r.end,0).rotate(q).add(at);
        var local = palm.sub(eye).rotateY((float)Math.toRadians(125));
        if (local.y>-.74 || local.y<-.83 || (local.x>0)!=left || Math.abs(Math.abs(local.x)-.36f)>.03
                || local.z<.01 || local.z>.30 || !local.isFinite()) throw new AssertionError("grip "+local);
        var joint = new Vector3f(r.guideX,r.base-r.length-r.end,0);
        var armEnd = new Vector3f(joint).rotate(q).add(at);
        var shaftStart = new Vector3f(joint).mul(scale).rotate(q).add(pose.tip());
        if (armEnd.distance(shaftStart)>.00002f || Math.abs(scale.x-1)>.000001 || Math.abs(scale.z-1)>.000001 || scale.y<=0 || scale.y>1.000001)
            throw new AssertionError("seam "+r.id+" gap="+armEnd.distance(shaftStart)+" "+scale);
        if (home==1 && Math.abs(at.distance(pose.tip())-(r.length-r.folded))>.00002f)
            throw new AssertionError("folded");
        return pose;
    }

    static void run() {
        int count=0;
        for (var r:RODS) for(boolean left:new boolean[]{false,true})
        for(boolean crouched:new boolean[]{false,true}) for(int pitch:new int[]{-90,-36,0,37,90})
        for(int end:new int[]{0,1,3,5,7,8,11,17,47}) {
            var motion=new RodMotion(r.id);
            var start = sample(r,left,pitch,crouched,motion);
            for(int t=1;t<=end;t++){
                motion.advance(t,0,0,false,false,false,false,false);
                sample(r,left,pitch,crouched,motion);
            }
            var before=sample(r,left,pitch,crouched,motion);
            motion.retrieve();
            if(!sample(r,left,pitch,crouched,motion).equals(before)) throw new AssertionError("reel first pose");
            float last=motion.rest(), angle=motion.lift();
            for(int t=1;t<=RodMotion.RETRIEVE_TICKS;t++){
                if(!motion.wind() || motion.rest()<last || motion.rest()>1 || (end<8 && motion.payout()!=0))
                    throw new AssertionError("early cancel");
                if (end>=17 && Math.abs(motion.lift()-angle)>1.18f) throw new AssertionError("wrist speed");
                last=motion.rest();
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
