package org.cloudxmc.fishing.manager;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.cloudxmc.fishing.model.WireProjection;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** 竿、线、漂共用出生点和插值时钟。竿的模型原点就是末环。 */
final class CastDisplay implements AutoCloseable {
    private final TaskScheduler scheduler;
    private final String tackleId, rodId;
    final double x,y,z;
    private final AtomicReference<Parts> parts=new AtomicReference<>();
    private record Parts(ItemDisplay rod,ItemDisplay line,ItemDisplay bobber) {}
    private static final Parts CLOSED=new Parts(null,null,null);
    private WireProjection.Span previousLine;
    private boolean previousHanging;
    private CastPose previousRod;
    private int lastTip, lastWheel;

    CastDisplay(TaskScheduler scheduler,String kind,String tier,Location at) {
        this.scheduler=scheduler;

        this.x=at.getX();
        this.y=at.getY();
        this.z=at.getZ();
        this.rodId="cast/"+kind+"/"+tier;
        this.tackleId="tackle/"+kind+"/"+tier;
    }

    private static ItemStack model(String name) {
        var stack=new ItemStack(Material.PAPER);
        var meta=stack.getItemMeta();
        meta.setItemModel(new NamespacedKey("cloudx_fishing",name));
        stack.setItemMeta(meta);
        return stack;
    }

    // 只给外观帧，展示物没有玩家竿的身份、耐久、签名或交易数据。
    private ItemStack rodModel(int tip, int wheel) {
        var stack=model(rodId);
        var meta=stack.getItemMeta();
        var data=meta.getCustomModelDataComponent();
        data.setFloats(List.of(0f,210f+tip,210f+wheel));
        meta.setCustomModelDataComponent(data);
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack wireModel(WireProjection.Span wire) {
        var item=model(wire.taut()?"leader_taut":"leader");
        var meta=item.getItemMeta();
        var data=meta.getCustomModelDataComponent();
        data.setFloats(List.of((float)wire.gauge()));
        meta.setCustomModelDataComponent(data);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemDisplay spawn(Location anchor,ItemStack item,Transformation pose) {
        return anchor.getWorld().spawn(anchor,ItemDisplay.class,d->{
            d.setPersistent(false);
            d.setGravity(false);
            d.setInvulnerable(true);
            d.setRotation(0,0);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setItemStack(item);
            d.setInterpolationDuration(1);
            d.setTransformation(pose);
        });
    }

    private static boolean owned(ItemDisplay display) {
        return TaskScheduler.owns(display)&&display.isValid();
    }

    private static void move(ItemDisplay display,Transformation pose) {
        display.setTransformation(pose);
        display.setInterpolationDelay(0);
    }

    boolean update(Location anchor, CastPose pose, int tip, int wheel, WireProjection basis,
                   WireProjection.Span wire, Vector3f bobber, boolean hanging) {
        Parts current=parts.get();
        if(current==CLOSED || !TaskScheduler.owns(anchor)) return false;
        if(current!=null && (!owned(current.rod)||!owned(current.line)||!owned(current.bobber))) return false;
        if(current!=null && (tip!=lastTip || wheel!=lastWheel)) {
            current.rod.setItemStack(rodModel(tip,wheel));
        }
        lastTip=tip;
        lastWheel=wheel;
        if(pose.equals(previousRod) && wire.equals(previousLine) && hanging==previousHanging) return true;

        // 只插值同一个末环坐标。即使竿在两刻之间旋转，局部原点也不会偏离鱼线。
        var shaft=new Transformation(wire.offset(),pose.rotation(),new Vector3f(pose.scale()),new Quaternionf());
        var leader=new Transformation(wire.offset(),basis.rotation(),wire.scale(),new Quaternionf());
        String markerId=hanging?tackleId:"float";
        float size=hanging?1f:.78f*Math.min(1f,wire.length()/.65f);
        var markerPose=new Transformation(bobber,new Quaternionf(),new Vector3f(size),new Quaternionf());
        if(current==null) {
            var rodDisplay=spawn(anchor,rodModel(tip,wheel),shaft);
            ItemDisplay lineDisplay=null, bobberDisplay=null;
            boolean published=false;
            try {
                if(!owned(rodDisplay) || parts.get()==CLOSED) return false;
                lineDisplay=spawn(anchor,wireModel(wire),leader);
                if(!owned(lineDisplay) || parts.get()==CLOSED) return false;
                bobberDisplay=spawn(anchor,model(markerId),markerPose);
                if(!owned(rodDisplay)||!owned(lineDisplay)||!owned(bobberDisplay))return false;
                published=parts.compareAndSet(null,new Parts(rodDisplay,lineDisplay,bobberDisplay));
                if(!published)return false;
            } finally {
                if(!published) {
                    remove(rodDisplay);
                    remove(lineDisplay);
                    if(bobberDisplay!=null)remove(bobberDisplay);
                }
            }
        } else {
            if(previousHanging!=hanging)current.bobber.setItemStack(model(markerId));
            if(previousLine==null||wire.taut()!=previousLine.taut()||wire.gauge()!=previousLine.gauge())
                current.line.setItemStack(wireModel(wire));
            // 浮漂随水面上下移动时，静止竿不重复重置客户端插值。
            // 末环移动时竿和线仍在同一刻提交。
            if (!pose.equals(previousRod)) move(current.rod,shaft);
            move(current.line,leader);
            move(current.bobber,markerPose);
        }
        previousRod=pose;
        previousHanging=hanging;
        previousLine=wire;
        return true;
    }

    private void remove(ItemDisplay display) {
        if(display==null)return;
        if(TaskScheduler.owns(display))display.remove();
        else scheduler.later(display,display::remove);
    }

    /** 退休回调只撤销引用。实际移除由各实体所有者执行。 */
    void retire() {
        Parts current=parts.getAndSet(CLOSED);
        if(current==null||current==CLOSED)return;
        for(var entity:new ItemDisplay[]{current.rod,current.line,current.bobber})
            if(entity!=null)scheduler.later(entity,entity::remove);
    }

    @Override
    public void close() {
        Parts current=parts.getAndSet(CLOSED);
        if(current==null||current==CLOSED)return;
        remove(current.rod);
        remove(current.line);
        remove(current.bobber);
    }
}
