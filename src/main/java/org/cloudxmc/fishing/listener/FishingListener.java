package org.cloudxmc.fishing.listener;

import org.cloudxmc.fishing.manager.FishingManager;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.bukkit.event.*;
import org.bukkit.entity.FishHook;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;

public final class FishingListener implements Listener {
    private final FishingManager manager;
    public FishingListener(FishingManager manager){this.manager=manager;}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void fish(PlayerFishEvent event){
        // 第三方Fake派生事件不作为真实抛竿处理，不依赖mcMMO类。
        if(event.getClass()!=PlayerFishEvent.class)return;
        if(event.getState()==PlayerFishEvent.State.FISHING)manager.cast(event);
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void intercept(PlayerFishEvent event){if(event.getState()!=PlayerFishEvent.State.FISHING)manager.interceptNative(event);}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void enforce(PlayerFishEvent event){manager.enforceNative(event);manager.validateVanillaCatch(event);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void charge(PlayerFishEvent event){
        if (event.getClass() == PlayerFishEvent.class && event.getState() == PlayerFishEvent.State.FISHING) {
            manager.rememberVanilla(event);
        } else manager.chargeVanillaCatch(event);
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void removed(EntityRemoveEvent event) {
        if (event.getEntity() instanceof FishHook hook) manager.hookRemoved(hook);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void move(PlayerMoveEvent event){manager.movement(event);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void interact(PlayerInteractEvent event){
        if (event.getHand() != EquipmentSlot.HAND || !event.getAction().isRightClick()) return;
        var player = event.getPlayer();
        if (!TaskScheduler.owns(player)) return;
        if (manager.active(player)) {
            event.setCancelled(true);
            manager.rightClick(player);
        } else if (manager.retractVanilla(player, player.getInventory().getHeldItemSlot())) {
            event.setCancelled(true);
        }
    }
    @EventHandler public void quit(PlayerQuitEvent event){manager.forget(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void held(PlayerItemHeldEvent event) {
        // 事件触发时主手仍可能指向旧槽，直接检查切换目标。
        if (event.getPreviousSlot() != event.getNewSlot()) manager.held(event.getPlayer(), event.getNewSlot());
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void swap(PlayerSwapHandItemsEvent event){if(manager.active(event.getPlayer()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void drop(PlayerDropItemEvent event){if(manager.active(event.getPlayer()))event.setCancelled(true);}
}
