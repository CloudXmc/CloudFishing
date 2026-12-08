package org.cloudxmc.fishing.api;

import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.Player;

/** 前置边界；业务不解析CE内部NBT，不使用反射构建物品。 */
public final class CraftEngineAccess {
    public String id(ItemStack item){if(item==null||item.getType().isAir())return "";var id=CraftEngineItems.getCustomItemId(item);return id==null?"":id.asString();}
    public boolean exists(String id){return CraftEngineItems.byId(id)!=null;}
    public ItemStack build(String id,Player player){var def=CraftEngineItems.byId(id);return def==null?null:def.buildBukkitItem(player);}
}
