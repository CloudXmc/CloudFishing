package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.RodMotion;
import org.joml.Vector3f;

/** 以同一个世界姿态核对第一人称的竿身可见范围与第三人称的掌心位置。 */
final class CameraChecks {
    private CameraChecks() {}

    // 将握点到末环的直线裁到 16∶9 视锥，再计算在 1080p 画面中占多少像素。
    private static double pixels(Vector3f start, Vector3f end, int fov) {
        double y = Math.tan(Math.toRadians(fov * .5)), x = y * 16 / 9;
        double low = 0, high = 1;
        double[] a = {start.z-.05,start.z*x-start.x,start.z*x+start.x,start.z*y-start.y,start.z*y+start.y};
        double[] b = {end.z-.05,end.z*x-end.x,end.z*x+end.x,end.z*y-end.y,end.z*y+end.y};
        for (int i=0; i<a.length; i++) {
            if (a[i]<0 && b[i]<0) return 0;
            if (a[i]<0) low = Math.max(low,a[i]/(a[i]-b[i]));
            if (b[i]<0) high = Math.min(high,a[i]/(a[i]-b[i]));
        }
        if (high<=low) return 0;
        var p = new Vector3f(start).lerp(end,(float)low);
        var q = new Vector3f(start).lerp(end,(float)high);
        return Math.hypot(p.x/p.z-q.x/q.z,p.y/p.z-q.y/q.z) * 540/y;
    }

    static void run() {
        int count = 0;
        for (String kind : FishingSettings.TYPES) for (boolean left : new boolean[]{true,false})
        for (boolean sneak : new boolean[]{true,false}) {
            float body = 173;
            var eye = new Vector3f(0,sneak ? 1.27f : 1.62f,0);
            var motion = new RodMotion(kind);
            var home = CastPose.held(eye,body,0,body,sneak,left,kind,motion);
            for (int turn=-50; turn<=50; turn+=5) {
                float yaw = (float)Math.IEEEremainder(body+turn,360);
                var pose = CastPose.held(eye,yaw,0,body,sneak,left,kind,motion);
                if (pose.palm(kind).distance(home.palm(kind))>.00001f)
                    throw new AssertionError("转头带走握把 "+kind+" "+turn);
                float camera = (float)Math.toRadians(yaw);
                var grip = pose.palm(kind).sub(eye).rotateY(camera);
                var tip = pose.tip().sub(eye).rotateY(camera);
                for (int fov : new int[]{30,50,70,90,110}) {
                    if (!(pixels(grip,tip,fov)>=20))
                        throw new AssertionError("平视待机出画 "+kind+" "+turn+" "+fov);
                    count++;
                }
                // 在头和身体不同向时抛收，不能到末帧才突然转回躯干方向。
                var cast = new RodMotion(kind);
                for (int age=1; age<=40; age++) cast.advance(age,0,0,false,false,false,false,false);
                cast.retrieve();
                for (int i=1; i<=RodMotion.RETRIEVE_TICKS; i++) {
                    if (!cast.wind()) throw new AssertionError("收线中断");
                    var next = CastPose.held(eye,yaw,0,body,sneak,left,kind,cast);
                    var axis = new Vector3f(0,1,0).rotate(next.rotation()).rotateY(camera);
                    if (Math.abs(Math.atan2(axis.x,axis.z))>Math.toRadians(16))
                        throw new AssertionError("收线偏离视线 "+kind+" "+turn);
                    if (i==RodMotion.RETRIEVE_TICKS && !next.equals(pose))
                        throw new AssertionError("收线与持竿姿态不一致");
                }
            }
        }
        System.out.println("CLOUDFISHING_CAMERA PASS steadyViews="+count);
    }
}
