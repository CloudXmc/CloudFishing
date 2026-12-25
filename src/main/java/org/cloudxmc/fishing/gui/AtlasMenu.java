package org.cloudxmc.fishing.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.manager.CatchMilestoneService;
import org.cloudxmc.fishing.model.AtlasIndex;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.text.FishingAudio;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 所有背包操作均在玩家实体上下文。异步任务只处理存档快照，不会主动重新打开窗口。 */
public final class AtlasMenu implements AutoCloseable {
    private record Viewer(Player player, AtlasHolder holder) {}
    private final ConcurrentHashMap<UUID, Viewer> viewers = new ConcurrentHashMap<>();
    private final ConfigurationManager config;
    private final Messages messages;
    private final CatchMilestoneService history;
    private final TaskScheduler tasks;
    private final AtlasRenderer renderer;
    private volatile boolean closed;

    public AtlasMenu(ConfigurationManager config, Messages messages, CraftEngineAccess ce,
                     CatchMilestoneService history, TaskScheduler tasks) {
        this.config = config;
        this.messages = messages;
        this.history = history;
        this.tasks = tasks;
        renderer = new AtlasRenderer(ce, messages, new AtlasIcons(config.atlasResourceRoot()));
    }

    public void open(Player player) {
        if (closed || !TaskScheduler.owns(player) || !player.isOnline()) return;
        UUID id = player.getUniqueId();
        if (viewers.containsKey(id)) return;
        if (viewers.size() >= 256) { messages.send(player, "capacity"); return; }
        var h = new AtlasHolder(config.current());
        h.inventory = Bukkit.createInventory(h, 54, messages.component("atlas.title", Map.of()));
        renderer.loading(h);
        var viewer = new Viewer(player, h);
        if (viewers.putIfAbsent(id, viewer) != null) return;
        if (player.openInventory(h.inventory) == null || !current(player, h)) {
            viewers.remove(id, viewer);
            return;
        }
        if (!history.loadAlbum(id, result -> {
            if (closed || viewers.get(id) != viewer) return;
            tasks.entity(player, () -> {
                if (!current(player, h)) return;
                if (result.isEmpty()) { fail(player); return; }
                h.index = new AtlasIndex(h.settings, result.get());
                renderer.draw(player, h);
            }, () -> viewers.remove(id, viewer), 1, 0);
        })) fail(player);
    }

    private void fail(Player player) {
        player.closeInventory();
        messages.send(player, "atlas.error");
    }

    private boolean current(Player player, AtlasHolder h) {
        var viewer = viewers.get(player.getUniqueId());
        return !closed && viewer != null && viewer.holder() == h && config.current() == h.settings
                && player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == h;
    }

    public boolean ours(Inventory inventory) { return inventory.getHolder() instanceof AtlasHolder; }

    public void click(Player player, Inventory inventory, int slot) {
        if (slot < 0 || slot >= 54 || !TaskScheduler.owns(player)
                || !(inventory.getHolder() instanceof AtlasHolder h) || !current(player, h)
                || h.queued || h.index == null || inventory.getItem(slot) == null) return;
        h.queued = true;
        // 点击事件结束后再改格子或关窗，合并同一刻的重复点击。
        tasks.later(player, () -> {
            if (!current(player, h)) return;
            h.queued = false;
            FishingAudio.menuClick(player, h.settings);
            if (slot == 8 && h.view != AtlasHolder.View.GROUPS) player.closeInventory();
            else if (h.navigate(slot)) renderer.draw(player, h);
        });
    }

    public void leave(Player player, Inventory inventory) {
        var id = player.getUniqueId();
        var viewer = viewers.get(id);
        if (viewer != null && (inventory == null || inventory.getHolder() == viewer.holder())) viewers.remove(id, viewer);
    }

    public void invalidate() {
        viewers.forEach((id, viewer) -> {
            if (!closed && viewer.holder().settings == config.current()) return;
            if (!viewers.remove(id, viewer)) return;
            var player = viewer.player();
            Runnable dismiss = () -> {
                if (player.getOpenInventory().getTopInventory().getHolder() == viewer.holder()) player.closeInventory();
            };
            if (TaskScheduler.owns(player)) dismiss.run();
            else if (!closed) tasks.later(player, dismiss);
        });
    }

    public void close() { closed = true; invalidate(); viewers.clear(); }
}
