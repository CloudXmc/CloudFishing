import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.cloudxmc.fishing.CloudFishingPlugin;
import org.cloudxmc.fishing.api.*;
import org.cloudxmc.fishing.config.*;
import org.cloudxmc.fishing.gui.ValuationMenu;
import org.cloudxmc.fishing.manager.*;
import org.cloudxmc.fishing.text.*;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** 只用于隔离测试服；反射仅获取测试目标，不做反射调度。所有物品操作走玩家Entity。 */
public final class FishingAudit extends JavaPlugin implements Listener,CommandExecutor {
    private CloudFishingPlugin plugin;private TaskScheduler tasks;private ConfigurationManager config;
    private FishingManager manager;private CraftEngineAccess ce;private FishDataService data;private Messages messages;private RodService rods;
    private final Set<UUID> cancelCast=ConcurrentHashMap.newKeySet(),cancelReward=ConcurrentHashMap.newKeySet();
    private final Map<UUID,AtomicInteger> caught=new ConcurrentHashMap<>(),bites=new ConcurrentHashMap<>();
    private static Object field(Object target,String name)throws Exception{var f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    public void onEnable(){try{
        plugin=(CloudFishingPlugin)Bukkit.getPluginManager().getPlugin("CloudFishing");tasks=(TaskScheduler)field(plugin,"scheduler");
        config=(ConfigurationManager)field(plugin,"configuration");manager=(FishingManager)field(plugin,"manager");ce=(CraftEngineAccess)field(plugin,"ce");messages=(Messages)field(plugin,"messages");
        var rewards=field(manager,"rewards");data=(FishDataService)field(rewards,"data");rods=new RodService(plugin,messages);
        getCommand("fa").setExecutor(this);Bukkit.getPluginManager().registerEvents(this,this);
    }catch(Exception e){throw new IllegalStateException(e);}}
    public void onDisable(){cancelCast.clear();cancelReward.clear();caught.clear();bites.clear();HandlerList.unregisterAll((Listener)this);}
    private void say(Player p,String text){getLogger().info("FISH_AUDIT "+text);p.sendMessage("FISH_AUDIT "+text);}
    private void check(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    @EventHandler public void join(PlayerJoinEvent e){tasks.player(e.getPlayer(),()->{e.getPlayer().setOp(true);e.getPlayer().setInvulnerable(true);});}
    @EventHandler(priority=EventPriority.MONITOR) public void fish(PlayerFishEvent e){
        if(e.getClass()!=PlayerFishEvent.class)return;
        var id=e.getPlayer().getUniqueId();
        if(e.getState()==PlayerFishEvent.State.FISHING){
            if(cancelCast.contains(id)){e.setCancelled(true);return;}
            var hook=e.getHook();tasks.entity(hook,()->{hook.setWaitTime(20,30);hook.setLureTime(10,20);hook.setSkyInfluenced(false);hook.setRainInfluenced(false);},()->{},1,0);
        }
        if(e.getState()==PlayerFishEvent.State.BITE)bites.computeIfAbsent(id,k->new AtomicInteger()).incrementAndGet();
    }
    @EventHandler public void reward(FishCaughtEvent e){caught.computeIfAbsent(e.getPlayer().getUniqueId(),k->new AtomicInteger()).incrementAndGet();if(cancelReward.contains(e.getPlayer().getUniqueId()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOW) public void early(PlayerFishEvent e){if(e.getState()==PlayerFishEvent.State.BITE&&manager.active(e.getPlayer())){
        check(e.isCancelled()&&e.getExpToDrop()==0,"special BITE blocked before LOW rewards");
    }}
    public boolean onCommand(CommandSender sender,Command c,String label,String[] args){if(!(sender instanceof Player p))return true;
        tasks.player(p,()->{try{
            switch(args.length==0?"core":args[0]){
                case "core"->core(p);
                case "setup"->setup(p);
                case "ready"->{manager.cancel(p);p.closeInventory();p.getInventory().clear();p.setGameMode(GameMode.SURVIVAL);p.getInventory().setHeldItemSlot(0);
                    p.setTotalExperience(0);p.setLevel(0);p.setExp(0);
                    p.getInventory().setItemInMainHand(rods.initialize(ce.build("cloudx_fishing:rod_pole_crystal",p)));
                    var bait=ce.build("cloudx_fishing:bait_feather_fly",p);bait.setAmount(64);p.getInventory().setItemInOffHand(bait);say(p,"READY");}
                case "cancelcast"->{cancelCast.add(p.getUniqueId());say(p,"CANCEL_MODE");}
                case "vanilla"->{p.getInventory().setItemInMainHand(new ItemStack(Material.FISHING_ROD));say(p,"VANILLA_ROD");}
                case "audio"->{var audio=new FishingAudio();for(String action:FishingSettings.AUDIO_ACTIONS)audio.play(p,config.current(),action);say(p,"AUDIO_18_SENT");}
                case "normal"->{cancelCast.remove(p.getUniqueId());say(p,"NORMAL_MODE");}
                case "stats"->say(p,"STATS uses="+rods.remaining(p.getInventory().getItemInMainHand())+" bait="+p.getInventory().getItemInOffHand().getAmount()+" active="+manager.activeCount()+" bites="+bites.getOrDefault(p.getUniqueId(),new AtomicInteger()).get()+" rewards="+caught.getOrDefault(p.getUniqueId(),new AtomicInteger()).get());
                case "reward"->rewardCases(p);
                case "records"->{var service=(CatchMilestoneService)field(plugin,"milestones");for(double kg:new double[]{1,2,2,1,2.5})service.caught(new CatchMilestoneService.Catch(p.getUniqueId(),p.getName(),"cloudx_fishing:record_audit","纪录测试鱼","common",5,kg,30,"钻石路亚竿"));say(p,"RECORD_TEST_SENT");}
                case "counttest"->{var service=(CatchMilestoneService)field(plugin,"milestones");var id=UUID.nameUUIDFromBytes("CountProbe".getBytes(java.nio.charset.StandardCharsets.UTF_8));for(int n=0;n<101;n++)service.caught(new CatchMilestoneService.Catch(id,"CountProbe","cloudx_fishing:count_audit","次数测试鱼","common",1,1,10,"钻石路亚竿"));say(p,"COUNT_TEST_SENT");}
                case "nobait"->{p.getInventory().setItem(2,p.getInventory().getItemInOffHand());p.getInventory().setItemInOffHand(null);say(p,"NO_OFFHAND_BAIT");}
                case "menu"->((ValuationMenu)field(plugin,"menu")).open(p);
                case "active"->say(p,"ACTIVE "+manager.activeCount());
                case "nativeprobe"->nativeProbe(p,false);
                case "retireprobe"->nativeProbe(p,true);
                case "verifycatch"->{int left=rods.remaining(p.getInventory().getItemInMainHand());check(left>=98&&left<=100,"random wear 0-2");
                    var lore=p.getInventory().getItemInMainHand().getItemMeta().lore();check(lore.size()==1&&net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(lore.getFirst()).contains("耐久 "+left+"/100"),"live lore matches PDC");
                    check(p.getTotalExperience()==0&&p.getLevel()==0&&p.getExp()==0,"no vanilla XP");
                    check(bites.getOrDefault(p.getUniqueId(),new AtomicInteger()).get()==0,"custom fishing never waits for vanilla BITE");
                    int real=0;for(var item:p.getInventory().getStorageContents())if(item!=null&&!item.getType().isAir()&&data.read(item,ce).isPresent())real++;
                    check(real==1,"exactly one custom fish");say(p,"CATCH_CHECK_PASS durability="+left+" lore=PASS xp=0");}
                case "economy"->realEconomy(p);
                case "baitcancel"->{var rewards=(CatchRewardService)field(manager,"rewards");var original=p.getInventory().getItemInOffHand().clone();cancelReward.add(p.getUniqueId());
                    try{var chosen=config.current().pools().values().stream().flatMap(List::stream).findFirst().orElseThrow();rewards.reward(p,config.current(),chosen,99,new FishingSettings.Rod("cloudx_fishing:rod_lure_diamond","lure","diamond"),original);}finally{cancelReward.remove(p.getUniqueId());}
                    check(original.equals(p.getInventory().getItemInOffHand()),"cancelled custom reward keeps bait");say(p,"BAIT_CANCEL_PASS");}
                case "movement"->movementCase(p);
                case "clickspam"->{check(manager.active(p),"waiting session exists");var before=p.getInventory().getItemInMainHand().clone();for(int i=0;i<100;i++)manager.rightClick(p);
                    check(manager.active(p),"immediate repeated right click cannot retract cast");check(before.equals(p.getInventory().getItemInMainHand()),"spam no extra wear");say(p,"CLICK_SPAM_PASS");}
            }
        }catch(Throwable error){getLogger().severe("FISH_AUDIT FAIL "+error);error.printStackTrace();say(p,"FAIL "+error.getMessage());}});return true;
    }
    private void realEconomy(Player p)throws Exception{
        p.closeInventory();manager.cancel(p);p.getInventory().clear();
        var registration=Bukkit.getServicesManager().getRegistration(net.milkbowl.vault.economy.Economy.class);check(registration!=null,"Vault economy registered");var provider=registration.getProvider();provider.createPlayerAccount(p);
        check(provider.getName().equalsIgnoreCase("XConomy"),"XConomy provider");
        var economy=EconomyAccess.create();check(economy.available(),"real economy available");double before=economy.balance(p);
        var fish=fish(p,"common");var info=data.read(fish,ce).orElseThrow();double price=org.cloudxmc.fishing.model.FishValuation.unit(info.rarity(),info.stars(),info.kg(),info.cm(),config.current());p.getInventory().setItem(0,fish);
        fish.setAmount(64);p.getInventory().setItem(0,fish);
        var menu=(ValuationMenu)field(plugin,"menu");menu.open(p);var top=p.getOpenInventory().getTopInventory();menu.click(p,top,81,true);
        menu.click(p,top,48,true);menu.click(p,top,48,true);check(economy.balance(p)==before&&p.getInventory().getItem(0).getAmount()==64,"no early real sale");
        later(p,66,()->{
            menu.click(p,top,48,true);menu.click(p,top,48,true);check(economy.balance(p)==before,"same tick cannot bypass confirmation");
            later(p,8,()->{menu.click(p,top,48,true);menu.click(p,top,48,true);
            double after=economy.balance(p);check(Math.abs(after-before-price)<.011,"actual XConomy payout matches ONE fish price");
            check(p.getInventory().getItem(0).getAmount()==63,"real sale 64 to63 only");p.closeInventory();say(p,"REAL_ECONOMY_PASS provider="+provider.getName()+" paid="+(after-before)+" stack=64->63");
            });
        });
    }
    private void later(Player p,long ticks,Runnable action){tasks.entity(p,()->{try{action.run();}catch(Throwable error){getLogger().severe("FISH_AUDIT FAIL "+error);error.printStackTrace();say(p,"FAIL "+error);}},()->{},ticks,0);}

    private void movementCase(Player p)throws Exception{
        var session=((Map<?,?>)field(manager,"players")).get(p.getUniqueId());check(session!=null,"movement session");var game=(org.cloudxmc.fishing.model.GameState)field(session,"game");check(game!=null,"movement game");
        var encounter=game.encounter();var kind=encounter.getClass().getDeclaredField("kind");kind.setAccessible(true);var revision=encounter.getClass().getDeclaredField("revision");revision.setAccessible(true);
        kind.setInt(encounter,4);revision.setInt(encounter,revision.getInt(encounter)+1);
        var movement=field(session,"movement");var update=movement.getClass().getDeclaredMethod("update",session.getClass());update.setAccessible(true);update.invoke(movement,session);
        var from=p.getLocation();float yaw=from.getYaw();
        for(float delta:new float[]{12,-12,12}){
            var to=from.clone();to.setYaw(yaw+delta);to.setPitch(-30);var event=new PlayerMoveEvent(p,from,to);manager.movement(event);
            check(event.getTo().getPitch()==-30,"pitch remains free");
        }
        var locked=movement.getClass().getDeclaredField("locked");locked.setAccessible(true);check(!locked.getBoolean(movement),"alternating look frees yaw");
        kind.setInt(encounter,-1);revision.setInt(encounter,revision.getInt(encounter)+1);say(p,"MOVEMENT_PASS yawReleased=PASS pitchFree=PASS");
    }
    private void nativeProbe(Player p,boolean terminal)throws Exception{
        var table=(Map<?,?>)field(manager,"players");var session=table.get(p.getUniqueId());check(session!=null,"probe session");var hook=(FishHook)field(session,"hook");
        tasks.entity(hook,()->{try{check(TaskScheduler.owns(p),"probe owner");if(terminal)manager.cancel(p);
            var event=new PlayerFishEvent(p,null,hook,EquipmentSlot.HAND,PlayerFishEvent.State.CAUGHT_FISH);event.setExpToDrop(12);Bukkit.getPluginManager().callEvent(event);
            check(event.isCancelled()&&event.getExpToDrop()==0,"native loot/XP blocked");
            var fake=new PlayerFishEvent(p,null,hook,EquipmentSlot.HAND,PlayerFishEvent.State.CAUGHT_FISH){};fake.setExpToDrop(12);Bukkit.getPluginManager().callEvent(fake);
            check(fake.isCancelled()&&fake.getExpToDrop()==0,"fake derived native loot blocked");say(p,terminal?"RETIRED_NATIVE_PASS":"NATIVE_BLOCK_PASS");
        }catch(Throwable e){say(p,"FAIL "+e);throw new IllegalStateException(e);}},()->{},1,0);
    }
    private void setup(Player p){
        var base=new Location(p.getWorld(),8.5,101,1.5,0,35);
        p.teleportAsync(base).thenAccept(ok->tasks.player(p,()->{
            check(ok,"teleport");var world=p.getWorld();
            for(int x=1;x<=14;x++)for(int z=3;z<=14;z++)for(int y=98;y<=103;y++){
                var at=new Location(world,x,y,z);check(TaskScheduler.owns(at),"pool owner");world.getBlockAt(at).setType(y==98?Material.STONE:y<=100?Material.WATER:Material.AIR,false);
            }
            world.getBlockAt(8,100,1).setType(Material.STONE,false);world.getBlockAt(8,101,1).setType(Material.AIR,false);world.getBlockAt(8,102,1).setType(Material.AIR,false);
            p.setGameMode(GameMode.SURVIVAL);say(p,"SETUP_READY");
        }));
    }
    private ItemStack fish(Player p,String rarity){var f=config.current().pools().values().stream().flatMap(List::stream).filter(v->v.rarity().equals(rarity)).findFirst().orElseThrow();
        var item=ce.build(f.id(),p);item.setAmount(1);data.apply(item,data.create(f.id(),f.rarity(),config.current(),new Random(42)));return item;}
    private void core(Player p)throws Exception{
        manager.cancel(p);p.closeInventory();p.getInventory().clear();var cfg=config.current();int assets=0;
        for(String id:cfg.rods().keySet()){var item=ce.build(id,p);check(item!=null&&item.getType()==Material.FISHING_ROD,"rod "+id);check(!item.getItemMeta().hasLore(),"rod lore");assets++;}
        for(var b:cfg.baits()){var item=ce.build(b.id(),p);check(item!=null,"bait");check(item.getItemMeta().lore().size()==1,"bait lore");assets++;}
        for(var pool:cfg.pools().values())for(var f:pool){check(ce.build(f.id(),p)!=null,"fish "+f.id());assets++;}
        var rod=rods.initialize(ce.build(cfg.rods().keySet().iterator().next(),p));check(rods.remaining(rod)==100,"initial100");
        check(rod.getItemMeta().lore().size()==1,"one durability lore");
        var shared=rod.getItemMeta();shared.lore(List.of(net.kyori.adventure.text.Component.text("other-plugin"),shared.lore().getFirst()));rod.setItemMeta(shared);
        var worn=rods.consume(rod,2);check(rods.remaining(worn)==98&&worn.getItemMeta().lore().size()==2,"random loss and preserve other lore");
        check(rods.initialize(worn).equals(worn),"lore refresh idempotent");check(rods.remaining(rods.consume(worn,0))==98,"zero wear");
        for(int i=0;i<100;i++)rod=rods.consume(rod);check(rods.remaining(rod)==0,"lastuse0");p.getInventory().setItem(0,rod);check(rods.breakExhausted(p,rods.identity(rod)),"exhaustedremoved");
        var real=fish(p,"common");check(data.read(real,ce).isPresent(),"signed fish");check(real.getItemMeta().lore().size()==2,"two lore");
        var forged=real.clone();var meta=forged.getItemMeta();meta.getPersistentDataContainer().set(new NamespacedKey(plugin,"fish_record"),PersistentDataType.STRING,"tampered");forged.setItemMeta(meta);check(data.read(forged,ce).isEmpty(),"HMACreject");
        check(data.read(ce.build(ce.id(real),p),ce).isEmpty(),"CEsampleReject");
        for(double[] dims:new double[][]{{.005,.5},{.001,.1},{1,100},{60,10000}}){
            var sample=real.clone();data.apply(sample,new FishDataService.Data(ce.id(real),"common",5,dims[0],dims[1],UUID.randomUUID().toString()));
            check(data.read(sample,ce).isPresent(),"g/mm and100m signed roundtrip");
            var display=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(sample.getItemMeta().lore().get(1));
            check(display.equals(FishMeasurements.weight(dims[0])+" "+FishMeasurements.length(dims[1])),"automatic units in lore "+display);
        }
        menuCases(p,0,assets);
    }
    private void menuCases(Player p,int index,int assets){
        if(index==4){menuLifecycle(p,()->{p.closeInventory();p.getInventory().clear();say(p,"CORE_PASS assets="+assets+" rods100=PASS HMAC=PASS GUI=PASS");});return;}
        String name=List.of("success","failure","exception","stale").get(index);
        menuCase(p,name,index==0,index==2,index==3,()->menuCases(p,index+1,assets));
    }
    private void menuCase(Player p,String name,boolean succeed,boolean throwing,boolean stale,Runnable next){
        p.closeInventory();p.getInventory().clear();var item=fish(p,"common");item.setAmount(64);p.getInventory().setItem(0,item);AtomicInteger calls=new AtomicInteger();
        EconomyAccess economy=new EconomyAccess(){public boolean available(){return true;}public double balance(Player p){return 100;}
            public boolean deposit(Player p,double amount){calls.incrementAndGet();check(p.getInventory().getItem(0).getAmount()==63,"remove ONE before credit");if(throwing)throw new IllegalStateException("EXPECTED_TEST_PROVIDER_EXCEPTION");return succeed;}};
        var menu=new ValuationMenu(config,messages,ce,data,economy,tasks);menu.open(p);var top=p.getOpenInventory().getTopInventory();
        long started=System.nanoTime();menu.click(p,top,81,true);var border=top.getItem(0).getItemMeta();check(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(border.displayName()).equals("✧ 闪闪发光的边框 ✧"),"border name");
        check(top.getItem(10).getAmount()==1&&data.read(top.getItem(10),ce).isEmpty(),"one unsigned preview");
        menu.click(p,top,48,true);menu.click(p,top,48,true);check(calls.get()==0&&p.getInventory().getItem(0).getAmount()==64,"estimating blocks early double click");
        later(p,40,()->{menu.click(p,top,48,true);menu.click(p,top,48,true);check(calls.get()==0,"not ready before three seconds");});
        later(p,66,()->{
            check(System.nanoTime()-started>=3_000_000_000L,"three second minimum");
            var previous=config.current();if(stale)try{config.publish(config.load());}catch(Exception e){throw new IllegalStateException(e);}
            menu.click(p,top,48,true);menu.click(p,top,48,true);check(calls.get()==0,"same tick cannot bypass confirmation");
            later(p,8,()->{menu.click(p,top,48,true);menu.click(p,top,48,true);
            if(stale){check(calls.get()==0,"stale no payout");config.publish(previous);}
            else{check(calls.get()==1,"exactly once payout attempt");var restored=p.getInventory().getItem(0);check(restored.getAmount()==(succeed||throwing?63:64),"single item inventory outcome "+name);}
            menu.close(p,top);menu.close();say(p,"GUI_"+name.toUpperCase()+"_PASS");next.run();
            });
        });
    }
    private void menuLifecycle(Player p,Runnable next){
        p.closeInventory();p.getInventory().clear();var first=fish(p,"common");first.setAmount(64);p.getInventory().setItem(0,first);p.getInventory().setItem(1,fish(p,"rare"));
        AtomicInteger calls=new AtomicInteger();EconomyAccess economy=new EconomyAccess(){public boolean available(){return true;}public double balance(Player p){return 0;}public boolean deposit(Player p,double value){calls.incrementAndGet();return true;}};
        var menu=new ValuationMenu(config,messages,ce,data,economy,tasks);menu.open(p);var top=p.getOpenInventory().getTopInventory();menu.click(p,top,81,true);
        later(p,30,()->{menu.click(p,top,82,true);});
        later(p,70,()->{menu.click(p,top,48,true);menu.click(p,top,48,true);check(calls.get()==0,"switching resets three second timer");menu.close(p,top);p.closeInventory();});
        later(p,100,()->{menu.click(p,top,48,true);check(calls.get()==0&&p.getInventory().getItem(0).getAmount()==64,"closed quote never pays or removes");
            menu.open(p);var reopened=p.getOpenInventory().getTopInventory();menu.click(p,reopened,81,true);menu.invalidateAll();
            later(p,66,()->{menu.click(p,reopened,48,true);check(calls.get()==0,"reload cancellation cannot finish old estimate");menu.close();say(p,"GUI_LIFECYCLE_PASS switch=PASS close=PASS reload=PASS");next.run();});
        });
    }
    private void rewardCases(Player p)throws Exception{
        p.closeInventory();p.getInventory().clear();var rewards=(CatchRewardService)field(manager,"rewards");
        cancelReward.add(p.getUniqueId());var chosen=config.current().pools().values().stream().flatMap(List::stream).findFirst().orElseThrow();rewards.reward(p,config.current(),chosen,99,new FishingSettings.Rod("cloudx_fishing:rod_lure_diamond","lure","diamond"));check(p.getInventory().firstEmpty()==0,"cancel custom reward");cancelReward.remove(p.getUniqueId());
        for(String rarity:FishingSettings.RARITIES){var f=config.current().pools().values().stream().flatMap(List::stream).filter(v->v.rarity().equals(rarity)).findFirst().orElseThrow();rewards.reward(p,config.current(),f,99,new FishingSettings.Rod("cloudx_fishing:rod_lure_diamond","lure","diamond"));}
        int n=0;for(var item:p.getInventory().getStorageContents())if(item!=null&&!item.getType().isAir()){check(data.read(item,ce).isPresent(),"reward signed");check(item.getItemMeta().lore().size()==2,"reward lore");n++;}check(n==5,"5 rewards");say(p,"REWARD_PASS count=5 expectedBroadcasts=2");
    }
}
