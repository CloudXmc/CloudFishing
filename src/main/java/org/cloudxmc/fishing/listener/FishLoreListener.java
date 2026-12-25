package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.manager.FishDataService;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.cloudxmc.fishing.gui.PracticeMenu;
import java.util.function.Predicate;

/** 旧签发鱼切换手持/登录/关背包时更新量纲展示；不重新随机尺寸，不改原签名数据。 */
public final class FishLoreListener implements Listener {
    private final FishDataService data;private final CraftEngineAccess ce;private final TaskScheduler tasks;
    private final java.util.Set<java.util.UUID> pending=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Predicate<Player> reading;
    public FishLoreListener(FishDataService data,CraftEngineAccess ce,TaskScheduler tasks) {
        this(data,ce,tasks, player -> false);
    }
    public FishLoreListener(FishDataService data,CraftEngineAccess ce,TaskScheduler tasks, Predicate<Player> reading) {
        this.data=data;this.ce=ce;this.tasks=tasks;
        this.reading = reading;
    }
    private void refresh(Player p){var id=p.getUniqueId();if(!pending.add(id))return;
        tasks.entity(p,()->{pending.remove(id);if(!p.isOnline()||p.isDead()||reading.test(p))return;
            for(int slot=0;slot<p.getInventory().getSize();slot++){
                var original=p.getInventory().getItem(slot);var saved=data.read(original,ce);if(saved.isEmpty())continue;
                var updated=original.clone();data.apply(updated,saved.get());if(!updated.equals(original))p.getInventory().setItem(slot,updated);
            }
        },()->pending.remove(id),1,0);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void pickup(org.bukkit.event.entity.EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && event.getItem().getItemStack().getType() == org.bukkit.Material.COD) refresh(p);
    }
    @EventHandler public void joined(PlayerJoinEvent e){refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent e){refresh(e.getPlayer());}
    @EventHandler(priority = EventPriority.LOWEST)
    public void close(InventoryCloseEvent e) {
        // 在教程注销窗口前识别只读切页，避免扫描、重写玩家背包。
        if (e.getPlayer() instanceof Player player && !reading.test(player)
                && !PracticeMenu.owns(e.getInventory())) refresh(player);
    }
    @EventHandler public void quit(PlayerQuitEvent e){pending.remove(e.getPlayer().getUniqueId());}
    public void clear(){pending.clear();}
}
