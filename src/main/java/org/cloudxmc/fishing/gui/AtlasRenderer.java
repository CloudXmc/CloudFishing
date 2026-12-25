package org.cloudxmc.fishing.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.AtlasIndex;
import org.cloudxmc.fishing.model.AtlasGroup;
import org.cloudxmc.fishing.text.FishMeasurements;
import org.cloudxmc.fishing.text.Messages;
import java.util.*;

import static org.bukkit.Material.*;

/** 图鉴只复制模型和展示名，不携带真实鱼的 CE 身份、签名、价格或可交易数据。 */
final class AtlasRenderer {
    private static final List<Material> GEMS = List.of(QUARTZ, EMERALD, DIAMOND, AMETHYST_SHARD, NETHER_STAR);
    private final CraftEngineAccess ce;
    private final Messages messages;

    private final AtlasIcons icons;

    AtlasRenderer(CraftEngineAccess ce, Messages messages, AtlasIcons icons) {
        this.ce = ce;
        this.messages = messages;
        this.icons = icons;
    }

    private Component line(String key, Map<String, ?> values) {
        return messages.component("atlas." + key, values).decoration(TextDecoration.ITALIC, false);
    }

    private String raw(String key) { return messages.raw("atlas." + key); }
    private String area(String key) { return key == null ? raw("world") : raw("area." + key); }

    private ItemStack icon(Material material, String name, Map<String, ?> values, String... lines) {
        return iconWithModel(name, material, name, values, lines);
    }

