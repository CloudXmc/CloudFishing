package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.LineProjection;
import org.cloudxmc.fishing.model.RodMotion;
import org.cloudxmc.fishing.model.TackleMotion;
import org.joml.Vector3f;
import java.util.HashSet;

/** 检查实际末环的位移和角度，而非仅检查动画内部的相对抬升量。 */
final class StrokeChecks {
    private StrokeChecks() {}

    private static void check(boolean ok, String kind, String message) {
        if (!ok) throw new AssertionError(kind + " " + message);
    }

    private static int trace(String kind, int pitch, boolean left, boolean crouched) {
        var motion = new RodMotion(kind);
        var eye = new Vector3f(0,crouched ? 1.27f : 1.62f,0);
        var target = new Vector3f(0,.29f,14);
        var tackle = new TackleMotion(motion.drop());
        int apex = 0, wrist = 0, release = 0, primed = 0, bottom = 0, locks = 0;
        double start = 0, last = 0, highest = -90, lowest = 90;
        float far = 0, rear = 0, previousPaid = 0;
        boolean loaded = false, straightened = false, reversed = false;
        int base = motion.telescopic() ? 10 : 5;
        for (int age = 0; age <= RodMotion.CAST_TICKS; age++) {
            String cue = motion.advance(age,0,0,false,false,false,false,false);
            var pose = CastPose.held(eye,0,pitch,0,crouched,left,kind,motion);
            var tip = pose.tip();
            // 过顶后 sin 会折回，按四元数分离俯仰，测量有符号的前后摆角。
            double angle = 90 - Math.toDegrees(2 * Math.atan2(pose.qx(),pose.qw()));
            check(tip.isFinite() && tip.y > 0,kind,"竿尖越界 "+tip);
            var bobber = tackle.sample(tip,target,motion);
            var wire = LineProjection.connect(tip,bobber,0);
            check(wire != null && wire.offset().equals(tip), kind,"末环脱线");
            if (motion.payout()==0) {
                check(tackle.hanging() && Math.abs(wire.length()-motion.drop()) < .00002f,kind,"短线伸缩");
                if (age==0) check(bobber.equals(new Vector3f(tip).sub(0,motion.drop(),0)),kind,"未垂挂");
            } else check(!tackle.hanging(),kind,"已出手仍挂钩");
            if (age == 0) start = angle;
            else check(Math.abs(angle-last) < (pitch==0 ? 16 : 18),kind,"前甩跳变 "+age);
            if (motion.drawBack() == 1) wrist = age;
            if (angle > highest) {
                apex = age;
                highest = angle;
                far = Math.max(far, tip.z);
                rear = tip.z;
            }
            int shape = motion.tip();
            check(shape >= 0 && shape <= base+5,kind,"帧号越界");
            if ("rod_lock".equals(cue)) locks++;
            if (motion.telescopic()) check(shape<6 || shape>10,kind,"出现旧套节帧");
            if (shape == base+3 && release==0) loaded = true;
            if (motion.primingLine()) {
                check(primed==0 && motion.payout()==0 && motion.wheel()==0,kind,"预备帧放线");
                check(tackle.hanging(),kind,"发射前挂钩丢失");
                primed = age;
            }
            if ("cast".equals(cue)) {
                check(release==0 && loaded && primed==age-1 && angle < last
                    && motion.payout()>0 && motion.payout()<.10f,kind,"出手不同步");
                release = age;
            }
            check((release > 0) == (motion.payout() > 0) && motion.payout()>=previousPaid,kind,"放线倒转");
            if (release>0) {
                if (shape==0) straightened = true;
                if (straightened && shape>base+3) reversed = true;
                if (angle < lowest) { lowest = angle; bottom = age; }
            }
            previousPaid = motion.payout();
            last = angle;
        }
        check(locks==0 && wrist+1==apex && apex<release,kind,"抬腕与出手次序");
        check(highest-start>40 && highest<=123 && release<bottom && last-lowest>=0 && last-lowest<18,
                kind,"蓄力或随动幅度 "+highest+" "+start+" "+lowest+" "+last);
        if (pitch==0) {
            check(far-rear>1.4f,kind,"没有实际回摆");
            check(kind.equals("pole") ? rear>0 : rear<0,kind,"过肩抛投");
            check(last-lowest>=8.9,kind,"缺少压竿回正");
        }
        check(reversed && motion.tip()==0 && motion.payout()==1 && motion.wheel()==0,kind,"卸力未完成");
        check(bobberAtRest(tackle,motion,eye,pitch,crouched,left,kind,target),kind,"收线结束姿态");
        return release;
    }

