package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.RodMotion;
import org.cloudxmc.fishing.model.TackleMotion;
import org.cloudxmc.fishing.model.WireProjection;
import org.joml.Vector3f;

/** 逐刻之间按客户端的平移、缩放和四元数插值重建鱼线两个接点。 */
final class WireChecks {
    private WireChecks() {}

    static void run() {
        int samples = 0;
        float worst = 0;
        for (String type : FishingSettings.TYPES) for (boolean left : new boolean[]{false,true})
        for (int pitch : new int[]{-90,-25,0,25,90}) for (int yaw : new int[]{-179,-36,0,55,180})
        for (int stop : new int[]{6,16,19,42}) {
            var motion = new RodMotion(type);
            var tackle = new TackleMotion(motion.drop());
            var basis = new WireProjection(yaw);
            var eye = new Vector3f(2,1.62f,-4);
            var target = new Vector3f(0,-1.33f,14).rotateY((float)Math.toRadians(-yaw)).add(eye);
            Vector3f priorTip = null, priorEnd = null;
            WireProjection.Span prior = null;
            for (int i=0; i<=stop+RodMotion.RETRIEVE_TICKS; i++) {
                if (i <= stop) motion.advance(i,0,0,false,false,false,false,false);
                else {
                    if (i==stop+1) { motion.retrieve(); tackle.retrieve(); }
                    if (!motion.wind()) throw new AssertionError("提前结束");
                }
                float turn = yaw + (i<18 ? 0 : Math.min(i-18,9)*9);
                var pose = CastPose.held(eye,turn,pitch,turn,false,left,type,motion);
                var tip = pose.tip();
                var marker = tackle.sample(tip,i<=stop ? target : null,motion);
                var wire = basis.project(tip,marker,i%2==0 ? 0 : 90);
                if (wire == null || !wire.scale().isFinite() || wire.gauge()<0 || wire.gauge()>27)
                    throw new AssertionError("无效鱼线");
                if (prior!=null) for (int s=0;s<=8;s++) {
                    float f=s/8f;
                    var origin = prior.offset().lerp(wire.offset(),f);
                    var end = prior.scale().lerp(wire.scale(),f).rotate(basis.rotation()).add(origin);
                    var error = Math.max(origin.distance(new Vector3f(priorTip).lerp(tip,f)),
                            end.distance(new Vector3f(priorEnd).lerp(marker,f)));
                    if (!(error<.00003f)) throw new AssertionError(type+" 插值断线 "+i+" "+error);
                    worst = Math.max(worst,error);
                    samples++;
                }
                prior = wire;
                priorTip = tip;
                priorEnd = marker;
            }
        }
        var basis = new WireProjection(0);
        var zero = new Vector3f();
        if (basis.project(zero,zero,0)==null || basis.project(zero,new Vector3f(Float.NaN),0)!=null
                || basis.project(zero,new Vector3f(0,0,81),0)!=null) throw new AssertionError("线长边界");
        var scale = basis.project(zero,new Vector3f(0,0,10),0).scale();
        var forward = new Vector3f(1,1,1).normalize().rotate(basis.rotation());
        if (forward.distance(new Vector3f(0,0,1))>.00001f || !scale.equals(new Vector3f(10f/(float)Math.sqrt(3)),.00001f))
            throw new AssertionError("对角线抛投轴 "+forward);
        System.out.println("CLOUDFISHING_WIRE PASS samples="+samples+" gap="+worst+" forward="+forward);
    }
}
