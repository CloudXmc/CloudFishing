package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.cloudxmc.fishing.gui.PracticeMenu;

/** 读取消费前的鼠标类型，禁止拖动、快捷键和 Shift 转移。 */
public final class PracticeListener implements Listener {
    private final PracticeMenu menu;
    public PracticeListener(PracticeMenu menu) { this.menu = menu; }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void click(InventoryClickEvent event) {
        var top = event.getView().getTopInventory();
        if (!PracticeMenu.owns(top)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        switch (event.getClick()) {
            case RIGHT, WINDOW_BORDER_RIGHT -> menu.click(player,top,event.getRawSlot(),true);
            case LEFT -> menu.click(player,top,event.getRawSlot(),false);
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void drag(InventoryDragEvent event) {
        if (PracticeMenu.owns(event.getView().getTopInventory())) event.setCancelled(true);
    }

    @EventHandler public void close(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) menu.close(player,event.getInventory());
    }
    @EventHandler public void died(PlayerDeathEvent event) { menu.quit(event.getEntity()); }
    @EventHandler public void quit(PlayerQuitEvent event) { menu.quit(event.getPlayer()); }
}
