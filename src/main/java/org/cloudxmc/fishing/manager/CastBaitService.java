package org.cloudxmc.fishing.manager;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;

/** 原版抛竿、钓获和经验由核心处理。只检查换竿绕过及旧版本已装在普通竿上的一份饵。 */
public final class CastBaitService implements AutoCloseable {
    private final ConfigurationManager config;
    private final CraftEngineAccess ce;
    private final Messages messages;
    private volatile boolean closed;

    public CastBaitService(ConfigurationManager config, CraftEngineAccess ce, Messages messages, TaskScheduler tasks) {
        this.config = config;
        this.ce = ce;
        this.messages = messages;
    }

    public void vanilla(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.FISHING || event.isCancelled() || closed) return;
        // 主手白名单竿已经在 FishingManager 处理。副手普通竿放行，副手特殊竿不能绕过消耗。
        if (event.getHand() == EquipmentSlot.OFF_HAND && specialInHand(event)) {
            event.setCancelled(true);
            messages.send(event.getPlayer(), "rod-main-hand");
        }
    }

    public void validateCatch(PlayerFishEvent event) {
        if (!caught(event) || !specialInHand(event)) return;
        // 其他插件直接换手时也不能拿特殊竿结算旧的原版鱼钩。
        event.setCancelled(true);
        event.setExpToDrop(0);
    }

    private boolean specialInHand(PlayerFishEvent event) {
        var hand = event.getHand();
        var player = event.getPlayer();
        if (hand == null || !TaskScheduler.owns(player)) return false;
        var item = player.getInventory().getItem(hand);
        return item.getType() == Material.FISHING_ROD && item.hasItemMeta()
                && config.current().rods().containsKey(ce.id(item));
    }

    private boolean caught(PlayerFishEvent event) {
        return !closed && !event.isCancelled() && event.getClass() == PlayerFishEvent.class
                && event.getState() == PlayerFishEvent.State.CAUGHT_FISH && config.current().enabled();
    }

    public void chargeCatch(PlayerFishEvent event) {
        if (!caught(event) || event.getHand() == null || !TaskScheduler.owns(event.getPlayer())) return;
        var rod = event.getPlayer().getInventory().getItem(event.getHand());
        if (rod.getType() != Material.FISHING_ROD || !rod.hasItemMeta()
                || BaitItems.loaded(rod).isEmpty() || !ce.id(rod).isEmpty()) return;
        // 仅清理旧版已挂饵的标记和对应说明，不替换核心正在结算耐久的手持物，不接触副手鱼饵。
        rod.setItemMeta(BaitItems.unloaded(rod).getItemMeta());
    }

    /** 保留已有调用方的二进制入口。普通竿已无待提交的上饵事务。 */
    @Deprecated
    public void quit(Player player) {}

    @Override public void close() { closed = true; }
}
