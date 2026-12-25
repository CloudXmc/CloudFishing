package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.cloudxmc.fishing.gui.TutorialBookMenu;

/** 只处理插件创建的虚拟讲台，不拦截玩家使用真实讲台和其他插件的窗口。 */
public final class TutorialBookListener implements Listener {
    private final TutorialBookMenu books;

    public TutorialBookListener(TutorialBookMenu books) { this.books = books; }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void take(PlayerTakeLecternBookEvent event) {
        // 虚拟讲台没有真实方块，不读取 event.getLectern() 或 event.getBook()。
        var player = event.getPlayer();
        if (books.owns(player,player.getOpenInventory())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void click(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player
                && books.owns(player,event.getView())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void drag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player
                && books.owns(player,event.getView())) event.setCancelled(true);
    }

    @EventHandler
    public void closed(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) books.leave(player,event.getView());
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) { books.quit(event.getPlayer()); }
}
