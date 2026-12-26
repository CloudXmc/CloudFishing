package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.model.CastAim;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.RodMotion;
import org.joml.Vector3f;

final class CastAimChecks {
    static void run() {
        int frames = 0;
        for (var kind : new String[]{"iso","pole","surf","lure","fly"}) {
            checkFishing(kind);
            for (boolean seated : new boolean[]{false,true}) {
                var aim = new CastAim();
                var motion = new RodMotion(kind);
                for (int i=1; i<50; i++) motion.advance(i,0,0,false,false,false,false,false);
                aim.update(179,0,179);
                var rest = sample(aim,kind,motion,seated);
                CastPose last = rest;
                for (int t=0; t<100; t++) {
                    float yaw = t < 40 ? (t%2==0 ? -179 : 177) : -121;
                    float pitch = t < 40 ? t%3-1 : -24;
                    aim.update(yaw,pitch,179);
                    var pose = sample(aim,kind,motion,seated).follow(last,kind);
                    if (t<40 && !rest.equals(pose)) throw new AssertionError("camera jitter");
                    if (pose.palm(kind).distance(rest.palm(kind))>.00001f) throw new AssertionError("grip");
                    if (t>=40 && pose.tip().distance(last.tip())>1.35f) throw new AssertionError("turn jump");
                    if (t>75 && !last.equals(pose)) throw new AssertionError("did not settle");
                    last = pose;
                    frames++;
                }
                if (Math.abs(Math.IEEEremainder(aim.yaw()+121,360))>3 || Math.abs(aim.pitch()+24)>2) throw new AssertionError("missed turn");
            }
        }
        System.out.println("CLOUDFISHING_AIM PASS frames="+frames);
    }

    private static void checkFishing(String kind) {
        var motion = new RodMotion(kind);
        for (int t=1; t<=50; t++) motion.advance(t,0,0,false,false,false,false,false);
        float previous = motion.lift(), peak = 0, maxStep = 0;
        int progress = 0;
        for (int t=51; t<=170; t++) {
            if (t==54 || t>=80 && t<100 && t%2==0) progress++;
            motion.advance(t,progress,t%4<2?26:27,false,true,false,false,false);
            float angle = motion.lift();
            maxStep = Math.max(maxStep,Math.abs(angle-previous));
            peak = Math.max(peak,angle);
            if (t>128 && motion.tip()!=1 && motion.tip()!=2) throw new AssertionError("tension response");
            previous = angle;
        }
        if (maxStep>.43f || peak<1f || previous!=0f) throw new AssertionError("fight "+kind+" "+maxStep+" "+peak+" "+previous);
        System.out.println("FIGHT "+kind+" maxStep="+maxStep+" peak="+peak);
    }

    private static CastPose sample(CastAim a,String kind,RodMotion motion,boolean seated) {
        return CastPose.casting(new Vector3f(),a.yaw(),a.pitch(),a.body(),seated,false,false,kind,motion);
    }
}
