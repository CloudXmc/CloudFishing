package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.cloudxmc.fishing.gui.FishingHub;

public final class FishingHubListener implements Listener {
    private final FishingHub hub;
    private org.cloudxmc.fishing.gui.CareerMenu career;
    public FishingHubListener(FishingHub hub,org.cloudxmc.fishing.gui.CareerMenu career) {this(hub);this.career=career;}
    public FishingHubListener(FishingHub hub) { this.hub = hub; }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent event) {
        var top = event.getView().getTopInventory();
        if (!hub.owns(top) && (career==null || !career.owns(top))) return;
        boolean left = !event.isCancelled() && event.getClick() == ClickType.LEFT;
        event.setCancelled(true);
        if (left && event.getWhoClicked() instanceof Player player) {
            if (hub.owns(top)) hub.click(player,top,event.getRawSlot());
            else career.click(player,top,event.getRawSlot());
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void drag(InventoryDragEvent event) {
        var top=event.getView().getTopInventory();
        if (hub.owns(top) || career!=null && career.owns(top)) event.setCancelled(true);
    }
}
