package org.cloudxmc.fishing.manager;

import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.GameState;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.bukkit.entity.Player;
import org.bukkit.entity.FishHook;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import java.util.UUID;
import java.util.concurrent.atomic.*;

/** Entity循环独占game/age，跨所有者仅交换不可变鱼钩快照与原子终结标记。 */
final class FishingSession {
    record HookView(UUID world,double x,double y,double z,String biome,boolean water){}
    final Player player;final FishHook hook;final UUID playerId,hookId;final FishingSettings config;final FishingSettings.Rod rod;
    final EquipmentSlot hand;final ItemStack expectedRod,expectedBait;final FishingSettings.Bait bait;
    private enum Stage { ACTIVE, RETRIEVING, TERMINATED }
    private final AtomicReference<Stage> stage = new AtomicReference<>(Stage.ACTIVE);
    boolean active() { return stage.get() == Stage.ACTIVE; }
    boolean retrieving() { return stage.get() == Stage.RETRIEVING; }
    boolean terminated() { return stage.get() == Stage.TERMINATED; }
    boolean beginRetrieval() { return stage.compareAndSet(Stage.ACTIVE, Stage.RETRIEVING); }
    boolean terminate() { return stage.getAndSet(Stage.TERMINATED) != Stage.TERMINATED; }
    final UUID worldId;
    int frames; // 玩家实体上的独立显示时钟，配置步长仅影响逻辑。
    boolean hudCleared, spent; // 已清理提示、已结算耗尽竿，仅玩家所有者修改。
    final AtomicReference<HookView> hookView=new AtomicReference<>();
    final AtomicReference<HookEffects.Frame> effectFrame=new AtomicReference<>();final HookEffects hookEffects=new HookEffects();
    final FishingMovement movement=new FishingMovement();
    // 仅用于本局动作轨迹，鱼池、成功率与奖励独立抽取。
    final long gameSeed=java.util.concurrent.ThreadLocalRandom.current().nextLong();
    final int waitTicks;
    int hookFrames; // 只由鱼钩所属线程修改。
    final RodPresentation presentation;
    final CastDisplay display;
    final double anchorX, anchorY, anchorZ;
    final org.cloudxmc.fishing.text.FishingFeedback.State feedback=new org.cloudxmc.fishing.text.FishingFeedback.State();
    volatile TaskScheduler.Handle commitTask,playerTask,hookTask;
    volatile boolean committed;String rodIdentity="";int remaining,age,waterTicks,pulse,lastSwing=-1000;double chance;boolean landingNotified;FishingSettings.Fish fish;GameState game;
    String prompt="";int promptAt=-1000;
    // 只在玩家实体上下文记录上次发送的副标题帧。
    int cueFrame = -1, cueAt = -1000;
    boolean updateCue(int frame) {
        if (cueFrame == frame && age - cueAt < 10) return false;
        cueFrame = frame;
        cueAt = age;
        return true;
    }
    FishingSession(Player player,FishHook hook,FishingSettings config,FishingSettings.Rod rod,EquipmentSlot hand,
                   ItemStack expectedRod,ItemStack expectedBait,FishingSettings.Bait bait,TaskScheduler scheduler){
        this.player=player;this.playerId=player.getUniqueId();this.hook=hook;this.hookId=hook.getUniqueId();this.config=config;this.rod=rod;this.hand=hand;
        this.expectedRod=expectedRod.clone();this.expectedBait=expectedBait.clone();this.bait=bait;
        display = new CastDisplay(scheduler, rod.type(), rod.tier());
        var anchor = player.getLocation();
        worldId = anchor.getWorld().getUID();
        anchorX = anchor.getX();
        anchorY = anchor.getY();
        anchorZ = anchor.getZ();
        presentation = new RodPresentation(rod.type());
        waitTicks=java.util.concurrent.ThreadLocalRandom.current().nextInt(config.waitMinSeconds()*20,config.waitMaxSeconds()*20+1);
    }
    void cancelTasks(){if(commitTask!=null)commitTask.cancel();if(playerTask!=null)playerTask.cancel();if(hookTask!=null)hookTask.cancel();}
}
