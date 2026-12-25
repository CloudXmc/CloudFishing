package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.RodMotion;
import org.cloudxmc.fishing.model.LineProjection;
import org.joml.Vector3f;

final class ProjectionChecks {
    private ProjectionChecks() {}

    private static void checkRetrieval(String rod,boolean left,int end) {
        var motion = new RodMotion(rod);
        var target = new Vector3f(.8f,-1.6f,15);
        var tip = CastPose.at(new Vector3f(),0,5,left,rod,0).tip();
        int wheel = 0, released = 0, recalled = 0;
        for (int t=1;t<=end;t++) {
            motion.advance(t,0,0,false,false,false,false,false);
            int delta = Math.floorMod(wheel - motion.wheel(),12);
            if (delta > 2 || (t < 8 && delta != 0)) throw new AssertionError("release direction");
            released += delta;
            wheel = motion.wheel();
        }
        if (end >= RodMotion.CAST_TICKS && released != (rod.equals("pole") ? 0 : 12))
            throw new AssertionError("full turn");
        float distance = motion.payout();
        var from = LineProjection.travel(tip,target,distance,false);
        motion.retrieve();
        if (motion.payout()!=distance || !LineProjection.travel(tip,from,1,true).equals(from))
            throw new AssertionError("retrieval jumped");
        for (int t=1;t<=RodMotion.RETRIEVE_TICKS;t++) {
            if (!motion.wind() || motion.payout() >= distance) throw new AssertionError("wind");
            distance = motion.payout();
            int delta = Math.floorMod(motion.wheel()-wheel,12);
            if (delta > 2) throw new AssertionError("wind direction");
            recalled += delta;
            wheel = motion.wheel();
            if(t==4) motion.retrieve();
            var now = CastPose.at(new Vector3f(),t*8,5,left,rod,motion.lift()).tip();
            var bobber = LineProjection.travel(now,from,1-motion.wound(),true);
            var line = LineProjection.connect(now,bobber,55);
            if(t==RodMotion.RETRIEVE_TICKS) {
                if (line!=null || !bobber.equals(now)) throw new AssertionError("tip");
            } else if(line==null || !line.offset().equals(now)
                    || new Vector3f(0,line.length(),0).rotate(line.rotation()).add(now).distance(bobber)>.0001f)
                throw new AssertionError("reel disconnected");
        }
        if (recalled!=released || motion.wind() || distance!=0 || motion.lift()!=0 || motion.wheel()!=0)
            throw new AssertionError("unbalanced line");
    }

    static void run() {
        GripChecks.run();
        int count = 0;
        for (var rod : FishingSettings.TYPES) for (boolean left : new boolean[]{false,true}) {
            for (int period=1;period<=10;period++) {
                var motion=new RodMotion(rod);
                boolean locked=!motion.telescopic();
                if (motion.payout()!=0) throw new AssertionError("cast");
                float previous=0;
                for(int age=1;age<=65;age+=period) {
                    String sound=motion.advance(age,age/4,age,age>31,age>20,false,false,false);
                    if ((!locked || age<4) && motion.payout()!=0) throw new AssertionError("early line");
                    if (motion.payout()<previous || motion.payout()>1) throw new AssertionError("retracted");
                    if ("rod_lock".equals(sound)) locked=true;
                    if (period == 1) {
                        int release = 8;
                        if ((age >= release) != (motion.payout() > 0)) throw new AssertionError("release");
                        if (age == release && motion.payout() > .07f) throw new AssertionError("first jump");
                        if (motion.payout()-previous > .22f) throw new AssertionError("payout jump");
                        if (motion.telescopic() && age < 5 && motion.tip() != 6+age) throw new AssertionError("extension");
                    }
                    previous=motion.payout();
                }
                if (motion.payout()!=1) throw new AssertionError("incomplete");
            }
            for (int end : new int[]{9,13,17,30}) checkRetrieval(rod,left,end);
            var swing = new RodMotion(rod);
            float[] angles = new float[17];
            int sounds = 0;
            for (int t=0;t<=16;t++) {
                if ("cast".equals(swing.advance(t,0,0,false,false,false,false,false))) sounds++;
                angles[t] = swing.lift();
                if (t<8 && swing.payout()>0) throw new AssertionError("backswing released");
                if (t==5 && swing.drawBack()!=1f) throw new AssertionError("grip");
            }
            if (angles[0]!=0 || angles[5]<30 || angles[9]>=0 || angles[12]<=0 || angles[16]!=0 || sounds!=1)
                throw new AssertionError("cast phases");
            for (int yaw : new int[]{-180,-90,0,45,90,180})
            for (int pitch : new int[]{-90,-45,0,10,45,90})
            for (float lift : new float[]{-7,0,2.8f,10,31,35}) {
                var mount=CastPose.at(new Vector3f(),yaw,pitch,left,rod,lift);
                var tip=mount.tip();
                var camera=new Vector3f(tip).rotateY((float)Math.toRadians(yaw)).rotateX((float)Math.toRadians(-pitch));
                if (camera.z<=0 || (camera.x>0)!=left || !mount.rotation().isFinite()) throw new AssertionError("arm");
                for (int tension : new int[]{0,44,45,100}) {
                    var hook = new Vector3f(.4f,-1.3f,12);
                    var pose = LineProjection.connect(tip, hook, tension);
                    var end = new Vector3f(0,pose.length(),0).rotate(pose.rotation()).add(pose.offset());
                    var sag = new Vector3f(pose.sagScale()/16,0,0).rotate(pose.rotation());
                    if (end.distance(hook) > .0001 || !pose.offset().equals(tip) || sag.y > .0001
                            || pose.taut() != (tension >= 45)) throw new AssertionError("line");
                    count++;
                }
            }
        }
        var zero = new Vector3f();
        if (LineProjection.connect(zero,zero,0)!=null) throw new AssertionError("zero");
        for(int y : new int[]{-1,1}) {
            var pose=LineProjection.connect(new Vector3f(0,y,0),zero,0);
            if (!pose.rotation().isFinite()) throw new AssertionError("vertical");
        }
        System.out.println("CLOUDFISHING_PROJECTION PASS cases="+count);
    }
}
