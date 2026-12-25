package org.cloudxmc.fishing.listener;

import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.cloudxmc.fishing.manager.BaitTinService;

/** 只接管已存档的本插件交互实体，鱼饵右键方块不再触发放置。 */
public final class BaitTinListener implements Listener {
    private final BaitTinService tins;
    public BaitTinListener(BaitTinService tins) { this.tins=tins; }

    // 保留旧版精确点击入口的二进制签名，只在父事件上注册一次。
    public void touch(PlayerInteractAtEntityEvent e) { touch((PlayerInteractEntityEvent)e); }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void touch(PlayerInteractEntityEvent e) {
        var part=e.getRightClicked();
        if (!BaitTinService.marked(part)) return;
        // 26.3 精确点击与普通点击共用 HandlerList，单一入口防止双次处理。
        e.setCancelled(true);
        if (e.getHand()==EquipmentSlot.HAND) tins.interact(e.getPlayer(),part);
    }
}
