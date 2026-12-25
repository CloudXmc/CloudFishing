package org.cloudxmc.fishing.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.AtlasGroup;
import org.cloudxmc.fishing.model.AtlasIndex;
import java.util.List;

/** 页面状态只在查看者的实体上下文读写。 */
final class AtlasHolder implements InventoryHolder {
    enum View { GROUPS, WATERS, FISH }
    static final List<AtlasGroup> GROUPS = List.of(AtlasGroup.values());
    final FishingSettings settings;
    Inventory inventory;
    AtlasIndex index;
    View view = View.GROUPS;
    AtlasGroup group;
    boolean queued;
    int page, waterPage;
    String area, rarity;
    AtlasIndex.Filter filter = AtlasIndex.Filter.ALL;
    List<AtlasIndex.Species> selection = List.of();

    AtlasHolder(FishingSettings settings) { this.settings = settings; }
    public Inventory getInventory() { return inventory; }
    boolean fishView() { return view == View.FISH; }
    int size() { return fishView() ? selection.size() : index.waters(group).size(); }
    int pageSize() { return fishView() ? AtlasIndex.PAGE_SIZE : 15; }
    int pages() { return Math.max(1, Math.ceilDiv(size(), pageSize())); }
    static int groupSlot(int index) { return 18 + 2 * index; }

    // 水域每行至多五格，末行居中。绘制与点击共用同一套位置计算。
    int slot(int index) {
        if (fishView()) return 10 + index / 7 * 9 + index % 7;
        int count = Math.min(pageSize(), size() - page * pageSize());
        int row = index / 5;
        int width = Math.min(5, count - row * 5);
        return (count <= 10 ? 18 : 9) + row * 9 + (9 - width) / 2 + index % 5;
    }

    boolean navigate(int slot) {
        if (view == View.GROUPS) {
            for (int i = 0; i < GROUPS.size(); i++) {
                if (slot != groupSlot(i)) continue;
                group = GROUPS.get(i);
                view = View.WATERS;
                page = waterPage = 0;
                return true;
            }
            return false;
        }
        if (slot == 46 && page > 0) { page--; return true; }
        if (slot == 52 && page + 1 < pages()) { page++; return true; }
        if (slot == 0) {
            view = fishView() ? View.WATERS : View.GROUPS;
            area = rarity = null;
            selection = List.of();
            filter = AtlasIndex.Filter.ALL;
            page = waterPage;
            return true;
        }
        if (!fishView()) waterPage = page;
        if (slot == 1) {
            area = rarity = null;
            filter = AtlasIndex.Filter.ALL;
        } else if (!fishView()) {
            int start = page * pageSize();
            int i = 0;
            int count = Math.min(pageSize(), size() - start);
            while (i < count && slot(i) != slot) i++;
            if (i == count) return false;
            area = index.waters(group).get(start + i);
        } else if (slot == 47) {
            area = null;
            rarity = "hidden".equals(rarity) ? null : "hidden";
        } else if (slot >= 2 && slot <= 6) {
            var key = FishingSettings.RARITIES.get(slot - 2);
            rarity = key.equals(rarity) ? null : key;
        } else if (slot == 7) {
            filter = switch (filter) {
                case ALL -> AtlasIndex.Filter.CAUGHT;
                case CAUGHT -> AtlasIndex.Filter.MISSING;
                case MISSING -> AtlasIndex.Filter.ALL;
            };
        } else return false;
        view = View.FISH;
        page = 0;
        selection = index.select(area, rarity, filter);
        return true;
    }
}
