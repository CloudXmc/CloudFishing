package org.cloudxmc.fishing.listener;

import org.cloudxmc.fishing.gui.ValuationMenu;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;

public final class ValuationListener implements Listener {
    private final ValuationMenu menu;
    public ValuationListener(ValuationMenu menu){this.menu=menu;}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent e) {
        if (e.isCancelled() || !menu.ours(e.getView().getTopInventory())) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClick() != ClickType.LEFT && e.getClick() != ClickType.RIGHT) return;
        menu.click(p, e.getView().getTopInventory(), e.getRawSlot(), e.getClick() == ClickType.LEFT);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void drag(InventoryDragEvent e){if(menu.ours(e.getView().getTopInventory()))e.setCancelled(true);}
    @EventHandler public void close(InventoryCloseEvent e){if(e.getPlayer() instanceof Player p)menu.close(p,e.getInventory());}
    @EventHandler public void quit(PlayerQuitEvent e){menu.quit(e.getPlayer());}
}