    private ItemStack iconWithModel(String id, Material material, String name, Map<String, ?> values, String... lines) {
        var item = new ItemStack(material);
        var meta = item.getItemMeta();
        var model = icons.model(messages.settings().text().getOrDefault("atlas.icons." + id.replace('.', '_').replace('-', '_'), id.replace('-', '_')));
        if (model != null) meta.setItemModel(model);
        meta.displayName(line(name, values));
        if (lines.length > 0) meta.lore(Arrays.stream(lines).map(key -> line(key, values)).toList());
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack highlight(ItemStack item, boolean active) {
        if (active) {
            var meta = item.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    private Map<String, Object> progress(AtlasIndex.Progress stat, String name) {
        int filled = 12 * stat.caught() / Math.max(1, stat.total());
        return Map.of("area", name, "found", stat.caught(), "total", stat.total(),
                "filled", "|".repeat(filled), "empty", "|".repeat(12 - filled),
                "percent", String.format(Locale.ROOT, "%.1f", 100.0 * stat.caught() / Math.max(1, stat.total())));
    }

    void loading(AtlasHolder h) { h.inventory.setItem(22, icon(CLOCK, "loading", Map.of())); }

    void draw(Player player, AtlasHolder h) {
        ItemStack[] items = new ItemStack[54];
        if (h.view == AtlasHolder.View.GROUPS) {
            for (int i = 0; i < AtlasHolder.GROUPS.size(); i++) {
                var group = AtlasHolder.GROUPS.get(i);
                items[AtlasHolder.groupSlot(i)] = icon(habitat(group), group.key(),
                        Map.of("size", h.index.waters(group).size()), "water-count", "group-tip");
            }
            h.inventory.setContents(items);
            return;
        }
        items[0] = h.fishView() ? icon(COMPASS, "directory", Map.of(), "directory-tip")
                : icon(COMPASS, "back", Map.of());
        items[1] = icon(BOOKSHELF, "all", Map.of(), "all-tip");
        if (h.fishView()) {
            filters(items, h);
            items[47] = highlight(icon(END_CRYSTAL, "tier.hidden", Map.of(), "hidden-tip"), "hidden".equals(h.rarity));
        }
        items[8] = icon(BARRIER, "close", Map.of());
        int start = h.page * h.pageSize();
        for (int i = 0; i < h.pageSize() && start+i < h.size(); i++) {
            items[h.slot(i)] = h.fishView() ? fish(player, h, h.selection.get(start+i))
                    : water(h, h.index.waters(h.group).get(start+i));
        }
        if (h.size() == 0) items[22] = icon(GLASS_BOTTLE, h.fishView() ? "none" : "no-waters", Map.of(), "empty-tip");
        if (h.page > 0) items[46] = icon(ARROW, "previous", Map.of("page", h.page));
        if (h.page + 1 < h.pages()) items[52] = icon(ARROW, "next", Map.of("page", h.page + 2));
        items[48] = icon(HEART_OF_THE_SEA, "collection", progress(h.index.total, area(null)), "meter", "count", "since");
        items[49] = iconWithModel("page", WRITABLE_BOOK, h.fishView() ? "page" : h.group.key(),
                Map.of("area", area(h.area), "page", h.page+1, "pages", h.pages(), "size", h.size()),
                h.fishView() ? "fish-count" : "water-count", "page-count");
        items[50] = icon(NAUTILUS_SHELL, "guide", Map.of(), "guide-first", "guide-size", "guide-glow");
        h.inventory.setContents(items);
    }

    private void filters(ItemStack[] items, AtlasHolder h) {
        for (int i = 0; i < 5; i++) {
            String key = FishingSettings.RARITIES.get(i);
            items[2+i] = highlight(icon(GEMS.get(i), "tier." + key, Map.of(), "tier-tip"), key.equals(h.rarity));
        }
        var filter = h.filter.name().toLowerCase(Locale.ROOT);
        items[7] = icon(switch (h.filter) {
            case ALL -> SPYGLASS;
            case CAUGHT -> LIME_DYE;
            case MISSING -> GRAY_DYE;
        }, "filter." + filter, Map.of(), "filter-tip");
    }

    private ItemStack water(AtlasHolder h, String key) {
        var stats = h.index.progress(key);
        boolean complete = stats.caught() == stats.total();
        String local="water_"+key.substring(key.indexOf(':')+1);
        String icon=icons.model(local)!=null || messages.settings().text().containsKey("atlas.icons."+local) ? local : h.group.key();
        return highlight(iconWithModel(icon, habitat(h.group), "water", progress(stats, area(key)),
                "meter", "count", "blank", complete ? "complete" : "explore"), complete);
    }

    private ItemStack fish(Player player, AtlasHolder h, AtlasIndex.Species f) {
        var source = ce.build(f.id(), player);
        var original = source == null ? null : source.getItemMeta();
        Component name = Component.text(f.id());
        if (original != null && (original.hasItemName() || original.hasDisplayName())) {
            name = original.hasItemName() ? original.itemName() : original.displayName();
        }
        var entry = h.index.records.get(f.id());
        var values = new HashMap<String,Object>();
        values.put("fish", f.rarity().equals("hidden") ? name : PlainTextComponentSerializer.plainText().serialize(name));
        values.put("no", String.format(Locale.ROOT, "%04d", f.number()));
        values.put("area", f.areas().isEmpty() ? area(null) : String.join("、", f.areas().stream().map(this::area).toList()));
        if (entry != null) {
            values.put("date", entry.first());
            values.put("length", FishMeasurements.length(entry.maxCm()));
            values.put("weight", FishMeasurements.weight(entry.maxKg()));
            values.put("times", entry.count());
        }
        var item = new ItemStack(PAPER);
        var meta = item.getItemMeta();
        meta.setItemModel(FishPreview.model(f.id(), original));
        meta.displayName(line("name." + f.rarity(), values));
        List<Component> lore = new ArrayList<>();
        lore.add(line("tier." + f.rarity(), values).append(line("number", values)));
        lore.add(line("habitat", values));
        lore.add(Component.empty());
        lore.add(line(entry == null ? "unknown" : "discovered", values));
        if (entry == null) {
            lore.add(line("hint", values));
        } else {
            lore.add(line("first", values));
            lore.add(line("length", values));
            lore.add(line("weight", values));
            lore.add(line("times", values));
            meta.setEnchantmentGlintOverride(true);
        }
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static Material habitat(AtlasGroup group) {
        return switch (group) {
            case RIVER -> WATER_BUCKET;
            case FOREST -> OAK_SAPLING;
            case PLAINS -> SUNFLOWER;
            case SNOW -> SNOWBALL;
            case OCEAN -> NAUTILUS_SHELL;
        };
    }
}
