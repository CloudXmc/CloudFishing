package org.cloudxmc.fishing.manager;

import net.kyori.adventure.text.TextComponent;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.ArrayList;

/** 只在玩家实体线程将旧版实物折回副手鱼饵，不在转换时生成掉落物。 */
public final class LegacyBaitInventory {
    private final CraftEngineAccess ce;
    private final Messages messages;
    private final RodService rods;

    public LegacyBaitInventory(CraftEngineAccess ce, Messages messages, RodService rods) {
        this.ce = ce;
        this.messages = messages;
        this.rods = rods;
    }

    public void refreshBait(Player player, int slot, ItemStack original) {
        if (!TaskScheduler.owns(player)) return;
        String id = ce.id(original);
        if (BaitItems.find(messages.settings(), id) == null) return;
        int left = BaitItems.portions(original);
        if (left < 0 || original.getAmount() < 1 || original.getAmount() > original.getMaxStackSize()) return;
        var copy = original.clone();
        // 无明确余量的同 ID 物品也可能是更早的单份鱼饵，绝不放大其数量。
        if (left > 0) BaitItems.clearPortions(copy);
        repairName(player, copy, id);
        rods.styleBait(copy);
        int total = original.getAmount() * Math.max(1, left);
        if (left == 0 && copy.equals(original)) return;
        var inventory = player.getInventory();
        int limit = Math.min(copy.getMaxStackSize(), inventory.getMaxStackSize());
        if (limit < 1) return;
        int needed = Math.ceilDiv(total, limit);
        var slots = new ArrayList<Integer>();
        slots.add(slot);
        // 原槽优先。全部放得下才一次性转换，满包时保留旧物等待下次刷新。
        for (int i = 0; i < 36 && slots.size() < needed; i++) {
            var item = inventory.getItem(i);
            if (i != slot && (item == null || item.getType().isAir())) slots.add(i);
        }
        if (slots.size() != needed || !original.equals(inventory.getItem(slot))) return;
        for (int target : slots) {
            var part = copy.clone();
            part.setAmount(Math.min(total,limit));
            inventory.setItem(target,part);
            total -= part.getAmount();
        }
    }

    private void repairName(Player player, ItemStack item, String id) {
        var meta = item.getItemMeta();
        if (!(meta.itemName() instanceof TextComponent name) || !name.content().endsWith("罐头")) return;
        var template = ce.build(id, player);
        if (template == null || !(template.getItemMeta().itemName() instanceof TextComponent expected)
                || !(expected.content() + "罐头").equals(name.content())) return;
        // 只恢复旧版 item_name，保留铁砧自定义名、附加数据和其他元信息。
        meta.itemName(expected);
        item.setItemMeta(meta);
    }

    /** 已挂在特殊竿上的一份独立退回，原版竿不经过此处。 */
    public ItemStack refund(Player player, int slot, ItemStack rod) {
        if (!TaskScheduler.owns(player) || rod.getAmount() != 1) return rod;
        String id = BaitItems.loaded(rod);
        if (id.isEmpty() || BaitItems.find(messages.settings(), id) == null) return rod;
        var inventory = player.getInventory();
        int target = inventory.firstEmpty();
        if (target < 0) return rod;
        var bait = ce.build(id, player);
        if (bait == null || !id.equals(ce.id(bait))) return rod;
        bait.setAmount(1);
        rods.styleBait(bait);
        var clean = BaitItems.unloaded(rod);
        var current = inventory.getItem(target);
        if (!player.isOnline() || player.isDead() || !rod.equals(inventory.getItem(slot))
                || (current != null && !current.getType().isAir())) return rod;
        inventory.setItem(slot, clean);
        try {
            inventory.setItem(target, bait);
        } catch (RuntimeException failure) {
            inventory.setItem(slot, rod);
            throw failure;
        }
        return clean;
    }
}
