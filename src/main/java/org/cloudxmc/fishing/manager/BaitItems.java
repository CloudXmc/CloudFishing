package org.cloudxmc.fishing.manager;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.FishingSettings;

/** 副手只接收单份、可堆叠的白名单饵料。旧版余量和挂饵键只读或移除。 */
public final class BaitItems {
    static final int CAPACITY = 16;
    private static final NamespacedKey PORTIONS = new NamespacedKey("cloudfishing", "portions");
    private static final NamespacedKey LOADED = new NamespacedKey("cloudfishing", "loaded_bait");
    private static final String MARK = "cloudfishing:loaded-bait";
    private BaitItems() {}

    static FishingSettings.Bait find(FishingSettings settings, String id) {
        for (var bait : settings.baits()) if (bait.id().equals(id)) return bait;
        return null;
    }

    static FishingSettings.Bait identify(FishingSettings settings, CraftEngineAccess ce, ItemStack stack) {
        if (stack == null || stack.getType().isAir() || stack.getAmount() < 1
                || stack.getAmount() > stack.getMaxStackSize()) return null;
        var bait = find(settings, ce.id(stack));
        if (bait == null || portions(stack) != 0) return null;
        return bait;
    }

    // 无标记按现有堆叠数保留。异常旧数据不可当作单份饵，也不可兑换。
    static int portions(ItemStack item) {
        var data = item.getItemMeta().getPersistentDataContainer();
        if (!data.has(PORTIONS)) return 0;
        if (!data.has(PORTIONS, PersistentDataType.INTEGER)) return -1;
        int left = data.getOrDefault(PORTIONS, PersistentDataType.INTEGER, 0);
        return left > 0 && left <= CAPACITY ? left : -1;
    }

    static void clearPortions(ItemStack item) {
        var meta = item.getItemMeta();
        meta.getPersistentDataContainer().remove(PORTIONS);
        if (!item.setItemMeta(meta)) throw new IllegalStateException("portions");
    }

    public static String loaded(ItemStack rod) {
        if (rod == null || rod.getType().isAir()) return "";
        var data = rod.getItemMeta().getPersistentDataContainer();
        return data.has(LOADED, PersistentDataType.STRING) ? data.getOrDefault(LOADED, PersistentDataType.STRING, "") : "";
    }

    static ItemStack unloaded(ItemStack rod) {
        var copy = rod.clone();
        var meta = copy.getItemMeta();
        meta.getPersistentDataContainer().remove(LOADED);
        if (meta.hasLore()) {
            var lines = meta.lore().stream().filter(line -> !MARK.equals(line.insertion())).toList();
            meta.lore(lines.isEmpty() ? null : lines);
        }
        if (!copy.setItemMeta(meta)) throw new IllegalStateException("rod");
        return copy;
    }
}
