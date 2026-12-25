package org.cloudxmc.fishing.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.manager.FishDataService;
import java.util.*;

/** 钓具与鱼获共用一套配色。只用已验证的数据渲染数值，物品身份不依赖说明。 */
public final class ItemLore {
    private static final String MARK = "cloudfishing:rod-durability";
    private final Messages messages;
    private final CraftEngineAccess ce;

    public ItemLore(Messages messages, CraftEngineAccess ce) {
        this.messages = messages;
        this.ce = ce;
    }

    private Component line(String key, Map<String, ?> fields) {
        return messages.component("item-style." + key, fields).decoration(TextDecoration.ITALIC, false);
    }

    public List<Component> fish(FishDataService.Data data) {
        var cfg = messages.settings();
        var values = Map.of("area", cfg.text().getOrDefault("habitat." + data.id(), messages.raw("atlas.world")),
                "stars", "★".repeat(data.stars()), "dim", "★".repeat(5-data.stars()),
                "weight", FishMeasurements.weight(data.kg()), "length", FishMeasurements.length(data.cm()));
        return List.of(line("fish." + data.rarity(), values), line("stars", values),
                line("size", values), Component.empty(), line("fish-tip", values));
    }

    public void rod(ItemStack item, ItemMeta meta, int uses) {
        var cfg = messages.settings();
        var rod = cfg.rods().get(ce.id(item));
        var rows = new ArrayList<Component>();
        if (meta.hasLore()) for (var row : meta.lore()) {
            if (!MARK.equals(row.insertion())) rows.add(row);
        }
        int bars = Math.ceilDiv(uses, 10);
        var fields = Map.of("uses", uses, "maximum", 100, "full", "|".repeat(bars),
                "empty", "|".repeat(10-bars), "bonus", rod == null ? "0" : FishDataService.number(cfg.bonuses().get(rod.tier())));
        if (rod != null) rows.add(line("rod." + rod.tier(), fields).insertion(MARK));
        rows.add(line(uses <= 15 ? "low" : "wear", fields).insertion(MARK));
        if (rod != null) {
            rows.add(line("bonus", fields).insertion(MARK));
            rows.add(line("action." + rod.type(), fields).insertion(MARK));
            rows.add(line("landing", fields).insertion(MARK));
        }
        meta.lore(rows);
    }

    // 仅处理白名单鱼饵，所有同类鱼饵使用相同说明以保持堆叠。
    public boolean bait(ItemStack item) {
        String id = ce.id(item);
        var cfg = messages.settings();
        for (var bait : cfg.baits()) {
            if (!bait.id().equals(id)) continue;
            String key = "bait." + id.substring(id.indexOf(':') + 1);
            var fields = Map.of("chance", FishDataService.number(bait.chance()), "bait", bait.name());
            var rows = List.of(line(cfg.text().containsKey("item-style." + key) ? key : "bait.default", fields),
                    line("chance", fields), line("offhand", fields), line("consume", fields));
            var meta = item.getItemMeta();
            if (rows.equals(meta.lore())) return false;
            meta.lore(rows);
            return item.setItemMeta(meta);
        }
        return false;
    }
}
