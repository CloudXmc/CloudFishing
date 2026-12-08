package org.cloudxmc.fishing.manager;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerMoveEvent;
import org.cloudxmc.fishing.util.TaskScheduler;

/** 当前玩家Entity独占；短时yaw约束与安全水平拖动，绝不传送玩家。 */
final class FishingMovement {
    private double previousX,previousZ,retreat;private boolean sampled;
    private float lockedYaw;private boolean locked;private int revision=-1,lastTurn,alternations;
    boolean backward(Player player,FishingSession.HookView hook){
        var loc=player.getLocation();boolean success=false;
        if(sampled&&hook!=null){
            double dx=loc.getX()-previousX,dz=loc.getZ()-previousZ,hx=hook.x()-loc.getX(),hz=hook.z()-loc.getZ(),distance=Math.max(.01,Math.hypot(hx,hz));
            double away=-(dx*hx+dz*hz)/distance;
            if(away>.002&&Math.hypot(dx,dz)<1)retreat+=away;else if(away<-.01)retreat=Math.max(0,retreat+away);
            success=retreat>=.22;
        }
        previousX=loc.getX();previousZ=loc.getZ();sampled=true;return success;
    }
    void update(FishingSession session){
        var game=session.game;var encounter=game.encounter();var p=session.player;
        if(encounter.revision()!=revision){revision=encounter.revision();retreat=0;alternations=0;lastTurn=0;
            locked=encounter.kind()==4&&session.config.cameraLock();lockedYaw=p.getLocation().getYaw();}
        if(!encounter.active())locked=false;
        if(encounter.kind()==4&&session.config.forwardDrag()&&game.age()%4<session.config.period())drag(p,session.hookView.get(),p.isSneaking()?.025:.09);
    }
    void move(PlayerMoveEvent event){
        if(!locked)return;var to=event.getTo();float delta=(to.getYaw()-lockedYaw)%360;if(delta>180)delta-=360;if(delta<-180)delta+=360;
        if(Math.abs(delta)>=3){int direction=delta>0?1:-1;if(lastTurn!=0&&direction!=lastTurn)alternations++;lastTurn=direction;}
        if(alternations>=2){locked=false;return;}
        // 只约束横向，保留抬头、后退与全部原坐标。
        var constrained=to.clone();constrained.setYaw(lockedYaw);event.setTo(constrained);
    }
    boolean struggled(Player p){return alternations>=2||!locked&&p.isSneaking();}
    private void drag(Player p,FishingSession.HookView hook,double speed){
        if(hook==null||!p.isOnGround()||p.isInsideVehicle()||p.isFlying()||p.isGliding())return;
        var loc=p.getLocation();if(!loc.getWorld().getUID().equals(hook.world()))return;
        double dx=hook.x()-loc.getX(),dz=hook.z()-loc.getZ(),distance=Math.hypot(dx,dz);if(distance<2)return;
        var next=loc.clone().add(dx/distance*.5,0,dz/distance*.5);var head=next.clone().add(0,1,0);var below=next.clone().subtract(0,.2,0);
        if(!TaskScheduler.owns(next)||!TaskScheduler.owns(head)||!TaskScheduler.owns(below)||!next.getBlock().isPassable()||!head.getBlock().isPassable()||!below.getBlock().getType().isSolid())return;
        var velocity=p.getVelocity();velocity.setX(Math.clamp(velocity.getX()+dx/distance*speed,-.18,.18));velocity.setZ(Math.clamp(velocity.getZ()+dz/distance*speed,-.18,.18));p.setVelocity(velocity);
    }
}
