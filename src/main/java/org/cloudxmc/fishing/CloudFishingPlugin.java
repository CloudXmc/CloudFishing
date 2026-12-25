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
import org.cloudxmc.fishing.gui.AtlasMenu;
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
    private CareerService career;
    private AtlasMenu atlas;
    private TutorialMusic tutorialMusic;
    private org.cloudxmc.fishing.gui.TutorialBookMenu tutorialBooks;
    private org.cloudxmc.fishing.gui.PracticeMenu practice;
    private RodLoreListener rodLore;
    private FishLoreListener fishLore;
    private final ThreadPoolExecutor io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1),r->{var t=new Thread(r,"CloudFishing-ConfigIO");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    public void onEnable(){
        scheduler=new TaskScheduler(this);
        try{
            configuration=new ConfigurationManager(this);configuration.publish(configuration.loadBundle());messages=new Messages(configuration);
            ce=new CraftEngineAccess();var rods=new RodService(this,messages);var fishData=new FishDataService(this,messages);
            milestones=new CatchMilestoneService(this,messages,scheduler,configuration);
            var audio=new FishingAudio();var reward=new CatchRewardService(ce,fishData,messages,scheduler,audio,milestones);
            manager=new FishingManager(configuration,ce,rods,scheduler,messages,new FishingHud(messages),audio,reward,new CastBaitService(configuration,ce,messages,scheduler));
            var tins = new BaitTinService(ce,messages,manager,rods);
            Bukkit.getPluginManager().registerEvents(new BaitTinListener(tins),this);
            Bukkit.getPluginManager().registerEvents(new BaitTinLifecycle(tins,scheduler),this);
            var economy=EconomyAccess.create();
            menu=new ValuationMenu(configuration,messages,ce,fishData,economy,scheduler);
            career=new CareerService(this,scheduler,economy,messages);
            atlas=new AtlasMenu(configuration,messages,ce,milestones,scheduler);
            Bukkit.getPluginManager().registerEvents(new AtlasListener(atlas),this);
            Bukkit.getPluginManager().registerEvents(new FishingListener(manager),this);
            Bukkit.getPluginManager().registerEvents(new ValuationListener(menu),this);
            var command=Objects.requireNonNull(getCommand("cloudfishing"));
            var executor = new FishingCommand(configuration,ce,manager,rods,menu,messages,scheduler,this::reload,new AtlasCommand(atlas,manager,messages,scheduler));
            var hub = new org.cloudxmc.fishing.gui.FishingHub(configuration, messages, scheduler,
                    (player, action) -> executor.onCommand(player, command, "cf", new String[]{action}));
            var careerMenu=new org.cloudxmc.fishing.gui.CareerMenu(career,scheduler,messages,hub);
            executor.attachCareer(new CareerCommand(careerMenu,manager,messages,scheduler));
            tutorialMusic = new TutorialMusic(configuration, scheduler);
            var tutorial = new TutorialService(manager, messages, configuration.tutorialInstalled(), hub::open, tutorialMusic);
            practice = new org.cloudxmc.fishing.gui.PracticeMenu(scheduler,tutorialMusic,messages,tutorial::resume);
            tutorial.attachPractice(practice);
            tutorialBooks = new org.cloudxmc.fishing.gui.TutorialBookMenu(scheduler,tutorialMusic,messages,tutorial::navigate);
            tutorial.attachBooks(tutorialBooks);
            rodLore = new RodLoreListener(manager, rods, scheduler, tutorialBooks::reading,
                    new LegacyBaitInventory(ce, messages, rods));
            Bukkit.getPluginManager().registerEvents(rodLore,this);
            fishLore=new FishLoreListener(fishData,ce,scheduler,tutorialBooks::reading);Bukkit.getPluginManager().registerEvents(fishLore,this);
            Bukkit.getPluginManager().registerEvents(new TutorialBookListener(tutorialBooks), this);
            Bukkit.getPluginManager().registerEvents(new TutorialMusicListener(tutorialMusic,tutorialBooks), this);
            Bukkit.getPluginManager().registerEvents(new PracticeListener(practice), this);
            executor.attachTutorial(new TutorialCommand(tutorial, messages, scheduler));
            executor.attachHub(hub);
            command.setExecutor(executor);
            Bukkit.getPluginManager().registerEvents(new FishingHubListener(hub,careerMenu), this);
            command.setTabCompleter(new FishingTabCompleter(configuration));
            scheduler.global(this::validateAssets);
            getLogger().info("CloudFishing "+getPluginMeta().getVersion()+" 已启用：五类游戏、副手鱼饵、随机耐久、估价回收。");
        }catch(Exception|LinkageError error){getLogger().severe("CloudFishing 无法启用："+error.getMessage());Bukkit.getPluginManager().disablePlugin(this);}
    }
    private void validateAssets(){if(!isEnabled())return;var cfg=configuration.current();var ids=new HashSet<>(cfg.rods().keySet());cfg.baits().forEach(b->ids.add(b.id()));cfg.pools().values().forEach(pool->pool.forEach(f->ids.add(f.id())));
        FishingSettings.HIDDEN.forEach(f -> ids.add(f.id()));
        var missing=ids.stream().filter(id->!ce.exists(id)).sorted().toList();if(!missing.isEmpty())getLogger().warning(messages.render(messages.raw("missing-assets-log"),Map.of("count",missing.size(),"id",missing.getFirst())).toString());}
    private void reload(CommandSender sender){
        if(!reloading.compareAndSet(false,true)){reply(sender,"reload-busy",Map.of());return;}
        reply(sender,"reload-start",Map.of());
        try{io.execute(()->{
            try{var next=configuration.loadBundle();scheduler.global(()->{try{manager.cancelAll();configuration.publish(next);menu.invalidateAll();menu.refreshMaintenance();practice.invalidateOld();tutorialBooks.invalidateOld();tutorialMusic.invalidateOld();atlas.invalidate();validateAssets();reply(sender,"reload-ok",Map.of());}finally{reloading.set(false);}});}
            catch(Exception error){reloading.set(false);reply(sender,"reload-failed",Map.of("reason",String.valueOf(error.getMessage())));}
        });}catch(RejectedExecutionException e){reloading.set(false);reply(sender,"reload-busy",Map.of());}
    }
    private void reply(CommandSender sender,String key,Map<String,?> values){if(sender instanceof Player p)scheduler.player(p,()->messages.send(p,key,values));else messages.send(sender,key,values);}
    public void onDisable(){io.shutdownNow();if(tutorialBooks!=null)tutorialBooks.close();if(practice!=null)practice.close();if(tutorialMusic!=null)tutorialMusic.close();if(career!=null)career.close();if(atlas!=null)atlas.close();if(menu!=null)menu.close();if(manager!=null)manager.close();if(milestones!=null)milestones.close();if(scheduler!=null)scheduler.close();if(rodLore!=null)rodLore.clear();if(fishLore!=null)fishLore.clear();HandlerList.unregisterAll(this);}
}
