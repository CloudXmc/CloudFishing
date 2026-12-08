package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.*;
import org.cloudxmc.fishing.manager.*;
import org.cloudxmc.fishing.util.TaskScheduler;

/** 从CE取出的旧竿在玩家Entity补齐耐久Lore；事件完成后至少等1tick。 */
public final class RodLoreListener implements Listener {
    private final FishingManager fishing;private final RodService rods;private final TaskScheduler tasks;
    private final java.util.Set<java.util.UUID> pending=java.util.concurrent.ConcurrentHashMap.newKeySet();
    public RodLoreListener(FishingManager fishing,RodService rods,TaskScheduler tasks){this.fishing=fishing;this.rods=rods;this.tasks=tasks;}
    private void refresh(Player p){var id=p.getUniqueId();if(!pending.add(id))return;
        tasks.entity(p,()->{pending.remove(id);if(!p.isOnline()||p.isDead()||fishing.active(p))return;
            for(int slot=0;slot<p.getInventory().getSize();slot++){
                var item=p.getInventory().getItem(slot);if(item==null||item.getType().isAir()||!fishing.special(item))continue;
                var updated=rods.initialize(item);if(!updated.equals(item))p.getInventory().setItem(slot,updated);
            }
        },()->pending.remove(id),1,0);
    }
    @EventHandler public void joined(PlayerJoinEvent e){refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent e){refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void click(InventoryClickEvent e){if(e.getWhoClicked() instanceof Player p)refresh(p);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void drag(InventoryDragEvent e){if(e.getWhoClicked() instanceof Player p)refresh(p);}
    @EventHandler public void close(InventoryCloseEvent e){if(e.getPlayer() instanceof Player p)refresh(p);}
    @EventHandler public void quit(PlayerQuitEvent e){pending.remove(e.getPlayer().getUniqueId());}
    public void clear(){pending.clear();}
}
