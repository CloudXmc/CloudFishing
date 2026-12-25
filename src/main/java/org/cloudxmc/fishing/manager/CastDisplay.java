package org.cloudxmc.fishing.manager;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.WireProjection;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** 固定竿最多三个、伸缩竿最多四个非持久展示。所有模型使用同一出生坐标，局部变换不移动实体。 */
final class CastDisplay implements AutoCloseable {
    private final TaskScheduler scheduler;
    private final String kind, tackleId, rodId, gripId, heldId;
    final double x, y, z;
    private final java.util.UUID world;
    private boolean idle;
    private final AtomicReference<Parts> parts = new AtomicReference<>();
    private record Parts(ItemDisplay rod, ItemDisplay grip, ItemDisplay line, ItemDisplay bobber) {}
    private static final Parts CLOSED = new Parts(null,null,null,null);
    private int lastTip = -1, lastWheel = -1;
    private CastPose previousRod;
    private WireProjection.Span previousLine;
    private boolean previousHanging;

    CastDisplay(TaskScheduler scheduler, String kind, String tier, Location at) {
        this.scheduler = scheduler;
        this.kind = kind;
        x = at.getX();
        y = at.getY();
        z = at.getZ();
        world = at.getWorld().getUID();
        heldId = "held/" + kind + "/" + tier;
        tackleId = "tackle/" + kind + "/" + tier;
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

    private static ItemStack wireModel(WireProjection.Span wire) {
        var item = model(wire.taut() ? "leader_taut" : "leader",-1,0);
        var meta = item.getItemMeta();
        var data = meta.getCustomModelDataComponent();
        data.setFloats(List.of((float)wire.gauge()));
        meta.setCustomModelDataComponent(data);
        item.setItemMeta(meta);
        return item;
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

    boolean near(Location eye) {
        if (!world.equals(eye.getWorld().getUID())) return false;
        double dx=eye.getX()-x, dy=eye.getY()-y, dz=eye.getZ()-z;
        return dx*dx + dy*dy + dz*dz < 100 && TaskScheduler.owns(new Location(eye.getWorld(),x,y,z));
    }

    private static Transformation shaft(CastPose pose) {
        return new Transformation(pose.tip(),pose.rotation(),new Vector3f(pose.scale()),new Quaternionf());
    }

    /** 待机只有完整竿。进出动作时原地换模型，保留实体编号和插值的上一帧。 */
    boolean hold(Location eye, CastPose pose) {
        var current = parts.get();
        if (current == CLOSED || !near(eye)) return false;
        if (current == null) {
            var at = new Location(eye.getWorld(),x,y,z);
            var rod = spawn(at,model(heldId,-1,0),true,shaft(pose));
            if (!owned(rod) || !parts.compareAndSet(null,new Parts(rod,null,null,null))) {
                remove(rod);
                return false;
            }
        } else {
            if (!owned(current.rod)) return false;
            if (!idle) {
                current.rod.setItemStack(model(heldId,-1,0));
                if (!parts.compareAndSet(current,new Parts(current.rod,null,null,null))) return false;
                remove(current.bobber);
                remove(current.line);
                remove(current.grip);
                previousLine = null;
            }
            if (!pose.equals(previousRod)) move(current.rod,shaft(pose));
        }
        previousRod = pose;
        idle = true;
        return true;
    }

    private Parts open(Parts prior, Location anchor, int tip, int wheel, Transformation shaft) {
        var item=model(rodId,tip,gripId==null ? wheel : 0);
        var rod = prior==null ? spawn(anchor,item,true,shaft) : prior.rod;
        ItemDisplay handle = null;
        boolean published = false;
        try {
            if (!owned(rod)) return null;
            if (gripId!=null) {
                handle = spawn(anchor,model(gripId,0,wheel),true,shaft);
                if (!owned(handle)) return null;
            }
            var group = new Parts(rod,handle,null,null);
            if (prior!=null) {
                rod.setItemStack(item);
            }
            published = parts.compareAndSet(prior,group);
            idle = false;
            return published ? group : null;
        } finally {
            if (!published) {
                if (prior==null) remove(rod);
                remove(handle);
            }
        }
    }

    CastPose follow(CastPose target) {
        return target.follow(previousRod, kind);
    }

    /** 拆分时沿用待机竿的最后一个已发姿态，新部件从同一点开始下一刻的插值。 */
    CastPose firstPose(CastPose fallback) {
        return idle && previousRod!=null ? previousRod : fallback;
    }

    boolean update(Location anchor, CastPose pose, int tip, int wheel, WireProjection basis, WireProjection.Span line,
                   Vector3f bobber, boolean hanging) {
        Parts current = parts.get();
        if (current == CLOSED || !TaskScheduler.owns(anchor)) return false;
        if (current!=null && (!owned(current.rod) || current.grip!=null && !owned(current.grip))) return false;
        if (idle || !pose.equals(previousRod)) {
            // 同一个末环变换驱动握把与竿身，客户端逐帧插值时两件也保持对齐。
            var shaft = shaft(pose);
            if (current == null || idle) {
                current = open(current,anchor,tip,wheel,shaft);
                if (current == null) return false;
                lastTip = tip;
                lastWheel = wheel;
            } else {
                move(current.rod,shaft);
                if (current.grip!=null) move(current.grip,shaft);
            }
            previousRod = pose;
        }
        if (lastTip!=tip || current.grip==null && lastWheel!=wheel)
            current.rod.setItemStack(model(rodId,tip,current.grip==null ? wheel : 0));
        if (current.grip!=null && lastWheel!=wheel)
            current.grip.setItemStack(model(gripId,0,wheel));
        lastTip = tip;
        lastWheel = wheel;
        if (current.line != null && (!owned(current.line) || !owned(current.bobber))) return false;
        if (line.equals(previousLine) && hanging == previousHanging) return true;
        // 由同一对展示实体承载短线挂钩和远处浮漂，交接时只切换模型。
        var leader = new Transformation(line.offset(),basis.rotation(),line.scale(),new Quaternionf());
        String markerId = hanging ? tackleId : "float";
        float size = hanging ? 1f : .78f*Math.min(1f,line.length()/.65f);
        var floatPose = new Transformation(bobber,new Quaternionf(),new Vector3f(size),new Quaternionf());
        if (current.line == null) {
            var wire = spawn(anchor,wireModel(line),false,leader);
            ItemDisplay marker = null;
            boolean published = false;
            try {
                marker = spawn(anchor,model(markerId,-1,0),false,floatPose);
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
            if (previousHanging != hanging) current.bobber.setItemStack(model(markerId,-1,0));
            if (previousLine == null || line.taut() != previousLine.taut() || line.gauge() != previousLine.gauge())
                current.line.setItemStack(wireModel(line));
            move(current.line,leader);
            move(current.bobber,floatPose);
        }
        previousHanging = hanging;
        previousLine = line;
        return true;
    }

    private void remove(ItemDisplay d) {
        if (d == null) return;
        if (TaskScheduler.owns(d)) d.remove();
        else scheduler.later(d,d::remove);
    }

    /** 退休回调只撤销引用。实际移除由各展示实体的所有者执行。 */
    void retire() {
        Parts current = parts.getAndSet(CLOSED);
        if (current == null || current == CLOSED) return;
        for (var entity : new ItemDisplay[]{current.rod,current.grip,current.line,current.bobber})
            if (entity != null) scheduler.later(entity,entity::remove);
    }

    boolean holding() {
        Parts current = parts.get();
        return idle && current != null && current != CLOSED && owned(current.rod);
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
