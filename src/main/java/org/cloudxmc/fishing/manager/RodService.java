package org.cloudxmc.fishing.manager;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.cloudxmc.fishing.model.RodWear;
import org.cloudxmc.fishing.text.Messages;
import org.bukkit.inventory.meta.ItemMeta;
import org.cloudxmc.fishing.text.ItemLore;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import java.util.*;

/** 100次写入每把竿的PDC，不按物品名或Lore识别，不写全局Player缓存。 */
public final class RodService {
    private final NamespacedKey uses,identity;private final ItemLore descriptions;
    private final CraftEngineAccess items = new CraftEngineAccess();
    public RodService(Plugin plugin){this(plugin,null);}
    public RodService(Plugin plugin,Messages messages){uses=new NamespacedKey(plugin,"remaining_uses");identity=new NamespacedKey(plugin,"rod_uuid");this.descriptions=messages==null?null:new ItemLore(messages,items);}
    public int remaining(ItemStack item){var n=item.getItemMeta().getPersistentDataContainer().get(uses,PersistentDataType.INTEGER);return n==null?100:Math.max(0,Math.min(100,n));}
    public String identity(ItemStack item){return identityOf(item.getItemMeta());}
    String identityOf(ItemMeta meta){return meta.getPersistentDataContainer().getOrDefault(identity,PersistentDataType.STRING,"");}
    public ItemStack initialize(ItemStack item) { return prepare(item, 0); }
    public ItemStack consume(ItemStack item) { return consume(item, 1); }
    public ItemStack consume(ItemStack item, int loss) { return prepare(item, loss); }

    // 在同一份副本上补全身份、清除旧帧并写入最终耐久，只解析一次耐久描述。
    private ItemStack prepare(ItemStack item, int loss) {
        var updated = item.clone();
        var meta = updated.getItemMeta();
        RodPresentation.clearMarker(meta);
        // 旧版由 CE 自动写入模型。只给本插件的旧竿补齐缺失或原版的物品模型。
        if (descriptions != null && (!meta.hasItemModel() || NamespacedKey.minecraft("fishing_rod").equals(meta.getItemModel()))) {
            String id = items.id(item);
            if (id.startsWith("cloudx_fishing:rod_")) meta.setItemModel(NamespacedKey.fromString(id));
        }
        meta.setUnbreakable(true);
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_UNBREAKABLE);
        var data = meta.getPersistentDataContainer();
        if (!data.has(identity, PersistentDataType.STRING)) {
            data.set(identity, PersistentDataType.STRING, UUID.randomUUID().toString());
        }
        int left = Math.clamp(data.getOrDefault(uses, PersistentDataType.INTEGER, 100), 0, 100);
        if (loss != 0) left = RodWear.apply(left, loss);
        data.set(uses, PersistentDataType.INTEGER, left);
        if (descriptions != null) descriptions.rod(item, meta, left);
        updated.setItemMeta(meta);
        return CraftEngineAccess.prepareRodAnimation(updated);
    }

    public boolean styleBait(ItemStack item) { return descriptions != null && descriptions.bait(item); }
    public boolean breakExhausted(Player p,String id){boolean removed=false;for(int slot=0;slot<p.getInventory().getSize();slot++){
        var item=p.getInventory().getItem(slot);if(item==null||item.getType().isAir())continue;
        if(identity(item).equals(id)&&remaining(item)==0){p.getInventory().setItem(slot,null);removed=true;}}
        return removed;}
}
