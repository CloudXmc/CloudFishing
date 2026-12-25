package org.cloudxmc.fishing.manager;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MainHand;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.CastPose;
import org.cloudxmc.fishing.model.RodMotion;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.joml.Vector3f;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** 只跟踪实际选中的主手特殊竿。待机与抛收共用世界投影，切换相机时无需读取客户端设置。 */
final class HeldRods implements AutoCloseable {
    private final ConfigurationManager config;
    private final CraftEngineAccess ce;
    private final RodService rods;
    private final TaskScheduler tasks;
    private final ConcurrentMap<UUID, Held> selected = new ConcurrentHashMap<>();
    private volatile boolean closed;

    HeldRods(ConfigurationManager config, CraftEngineAccess ce, RodService rods, TaskScheduler tasks) {
        this.config = config;
        this.ce = ce;
        this.rods = rods;
        this.tasks = tasks;
    }

    private static boolean eligible(Player p) {
        return p.isOnline() && !p.isDead() && p.getGameMode()!=GameMode.SPECTATOR && !p.isInvisible()
                && !p.isGliding() && !p.isSwimming() && !p.isSleeping() && !p.isInsideVehicle();
    }

    /** 装入会话前撤下待机任务，同一次交接不写入物品。 */
    CastDisplay take(Player p, FishingSettings.Rod rod, ItemStack original) {
        Held prior = selected.remove(p.getUniqueId());
        if (prior != null) {
            prior.cancel();
            if (rod.equals(prior.rod) && original.equals(prior.marked) && prior.display.near(p.getEyeLocation()))
                return prior.display;
            prior.display.close();
        }
        return new CastDisplay(tasks,rod.type(),rod.tier(),p.getLocation());
    }

    boolean showing(Player p, ItemStack rod) {
        var held = selected.get(p.getUniqueId());
        return held != null && held.marked.equals(rod);
    }

    void refresh(Player p) {
        if (closed || !TaskScheduler.owns(p)) return;
        var item = p.getInventory().getItemInMainHand();
        if (showing(p,item)) return;
        stop(p);
        if (!config.current().enabled() || !eligible(p) || item.getType()!=Material.FISHING_ROD) return;
        var rod = config.current().rods().get(ce.id(item));
        if (rod == null || item.getAmount()!=1 || rods.remaining(item)<=0 || rods.identity(item).isEmpty()) return;
        hold(p,rod,new CastDisplay(tasks,rod.type(),rod.tier(),p.getLocation()));
    }

    /** 只有展示成功且槽位仍为同一物品才隐藏手持。生成事件中的第三方改动必须保留。 */
    boolean hold(Player p, FishingSettings.Rod rod, CastDisplay display) {
        var id = p.getUniqueId();
        boolean installed = false;
        try {
            if (closed || !config.current().enabled() || !eligible(p) || selected.containsKey(id)) return false;
            var inv = p.getInventory();
            int slot = inv.getHeldItemSlot();
            var item = inv.getItemInMainHand().clone();
            if (item.getType()!=Material.FISHING_ROD || !rod.id().equals(ce.id(item))) return false;
            var copy = item.clone();
            if (!RodPresentation.markIdle(copy)) return false;
            var held = new Held(p,slot,rod,copy,display);
            if (!held.draw(p.getEyeLocation()) || closed || !tasks.active() || slot!=inv.getHeldItemSlot()
                    || !item.equals(inv.getItemInMainHand()) || selected.putIfAbsent(id,held)!=null) return false;
            try {
                if (!copy.equals(item)) inv.setItemInMainHand(copy.clone());
                held.task=tasks.entity(p,held::tick,held::retired,1,1);
                installed = !closed && tasks.active() && selected.get(id)==held;
                return installed;
            } finally {
                if (!installed) {
                    selected.remove(id,held);
                    held.cancel();
                    held.clear();
                }
            }
        } finally {
            if (!installed) display.close();
        }
    }

    /** 仅剥离仍属于这把竿的待机标志。更名、修理等操作写入的其他字段原样保留。 */
    ItemStack unmark(Player p, ItemStack item) {
        var held = selected.get(p.getUniqueId());
        return held == null ? null : held.clean(item);
    }

