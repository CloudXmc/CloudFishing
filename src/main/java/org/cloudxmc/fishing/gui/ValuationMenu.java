package org.cloudxmc.fishing.gui;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.cloudxmc.fishing.api.*;
import org.cloudxmc.fishing.manager.*;
import org.cloudxmc.fishing.config.*;
import org.cloudxmc.fishing.model.FishingMath;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 纯展示菜单、二次确认、逐槽重验；不把玩家物品临时托管到GUI。 */
public final class ValuationMenu implements AutoCloseable {
    private static final List<Integer> DISPLAY=List.of(10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34);
    private final ConcurrentHashMap<UUID,SaleHolder> sessions=new ConcurrentHashMap<>();
    private final ConfigurationManager config;private final Messages messages;private final CraftEngineAccess ce;
    private final FishDataService data;private final EconomyAccess economy;private final TaskScheduler tasks;
    private final SaleTransactionService transactions;
    private volatile boolean closed;
    public ValuationMenu(ConfigurationManager config,Messages messages,CraftEngineAccess ce,FishDataService data,EconomyAccess economy,TaskScheduler tasks){this.config=config;this.messages=messages;this.ce=ce;this.data=data;this.economy=economy;this.tasks=tasks;this.transactions=new SaleTransactionService(economy);}
    public void open(Player p){if(closed)return;if(!TaskScheduler.owns(p))throw new IllegalStateException("Entity ownership");
        if(sessions.size()>=256&&!sessions.containsKey(p.getUniqueId())){messages.send(p,"capacity");return;}
        var holder=new SaleHolder(p.getUniqueId(),config.current());holder.inventory=Bukkit.createInventory(holder,54,messages.component("gui-title",Map.of()));
        var previous=sessions.put(p.getUniqueId(),holder);if(previous!=null)dispose(previous);draw(p,holder);p.openInventory(holder.inventory);
    }
    private ItemStack item(String key,Map<String,?> placeholders){var settings=config.current().menu().get(key);var item=new ItemStack(settings.material());var meta=item.getItemMeta();
        meta.displayName(messages.render(settings.name(),placeholders));meta.lore(settings.lore().stream().map(s->messages.render(s,placeholders)).toList());
        meta.addItemFlags(ItemFlag.values());item.setItemMeta(meta);return item;
    }
    private Map<String,Object> variables(Player p,SaleHolder holder){return Map.of("amount",holder.selected.isEmpty()?0:1,"seconds",holder.seconds,"price",FishDataService.number(holder.price),"balance",FishDataService.number(economy.balance(p)));}
    private ItemStack preview(ItemStack original){
        // 顶部永不放真实CE物品/签发数据；停用插件后残留展示也不能成为可回收鱼。
        var item=new ItemStack(Material.PAPER,1);var meta=item.getItemMeta();var source=original.getItemMeta();
        if(source.hasItemModel())meta.setItemModel(source.getItemModel());
        if(source.hasDisplayName())meta.displayName(source.displayName());else if(source.hasItemName())meta.itemName(source.itemName());
        if(source.hasLore())meta.lore(source.lore());item.setItemMeta(meta);return item;
    }
    private void draw(Player p,SaleHolder holder){
        holder.inventory.clear();var empty=item("border",Map.of());
        for(int i=0;i<54;i++)if(i<9||i>=45||i%9==0||i%9==8)holder.inventory.setItem(i,empty);
        for(var entry:holder.selected.entrySet())holder.inventory.setItem(DISPLAY.getFirst(),preview(entry.getValue()));
        var values=variables(p,holder);
        if(holder.selected.isEmpty())holder.inventory.setItem(22,item("empty",values));
        holder.inventory.setItem(40,item(holder.estimating?"estimating":"estimate",values));holder.inventory.setItem(48,item(holder.estimating?"estimating":holder.confirmation?"confirm":"sell",values));
        holder.inventory.setItem(50,item(holder.confirmation?"back":"close",values));
    }
    public boolean ours(Inventory inventory){return inventory.getHolder(false) instanceof SaleHolder;}
    public void click(Player p,Inventory top,int rawSlot,boolean left){
        if(!(top.getHolder(false) instanceof SaleHolder h)||!valid(p,h)||h.committed)return;
        if(rawSlot>=top.getSize()){
            if(!left)return;int slot=p.getOpenInventory().convertSlot(rawSlot);
            if(slot<0||slot>=36)return;
            if(h.selected.containsKey(slot)){clearSelection(h);draw(p,h);return;}
            var original=p.getInventory().getItem(slot);if(data.read(original,ce).isEmpty()){messages.send(p,"sale.invalid");return;}
            clearSelection(h);h.selected.put(slot,original.clone());estimate(p,h);return;
        }
        if(rawSlot==50){if(h.confirmation){h.confirmation=false;draw(p,h);}else tasks.later(p,()->{if(valid(p,h))p.closeInventory();});return;}
        if(rawSlot==48&&left){
            if(h.selected.isEmpty()){messages.send(p,"sale.empty");return;}
            if(!h.estimated){return;}
            long now=System.nanoTime();if(h.confirmClicked&&now-h.confirmClickAt<300_000_000L)return;
            h.confirmClicked=true;h.confirmClickAt=now;
            if(System.nanoTime()-h.quoteNanos>30_000_000_000L){reset(p,h);return;}
            if(!h.confirmation){
                if(!revalidate(p,h)){reset(p,h);return;}
                h.confirmation=true;draw(p,h);return;
            }
            sell(p,h);
        }
        if(DISPLAY.contains(rawSlot)&&left&&rawSlot==DISPLAY.getFirst()){clearSelection(h);draw(p,h);}
    }
    private boolean valid(Player p,SaleHolder h){return !closed&&!h.disposed.get()&&h.settings==config.current()&&!p.isDead()&&h.player.equals(p.getUniqueId())&&sessions.get(h.player)==h;}
    private void clearSelection(SaleHolder h){h.cancelEstimate();h.selected.clear();h.confirmation=false;h.confirmClicked=false;h.estimated=false;h.estimating=false;h.price=0;h.seconds=0;}
    private void estimate(Player p,SaleHolder h){
        h.estimating=true;h.seconds=3;h.estimateStarted=System.nanoTime();draw(p,h);
        // 只在玩家Entity读背包；每2tick检查时间，UI仅在整数秒变化时刷新。
        h.estimateTask=tasks.entity(p,()->{
            if(!valid(p,h)||p.getOpenInventory().getTopInventory()!=h.inventory){h.cancelEstimate();return;}
            if(!revalidate(p,h)){reset(p,h);return;}
            long remaining=3_000_000_000L-(System.nanoTime()-h.estimateStarted);
            if(remaining>0){int seconds=(int)((remaining+999_999_999L)/1_000_000_000L);if(seconds!=h.seconds){h.seconds=seconds;draw(p,h);}return;}
            h.cancelEstimate();var info=data.read(h.selected.values().iterator().next(),ce).orElseThrow();
            h.price=Math.round(org.cloudxmc.fishing.model.FishValuation.unit(info.rarity(),info.stars(),info.kg(),info.cm(),h.settings)*100)/100.0;
            h.estimating=false;h.estimated=true;h.seconds=0;h.quoteNanos=System.nanoTime();draw(p,h);
        },()->{sessions.remove(h.player,h);dispose(h);},1,2);
    }
    private boolean revalidate(Player p,SaleHolder h){for(var e:h.selected.entrySet()){
        var current=p.getInventory().getItem(e.getKey());if(current==null||!current.equals(e.getValue())||data.read(current,ce).isEmpty())return false;}return true;}
    private void reset(Player p,SaleHolder h){clearSelection(h);draw(p,h);messages.send(p,"sale.changed");}
    private void sell(Player p,SaleHolder h){
        if(!TaskScheduler.owns(p))throw new IllegalStateException("Entity ownership");
        if(!economy.available()){messages.send(p,"sale.no-economy");return;}
        if(!revalidate(p,h)){reset(p,h);return;}
        // 固定报价仅30秒、未重载。UI快照保持完整，点击重放不能重复出售。
        double amount=h.price;if(!Double.isFinite(amount)||amount<=0){messages.send(p,"sale.zero");return;}
        h.committed=true;int count=1;var transaction=UUID.randomUUID();
        var result=transactions.execute(p,h.selected,amount,transaction);
        clearSelection(h);h.committed=result==SaleTransactionService.Result.UNCERTAIN;draw(p,h);
        if(result==SaleTransactionService.Result.UNCERTAIN){messages.send(p,"sale.uncertain",Map.of("transaction",transaction));return;}
        if(result==SaleTransactionService.Result.REJECTED){messages.send(p,"sale.failed");return;}
        messages.send(p,"sale.sold",Map.of("amount",count,"price",FishDataService.number(amount)));p.playSound(p.getLocation(),"minecraft:entity.experience_orb.pickup",.5f,1f);
    }
    private void dispose(SaleHolder h){h.disposed.set(true);h.cancelEstimate();}
    public void close(Player p,Inventory top){if(top.getHolder(false) instanceof SaleHolder h){sessions.remove(p.getUniqueId(),h);dispose(h);h.selected.clear();top.clear();}}
    public void quit(Player p){var h=sessions.remove(p.getUniqueId());if(h!=null){dispose(h);h.selected.clear();}}
    public void invalidateAll(){for(var entry:sessions.entrySet()){
        dispose(entry.getValue());
        // Global可查玩家目录，但实际UI所有权通过实体调度。
        tasks.global(()->{var p=Bukkit.getPlayer(entry.getKey());if(p!=null)tasks.later(p,()->{if(sessions.remove(entry.getKey(),entry.getValue())){
            if(p.getOpenInventory().getTopInventory().getHolder(false)==entry.getValue())p.closeInventory();}});});}
    }
    public void close(){closed=true;sessions.values().forEach(this::dispose);sessions.clear();}
}
