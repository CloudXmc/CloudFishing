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
    final AtomicBoolean terminal=new AtomicBoolean();final AtomicBoolean playing=new AtomicBoolean();
    final AtomicReference<HookView> hookView=new AtomicReference<>();
    final AtomicReference<HookEffects.Frame> effectFrame=new AtomicReference<>();final HookEffects hookEffects=new HookEffects();
    final FishingMovement movement=new FishingMovement();
    final long gameSeed=new java.security.SecureRandom().nextLong();
    final int waitTicks;
    final org.cloudxmc.fishing.text.FishingFeedback.State feedback=new org.cloudxmc.fishing.text.FishingFeedback.State();
    volatile TaskScheduler.Handle commitTask,playerTask,hookTask;
    volatile boolean committed;String rodIdentity="";int remaining,age,waterTicks,pulse,lastSwing=-1000;double chance;boolean landingNotified;FishingSettings.Fish fish;GameState game;
    String prompt="";int promptAt=-1000;
    FishingSession(Player player,FishHook hook,FishingSettings config,FishingSettings.Rod rod,EquipmentSlot hand,
                   ItemStack expectedRod,ItemStack expectedBait,FishingSettings.Bait bait){
        this.player=player;this.playerId=player.getUniqueId();this.hook=hook;this.hookId=hook.getUniqueId();this.config=config;this.rod=rod;this.hand=hand;
        this.expectedRod=expectedRod.clone();this.expectedBait=expectedBait.clone();this.bait=bait;
        waitTicks=java.util.concurrent.ThreadLocalRandom.current().nextInt(config.waitMinSeconds()*20,config.waitMaxSeconds()*20+1);
    }
    void cancelTasks(){if(commitTask!=null)commitTask.cancel();if(playerTask!=null)playerTask.cancel();if(hookTask!=null)hookTask.cancel();}
}
