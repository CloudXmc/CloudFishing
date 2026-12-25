package org.cloudxmc.fishing.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.api.EconomyAccess;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.FishValuation;
import org.cloudxmc.fishing.model.SaleLine;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** 只允许本次已落盘的预约进入扣鱼与付款步骤。经济调用和背包读写均在玩家实体线程。 */
public final class SaleTransactionService {
    public enum Result { PAID, REJECTED, UNCERTAIN, STALE, DUPLICATE, UNAVAILABLE }
    private final EconomyAccess economy;
    private final FishDataService data;
    private final CraftEngineAccess ce;
    private final Map<UUID,SaleLedger.Batch> approvals = new ConcurrentHashMap<>();

    public SaleTransactionService(EconomyAccess economy) { this(economy,null,null); }
    public SaleTransactionService(EconomyAccess economy, FishDataService data, CraftEngineAccess ce) {
        this.economy = economy;
        this.data = data;
        this.ce = ce;
    }

    /** 先按原签发数据重新定价并比对整批，任何一格不同则完全不扣。 */
    Result commit(Player player, SaleLedger.Batch batch, FishingSettings settings, Map<Integer,SaleLine> selected) {
        if (!TaskScheduler.owns(player)) throw new IllegalStateException("Entity ownership");
        if (data == null || ce == null || !batch.player().equals(player.getUniqueId())
                || selected.size() != batch.serials().size()) return Result.STALE;
        var originals = new LinkedHashMap<Integer,ItemStack>();
        long cents = 0;
        for (var entry : selected.entrySet()) {
            int slot = entry.getKey();
            if (slot < 0 || slot >= 36) return Result.STALE;
            var current = player.getInventory().getItem(slot);
            if (current == null || current.getAmount() != 1 || !entry.getValue().matches(current)) return Result.STALE;
            var fish = data.read(current,ce).orElse(null);
            if (fish == null || !batch.serials().get(originals.size()).equals(UUID.fromString(fish.serial())))
                return Result.STALE;
            long unit = Math.round(FishValuation.unit(fish.rarity(),fish.stars(),fish.kg(),fish.cm(),settings) * 100);
            if (unit < 1 || unit != entry.getValue().unitCents()) return Result.STALE;
            cents += unit;
            originals.put(slot,current.clone());
        }
        if (cents != batch.cents() || !economy.available()) return Result.STALE;
        if (approvals.putIfAbsent(batch.transaction(),batch) != null) return Result.STALE;
        try { return execute(player,originals,cents / 100.0,batch.transaction()); }
        finally { approvals.remove(batch.transaction(),batch); }
    }

    /** 保留原方法签名。旧版直接调用缺乏持久化预约，必须拒付。许可在 Vault 回调之前即用尽。 */
    public Result execute(Player player, Map<Integer,ItemStack> selected, double amount, UUID transaction) {
        if (!TaskScheduler.owns(player)) throw new IllegalStateException("Entity ownership");
        var batch = transaction == null ? null : approvals.remove(transaction);
        if (batch == null || !batch.player().equals(player.getUniqueId()) || batch.cents()/100.0 != amount
                || selected.size() != batch.serials().size()) return Result.REJECTED;
        var inventory = player.getInventory();
        for (var entry : selected.entrySet()) {
            if (!entry.getValue().equals(inventory.getItem(entry.getKey()))) return Result.STALE;
        }
        var written = new LinkedHashMap<Integer,ItemStack>();
        try {
            for (var entry : selected.entrySet()) {
                written.put(entry.getKey(),entry.getValue());
                inventory.setItem(entry.getKey(),null);
                if (!empty(inventory.getItem(entry.getKey()))) return restore(player,batch,written);
            }
        } catch (RuntimeException error) {
            return restore(player,batch,written);
        }
        try {
            if (economy.deposit(player,amount)) return Result.PAID;
        } catch (RuntimeException | LinkageError error) {
            record(batch,written,"经济结果未知 " + error);
            return Result.UNCERTAIN;
        }
        return restore(player,batch,written);
    }

    private boolean empty(ItemStack item) { return item == null || item.getType().isAir(); }

    private Result restore(Player player, SaleLedger.Batch batch, Map<Integer,ItemStack> removed) {
        var inventory = player.getInventory();
        var conflicts = new LinkedHashMap<Integer,ItemStack>();
        var pending = new LinkedHashMap<Integer,ItemStack>();
        // 先恢复原槽。经济回调已返还的同一编号不再补第二份。
        Set<UUID> present = new HashSet<>();
        for (var item : inventory.getContents())
            data.read(item,ce).ifPresent(fish -> present.add(UUID.fromString(fish.serial())));
        int index = 0;
        for (var entry : removed.entrySet()) {
            if (present.contains(batch.serials().get(index++))) continue;
            int slot = entry.getKey();
            try {
                if (empty(inventory.getItem(slot))) inventory.setItem(slot,entry.getValue().clone());
                else conflicts.put(slot,entry.getValue());
            } catch (RuntimeException error) { pending.put(slot,entry.getValue()); }
        }
        // 最后处理原槽被其他插件占用的情况，不覆盖物品，也不向地面掉落。
        for (var entry : conflicts.entrySet()) {
            int slot = inventory.firstEmpty();
            try {
                if (slot >= 0) inventory.setItem(slot,entry.getValue().clone());
                else pending.put(entry.getKey(),entry.getValue());
            } catch (RuntimeException error) { pending.put(entry.getKey(),entry.getValue()); }
        }
        if (pending.isEmpty()) return Result.REJECTED;
        record(batch,pending,"未入账，需核查未恢复的鱼获");
        return Result.UNCERTAIN;
    }

    private void record(SaleLedger.Batch batch, Map<Integer,ItemStack> items, String reason) {
        String recovery = items.entrySet().stream().map(e -> e.getKey() + ":" +
                Base64.getEncoder().encodeToString(e.getValue().serializeAsBytes())).collect(Collectors.joining(","));
        Bukkit.getLogger().severe("[CloudFishing] ECONOMY_UNCERTAIN transaction=" + batch.transaction() +
                " player=" + batch.player() + " amount=" + batch.cents()/100.0 + " items=" + recovery + " reason=" + reason);
    }
}
