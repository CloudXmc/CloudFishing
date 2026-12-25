package org.cloudxmc.fishing.gui;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

/** 图鉴和回收菜单只借用鱼的模型，展示物不携带真实鱼获的身份和签发数据。 */
final class FishPreview {
    private FishPreview() {}

    static NamespacedKey model(String fishId, ItemMeta source) {
        // CraftEngine 可能在发送给玩家时才附加模型。此时使用资源包中与鱼种同名的物品定义。
        return source != null && source.hasItemModel() ? source.getItemModel() : NamespacedKey.fromString(fishId);
    }
}
