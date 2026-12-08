package org.cloudxmc.fishing.listener;

import org.cloudxmc.fishing.manager.FishingManager;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.bukkit.event.*;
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
    public void charge(PlayerFishEvent event){manager.chargeVanillaCatch(event);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void move(PlayerMoveEvent event){manager.movement(event);}
    @EventHandler(priority=EventPriority.LOWEST)
    public void interact(PlayerInteractEvent event){
        if(event.getHand()!=EquipmentSlot.HAND||!event.getAction().isRightClick()||!manager.active(event.getPlayer()))return;
        event.setCancelled(true);
        manager.rightClick(event.getPlayer());
    }
    @EventHandler public void quit(PlayerQuitEvent event){manager.forget(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void held(PlayerItemHeldEvent event){if(event.getPreviousSlot()!=event.getNewSlot()&&manager.active(event.getPlayer()))manager.cancel(event.getPlayer());}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void swap(PlayerSwapHandItemsEvent event){if(manager.active(event.getPlayer()))event.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void drop(PlayerDropItemEvent event){if(manager.active(event.getPlayer()))event.setCancelled(true);}
}
