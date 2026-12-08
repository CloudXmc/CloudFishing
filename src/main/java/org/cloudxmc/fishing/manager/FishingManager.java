package org.cloudxmc.fishing.manager;

import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.*;
import org.cloudxmc.fishing.model.*;
import org.cloudxmc.fishing.text.*;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.event.player.PlayerFishEvent;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** 唯一抛竿/游戏事务入口；玩家与鱼钩分属的实体调度不能互相读取live状态。 */
public final class FishingManager implements AutoCloseable {
    private final ConfigurationManager configuration;private final CraftEngineAccess ce;private final RodService rods;
    private final TaskScheduler scheduler;private final Messages messages;private final FishingHud hud;
    private final FishingAudio audio;private final CatchRewardService rewards;
    private final CastBaitService baitGate;
    private final FishingFeedback feedback;
    private final ClickThrottle castClicks=new ClickThrottle(),actionClicks=new ClickThrottle();
    private static final long CAST_CLICK_NANOS=750_000_000L,ACTION_CLICK_NANOS=200_000_000L;
    private final ConcurrentMap<UUID,FishingSession> players=new ConcurrentHashMap<>(),hooks=new ConcurrentHashMap<>();
    private final AtomicInteger count=new AtomicInteger();private volatile boolean closed;
    public FishingManager(ConfigurationManager config,CraftEngineAccess ce,RodService rods,TaskScheduler scheduler,Messages messages,FishingHud hud,FishingAudio audio,CatchRewardService rewards,CastBaitService baitGate){
        this.configuration=config;this.ce=ce;this.rods=rods;this.scheduler=scheduler;this.messages=messages;this.hud=hud;this.audio=audio;this.rewards=rewards;
        this.baitGate=baitGate;
        this.feedback=new FishingFeedback(audio);
    }
    public boolean special(ItemStack item){return configuration.current().rods().containsKey(ce.id(item));}
    public int activeCount(){return count.get();}
    public boolean active(Player p){return players.containsKey(p.getUniqueId());}
    public void cast(PlayerFishEvent event){
        var p=event.getPlayer();if(!TaskScheduler.owns(p)){event.setCancelled(true);return;}
        var hand=event.getHand();if(hand==null||hand!=EquipmentSlot.HAND){baitGate.vanilla(event);return;}
        var original=p.getInventory().getItem(hand);var cfg=configuration.current();var rod=cfg.rods().get(ce.id(original));if(rod==null){baitGate.vanilla(event);return;}
        long now=System.nanoTime();
        if(!castClicks.acquire(p.getUniqueId(),now,CAST_CLICK_NANOS)){event.setCancelled(true);return;}
        if(!cfg.enabled()||closed||!p.hasPermission("cloudfishing.use")){reject(event,"disabled");return;}
        if(p.getWorld().getEnvironment()!=World.Environment.NORMAL){reject(event,"overworld-only");return;}
        if(active(p)){reject(event,"busy");return;}
        if(original.getAmount()!=1||rods.remaining(original)<=0){reject(event,"rod-broken");if(rods.remaining(original)<=0)p.getInventory().setItem(hand,null);return;}
        // 只检查副手；不查主背包、不自动换饵。
        var offhand=p.getInventory().getItemInOffHand();String baitId=ce.id(offhand);
        var bait=cfg.baits().stream().filter(b->b.id().equals(baitId)).findFirst().orElse(null);
        if(bait==null){reject(event,"no-bait");return;}
        if(count.incrementAndGet()>cfg.maximum()){count.decrementAndGet();reject(event,"capacity");return;}
        var session=new FishingSession(p,event.getHook(),cfg,rod,hand,original,offhand,bait);
        if(players.putIfAbsent(p.getUniqueId(),session)!=null){count.decrementAndGet();reject(event,"busy");return;}
        hooks.put(session.hookId,session);
        actionClicks.acquire(p.getUniqueId(),now,CAST_CLICK_NANOS);
        // 此时事件仍会经过MONITOR，下一tick最终核对后才扣竿次数和副手鱼饵。
        session.commitTask=scheduler.entity(p,()->{
            if(session.terminal.get())return;
            if(event.isCancelled()){finish(session,null,false);return;}
            if(session.config!=configuration.current()){finish(session,"cancelled",true);return;}
            if(!p.isOnline()||p.isDead()||!p.getInventory().getItem(hand).equals(session.expectedRod)
                    ||!p.getInventory().getItemInOffHand().equals(session.expectedBait)){finish(session,"changed",true);return;}
            int loss=RodWear.choose(cfg.wearRolls(),ThreadLocalRandom.current().nextDouble());
            var edited=rods.consume(session.expectedRod,loss);
            p.getInventory().setItem(hand,edited);
            session.rodIdentity=rods.identity(edited);session.remaining=rods.remaining(edited);
            session.chance=FishingMath.chance(bait.chance(),cfg.bonuses().get(rod.tier()),cfg.maximumChance());
            session.committed=true;audio.play(p,cfg,"cast");start(session);
        },()->retired(session),1,0);
        if(session.terminal.get())session.commitTask.cancel();
    }
    private void reject(PlayerFishEvent e,String key){e.setCancelled(true);messages.send(e.getPlayer(),key);}
    private void start(FishingSession s){
        s.playerTask=scheduler.entity(s.player,()->tick(s),()->retired(s),1,s.config.period());
        if(s.terminal.get())s.playerTask.cancel();
        // 原版只作鱼线/浮漂载体，等待和咬钩完全由本插件计时。
        scheduler.entity(s.hook,()->{if(s.terminal.get())return;s.hook.setWaitTime(72000,72000);s.hook.setLureTime(72000,72000);s.hook.setApplyLure(false);s.hook.setSkyInfluenced(false);s.hook.setRainInfluenced(false);},()->retired(s),1,0);
        s.hookTask=scheduler.entity(s.hook,()->{
            if(s.terminal.get())return;
            var loc=s.hook.getLocation();if(!TaskScheduler.owns(loc))return;
            String biome=loc.getBlock().getBiome().getKey().toString();var below=loc.clone().subtract(0,.3,0);
            boolean water=loc.getBlock().getType()==Material.WATER||(TaskScheduler.owns(below)&&below.getBlock().getType()==Material.WATER);
            s.hookView.set(new FishingSession.HookView(loc.getWorld().getUID(),loc.getX(),loc.getY(),loc.getZ(),biome,water));
            s.hookEffects.tick(s.hook,s.effectFrame.get(),water);
        },()->retired(s),1,2);
        if(s.terminal.get())s.hookTask.cancel();
    }
    /** BITE的调用者为鱼钩线程，只看UUID/原子标记，不访问玩家背包或状态。 */
    public void interceptNative(PlayerFishEvent event){
        if(!hooks.containsKey(event.getHook().getUniqueId()))return;
        if(event.getClass()!=PlayerFishEvent.class){event.setCancelled(true);event.setExpToDrop(0);return;}
        if(!event.isCancelled())hookEvent(event);
        enforceNative(event);
    }
    public void enforceNative(PlayerFishEvent event){
        var s=hooks.get(event.getHook().getUniqueId());if(s==null)return;
        if(s.terminal.get()||switch(event.getState()){case BITE,CAUGHT_FISH,CAUGHT_ENTITY,REEL_IN,IN_GROUND,FAILED_ATTEMPT->true;default->false;}){
            event.setCancelled(true);event.setExpToDrop(0);
        }
    }
    public void hookEvent(PlayerFishEvent event){
        var s=hooks.get(event.getHook().getUniqueId());if(s==null)return;if(s.terminal.get()){event.setCancelled(true);return;}
        switch(event.getState()){
            case BITE -> event.setCancelled(true);
            case CAUGHT_FISH -> event.setCancelled(true);
            case CAUGHT_ENTITY -> {event.setCancelled(true);finish(s,"cancelled",true);}
            case REEL_IN -> {event.setCancelled(true);scheduler.player(s.player,()->rightClick(s.player));}
            case IN_GROUND -> {event.setCancelled(true);finish(s,null,true);}
            case FAILED_ATTEMPT -> event.setCancelled(true);
            default -> {}
        }
    }
    public void rightClick(Player p){
        if(!TaskScheduler.owns(p))throw new IllegalStateException("Entity ownership");
        var s=players.get(p.getUniqueId());if(s==null||s.terminal.get())return;
        long now=System.nanoTime();
        if(s.game==null&&!castClicks.acquire(p.getUniqueId(),now,CAST_CLICK_NANOS))return;
        if(!actionClicks.acquire(p.getUniqueId(),now,s.game==null?CAST_CLICK_NANOS:ACTION_CLICK_NANOS))return;
        if(s.game==null){cancel(p);return;}applyClick(p,s);
    }
    public void click(Player p){
        if(!TaskScheduler.owns(p))throw new IllegalStateException("Entity ownership");
        var s=players.get(p.getUniqueId());if(s!=null&&s.game!=null&&!s.terminal.get()&&actionClicks.acquire(p.getUniqueId(),System.nanoTime(),ACTION_CLICK_NANOS))applyClick(p,s);
    }
    private void applyClick(Player p,FishingSession s){
        int before=s.game.progress(),mistakes=s.game.mistakes();s.game.click();feedback.input(p,s.config,s.feedback,s.game,before,mistakes);
        if(s.game.progress()>before&&s.game.age()-s.lastSwing>=4){s.lastSwing=s.game.age();s.pulse++;p.swingMainHand();}
    }
    public boolean playing(Player p){var s=players.get(p.getUniqueId());return s!=null&&s.game!=null&&!s.terminal.get();}
    private void tick(FishingSession s){
        if(s.terminal.get())return;var p=s.player;s.age+=s.config.period();
        if(closed||s.config!=configuration.current()||!p.isOnline()||p.isDead()){finish(s,null,true);return;}
        if(s.age>s.config.castSeconds()*20){finish(s,"timeout",true);return;}
        var held=p.getInventory().getItem(s.hand);
        if(held.getType()!=Material.FISHING_ROD||!rods.identity(held).equals(s.rodIdentity)){finish(s,"cancelled",true);return;}
        var hook=s.hookView.get();
        if(hook!=null)feedback.origin(s.feedback,new FishingAudio.Origin(hook.world(),hook.x(),hook.y(),hook.z()));
        if(s.game==null)feedback.waiting(p,s.config,s.feedback,s.age,hook!=null&&hook.water());
        if(hook!=null){var loc=p.getLocation();if(!loc.getWorld().getUID().equals(hook.world())
                    ||Math.pow(loc.getX()-hook.x(),2)+Math.pow(loc.getY()-hook.y(),2)+Math.pow(loc.getZ()-hook.z(),2)>s.config.distance()*s.config.distance()){
                finish(s,"escaped",true);return;}}
        if(s.game==null){
            if(hook!=null&&hook.water())s.waterTicks+=s.config.period();else s.waterTicks=0;
            if(s.waterTicks>=s.waitTicks&&hook!=null){
                var pool=s.config.pools().get(hook.biome());if(pool==null)pool=s.config.pools().get(s.config.fallback());
                if(pool==null||!hook.water()){finish(s,"escaped",true);return;}
                s.fish=FishingMath.choose(pool,ThreadLocalRandom.current().nextDouble());
                if(!ce.exists(s.fish.id())){messages.send(p,"missing-item",Map.of("id",s.fish.id()));finish(s,null,true);return;}
                s.game=new GameState(s.rod.type(),s.config.difficulties().get(s.fish.rarity()),s.gameSeed);s.playing.set(true);
                audio.playAt(p,s.config,"bite",new FishingAudio.Origin(hook.world(),hook.x(),hook.y(),hook.z()));
            }else if(s.age>s.config.castSeconds()*20){finish(s,"timeout",true);return;}
            else{hud.waiting(p,s.config,s.bait.name(),s.chance,s.remaining,s.age);prompt(s,"prompts.waiting");return;}
        }
        s.movement.update(s);
        s.game.tick(s.config.period(),p.isSneaking(),p.getLocation().getPitch()<=-25,s.movement.backward(p,hook),s.movement.struggled(p));
        var playerLoc=p.getLocation();s.effectFrame.set(new HookEffects.Frame(s.rod.type(),s.game.progress(),s.game.tension(),s.game.surge(),s.pulse,playerLoc.getX(),playerLoc.getZ()));
        feedback.game(p,s.config,s.feedback,s.game,p.isSneaking());
        prompt(s,s.game.landing()?"prompts.landing":s.game.encounter().active()?"encounters."+s.game.encounter().kind():"prompts."+s.rod.type());
        hud.game(p,s.config,s.game,s.remaining);
        if(s.game.broken()){audio.play(p,s.config,"line_break");finish(s,"line-broken",true);}
        else if(s.game.age()>s.config.gameSeconds()*20){finish(s,"timeout",true);}
        else if(s.game.won()&&s.age>=s.config.minimumCatchSeconds()*20){
            if(!terminate(s))return;
            cleanupPlayer(s,true);
            if(ThreadLocalRandom.current().nextDouble()*100<s.chance)rewards.reward(p,s.config,s.fish,s.remaining,s.rod,s.expectedBait);
            else {audio.play(p,s.config,"escape");FishingPrompts.show(p,messages,"prompts.escaped",Map.of());}
        }
    }
    private void prompt(FishingSession s,String key){if(!key.equals(s.prompt)||s.age-s.promptAt>=20){s.prompt=key;s.promptAt=s.age;FishingPrompts.show(s.player,messages,key,Map.of());}}
    private boolean terminate(FishingSession s){if(!s.terminal.compareAndSet(false,true))return false;
        players.remove(s.playerId,s);count.decrementAndGet();s.cancelTasks();return true;}
    private void retired(FishingSession s){if(!terminate(s))return;removeHook(s);scheduler.player(s.player,()->cleanupPlayer(s,false));}
    private void removeHook(FishingSession s){if(!scheduler.active()){hooks.remove(s.hookId,s);return;}
        scheduler.entity(s.hook,()->{try{if(s.hook.isValid())s.hook.remove();}finally{hooks.remove(s.hookId,s);}},()->hooks.remove(s.hookId,s),1,0);}
    private void cleanupPlayer(FishingSession s,boolean removeHook){
        s.player.sendActionBar(net.kyori.adventure.text.Component.empty());
        s.player.clearTitle();
        if(!s.rodIdentity.isEmpty()&&rods.breakExhausted(s.player,s.rodIdentity))messages.send(s.player,"rod-broken");
        if(removeHook)removeHook(s);
    }
    private void finish(FishingSession s,String key,boolean removeHook){if(!terminate(s))return;
        // 鱼钩清理不依赖玩家下一tick还能运行，退出/退休也不会留下本插件跟踪实体。
        if(removeHook)removeHook(s);else hooks.remove(s.hookId,s);
        if(TaskScheduler.owns(s.player)){cleanupPlayer(s,false);finishFeedback(s,key);}
        else scheduler.player(s.player,()->{cleanupPlayer(s,false);finishFeedback(s,key);});}
    private void finishFeedback(FishingSession s,String key){if(key==null||!s.player.isOnline())return;
        if(java.util.Set.of("cancelled","escaped","timeout","line-broken","changed").contains(key))FishingPrompts.show(s.player,messages,"prompts."+key,Map.of());else messages.send(s.player,key);
        if(key.equals("cancelled"))audio.play(s.player,s.config,"retrieve");else if(key.equals("timeout")||key.equals("escaped"))audio.play(s.player,s.config,"escape");}
    public void cancel(Player p){baitGate.quit(p);var s=players.get(p.getUniqueId());if(s!=null)finish(s,"cancelled",true);}
    public void forget(Player p){cancel(p);castClicks.forget(p.getUniqueId());actionClicks.forget(p.getUniqueId());}
    public void validateVanillaCatch(PlayerFishEvent event){if(!hooks.containsKey(event.getHook().getUniqueId()))baitGate.validateCatch(event);}
    public void chargeVanillaCatch(PlayerFishEvent event){if(!hooks.containsKey(event.getHook().getUniqueId()))baitGate.chargeCatch(event);}
    public void movement(org.bukkit.event.player.PlayerMoveEvent event){var s=players.get(event.getPlayer().getUniqueId());if(s!=null&&s.game!=null&&!s.terminal.get())s.movement.move(event);}
    public void cancelAll(){castClicks.clear();actionClicks.clear();for(var s:players.values())scheduler.player(s.player,()->finish(s,"cancelled",true));}
    public void close(){closed=true;baitGate.close();for(var s:players.values())if(terminate(s)){
        // 禁用不跨Region移除原版鱼钩；同owner可清理耗尽竿，其他在下一次登录/使用时处理。
        if(TaskScheduler.owns(s.player))cleanupPlayer(s,false);
    }players.clear();hooks.clear();castClicks.clear();actionClicks.clear();}
}
