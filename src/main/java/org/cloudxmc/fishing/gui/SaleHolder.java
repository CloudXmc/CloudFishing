package org.cloudxmc.fishing.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import java.util.*;

/** 顶部仅放展示副本，鱼始终留玩家原背包；不会在关闭时返还或掉落。 */
public final class SaleHolder implements InventoryHolder {
    final UUID player;final UUID token=UUID.randomUUID();final Map<Integer,ItemStack> selected=new LinkedHashMap<>();
    Inventory inventory;boolean confirmation,committed,estimated,estimating;double price;long quoteNanos,estimateStarted;
    int seconds;long confirmClickAt;boolean confirmClicked;
    volatile org.cloudxmc.fishing.util.TaskScheduler.Handle estimateTask;
    final java.util.concurrent.atomic.AtomicBoolean disposed=new java.util.concurrent.atomic.AtomicBoolean();
    void cancelEstimate(){var task=estimateTask;estimateTask=null;if(task!=null)task.cancel();}
    final org.cloudxmc.fishing.config.FishingSettings settings;
    SaleHolder(UUID player,org.cloudxmc.fishing.config.FishingSettings settings){this.player=player;this.settings=settings;}
    public Inventory getInventory(){return inventory;}
}
