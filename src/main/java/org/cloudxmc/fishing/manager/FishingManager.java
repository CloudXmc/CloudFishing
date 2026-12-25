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
    private final VanillaHooks vanillaHooks = new VanillaHooks();
    private final FishingFeedback feedback;
    private final HeldRods heldRods;
    private final ClickThrottle castClicks=new ClickThrottle(),actionClicks=new ClickThrottle();
    private static final long CAST_CLICK_NANOS=750_000_000L,ACTION_CLICK_NANOS=200_000_000L;
    private final ConcurrentMap<UUID,FishingSession> players=new ConcurrentHashMap<>(),hooks=new ConcurrentHashMap<>();
    private final AtomicInteger count=new AtomicInteger();private volatile boolean closed;
    public FishingManager(ConfigurationManager config,CraftEngineAccess ce,RodService rods,TaskScheduler scheduler,Messages messages,FishingHud hud,FishingAudio audio,CatchRewardService rewards,CastBaitService baitGate){
        this.configuration=config;this.ce=ce;this.rods=rods;this.scheduler=scheduler;this.messages=messages;this.hud=hud;this.audio=audio;this.rewards=rewards;
        this.baitGate=baitGate;
        this.feedback=new FishingFeedback(audio);
        this.heldRods=new HeldRods(config,ce,scheduler);
    }
    public boolean special(ItemStack item){return configuration.current().rods().containsKey(ce.id(item));}
    public int activeCount(){return count.get();}
    public boolean active(Player p){return players.containsKey(p.getUniqueId());}
    public boolean hasCast(Player player) {
        return active(player) || vanillaHooks.has(player.getUniqueId());
    }
    public void rememberVanilla(PlayerFishEvent event) {
        var player = event.getPlayer();
        var hook = event.getHook();
        if (closed || !configuration.current().enabled() || !TaskScheduler.owns(player)
                || !TaskScheduler.owns(hook) || active(player)) return;
        vanillaHooks.remember(player.getUniqueId(), hook);
    }

    public void hookRemoved(FishHook hook) {
        vanillaHooks.removed(hook.getUniqueId());
    }

    public void refreshHeld(Player p) {
        if (!closed && TaskScheduler.owns(p) && !active(p)) heldRods.refresh(p);
    }

    /** 只供玩家物品离手的事件清理展示标记，不转移物品。 */
    public ItemStack unmarkHeld(Player player, ItemStack item) {
        if (item==null || item.getType()!=Material.FISHING_ROD || !TaskScheduler.owns(player)) return null;
        var session = players.get(player.getUniqueId());
        if (session==null) return heldRods.unmark(item);
        if (session.spent || session.rodIdentity.isEmpty() || !session.rodIdentity.equals(rods.identity(item))) return null;
        var clean = item.clone();
        return RodPresentation.clearMarker(clean) ? clean : null;
    }

    public void held(Player player, int slot) {
        if (!TaskScheduler.owns(player)) return;
        if (active(player)) abort(player);
        else retractVanilla(player, slot);
        heldRods.stop(player);
    }

    public boolean retractVanilla(Player player, int slot) {
        if (closed || !TaskScheduler.owns(player) || !vanillaHooks.has(player.getUniqueId())) return false;
        var selected = player.getInventory().getItem(slot);
        if (selected == null || selected.getType() != Material.FISHING_ROD || !special(selected)) return false;
        return vanillaHooks.retract(player.getUniqueId(), scheduler);
    }

    public void cast(PlayerFishEvent event){
        var p=event.getPlayer();if(!TaskScheduler.owns(p)){event.setCancelled(true);return;}
        var hand = event.getHand();
        if (hand != EquipmentSlot.HAND) {
            baitGate.vanilla(event);
            return;
        }
        var original = p.getInventory().getItem(hand);
        var cfg = configuration.current();
        var rod = cfg.rods().get(ce.id(original));
        // 普通竿不查饵、不占小游戏名额，也不进入特殊竿的冷却。
        if (rod == null) return;
        long now=System.nanoTime();
        if(!castClicks.acquire(p.getUniqueId(),now,CAST_CLICK_NANOS)){event.setCancelled(true);return;}
        if(!cfg.enabled()||closed||!p.hasPermission("cloudfishing.use")){reject(event,"disabled");return;}
        if(p.getWorld().getEnvironment()!=World.Environment.NORMAL){reject(event,"overworld-only");return;}
        if(active(p)){reject(event,"busy");return;}
        int remaining = rods.remaining(original);
        if(original.getAmount()!=1||remaining<=0){reject(event,"rod-broken");if(remaining<=0)p.getInventory().setItem(hand,null);return;}
        // 主手特殊竿只读取副手的实际鱼饵。旧挂饵交由背包迁移退回，不能代替副手。
        var offhand = p.getInventory().getItemInOffHand();
        var bait = BaitItems.identify(cfg, ce, offhand);
        if (bait == null) { reject(event,"no-bait"); return; }
        if (!BaitItems.loaded(original).isEmpty()) { reject(event,"tin.return-space"); return; }
        if(count.incrementAndGet()>cfg.maximum()){count.decrementAndGet();reject(event,"capacity");return;}
        if(!TaskScheduler.owns(event.getHook())){count.decrementAndGet();reject(event,"cancelled");return;}
        var display=heldRods.take(p,rod);
        var session=new FishingSession(p,event.getHook(),cfg,rod,hand,original,offhand,bait,display,rods);
        session.rodIdentity=rods.identity(original);
        if(players.putIfAbsent(p.getUniqueId(),session)!=null){display.close();count.decrementAndGet();reject(event,"busy");return;}
        // Paper 26.3 在 FISHING 事件之后才追踪鱼钩。只隐藏这一枚判定钩。
        try {
            event.getHook().setVisibleByDefault(false);
        } catch (RuntimeException failure) {
            finish(session,null,false);
            event.setCancelled(true);
            throw failure;
        }
        hooks.put(session.hookId,session);
        actionClicks.acquire(p.getUniqueId(),now,CAST_CLICK_NANOS);
        // 等待事件派发结束，下一刻只提交耐久。副手饵在成功发鱼时才扣。
        session.commitTask=scheduler.entity(p,()->{
            if(session.terminated())return;
            if(event.isCancelled()){rejectPending(session,null,false);return;}
            if(session.config!=configuration.current()){finish(session,"cancelled",true);return;}
            if(!p.isOnline()||p.isDead()||!session.worldId.equals(p.getWorld().getUID())
                    || !p.getInventory().getItem(hand).equals(session.expectedRod)
                    ||!session.expectedBait.equals(p.getInventory().getItemInOffHand())){rejectPending(session,"changed",true);return;}
            int loss=RodWear.choose(cfg.wearRolls(),ThreadLocalRandom.current().nextDouble());
            var edited=rods.consume(session.expectedRod,loss);
            if(!session.presentation.begin(session, edited) || session.terminated()
                    || !session.expectedRod.equals(p.getInventory().getItem(hand))
                    || !session.expectedBait.equals(p.getInventory().getItemInOffHand())){
                finish(session,"cancelled",true);
                return;
            }
            p.getInventory().setItem(hand,edited);
            session.rodIdentity=rods.identity(edited);session.remaining=rods.remaining(edited);
            session.chance=FishingMath.chance(bait.chance(),cfg.bonuses().get(rod.tier()),cfg.maximumChance());
            session.committed=true;start(session);
        },()->retired(session),1,0);
        if(session.terminated())session.commitTask.cancel();
    }
    private void reject(PlayerFishEvent e,String key){e.setCancelled(true);messages.send(e.getPlayer(),key);}
    private void start(FishingSession s){
        s.playerTask=scheduler.entity(s.player,()->tick(s),()->retired(s),1,1);
        if(s.terminated())s.playerTask.cancel();
        // 服务端保留物理判定和落水特效，客户端显示独立鱼线和浮漂。
        scheduler.entity(s.hook,()->{if(s.terminated())return;s.hook.setWaitTime(72000,72000);s.hook.setLureTime(72000,72000);s.hook.setApplyLure(false);s.hook.setSkyInfluenced(false);s.hook.setRainInfluenced(false);},()->retired(s),1,0);
        s.hookTask=scheduler.entity(s.hook,()->{
            if(!s.active())return;
            var loc=s.hook.getLocation();if(!TaskScheduler.owns(loc))return;
            String biome=loc.getBlock().getBiome().getKey().toString();var below=loc.clone().subtract(0,.3,0);
            boolean water=loc.getBlock().getType()==Material.WATER||(TaskScheduler.owns(below)&&below.getBlock().getType()==Material.WATER);
            s.hookView.set(new FishingSession.HookView(loc.getWorld().getUID(),loc.getX(),loc.getY(),loc.getZ(),biome,water));
            if ((++s.hookFrames & 1) == 0) s.hookEffects.tick(s.hook,s.effectFrame.get(),water);
        },()->retired(s),1,1);
        if(s.terminated())s.hookTask.cancel();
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
        if(s.terminated()||switch(event.getState()){case BITE,CAUGHT_FISH,CAUGHT_ENTITY,REEL_IN,IN_GROUND,FAILED_ATTEMPT->true;default->false;}){
            event.setCancelled(true);event.setExpToDrop(0);
        }
    }
    public void hookEvent(PlayerFishEvent event){
        var s=hooks.get(event.getHook().getUniqueId());if(s==null)return;if(!s.active()){event.setCancelled(true);return;}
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
        var s=players.get(p.getUniqueId());if(s==null||!s.active())return;
        long now=System.nanoTime();
        if(s.game==null&&!castClicks.acquire(p.getUniqueId(),now,CAST_CLICK_NANOS))return;
        if(!actionClicks.acquire(p.getUniqueId(),now,s.game==null?CAST_CLICK_NANOS:ACTION_CLICK_NANOS))return;
        if(s.game==null){cancel(p);return;}applyClick(p,s);
    }
    public void click(Player p){
        if(!TaskScheduler.owns(p))throw new IllegalStateException("Entity ownership");
        var s=players.get(p.getUniqueId());if(s!=null&&s.game!=null&&s.active()&&actionClicks.acquire(p.getUniqueId(),System.nanoTime(),ACTION_CLICK_NANOS))applyClick(p,s);
    }
    private void applyClick(Player p,FishingSession s){
        // 途中侧冲仍能右键。已锁定的轮次和追鱼操作不重复播放错误反馈。
        if (!s.game.encounter().active() && (s.game.targetUsed() || s.game.line().tracking() || s.game.landing())) return;
        int before=s.game.progress(),mistakes=s.game.mistakes();s.game.click();feedback.input(p,s.config,s.feedback,s.game,before,mistakes);
        if(s.game.progress()>before&&s.game.age()-s.lastSwing>=4){s.lastSwing=s.game.age();s.pulse++;}
    }
    public boolean playing(Player p){var s=players.get(p.getUniqueId());return s!=null&&s.game!=null&&s.active();}
    private void tick(FishingSession s){
        if (s.terminated()) return;
        var p = s.player;
        // 首帧及后续逻辑仍遵循服主配置的步长，动作期间额外帧只做显示。
        boolean logic = s.frames++ % s.config.period() == 0;
        // 即使服主将逻辑步长设为 10，换视角和转身也要每刻更新竿、线与漂。
        if (closed || s.config != configuration.current() || !p.isOnline() || p.isDead()
                || !s.worldId.equals(p.getWorld().getUID())) { finish(s,null,true); return; }
        var held = p.getInventory().getItem(s.hand);
        if (held.getType()!=Material.FISHING_ROD || !rods.identity(held).equals(s.rodIdentity)) {
            finish(s,s.retrieving() ? null : "cancelled",true);
            return;
        }
        if (s.retrieving()) {
            if (s.presentation.returned()) {
                if (s.spent || s.remaining <= 0) finish(s,null,true);
                else completeStroke(s);
            } else if (!s.presentation.wind(s)) finish(s,null,true);
            return;
        }
        var hook = s.hookView.get();
        if (!logic) {
            if (!s.presentation.update(s,hook,audio)) finish(s,"cancelled",true);
            return;
        }
        s.age += s.config.period();
        if(s.age>s.config.castSeconds()*20){finish(s,"timeout",true);return;}
        if(hook!=null)feedback.origin(s.feedback,new FishingAudio.Origin(hook.world(),hook.x(),hook.y(),hook.z()));
        if(s.game==null)feedback.waiting(p,s.config,s.feedback,s.age,s.presentation.paidOut()&&hook!=null&&hook.water());
        if(hook!=null){var loc=p.getLocation();if(!loc.getWorld().getUID().equals(hook.world())
                    ||Math.pow(loc.getX()-hook.x(),2)+Math.pow(loc.getY()-hook.y(),2)+Math.pow(loc.getZ()-hook.z(),2)>s.config.distance()*s.config.distance()){
                finish(s,"escaped",true);return;}}
        if(s.game==null){
            if(hook!=null&&hook.water())s.waterTicks+=s.config.period();else s.waterTicks=0;
            if(s.waterTicks>=s.waitTicks&&hook!=null){
                var pool=s.config.pools().get(hook.biome());if(pool==null)pool=s.config.pools().get(s.config.fallback());
                if(pool==null||!hook.water()){finish(s,"escaped",true);return;}
                var random=ThreadLocalRandom.current();
                s.fish=FishingMath.bite(pool,s.config.hiddenPercent(),random.nextDouble(),random.nextDouble());
                // 缺少隐藏资源时保留本次普通咬钩，避免损失鱼饵和抛竿机会。
                if(s.fish.rarity().equals("hidden")&&!ce.exists(s.fish.id()))
                    s.fish=FishingMath.choose(pool,random.nextDouble());
                if(!ce.exists(s.fish.id())){messages.send(p,"missing-item",Map.of("id",s.fish.id()));finish(s,null,true);return;}
                s.game=new GameState(s.rod.type(),s.config.difficulties().get(s.fish.rarity()),s.gameSeed,s.fish.rarity());
                audio.playAt(p,s.config,"bite",new FishingAudio.Origin(hook.world(),hook.x(),hook.y(),hook.z()));
            }else if(s.age>s.config.castSeconds()*20){finish(s,"timeout",true);return;}
            else {
                if (!s.presentation.update(s,hook,audio)) {finish(s,"cancelled",true);return;}
                if (s.updateCue(s.config.fontHud() ? (s.age / 4) % 8 : 0)) {
                    hud.waiting(p, s.config, s.bait.name(), s.chance, s.remaining, s.age);
                }
                return;
            }
        }
        s.movement.update(s);
        s.game.tick(s.config.period(),p.isSneaking(),p.getLocation().getPitch()<=-25,s.movement.backward(p,hook),s.movement.struggled(p));
        var playerLoc=p.getLocation();s.effectFrame.set(new HookEffects.Frame(s.rod.type(),s.game.progress(),s.game.tension(),s.game.surge(),s.pulse,playerLoc.getX(),playerLoc.getZ()));
        if (!s.presentation.update(s,hook,audio)) {finish(s,"cancelled",true);return;}
        feedback.game(p,s.config,s.feedback,s.game,p.isSneaking());
        displayGame(s);
        if(s.game.broken()){audio.play(p,s.config,"line_break");finish(s,"line-broken",true);}
        else if(s.game.age()>s.config.gameSeconds()*20){finish(s,"timeout",true);}
        else if(s.game.won()&&s.age>=s.config.minimumCatchSeconds()*20){
            retrieve(s,true);
        }
    }
    /** 玩家所有者只接受一次收竿，结算与动画寿命分离。物理钩保留至展示清理。 */
    private void retrieve(FishingSession s, boolean landed) {
        if (!s.beginRetrieval()) return;
        if (s.hookTask != null) s.hookTask.cancel();
        s.effectFrame.set(null);
        if (s.committed) s.presentation.startRetrieval();
        clearHud(s.player);
        s.hudCleared = true;
        // 沿用发奖前释放耗尽竿的顺序，满背包也能使用这个空位。
        if (landed) releaseExhausted(s);
        if (!s.committed) finish(s,null,true);
        if (!landed) {
            finishFeedback(s,"cancelled");
            return;
        }
        var p = s.player;
        try {
            if (ThreadLocalRandom.current().nextDouble()*100 < s.chance) {
                rewards.reward(p, s.config, s.fish, s.remaining, s.rod, s.expectedBait,
                        () -> validRetrieval(s));
            } else {
                audio.play(p,s.config,"escape");
                FishingPrompts.show(p,messages,"prompts.escaped",Map.of());
            }
        } finally {
            // 耗尽的竿已给新鱼获腾出格子，不能再留下无竿的线和漂，也不能写回旧竿。
            if (s.spent) finish(s,null,true);
        }
    }

    private boolean validRetrieval(FishingSession s) {
        if (!s.retrieving() || closed || !s.worldId.equals(s.player.getWorld().getUID())) return false;
        if (s.spent) return true;
        var held = s.player.getInventory().getItem(s.hand);
        return held.getType() == Material.FISHING_ROD && s.rodIdentity.equals(rods.identity(held));
    }

    private void displayGame(FishingSession s) {
        var game = s.game;
        var event = game.encounter();
        if (event.active() && !game.landing()) {
            // 事件期间基础操作已暂停，隐藏过期的动作栏，保留准星下方的操作与倒计时。
            if (s.cueFrame < 0) s.player.sendActionBar(net.kyori.adventure.text.Component.empty());
            if (s.updateCue(8 + event.kind() * 21 + event.remaining())) {
                hud.game(s.player, s.config, game, s.remaining);
            }
            return;
        }
        if (s.cueFrame >= 0) {
            s.player.clearTitle();
            s.cueFrame = -1;
        }
        if (s.config.fontHud()) {
            prompt(s, game.landing() ? "prompts.landing" : "prompts." + s.rod.type());
        }
        hud.game(s.player, s.config, game, s.remaining);
    }

    private void prompt(FishingSession s, String key) {
        // 常规操作在咬钩时提醒一次，抬头收鱼持续提示。
        boolean repeat = key.equals("prompts.landing");
        if (key.equals(s.prompt) && (!repeat || s.age - s.promptAt < 20)) return;
        s.prompt = key;
        s.promptAt = s.age;
        FishingPrompts.show(s.player, messages, key, Map.of());
    }
    /** 末帧显示满一刻后恢复手持姿态并移除线漂，判定钩单独清理。 */
    private void completeStroke(FishingSession s) {
        if (!detach(s)) return;
        removeHook(s);
        if (!heldRods.hold(s.player,s.rod,s.display)) cleanupPlayer(s);
    }

    /** 提交前取消时仅关闭动作实体，不会重新写回旧物品或扣损耐久。 */
    private void rejectPending(FishingSession s,String reason,boolean remove) {
        if (closed || s.config!=configuration.current() || !s.player.isOnline() || s.player.isDead()
                || !s.expectedRod.equals(s.player.getInventory().getItem(s.hand))) {
            finish(s,reason,remove);
            return;
        }
        if (!detach(s)) return;
        if (remove) removeHook(s);
        else hooks.remove(s.hookId,s);
        if (!heldRods.hold(s.player,s.rod,s.display)) cleanupPlayer(s);
        finishFeedback(s,reason);
    }

    private boolean detach(FishingSession s) {
        if (!s.terminate()) return false;
        players.remove(s.playerId,s);
        count.decrementAndGet();
        s.cancelTasks();
        return true;
    }

    private boolean terminate(FishingSession s) {
        if (!detach(s)) return false;
        s.display.close();
        return true;
    }
    private void retired(FishingSession s) {
        if (!detach(s)) return;
        s.display.retire();
        removeHook(s);
        scheduler.later(s.player,()->cleanupPlayer(s));
    }
    private void removeHook(FishingSession s){if(!scheduler.active()){hooks.remove(s.hookId,s);return;}
        scheduler.entity(s.hook,()->{try{if(s.hook.isValid())s.hook.remove();}finally{hooks.remove(s.hookId,s);}},()->hooks.remove(s.hookId,s),1,0);}
    private void clearHud(Player player) {
        player.sendActionBar(net.kyori.adventure.text.Component.empty());
        player.clearTitle();
    }
    private void cleanupPlayer(FishingSession s){
        if (!s.hudCleared) clearHud(s.player);
        s.presentation.clear(s);
        releaseExhausted(s);
        if (!closed && !s.spent && s.player.isOnline() && !s.player.isDead() && !active(s.player)
                && (s.player.isInsideVehicle() || s.player.getPose()==org.bukkit.entity.Pose.SNEAKING))
            heldRods.refresh(s.player);
    }
    private void releaseExhausted(FishingSession s) {
        if (s.committed && !s.spent && s.remaining == 0 && !s.rodIdentity.isEmpty() && rods.breakExhausted(s.player,s.rodIdentity)) {
            s.spent = true;
            messages.send(s.player,"rod-broken");
        }
    }
    private void finish(FishingSession s,String key,boolean removeHook){if(!terminate(s))return;
        // 鱼钩清理不依赖玩家下一tick还能运行，退出/退休也不会留下本插件跟踪实体。
        if(removeHook)removeHook(s);else hooks.remove(s.hookId,s);
        if(TaskScheduler.owns(s.player)){cleanupPlayer(s);finishFeedback(s,key);}
        else scheduler.player(s.player,()->{cleanupPlayer(s);finishFeedback(s,key);});}
    private void finishFeedback(FishingSession s,String key){if(key==null||!s.player.isOnline())return;
        if(java.util.Set.of("cancelled","escaped","timeout","line-broken","changed").contains(key))FishingPrompts.show(s.player,messages,"prompts."+key,Map.of());else messages.send(s.player,key);
        if(key.equals("cancelled"))audio.play(s.player,s.config,"retrieve");else if(key.equals("timeout")||key.equals("escaped"))audio.play(s.player,s.config,"escape");}
    public void cancel(Player p) {
        if (!TaskScheduler.owns(p)) return;
        var session = players.get(p.getUniqueId());
        if (session != null) retrieve(session,false);
    }
    private void abort(Player p) {
        var session = players.get(p.getUniqueId());
        if (session != null) finish(session,session.retrieving() ? null : "cancelled",true);
    }
    public void forget(Player p){vanillaHooks.forget(p.getUniqueId());abort(p);heldRods.stop(p);castClicks.forget(p.getUniqueId());actionClicks.forget(p.getUniqueId());}
    public void validateVanillaCatch(PlayerFishEvent event){if(!hooks.containsKey(event.getHook().getUniqueId()))baitGate.validateCatch(event);}
    public void chargeVanillaCatch(PlayerFishEvent event){if(!hooks.containsKey(event.getHook().getUniqueId()))baitGate.chargeCatch(event);}
    public void movement(org.bukkit.event.player.PlayerMoveEvent event){var s=players.get(event.getPlayer().getUniqueId());if(s!=null&&s.game!=null&&s.active())s.movement.move(event);}
    public void cancelAll() {
        vanillaHooks.clear();
        castClicks.clear();
        actionClicks.clear();
        for (var s:players.values()) scheduler.player(s.player,()->{
            finish(s,"cancelled",true);
        });
    }
    public void close(){closed=true;heldRods.close();vanillaHooks.clear();baitGate.close();for(var s:players.values())if(terminate(s)){
        // 禁用不跨Region移除原版鱼钩；同owner可清理耗尽竿，其他在下一次登录/使用时处理。
        if(TaskScheduler.owns(s.player))cleanupPlayer(s);
        if(TaskScheduler.owns(s.hook) && s.hook.isValid())s.hook.remove();
    }players.clear();hooks.clear();castClicks.clear();actionClicks.clear();}
}
