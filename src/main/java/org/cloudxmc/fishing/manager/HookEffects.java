package org.cloudxmc.fishing.manager;

import org.bukkit.Particle;
import org.bukkit.entity.FishHook;
import org.bukkit.util.Vector;
import org.cloudxmc.fishing.util.TaskScheduler;

/** 仅鱼钩Entity循环调用；不接收玩家实体，只读玩家/游戏的不可变快照。 */
final class HookEffects {
    record Frame(String type,int progress,int tension,boolean surge,int pulse,double playerX,double playerZ){}
    private int age,lastPulse=-1;private boolean bitten;
    void tick(FishHook hook,Frame frame,boolean water){
        age+=2;if(!water||!TaskScheduler.owns(hook))return;var loc=hook.getLocation();var world=loc.getWorld();
        if(frame==null){if(age%40==0)world.spawnParticle(Particle.BUBBLE,loc.clone().subtract(0,.1,0),1,.08,.02,.08,0);return;}
        if(!bitten){bitten=true;hook.setVelocity(new Vector(0,-.09,0));world.spawnParticle(Particle.SPLASH,loc,5,.12,.02,.12,.02);}
        double dx=frame.playerX()-loc.getX(),dz=frame.playerZ()-loc.getZ(),distance=Math.max(1,Math.hypot(dx,dz));
        if(frame.pulse()!=lastPulse){
            if(lastPulse>=0&&frame.type().equals("lure")){
                hook.setVelocity(new Vector(dx/distance*.07,.025,dz/distance*.07));world.spawnParticle(Particle.FISHING,loc,4,.15,.01,.15,0);
            }lastPulse=frame.pulse();
        }
        if(frame.surge()&&age%10==0){
            hook.setVelocity(new Vector(-dx/distance*.045,.02,-dz/distance*.045));world.spawnParticle(Particle.SPLASH,loc,3,.16,.02,.16,.015);
        }else if(age%16==0)world.spawnParticle(Particle.FISHING,loc,2,.1,.01,.1,0);
        if(frame.progress()>=100&&age%12==0)world.spawnParticle(Particle.SPLASH,loc,3,.1,.02,.1,.02);
    }
}
