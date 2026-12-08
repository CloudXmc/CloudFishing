package org.cloudxmc.fishing.api;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Cancellable;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 真实完成小游戏后的单次可取消奖励；只在玩家Entity上下文派发，不冒充原版钓获。 */
public final class FishCaughtEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS=new HandlerList();private final Player player;private final ItemStack fish;private boolean cancelled;
    public FishCaughtEvent(Player player,ItemStack fish){this.player=player;this.fish=fish.clone();}
    public Player getPlayer(){return player;}public ItemStack getFish(){return fish.clone();}
    public boolean isCancelled(){return cancelled;}public void setCancelled(boolean value){cancelled=value;}
    public HandlerList getHandlers(){return HANDLERS;}public static HandlerList getHandlerList(){return HANDLERS;}
}