    void stop(Player p) {
        var held=selected.remove(p.getUniqueId());
        if (held!=null) held.dispose();
    }

    private final class Held {
        final Player player;
        final UUID id;
        final int slot;
        final FishingSettings.Rod rod;
        final ItemStack marked;
        final RodMotion motion;
        final String identity;
        private Location lastEye;
        private float lastBodyYaw;
        private boolean lastCrouched, lastLeft, turning;
        volatile CastDisplay display;
        volatile TaskScheduler.Handle task;

        Held(Player player,int slot,FishingSettings.Rod rod,ItemStack marked,CastDisplay display) {
            this.player=player;
            this.id=player.getUniqueId();
            this.slot=slot;
            this.rod=rod;
            this.marked=marked;
            this.motion=new RodMotion(rod.type());
            this.identity=rods.identity(marked);
            this.display=display;
        }

        boolean draw(Location eye) {
            var d=display;
            float yaw=player.getBodyYaw();
            boolean crouched=player.isSneaking(), left=player.getMainHand()==MainHand.LEFT;
            // 水平转头也要转腕。单独抬头不改变待机角度，让短线保持铅垂。
            if (!turning && lastEye!=null && lastEye.getX()==eye.getX() && lastEye.getY()==eye.getY()
                    && lastEye.getZ()==eye.getZ() && lastBodyYaw==yaw && lastEye.getYaw()==eye.getYaw()
                    && lastCrouched==crouched
                    && lastLeft==left && d.holding()) return true;
            lastEye=eye;
            lastBodyYaw=yaw;
            lastCrouched=crouched;
            lastLeft=left;
            var local=new Vector3f((float)(eye.getX()-d.x),(float)(eye.getY()-d.y),(float)(eye.getZ()-d.z));
            var pose=CastPose.held(local,eye.getYaw(),eye.getPitch(),yaw,crouched,left,rod.type(),motion);
            var visible = d.follow(pose);
            turning = !visible.equals(pose);
            return d.hold(eye,visible);
        }

        void tick() {
            if (selected.get(id)!=this) return;
            var inv=player.getInventory();
            if (closed || !eligible(player) || !config.current().enabled() || slot!=inv.getHeldItemSlot()
                    || !marked.equals(inv.getItemInMainHand())) {
                if (selected.remove(id,this)) dispose();
                return;
            }
            var eye=player.getEyeLocation();
            // 行走越过锚点或跨世界时重新建立本地展示，旧实体归原所有者移除。
            if (!display.near(eye)) {
                var old=display;
                display=new CastDisplay(tasks,rod.type(),rod.tier(),player.getLocation());
                old.close();
            }
            if (!draw(eye) || closed || selected.get(id)!=this) {
                if (selected.remove(id,this)) dispose();
                else display.close();
            }
        }

        ItemStack clean(ItemStack item) {
            if (item==null || item.getType()!=Material.FISHING_ROD || identity.isEmpty()
                    || !RodPresentation.idleMarker(item) || !identity.equals(rods.identity(item))) return null;
            var copy=item.clone();
            return RodPresentation.clearMarker(copy) ? copy : null;
        }

        void clear() {
            if (!TaskScheduler.owns(player)) return;
            var inv=player.getInventory();
            for (int i=0;i<inv.getSize();i++) {
                var item=clean(inv.getItem(i));
                if (item!=null) {
                    inv.setItem(i,item);
                    return;
                }
            }
            var cursor=clean(player.getItemOnCursor());
            if (cursor!=null) player.setItemOnCursor(cursor);
        }

        void retired() {
            if (selected.remove(id,this)) display.retire();
        }

        void cancel() {
            var handle=task;
            if (handle!=null) handle.cancel();
        }

        void dispose() {
            cancel();
            display.close();
            clear();
        }
    }

    void reset(java.util.function.Consumer<Player> resume) {
        for (var h:selected.values()) tasks.player(h.player,()->{
            if (selected.remove(h.id,h)) {
                h.dispose();
                tasks.later(h.player,()->resume.accept(h.player));
            }
        });
    }

    @Override public void close() {
        closed=true;
        for (var h:selected.values()) if(selected.remove(h.id,h)) h.dispose();
    }
}
