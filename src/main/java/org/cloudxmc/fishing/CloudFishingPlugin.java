package org.cloudxmc.fishing;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.cloudxmc.fishing.api.*;
import org.cloudxmc.fishing.config.*;
import org.cloudxmc.fishing.command.*;
import org.cloudxmc.fishing.manager.*;
import org.cloudxmc.fishing.gui.ValuationMenu;
import org.cloudxmc.fishing.listener.*;
import org.cloudxmc.fishing.text.*;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** 只组装各层；不混入小游戏、GUI或物品交易逻辑。 */
public final class CloudFishingPlugin extends JavaPlugin {
    private TaskScheduler scheduler;private ConfigurationManager configuration;private FishingManager manager;private ValuationMenu menu;
    private Messages messages;private CraftEngineAccess ce;private final AtomicBoolean reloading=new AtomicBoolean();
    private CatchMilestoneService milestones;
    private RodLoreListener rodLore;
    private FishLoreListener fishLore;
    private final ThreadPoolExecutor io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1),r->{var t=new Thread(r,"CloudFishing-ConfigIO");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    public void onEnable(){
        scheduler=new TaskScheduler(this);
        try{
            configuration=new ConfigurationManager(this);configuration.publish(configuration.load());messages=new Messages(configuration);
            ce=new CraftEngineAccess();var rods=new RodService(this,messages);var fishData=new FishDataService(this,messages);
            milestones=new CatchMilestoneService(this,messages,scheduler,configuration);
            var audio=new FishingAudio();var reward=new CatchRewardService(ce,fishData,messages,scheduler,audio,milestones);
            manager=new FishingManager(configuration,ce,rods,scheduler,messages,new FishingHud(messages),audio,reward,new CastBaitService(configuration,ce,messages,scheduler));
            menu=new ValuationMenu(configuration,messages,ce,fishData,EconomyAccess.create(),scheduler);
            Bukkit.getPluginManager().registerEvents(new FishingListener(manager),this);
            Bukkit.getPluginManager().registerEvents(new ValuationListener(menu),this);
            rodLore=new RodLoreListener(manager,rods,scheduler);Bukkit.getPluginManager().registerEvents(rodLore,this);
            fishLore=new FishLoreListener(fishData,ce,scheduler);Bukkit.getPluginManager().registerEvents(fishLore,this);
            var command=Objects.requireNonNull(getCommand("cloudfishing"));
            command.setExecutor(new FishingCommand(configuration,ce,manager,rods,menu,messages,scheduler,this::reload));
            command.setTabCompleter(new FishingTabCompleter(configuration));
            scheduler.global(this::validateAssets);
            getLogger().info("CloudFishing "+getPluginMeta().getVersion()+" 已启用：五类游戏、副手鱼饵、随机耐久、估价回收。");
        }catch(Exception|LinkageError error){getLogger().severe("CloudFishing 无法启用："+error.getMessage());Bukkit.getPluginManager().disablePlugin(this);}
    }
    private void validateAssets(){if(!isEnabled())return;var cfg=configuration.current();var ids=new HashSet<>(cfg.rods().keySet());cfg.baits().forEach(b->ids.add(b.id()));cfg.pools().values().forEach(pool->pool.forEach(f->ids.add(f.id())));
        var missing=ids.stream().filter(id->!ce.exists(id)).sorted().toList();if(!missing.isEmpty())getLogger().warning(messages.render(messages.raw("missing-assets-log"),Map.of("count",missing.size(),"id",missing.getFirst())).toString());}
    private void reload(CommandSender sender){
        if(!reloading.compareAndSet(false,true)){reply(sender,"reload-busy",Map.of());return;}
        reply(sender,"reload-start",Map.of());
        try{io.execute(()->{
            try{var next=configuration.load();scheduler.global(()->{try{manager.cancelAll();menu.invalidateAll();configuration.publish(next);validateAssets();reply(sender,"reload-ok",Map.of());}finally{reloading.set(false);}});}
            catch(Exception error){reloading.set(false);reply(sender,"reload-failed",Map.of("reason",String.valueOf(error.getMessage())));}
        });}catch(RejectedExecutionException e){reloading.set(false);reply(sender,"reload-busy",Map.of());}
    }
    private void reply(CommandSender sender,String key,Map<String,?> values){if(sender instanceof Player p)scheduler.player(p,()->messages.send(p,key,values));else messages.send(sender,key,values);}
    public void onDisable(){io.shutdownNow();if(menu!=null)menu.close();if(manager!=null)manager.close();if(milestones!=null)milestones.close();if(scheduler!=null)scheduler.close();if(rodLore!=null)rodLore.clear();if(fishLore!=null)fishLore.clear();HandlerList.unregisterAll(this);}
}
