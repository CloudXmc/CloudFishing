package org.cloudxmc.fishing.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.SaleLine;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** 玩家实体线程独占选择表，最多 36 项。只有失效标记和任务取消可由全局线程操作。 */
public final class SaleHolder implements InventoryHolder {
    final UUID player;
    final FishingSettings settings;
    final Map<Integer,SaleLine> selected = new LinkedHashMap<>();
    final AtomicBoolean disposed = new AtomicBoolean();
    volatile TaskScheduler.Handle estimateTask;
    Inventory inventory;
    boolean confirmation, committed, estimated, estimating, confirmClicked;
    long quoteNanos, confirmClickAt, cents, revision;
    int seconds, page;
    double balance;

    SaleHolder(UUID player, FishingSettings settings) {
        this.player = player;
        this.settings = settings;
    }

    void cancelEstimate() {
        var task = estimateTask;
        estimateTask = null;
        if (task != null) task.cancel();
    }

    void expireQuote() {
        cancelEstimate();
        revision++;
        confirmation = confirmClicked = estimated = estimating = false;
        cents = seconds = 0;
    }

    int amount() { return selected.size(); }
    int hidden() { return (int) selected.values().stream().filter(SaleLine::hidden).count(); }
    long total() { return selected.values().stream().mapToLong(SaleLine::unitCents).sum(); }

    @Override public Inventory getInventory() { return inventory; }
}
