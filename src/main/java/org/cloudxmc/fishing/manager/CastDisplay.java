package org.cloudxmc.fishing.manager;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.LineProjection;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** 固定竿最多三个、伸缩竿最多四个非持久展示。所有模型使用同一出生坐标，局部变换不移动实体。 */
final class CastDisplay implements AutoCloseable {
    private final TaskScheduler scheduler;
    private final String kind, rodId, gripId;
    private final AtomicReference<Parts> parts = new AtomicReference<>();
    private record Parts(ItemDisplay rod, ItemDisplay grip, ItemDisplay line, ItemDisplay bobber) {}
    private static final Parts CLOSED = new Parts(null,null,null,null);
    private int lastTip = -1, lastWheel = -1;
    private CastPose previousRod;
    private LineProjection.Pose previousLine;

    CastDisplay(TaskScheduler scheduler, String kind, String tier) {
        this.scheduler = scheduler;
        this.kind = kind;
        boolean split = org.cloudxmc.fishing.model.RodMotion.telescopic(kind);
        String root = "rig/" + kind + "/" + tier;
        rodId = split ? root + "_shaft" : "rod_" + kind + "_" + tier;
        gripId = split ? root + "_grip" : null;
    }

    // 展示物仅携带模型与帧号，不复制可交易的鱼竿、耐久和身份数据。
    private static ItemStack model(String name, int tip, int wheel) {
        var stack = new ItemStack(Material.PAPER);
        var meta = stack.getItemMeta();
        meta.setItemModel(new NamespacedKey("cloudx_fishing", name));
        if (tip >= 0) {
            var data = meta.getCustomModelDataComponent();
            data.setFloats(List.of(0f,210f+tip,210f+wheel));
            meta.setCustomModelDataComponent(data);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemDisplay spawn(Location anchor, ItemStack item, boolean rod, Transformation pose) {
        return anchor.getWorld().spawn(anchor, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setGravity(false);
            d.setInvulnerable(true);
            d.setRotation(0,0);
            d.setItemDisplayTransform(rod ? ItemDisplay.ItemDisplayTransform.FIXED : ItemDisplay.ItemDisplayTransform.NONE);
            d.setItemStack(item);
            d.setInterpolationDuration(1);
            d.setTransformation(pose);
        });
    }

    private static boolean owned(ItemDisplay d) {
        return TaskScheduler.owns(d) && d.isValid();
    }

    private static void move(ItemDisplay d, Transformation pose) {
        d.setTransformation(pose);
        d.setInterpolationDelay(0);
    }

    private Parts open(Location anchor, int tip, int wheel, Transformation shaft, Transformation grip) {
        var rod = spawn(anchor,model(rodId,tip,gripId==null ? wheel : 0),true,shaft);
        ItemDisplay handle = null;
        boolean published = false;
        try {
            if (!owned(rod)) return null;
            if (gripId!=null) {
                handle = spawn(anchor,model(gripId,0,wheel),true,grip);
                if (!owned(handle)) return null;
            }
            var group = new Parts(rod,handle,null,null);
            published = parts.compareAndSet(null,group);
            return published ? group : null;
        } finally {
            if (!published) {
                remove(rod);
                remove(handle);
            }
        }
    }

    boolean update(Location anchor, CastPose pose, float rest, int tip, int wheel, LineProjection.Pose line, Vector3f bobber) {
        Parts current = parts.get();
        if (current == CLOSED || !TaskScheduler.owns(anchor)) return false;
        if (current!=null && (!owned(current.rod) || current.grip!=null && !owned(current.grip))) return false;
        if (!pose.equals(previousRod)) {
            var shaft = new Transformation(pose.tip(),pose.rotation(),pose.shaftScale(kind,rest),new Quaternionf());
            var grip = gripId==null ? null : new Transformation(pose.handleOrigin(kind,rest),pose.rotation(),
                    new Vector3f(pose.scale()),new Quaternionf());
            if (current == null) {
                current = open(anchor,tip,wheel,shaft,grip);
                if (current == null) return false;
                lastTip = tip;
                lastWheel = wheel;
            } else {
                move(current.rod,shaft);
                if (current.grip!=null) move(current.grip,grip);
            }
            previousRod = pose;
        }
        if (lastTip!=tip || current.grip==null && lastWheel!=wheel)
            current.rod.setItemStack(model(rodId,tip,current.grip==null ? wheel : 0));
        if (current.grip!=null && lastWheel!=wheel)
            current.grip.setItemStack(model(gripId,0,wheel));
        lastTip = tip;
        lastWheel = wheel;
        if (line == null) {
            if (current.line == null) return true;
            // 零长度帧让浮漂与线在同一刻缩到末环，再清理整组展示。
            if (!owned(current.line) || !owned(current.bobber)) return false;
            // 最后一次插值沿原线方向缩回，避免零长帧绕回单位旋转而横扫。
            var rotation = previousLine==null ? new Quaternionf() : previousLine.rotation();
            move(current.line,new Transformation(pose.tip(),rotation,new Vector3f(0),new Quaternionf()));
            move(current.bobber,new Transformation(pose.tip(),new Quaternionf(),new Vector3f(0),new Quaternionf()));
            previousLine = null;
            return true;
        }
        if (current.line != null && (!owned(current.line) || !owned(current.bobber))) return false;
        if (line.equals(previousLine)) return true;
        // 线的起点与竿尖逐帧共用同一平移，收至末环前逐渐缩小浮漂。
        var leader = new Transformation(pose.tip(),line.rotation(),
                new Vector3f(line.sagScale(),line.length(),line.thickness()),new Quaternionf());
        var floatPose = new Transformation(bobber,new Quaternionf(),new Vector3f(.78f*Math.min(1f,line.length()/.52f)),new Quaternionf());
        String name = line.taut() ? "leader_taut" : "leader";
        if (current.line == null) {
            var wire = spawn(anchor,model(name,-1,0),false,leader);
            ItemDisplay marker = null;
            boolean published = false;
            try {
                marker = spawn(anchor,model("float",-1,0),false,floatPose);
                if (!owned(wire) || !owned(marker)) return false;
                published = parts.compareAndSet(current,new Parts(current.rod,current.grip,wire,marker));
                if (!published) return false;
            } finally {
                if (!published) {
                    remove(wire);
                    if (marker != null) remove(marker);
                }
            }
        } else {
            if (previousLine == null || line.taut() != previousLine.taut()) current.line.setItemStack(model(name,-1,0));
            move(current.line,leader);
            move(current.bobber,floatPose);
        }
        previousLine = line;
        return true;
    }

    private void remove(ItemDisplay d) {
        if (d == null) return;
        if (TaskScheduler.owns(d)) d.remove();
        else scheduler.later(d,d::remove);
    }

    @Override public void close() {
        Parts current = parts.getAndSet(CLOSED);
        if (current == null || current == CLOSED) return;
        remove(current.line);
        remove(current.bobber);
        remove(current.grip);
        remove(current.rod);
    }
}
