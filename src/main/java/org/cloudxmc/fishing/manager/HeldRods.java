package org.cloudxmc.fishing.manager;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.util.TaskScheduler;

/** 静止与活动钓鱼姿态均由客户端当前主手模型跟随手臂和相机渲染。 */
final class HeldRods implements AutoCloseable {
    private final ConfigurationManager config;
    private final CraftEngineAccess ce;
    private final TaskScheduler tasks;
    private volatile boolean closed;

    HeldRods(ConfigurationManager config, CraftEngineAccess ce, TaskScheduler tasks) {
        this.config = config;
        this.ce = ce;
        this.tasks = tasks;
    }

    /** 仅创建鱼线、浮漂的世界展示，不创建鱼竿实体。 */
    CastDisplay take(Player player, FishingSettings.Rod rod) {
        return new CastDisplay(tasks, rod.type(), rod.tier(), player.getLocation());
    }

    /** 随上下坐骑、潜行、换手事件切换待机补偿，静止时没有逐刻背包写入。 */
    void refresh(Player player) {
        if (closed || !TaskScheduler.owns(player)) return;
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType() != Material.FISHING_ROD
                || !config.current().rods().containsKey(ce.id(item))) return;
        ItemStack clean = item.clone();
        if (RodPresentation.idle(clean,player.isInsideVehicle(),player.getPose()==org.bukkit.entity.Pose.SNEAKING))
            player.getInventory().setItemInMainHand(clean);
    }

    /** 还原 0.1.46 留下的待机标记，活动会话的动作标记由 FishingManager 结算。 */
    ItemStack unmark(ItemStack item) {
        if (item == null || item.getType() != Material.FISHING_ROD
                || !config.current().rods().containsKey(ce.id(item))) return null;
        ItemStack clean = item.clone();
        return RodPresentation.clearMarker(clean) ? clean : null;
    }

    /** 收竿完成后清除动作帧，交还当前物品的静止握姿。 */
    boolean hold(Player player, FishingSettings.Rod rod, CastDisplay display) {
        try {
            if (!TaskScheduler.owns(player)) return false;
            ItemStack current = player.getInventory().getItemInMainHand();
            if (current.getType() != Material.FISHING_ROD
                    || !rod.id().equals(ce.id(current))) return false;
            ItemStack clean = current.clone();
            if (RodPresentation.idle(clean,player.isInsideVehicle(),player.getPose()==org.bukkit.entity.Pose.SNEAKING))
                player.getInventory().setItemInMainHand(clean);
            return true;
        } finally {
            display.close();
        }
    }

    void stop(Player player) {
        if (closed || !TaskScheduler.owns(player)) return;
        var clean = unmark(player.getInventory().getItemInMainHand());
        if (clean != null) player.getInventory().setItemInMainHand(clean);
    }

    @Override
    public void close() {
        closed = true;
    }
}