    private static boolean bobberAtRest(TackleMotion tackle, RodMotion motion, Vector3f eye, int pitch,
                                        boolean crouched, boolean left, String kind, Vector3f target) {
        motion.retrieve();
        tackle.retrieve();
        Vector3f last = target;
        float max = -90, end = 0;
        int peak = 0;
        for (int i=1;i<=RodMotion.RETRIEVE_TICKS;i++) {
            check(motion.wind(),kind,"回收意外终止");
            var pose = CastPose.held(eye,0,pitch,0,crouched,left,kind,motion);
            var tip = pose.tip();
            var point = tackle.sample(tip,null,motion);
            end = (float)(90 - Math.toDegrees(2*Math.atan2(pose.qx(),pose.qw())));
            if (end > max) { max = end; peak = i; }
            var wire = LineProjection.connect(tip,point,0);
            check(wire != null && point.distance(last)<1.9f,kind,"收线中断或漂位跳变");
            if (i==RodMotion.RETRIEVE_TICKS)
                check(point.equals(new Vector3f(tip).sub(0,motion.drop(),0)),kind,"末帧悬垂");
            last=point;
        }
        if (pitch==0) check(peak>=5 && peak<=9 && max>end+3,kind,"未先提后落");
        return tackle.hanging() && motion.tip()==0 && motion.wheel()==0;
    }

    private static void reverseAtRelease(String kind, int release) {
        var motion = new RodMotion(kind);
        var free = new RodMotion(kind);
        for (int frame=1; frame<=release; frame++) {
            motion.advance(frame,0,0,false,false,false,false,false);
            free.advance(frame,0,0,false,false,false,false,false);
        }
        var eye = new Vector3f(0,1.62f,0);
        var tip = CastPose.held(eye,0,0,0,false,false,kind,motion).tip();
        float paid = motion.payout();
        motion.retrieve();
        motion.wind();
        free.advance(release+1,0,0,false,false,false,false,false);
        var next = CastPose.held(eye,0,0,0,false,false,kind,motion).tip();
        var forward = CastPose.held(eye,0,0,0,false,false,kind,free).tip();
        check(next.y<tip.y && next.distance(forward)<.06f && motion.payout()<paid,
                kind,"刚出线收竿时急停或继续放线");
    }

    /** 在每个可能的时点收线，检查换向速度和浮漂衔接，不依靠动画内部的进度推断。 */
    private static int interruptions(String kind) {
        int cases = 0;
        for (int pitch : new int[]{-35,0,25,65}) for (int stop=1; stop<=42; stop++) {
            var eye = new Vector3f(0,1.62f,0);
            var target = new Vector3f(0,.28f,14);
            var motion = new RodMotion(kind);
            var tackle = new TackleMotion(motion.drop());
            Vector3f last = null, velocity = null;
            double angle = 0, speed = 0;
            for (int t=0;t<=stop+RodMotion.RETRIEVE_TICKS;t++) {
                if (t<=stop) motion.advance(t,0,0,false,false,false,false,false);
                else {
                    if (t==stop+1) { motion.retrieve(); tackle.retrieve(); }
                    check(motion.wind(),kind,"收线中断");
                }
                var pose = CastPose.held(eye,0,pitch,0,false,false,kind,motion);
                double now = 90 - Math.toDegrees(2*Math.atan2(pose.qx(),pose.qw()));
                var bobber = tackle.sample(pose.tip(),t<=stop ? target : null,motion);
                var delta = last==null ? new Vector3f() : new Vector3f(bobber).sub(last);
                if (t>stop) {
                    check(Math.abs(now-angle-speed)<7,kind,"提竿突变 "+stop+"/"+t);
                    check(delta.distance(velocity)<.85f,kind,"漂位急停 "+stop+"/"+t);
                }
                velocity=delta;
                last=bobber;
                speed=now-angle;
                angle=now;
            }
            cases++;
        }
        return cases;
    }

    static void run() {
        var releases = new HashSet<Integer>();
        int cases = 0, turns = 0;
        for (String kind : FishingSettings.TYPES) {
            turns += interruptions(kind);
            int release = trace(kind,0,false,false);
            check(releases.add(release),kind,"出手节奏重复");
            reverseAtRelease(kind,release);
            for (boolean left : new boolean[]{true,false}) for (boolean crouched : new boolean[]{true,false})
            for (int pitch=-90; pitch<=90; pitch+=5) {
                check(trace(kind,pitch,left,crouched)==release,kind,"视角改变出手时机");
                cases++;
            }
        }
        System.out.println("CLOUDFISHING_STROKE PASS poses="+cases+" interruptions="+turns+" release="+releases);
    }
}
