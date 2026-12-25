package org.cloudxmc.fishing.manager;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.cloudxmc.fishing.model.WireProjection;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** 承载与玩家手持模型同步的鱼线和钓组。鱼竿本体由玩家物品按当前相机姿态渲染。 */
final class CastDisplay implements AutoCloseable {
    private final TaskScheduler scheduler;
    private final String tackleId;
    final double x,y,z;
    private final AtomicReference<Parts> parts=new AtomicReference<>();
    private record Parts(ItemDisplay line,ItemDisplay bobber) {}
    private static final Parts CLOSED=new Parts(null,null);
    private WireProjection.Span previousLine;
    private boolean previousHanging, previousTurning;

    CastDisplay(TaskScheduler scheduler,String kind,String tier,Location at) {
        this.scheduler=scheduler;

        this.x=at.getX();
        this.y=at.getY();
        this.z=at.getZ();
        this.tackleId="tackle/"+kind+"/"+tier;
    }

    private static ItemStack model(String name) {
        var stack=new ItemStack(Material.PAPER);
        var meta=stack.getItemMeta();
        meta.setItemModel(new NamespacedKey("cloudx_fishing",name));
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

    private void move(ItemDisplay display,Transformation pose,boolean turning) {
        // 物品模型逐帧切换。换角时线和漂同帧到位，平移与水面起伏仍使用一刻插值。
        if (turning != previousTurning) display.setInterpolationDuration(turning ? 0 : 1);
        display.setTransformation(pose);
        display.setInterpolationDelay(0);
    }

    boolean update(Location anchor,WireProjection basis,WireProjection.Span wire,
                   Vector3f bobber,boolean hanging,boolean turning) {
        Parts current=parts.get();
        if(current==CLOSED||!TaskScheduler.owns(anchor))return false;
        if(current!=null&&(!owned(current.line)||!owned(current.bobber)))return false;
        if(wire.equals(previousLine)&&hanging==previousHanging&&turning==previousTurning)return true;

        var leader=new Transformation(wire.offset(),basis.rotation(),wire.scale(),new Quaternionf());
        String markerId=hanging?tackleId:"float";
        float size=hanging?1f:.78f*Math.min(1f,wire.length()/.65f);
        var markerPose=new Transformation(bobber,new Quaternionf(),new Vector3f(size),new Quaternionf());
        if(current==null) {
            var lineDisplay=spawn(anchor,wireModel(wire),leader);
            ItemDisplay bobberDisplay=null;
            boolean published=false;
            try {
                bobberDisplay=spawn(anchor,model(markerId),markerPose);
                if(!owned(lineDisplay)||!owned(bobberDisplay))return false;
                published=parts.compareAndSet(null,new Parts(lineDisplay,bobberDisplay));
                if(!published)return false;
            } finally {
                if(!published) {
                    remove(lineDisplay);
                    if(bobberDisplay!=null)remove(bobberDisplay);
                }
            }
        } else {
            if(previousHanging!=hanging)current.bobber.setItemStack(model(markerId));
            if(previousLine==null||wire.taut()!=previousLine.taut()||wire.gauge()!=previousLine.gauge())
                current.line.setItemStack(wireModel(wire));
            move(current.line,leader,turning);
            move(current.bobber,markerPose,turning);
        }
        previousTurning=turning;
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
        for(var entity:new ItemDisplay[]{current.line,current.bobber})
            if(entity!=null)scheduler.later(entity,entity::remove);
    }

    @Override
    public void close() {
        Parts current=parts.getAndSet(CLOSED);
        if(current==null||current==CLOSED)return;
        remove(current.line);
        remove(current.bobber);
    }
}
