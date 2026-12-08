package org.cloudxmc.fishing.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.api.EconomyAccess;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.*;

/** 只负责背包扣除、经济提交与异常核账；调用者先验证签名和报价。 */
public final class SaleTransactionService {
    public enum Result { PAID, REJECTED, UNCERTAIN }
    private final EconomyAccess economy;
    public SaleTransactionService(EconomyAccess economy){this.economy=economy;}
    public Result execute(Player player,Map<Integer,ItemStack> selected,double amount,UUID transaction){
        if(!TaskScheduler.owns(player))throw new IllegalStateException("Entity ownership");
        if(selected.size()!=1||!Double.isFinite(amount)||amount<=0)return Result.REJECTED;
        // 再次逐槽比较，避免任何调用方用过期快照扣除其他物品。
        for(var entry:selected.entrySet())if(!entry.getValue().equals(player.getInventory().getItem(entry.getKey())))return Result.REJECTED;
        var entry=selected.entrySet().iterator().next();int slot=entry.getKey();var before=entry.getValue().clone();
        if(before.getAmount()<1)return Result.REJECTED;
        var removed=before.clone();removed.setAmount(1);
        ItemStack after=null;if(before.getAmount()>1){after=before.clone();after.setAmount(before.getAmount()-1);}
        player.getInventory().setItem(slot,after);
        var snapshot=Map.of(slot,removed);
        final boolean paid;
        try{paid=economy.deposit(player,amount);}catch(RuntimeException error){
            record(player,transaction,amount,snapshot,"经济结果未知: "+error);return Result.UNCERTAIN;
        }
        if(paid)return Result.PAID;
        // 明确失败时返还；其他插件若占用了原槽，则尝试空余位置，绝不覆盖。
        var pending=new LinkedHashMap<Integer,ItemStack>();
        var current=player.getInventory().getItem(slot);
        if(Objects.equals(current,after)||(after==null&&(current==null||current.getType().isAir())))player.getInventory().setItem(slot,before);
        else for(var leftover:player.getInventory().addItem(removed).values())pending.put(pending.size(),leftover);
        if(!pending.isEmpty()){record(player,transaction,amount,pending,"经济明确失败，部分返还需人工恢复");return Result.UNCERTAIN;}
        return Result.REJECTED;
    }
    private void record(Player player,UUID transaction,double amount,Map<Integer,ItemStack> items,String reason){
        String recovery=items.entrySet().stream().map(e->e.getKey()+":"+Base64.getEncoder().encodeToString(e.getValue().serializeAsBytes())).collect(java.util.stream.Collectors.joining(","));
        Bukkit.getLogger().severe("[CloudFishing] ECONOMY_UNCERTAIN transaction="+transaction+" player="+player.getUniqueId()+" amount="+amount+" items="+recovery+" reason="+reason);
    }
}
