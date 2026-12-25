package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.*;
import org.cloudxmc.fishing.manager.*;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.cloudxmc.fishing.gui.PracticeMenu;
import java.util.function.Predicate;

/** 从CE取出的旧竿在玩家Entity补齐耐久Lore；事件完成后至少等1tick。 */
public final class RodLoreListener implements Listener {
    private final FishingManager fishing;private final RodService rods;private final TaskScheduler tasks;
    private final java.util.Set<java.util.UUID> pending=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Predicate<Player> reading;
    private final LegacyBaitInventory legacy;
    public RodLoreListener(FishingManager fishing,RodService rods,TaskScheduler tasks) {
        this(fishing,rods,tasks, player -> false);
    }
    public RodLoreListener(FishingManager fishing,RodService rods,TaskScheduler tasks, Predicate<Player> reading) {
        this(fishing, rods, tasks, reading, null);
    }
    public RodLoreListener(FishingManager fishing, RodService rods, TaskScheduler tasks,
                           Predicate<Player> reading, LegacyBaitInventory legacy) {
        this.legacy = legacy;
        this.fishing=fishing;this.rods=rods;this.tasks=tasks;
        this.reading = reading;
    }
    private void refresh(Player p){var id=p.getUniqueId();if(!pending.add(id))return;
        tasks.entity(p,()->{pending.remove(id);if(!p.isOnline()||p.isDead()||reading.test(p)||fishing.active(p))return;
            // 背包数字键、拖动等操作可原位替换手中物品，不一定触发换槽事件。
            fishing.retractVanilla(p, p.getInventory().getHeldItemSlot());
            for(int slot=0;slot<p.getInventory().getSize();slot++){
                var item=p.getInventory().getItem(slot);if(item==null||item.getType().isAir())continue;
                if (item.getType() == org.bukkit.Material.PAPER) {
                    if (legacy != null) {
                        legacy.refreshBait(p, slot, item);
                        continue;
                    }
                    var copy = item.clone();
                    if (rods.styleBait(copy)) p.getInventory().setItem(slot, copy);
                    continue;
                }
                if (item.getType() != org.bukkit.Material.FISHING_ROD || !fishing.special(item)) continue;
                if (legacy != null && !BaitItems.loaded(item).isEmpty()) {
                    var clean = legacy.refund(p, slot, item);
                    // 无空位时连旧竿说明的顺序也不改变，稍后原样重试。
                    if (clean == item) continue;
                    item = clean;
                }
                var updated=rods.initialize(item);if(!updated.equals(item))p.getInventory().setItem(slot,updated);
            }
            fishing.refreshHeld(p);
        },()->pending.remove(id),1,0);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void pickup(org.bukkit.event.entity.EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p) {
            var type = event.getItem().getItemStack().getType();
            if (type == org.bukkit.Material.PAPER || type == org.bukkit.Material.FISHING_ROD) refresh(p);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void swapped(PlayerSwapHandItemsEvent event) { refresh(event.getPlayer()); }
    @EventHandler public void joined(PlayerJoinEvent e){refresh(e.getPlayer());}

    /** 在背包事务前还原参与移动的主手竿，避免将姿态标记带进箱子或留在光标上。 */
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void moveRod(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p) || !TaskScheduler.owns(p)) return;
        if (event.getAction()==InventoryAction.NOTHING || event.getClick()==ClickType.DROP
                || event.getClick()==ClickType.CONTROL_DROP) return;
        var inv=p.getInventory();
        int slot=inv.getHeldItemSlot();
        if (inv.equals(event.getClickedInventory()) && event.getSlot()==slot) {
            var clean=fishing.unmarkHeld(p,event.getCurrentItem());
            if (clean!=null) event.setCurrentItem(clean);
        } else if (event.getHotbarButton()==slot) {
            var clean=fishing.unmarkHeld(p,inv.getItem(slot));
            if (clean!=null) inv.setItem(slot,clean);
        }
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void swim(org.bukkit.event.entity.EntityToggleSwimEvent e) {
        if (!e.isSwimming() && e.getEntity() instanceof Player p) refresh(p);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void glide(org.bukkit.event.entity.EntityToggleGlideEvent e) {
        if (!e.isGliding() && e.getEntity() instanceof Player p) refresh(p);
    }
    /** 事件派发时骑乘关系可能尚未提交。下一刻只检查主手，抛收途中由会话自己更新。 */
    private void pose(Player player) {
        tasks.later(player, () -> {
            if (player.isOnline() && !player.isDead() && !reading.test(player)) fishing.refreshHeld(player);
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void mount(org.bukkit.event.entity.EntityMountEvent e) {
        if (e.getEntity() instanceof Player p) pose(p);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void dismount(org.bukkit.event.entity.EntityDismountEvent e) {
        if (e.getEntity() instanceof Player p) pose(p);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void changed(org.bukkit.event.entity.EntityPoseChangeEvent e) {
        if (e.getEntity() instanceof Player p && TaskScheduler.owns(p)
                && (e.getPose()==org.bukkit.entity.Pose.SNEAKING || p.getPose()==org.bukkit.entity.Pose.SNEAKING))
            pose(p);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void wake(PlayerBedLeaveEvent e) { refresh(e.getPlayer()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void mode(PlayerGameModeChangeEvent e) { refresh(e.getPlayer()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent e){refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void click(InventoryClickEvent e){if(e.getWhoClicked() instanceof Player p)refresh(p);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void drag(InventoryDragEvent e){if(e.getWhoClicked() instanceof Player p)refresh(p);}
    @EventHandler(priority = EventPriority.LOWEST)
    public void close(InventoryCloseEvent e) {
        // 在教程注销窗口前识别只读切页，避免扫描、重写玩家背包。
        if (e.getPlayer() instanceof Player player && !reading.test(player)
                && !PracticeMenu.owns(e.getInventory())) refresh(player);
    }
    @EventHandler public void quit(PlayerQuitEvent e){pending.remove(e.getPlayer().getUniqueId());}
    public void clear(){pending.clear();}
}
