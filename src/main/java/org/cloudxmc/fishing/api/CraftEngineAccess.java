package org.cloudxmc.fishing.api;

import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.Player;

/** 前置边界；业务不解析CE内部NBT，不使用反射构建物品。 */
public final class CraftEngineAccess {
    public String id(ItemStack item){if(item==null||item.getType().isAir())return "";var id=CraftEngineItems.getCustomItemId(item);return id==null?"":id.asString();}
    /** 旧竿只补 26.3 右键动作。由 CraftEngine 的 Bukkit 物品适配器写入副本，不覆盖服主自定义动作。 */
    public static ItemStack prepareRodAnimation(ItemStack copy) {
        if (copy.getType()!=org.bukkit.Material.FISHING_ROD || !CraftEngineItems.isCustomItem(copy)) return copy;
        var rod = net.momirealms.craftengine.bukkit.item.BukkitItemManager.instance().wrap(copy);
        var key = net.momirealms.craftengine.core.item.component.DataComponentKeys.INTERACT_ANIMATION;
        if (rod.hasNonDefaultComponent(key)) return copy;
        rod.setJavaComponent(key,java.util.Map.of("type","none","duration",1));
        return rod.getBukkitItem();
    }
    public boolean exists(String id){return CraftEngineItems.byId(id)!=null;}
    public ItemStack build(String id,Player player){var def=CraftEngineItems.byId(id);return def==null?null:def.buildBukkitItem(player);}
}
