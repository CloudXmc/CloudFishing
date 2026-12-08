package org.cloudxmc.fishing.manager;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.cloudxmc.fishing.model.RodWear;
import org.cloudxmc.fishing.text.Messages;
import org.bukkit.inventory.meta.ItemMeta;
import net.kyori.adventure.text.Component;
import java.util.*;

/** 100次写入每把竿的PDC，不按物品名或Lore识别，不写全局Player缓存。 */
public final class RodService {
    private static final String LORE_MARKER="cloudfishing:rod-durability";
    private final NamespacedKey uses,identity;private final Messages messages;
    public RodService(Plugin plugin){this(plugin,null);}
    public RodService(Plugin plugin,Messages messages){uses=new NamespacedKey(plugin,"remaining_uses");identity=new NamespacedKey(plugin,"rod_uuid");this.messages=messages;}
    public int remaining(ItemStack item){var n=item.getItemMeta().getPersistentDataContainer().get(uses,PersistentDataType.INTEGER);return n==null?100:Math.max(0,Math.min(100,n));}
    public String identity(ItemStack item){return item.getItemMeta().getPersistentDataContainer().getOrDefault(identity,PersistentDataType.STRING,"");}
    public ItemStack initialize(ItemStack item){var updated=item.clone();var meta=updated.getItemMeta();meta.setUnbreakable(true);var data=meta.getPersistentDataContainer();
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_UNBREAKABLE);
        if(!data.has(identity,PersistentDataType.STRING))data.set(identity,PersistentDataType.STRING,UUID.randomUUID().toString());
        if(!data.has(uses,PersistentDataType.INTEGER))data.set(uses,PersistentDataType.INTEGER,100);
        lore(meta,Math.clamp(data.getOrDefault(uses,PersistentDataType.INTEGER,100),0,100));updated.setItemMeta(meta);return updated;}
    public ItemStack consume(ItemStack item){return consume(item,1);}
    public ItemStack consume(ItemStack item,int loss){var updated=initialize(item);var meta=updated.getItemMeta();int left=RodWear.apply(remaining(updated),loss);
        meta.getPersistentDataContainer().set(uses,PersistentDataType.INTEGER,left);lore(meta,left);updated.setItemMeta(meta);return updated;}
    private void lore(ItemMeta meta,int left){if(messages==null)return;
        var lines=new ArrayList<Component>();if(meta.hasLore())for(var line:meta.lore())if(!LORE_MARKER.equals(line.insertion()))lines.add(line);
        lines.add(messages.component("rod-lore.durability",Map.of("uses",left,"maximum",100)).insertion(LORE_MARKER));meta.lore(lines);
    }
    public boolean breakExhausted(Player p,String id){boolean removed=false;for(int slot=0;slot<p.getInventory().getSize();slot++){
        var item=p.getInventory().getItem(slot);if(item==null||item.getType().isAir())continue;
        if(identity(item).equals(id)&&remaining(item)==0){p.getInventory().setItem(slot,null);removed=true;}}
        return removed;}
}
