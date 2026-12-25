package org.cloudxmc.fishing.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.api.*;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.text.*;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

/** 成功发放一次；自定义事件取消、满背包或前置缺失均不产生额外掉落。 */
public final class CatchRewardService {
    // 仅在同步发奖期间占用，拦截事件处理器重入。不同玩家可以在各自区域并行结算。
    private final Set<UUID> settling = ConcurrentHashMap.newKeySet();
    private final CraftEngineAccess ce;private final FishDataService data;private final Messages messages;private final TaskScheduler scheduler;private final FishingAudio audio;private final CatchMilestoneService milestones;
    public CatchRewardService(CraftEngineAccess ce,FishDataService data,Messages messages,TaskScheduler scheduler,FishingAudio audio,CatchMilestoneService milestones){this.ce=ce;this.data=data;this.messages=messages;this.scheduler=scheduler;this.audio=audio;this.milestones=milestones;}
    public void reward(Player p,FishingSettings cfg,FishingSettings.Fish chosen,int uses,FishingSettings.Rod rod){
        if (!TaskScheduler.owns(p)) return;
        reward(p,cfg,chosen,uses,rod,p.getInventory().getItemInOffHand().clone());
    }

    public void reward(Player p, FishingSettings cfg, FishingSettings.Fish chosen, int uses,
                       FishingSettings.Rod rod, ItemStack expectedBait) {
        reward(p, cfg, chosen, uses, rod, expectedBait, () -> true);
    }

    void reward(Player p, FishingSettings cfg, FishingSettings.Fish chosen, int uses,
                FishingSettings.Rod rod, ItemStack expectedBait, BooleanSupplier current) {
        if (!TaskScheduler.owns(p)) return;
        var id = p.getUniqueId();
        if (!settling.add(id)) return;
        try {
            issue(p, cfg, chosen, rod, expectedBait, current);
        } finally {
            settling.remove(id);
        }
    }

    private void issue(Player p, FishingSettings cfg, FishingSettings.Fish chosen,
                       FishingSettings.Rod rod, ItemStack expectedBait, BooleanSupplier current) {
        if (availableSlot(p, cfg, expectedBait, current) < 0) return;
        var item = ce.build(chosen.id(),p);
        if (item == null) { messages.send(p,"missing-item",Map.of("id",chosen.id())); return; }
        item.setAmount(1);
        var stats = data.create(chosen.id(),chosen.rarity(),cfg,ThreadLocalRandom.current());
        data.apply(item,stats);

        var event = new FishCaughtEvent(p,item);
        Bukkit.getPluginManager().callEvent(event);
        // 回调可以取消、换手、塞满背包或结束会话。第二次核对之后同一实体线程直接写两个槽。
        if (event.isCancelled()) return;
        int slot = availableSlot(p, cfg, expectedBait, current);
        if (slot < 0) return;
        var inventory = p.getInventory();
        var remaining = expectedBait.clone();
        remaining.setAmount(remaining.getAmount() - 1);
        inventory.setItemInOffHand(remaining.getAmount() == 0 ? null : remaining);
        try {
            // 鱼获带唯一签发编号，使用确认为空的储物格，不参与堆叠或掉落。
            inventory.setItem(slot, item);
        } catch (RuntimeException failure) {
            inventory.setItemInOffHand(expectedBait.clone());
            throw failure;
        }
        var meta=item.getItemMeta();
        var itemName=meta.hasItemName()?meta.itemName():meta.displayName();
        String name=itemName==null?chosen.id():net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(itemName);
        var hiddenName=chosen.rarity().equals("hidden")?itemName:null;
        FishingPrompts.reward(p,messages,Map.of("fish",hiddenName==null?name:hiddenName,"stars","⭑".repeat(stats.stars()),"weight_display",FishMeasurements.weight(stats.kg()),"length_display",FishMeasurements.length(stats.cm())));audio.play(p,cfg,"catch_success");
        if(chosen.rarity().equals("mythic")||chosen.rarity().equals("legendary")||chosen.rarity().equals("hidden"))audio.play(p,cfg,"rare_catch");
        String rodName=RodNames.display(rod,messages);
        milestones.caught(new CatchMilestoneService.Catch(p.getUniqueId(),p.getName(),chosen.id(),name,chosen.rarity(),stats.stars(),stats.kg(),stats.cm(),rodName),hiddenName);
    }

    private int availableSlot(Player p, FishingSettings cfg, ItemStack expected, BooleanSupplier current) {
        if (!TaskScheduler.owns(p) || !scheduler.active() || !p.isOnline() || p.isDead()
                || cfg != messages.settings() || !current.getAsBoolean()) return -1;
        var inventory = p.getInventory();
        var held = inventory.getItemInOffHand();
        if (expected == null || !expected.equals(held) || BaitItems.identify(cfg, ce, held) == null) {
            messages.send(p,"no-bait");
            return -1;
        }
        int slot = inventory.firstEmpty();
        if (slot < 0) messages.send(p,"full");
        return slot;
    }
}
