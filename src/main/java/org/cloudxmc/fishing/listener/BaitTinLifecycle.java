package org.cloudxmc.fishing.listener;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Shulker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.cloudxmc.fishing.manager.BaitTinService;
import org.cloudxmc.fishing.util.TaskScheduler;

/** 区块恢复与外部插件拆除。只检查带本插件标识的罐头部件，无需长期持有实体。 */
public final class BaitTinLifecycle implements Listener {
    private final BaitTinService tins;
    private final TaskScheduler scheduler;

    public BaitTinLifecycle(BaitTinService tins, TaskScheduler scheduler) {
        this.tins = tins;
        this.scheduler = scheduler;
    }

    @EventHandler
    public void loaded(EntitiesLoadEvent event) {
        for (var part : event.getEntities()) {
            if (!BaitTinService.marked(part)) continue;
            if (part instanceof ItemDisplay model) scheduler.later(model, () -> tins.restore(model));
            else checkPassenger(part);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void detached(EntityDismountEvent event) {
        var part = event.getEntity();
        if (!(event.getDismounted() instanceof ItemDisplay model) || !BaitTinService.marked(part)
                || !BaitTinService.marked(model)) return;
        // 事件触发时乘客列表可能尚未更新。外部删除载具或拆掉交互框后，下一刻再处理。
        checkPassenger(part);
        if (part instanceof Interaction) scheduler.later(model, () -> tins.restore(model));
    }

    private void checkPassenger(Entity part) {
        if (!(part instanceof Interaction || part instanceof Shulker)) return;
        scheduler.later(part, () -> {
            if (!BaitTinService.marked(part)) return;
            // 旧碰撞无论是否仍有载具都应移除，只操作带本插件标记的实体。
            if (part instanceof Shulker) {
                part.remove();
                return;
            }
            var vehicle = part.getVehicle();
            if (vehicle != null && !TaskScheduler.owns(vehicle)) return;
            if (!(vehicle instanceof ItemDisplay) || !BaitTinService.marked(vehicle) || !vehicle.isValid()) {
                part.remove();
            }
        });
    }
}
