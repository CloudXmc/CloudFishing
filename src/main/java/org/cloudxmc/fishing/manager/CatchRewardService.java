package org.cloudxmc.fishing.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.api.*;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.text.*;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** 成功发放一次；自定义事件取消、满背包或前置缺失均不产生额外掉落。 */
public final class CatchRewardService {
    private final CraftEngineAccess ce;private final FishDataService data;private final Messages messages;private final TaskScheduler scheduler;private final FishingAudio audio;private final CatchMilestoneService milestones;
    public CatchRewardService(CraftEngineAccess ce,FishDataService data,Messages messages,TaskScheduler scheduler,FishingAudio audio,CatchMilestoneService milestones){this.ce=ce;this.data=data;this.messages=messages;this.scheduler=scheduler;this.audio=audio;this.milestones=milestones;}
    public void reward(Player p,FishingSettings cfg,FishingSettings.Fish chosen,int uses,FishingSettings.Rod rod){
        reward(p,cfg,chosen,uses,rod,null);
    }
    public void reward(Player p,FishingSettings cfg,FishingSettings.Fish chosen,int uses,FishingSettings.Rod rod,ItemStack expectedBait){
        var item=ce.build(chosen.id(),p);if(item==null){messages.send(p,"missing-item",Map.of("id",chosen.id()));return;}
        item.setAmount(1);var stats=data.create(chosen.id(),chosen.rarity(),cfg,ThreadLocalRandom.current());data.apply(item,stats);
        if(p.getInventory().firstEmpty()<0){messages.send(p,"full");return;}
        var event=new FishCaughtEvent(p,item);Bukkit.getPluginManager().callEvent(event);if(event.isCancelled())return;
        // 插件事件允许其他监听器修改背包，发放前再次检查。
        if(p.getInventory().firstEmpty()<0){messages.send(p,"full");return;}
        if(expectedBait!=null&&!expectedBait.equals(p.getInventory().getItemInOffHand())){messages.send(p,"no-bait");return;}
        if(expectedBait!=null){var bait=expectedBait.clone();bait.setAmount(bait.getAmount()-1);p.getInventory().setItemInOffHand(bait.getAmount()>0?bait:null);}
        var left=p.getInventory().addItem(item);if(!left.isEmpty()){messages.send(p,"full");return;}
        String name=item.getItemMeta().hasItemName()?net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(item.getItemMeta().itemName()):chosen.id();
        FishingPrompts.reward(p,messages,Map.of("fish",name,"stars","⭑".repeat(stats.stars()),"weight_display",FishMeasurements.weight(stats.kg()),"length_display",FishMeasurements.length(stats.cm())));audio.play(p,cfg,"catch_success");
        if(chosen.rarity().equals("mythic")||chosen.rarity().equals("legendary"))audio.play(p,cfg,"rare_catch");
        String rodName=RodNames.display(rod,messages);
        milestones.caught(new CatchMilestoneService.Catch(p.getUniqueId(),p.getName(),chosen.id(),name,chosen.rarity(),stats.stars(),stats.kg(),stats.cm(),rodName));
    }
}
