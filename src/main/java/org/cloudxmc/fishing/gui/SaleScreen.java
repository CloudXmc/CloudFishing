package org.cloudxmc.fishing.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.manager.FishDataService;
import org.cloudxmc.fishing.model.SaleLine;
import org.cloudxmc.fishing.text.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 卖鱼界面只展示无签发数据的副本。每页 21 格，翻页只改变预览。 */
final class SaleScreen {
    static final int PREVIOUS = 37, ALL = 39, QUOTE = 40, CLEAR = 41, NEXT = 43, SELL = 48, CLOSE = 50;
    private static final List<Integer> DISPLAY = List.of(
            10,11,12,13,14,15,16, 19,20,21,22,23,24,25, 28,29,30,31,32,33,34);
    private final Messages messages;

    SaleScreen(Messages messages) { this.messages = messages; }

    int pages(SaleHolder holder) {
        return Math.max(1, Math.ceilDiv(holder.selected.size(), DISPLAY.size()));
    }

    Integer selectedSlot(SaleHolder holder, int rawSlot) {
        int index = DISPLAY.indexOf(rawSlot);
        if (index < 0) return null;
        return holder.selected.keySet().stream().skip((long) holder.page * DISPLAY.size() + index)
                .findFirst().orElse(null);
    }

    private ItemStack button(SaleHolder holder, String key, Map<String,?> values) {
        var settings = holder.settings.menu().get(key);
        var item = new ItemStack(settings.material());
        var meta = item.getItemMeta();
        meta.displayName(messages.render(settings.name(), values));
        meta.lore(settings.lore().stream().map(s -> messages.render(s, values)).toList());
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private Map<String,Object> variables(SaleHolder holder) {
        return Map.of("amount", holder.amount(), "seconds", holder.seconds,
                "price", FishDataService.number(holder.cents / 100.0), "balance",
                Double.isFinite(holder.balance) ? FishDataService.number(holder.balance) : messages.raw("sale.balance-unknown"),
                "page", holder.page + 1, "pages", pages(holder), "hidden", holder.hidden());
    }

    private ItemStack preview(SaleLine line, boolean estimated) {
        var item = new ItemStack(Material.PAPER, 1);
        var meta = item.getItemMeta();
        var source = line.original().getItemMeta();
        meta.setItemModel(FishPreview.model(line.fishId(), source));
        if (source.hasDisplayName()) meta.displayName(source.displayName());
        else if (source.hasItemName()) meta.itemName(source.itemName());
        var lore = new ArrayList<Component>();
        if (source.hasLore()) lore.addAll(source.lore());
        lore.add(Component.empty());
        var values = Map.of("amount", "1",
                "price", FishDataService.number(line.unitCents() / 100.0));
        lore.add(messages.component(estimated ? "sale.preview-priced" : "sale.preview", values));
        lore.add(messages.component("sale.remove", values));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    void draw(SaleHolder holder) {
        var top = holder.inventory;
        top.clear();
        var border = button(holder, "border", Map.of());
        for (int i = 0; i < 54; i++) {
            if (i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8) top.setItem(i, border);
        }
        holder.page = Math.clamp(holder.page, 0, pages(holder) - 1);
        int index = -holder.page * DISPLAY.size();
        for (var line : holder.selected.values()) {
            if (index == DISPLAY.size()) break;
            if (index >= 0) top.setItem(DISPLAY.get(index), preview(line, holder.estimated));
            index++;
        }
        var values = variables(holder);
        if (holder.selected.isEmpty()) top.setItem(22, button(holder, "empty", values));
        if (holder.page > 0) top.setItem(PREVIOUS, button(holder, "previous", values));
        if (holder.page + 1 < pages(holder)) top.setItem(NEXT, button(holder, "next", values));
        top.setItem(ALL, button(holder, "select-all", values));
        top.setItem(CLEAR, button(holder, "clear", values));
        top.setItem(CLOSE, button(holder, holder.confirmation ? "back" : "close", values));
        updateControls(holder);
    }

    /** 估价期间只换两个倒计时图标，不重复绘制整页鱼获。 */
    void updateControls(SaleHolder holder) {
        var values = variables(holder);
        holder.inventory.setItem(QUOTE, button(holder, holder.estimating ? "estimating" : "estimate", values));
        holder.inventory.setItem(SELL, button(holder, holder.estimating ? "estimating" :
                holder.confirmation ? "confirm" : "sell", values));
    }
}
