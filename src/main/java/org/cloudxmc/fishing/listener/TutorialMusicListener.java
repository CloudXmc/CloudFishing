package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.cloudxmc.fishing.gui.PracticeMenu;
import org.cloudxmc.fishing.gui.TutorialBookMenu;
import org.cloudxmc.fishing.manager.TutorialMusic;

/** 使用原版窗口的实际关闭事件，避免移动包、转头或换槽误停配乐。 */
public final class TutorialMusicListener implements Listener {
    private final TutorialMusic music;
    private final TutorialBookMenu books;

    public TutorialMusicListener(TutorialMusic music) { this(music,null); }

    public TutorialMusicListener(TutorialMusic music, TutorialBookMenu books) {
        this.music = music;
        this.books = books;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void opened(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (books != null && books.owns(player,event.getView())) return;
        if (!PracticeMenu.owns(event.getInventory())) music.stop(player);
    }

    @EventHandler
    public void died(PlayerDeathEvent event) {
        music.stop(event.getEntity());
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        music.stop(event.getPlayer());
    }
}
