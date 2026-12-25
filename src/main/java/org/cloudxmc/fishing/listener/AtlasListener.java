package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.cloudxmc.fishing.gui.AtlasMenu;

public final class AtlasListener implements Listener {
    private final AtlasMenu menu;
    public AtlasListener(AtlasMenu menu) { this.menu = menu; }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void click(InventoryClickEvent event) {
        var top = event.getView().getTopInventory();
        if (!menu.ours(top)) return;
        boolean allowed = !event.isCancelled() && event.getClick() == ClickType.LEFT;
        event.setCancelled(true);
        if (allowed && event.getWhoClicked() instanceof Player player) menu.click(player, top, event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void drag(InventoryDragEvent event) {
        if (menu.ours(event.getView().getTopInventory())) event.setCancelled(true);
    }

    @EventHandler public void close(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) menu.leave(player, event.getInventory());
    }
    @EventHandler public void quit(PlayerQuitEvent event) { menu.leave(event.getPlayer(), null); }
}
