package org.cloudxmc.fishing.manager;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** 普通竿的鱼饵事务；不接管原版钓获、不修改原版鱼竿耐久。 */
public final class CastBaitService implements AutoCloseable {
    private final ConfigurationManager config;private final CraftEngineAccess ce;private final Messages messages;private final TaskScheduler tasks;
    private final ConcurrentMap<UUID,Pending> pending=new ConcurrentHashMap<>();private final AtomicInteger count=new AtomicInteger();private volatile boolean closed;
    private static final class Pending {final AtomicBoolean terminal=new AtomicBoolean();volatile TaskScheduler.Handle handle;}
    public CastBaitService(ConfigurationManager config,CraftEngineAccess ce,Messages messages,TaskScheduler tasks){this.config=config;this.ce=ce;this.messages=messages;this.tasks=tasks;}
    public void vanilla(PlayerFishEvent event){
        var p=event.getPlayer();var cfg=config.current();if(!cfg.enabled()||closed)return;
        if(!TaskScheduler.owns(p)){event.setCancelled(true);tasks.player(p,()->messages.send(p,"no-bait"));return;}
        if(event.getHand()!=EquipmentSlot.HAND){event.setCancelled(true);messages.send(p,"no-bait");return;}
        var inventory=p.getInventory();var bait=inventory.getItemInOffHand().clone();var rod=inventory.getItemInMainHand().clone();String id=ce.id(bait);
        if(cfg.baits().stream().noneMatch(b->b.id().equals(id))){event.setCancelled(true);messages.send(p,"no-bait");return;}
        var key=p.getUniqueId();var state=new Pending();
        if(count.incrementAndGet()>cfg.maximum()){count.decrementAndGet();event.setCancelled(true);messages.send(p,"capacity");return;}
        if(pending.putIfAbsent(key,state)!=null){count.decrementAndGet();event.setCancelled(true);messages.send(p,"busy");return;}
        var hook=event.getHook();
        state.handle=tasks.entity(p,()->{
            if(!end(key,state))return;if(event.isCancelled())return;
            if(config.current()!=cfg||!p.isOnline()||p.isDead()||!rod.equals(inventory.getItemInMainHand())||!bait.equals(inventory.getItemInOffHand())){
                messages.send(p,"changed");tasks.later(hook,()->{if(hook.isValid())hook.remove();});return;
            }
        },()->end(key,state),1,0);
        if(state.terminal.get())state.handle.cancel();
    }
    public void validateCatch(PlayerFishEvent e){
        if(e.getClass()!=PlayerFishEvent.class||e.getState()!=PlayerFishEvent.State.CAUGHT_FISH||e.isCancelled()||!config.current().enabled()||closed)return;
        if(!TaskScheduler.owns(e.getPlayer())||!validBait(e.getPlayer())){e.setCancelled(true);e.setExpToDrop(0);}
    }
    public void chargeCatch(PlayerFishEvent e){
        if(e.getClass()!=PlayerFishEvent.class||e.getState()!=PlayerFishEvent.State.CAUGHT_FISH||e.isCancelled()||!config.current().enabled()||closed)return;
        if(!TaskScheduler.owns(e.getPlayer())||!validBait(e.getPlayer()))return;
        var p=e.getPlayer();var bait=p.getInventory().getItemInOffHand().clone();bait.setAmount(bait.getAmount()-1);p.getInventory().setItemInOffHand(bait.getAmount()>0?bait:null);
    }
    private boolean validBait(Player p){String id=ce.id(p.getInventory().getItemInOffHand());return config.current().baits().stream().anyMatch(b->b.id().equals(id));}
    private boolean end(UUID key,Pending state){if(!state.terminal.compareAndSet(false,true))return false;pending.remove(key,state);count.decrementAndGet();return true;}
    public void quit(Player p){var state=pending.get(p.getUniqueId());if(state!=null&&end(p.getUniqueId(),state)&&state.handle!=null)state.handle.cancel();}
    public void close(){closed=true;pending.forEach((key,state)->{if(end(key,state)&&state.handle!=null)state.handle.cancel();});pending.clear();}
}
