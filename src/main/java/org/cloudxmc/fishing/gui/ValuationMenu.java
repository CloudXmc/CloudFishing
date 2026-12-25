package org.cloudxmc.fishing.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.api.EconomyAccess;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.manager.FishDataService;
import org.cloudxmc.fishing.manager.SaleTransactionService;
import org.cloudxmc.fishing.manager.SaleSettlement;
import org.cloudxmc.fishing.manager.SaleLedger;
import org.cloudxmc.fishing.command.CommandAccess;
import org.cloudxmc.fishing.model.FishValuation;
import org.cloudxmc.fishing.model.SaleLine;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.text.FishingAudio;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 单人估价会话。鱼获留在原槽，确认前逐格复核整批。 */
public final class ValuationMenu implements AutoCloseable {
    private final ConcurrentHashMap<UUID, SaleHolder> sessions = new ConcurrentHashMap<>();
    private final ConfigurationManager config;
    private final Messages messages;
    private final CraftEngineAccess ce;
    private final FishDataService data;
    private final EconomyAccess economy;
    private final TaskScheduler tasks;
    private final SaleSettlement settlement;
    private final CommandAccess access;
    private final SaleScreen screen;
    private volatile boolean closed;

    public ValuationMenu(ConfigurationManager config, Messages messages, CraftEngineAccess ce,
                         FishDataService data, EconomyAccess economy, TaskScheduler tasks) {
        this.config = config;
        this.messages = messages;
        this.ce = ce;
        this.data = data;
        this.economy = economy;
        this.tasks = tasks;
        this.settlement = new SaleSettlement(new SaleLedger(config.salesDatabase()),
                new SaleTransactionService(economy,data,ce),tasks,Bukkit.getLogger());
        this.access = new CommandAccess(messages);
        this.screen = new SaleScreen(messages);
        refreshMaintenance();
    }

    public void refreshMaintenance() { settlement.refresh(config.retention()); }

    public void open(Player player) {
        if (closed) return;
        if (!TaskScheduler.owns(player)) throw new IllegalStateException("Entity ownership");
        var id = player.getUniqueId();
        if (sessions.size() >= 256 && !sessions.containsKey(id)) {
            messages.send(player, "capacity");
            return;
        }
        var holder = new SaleHolder(id, config.current());
        holder.inventory = Bukkit.createInventory(holder, 54, messages.component("gui-title", Map.of()));
        holder.balance = displayedBalance(player);
        var previous = sessions.put(id, holder);
        if (previous != null) dispose(previous);
        screen.draw(holder);
        if (player.openInventory(holder.inventory) == null || !viewing(player, holder)) discard(holder);
    }

    // 余额只用于展示，第三方读取异常不能中断结算回执或使菜单卡在确认中。
    private double displayedBalance(Player player) {
        try {
            return economy.available() ? economy.balance(player) : Double.NaN;
        } catch (RuntimeException | LinkageError unavailable) {
            return Double.NaN;
        }
    }

    public boolean ours(Inventory inventory) { return inventory.getHolder(false) instanceof SaleHolder; }

    public void click(Player player, Inventory top, int rawSlot, boolean left) {
        if (!TaskScheduler.owns(player) || !(top.getHolder(false) instanceof SaleHolder holder)
                || !viewing(player, holder) || holder.committed || rawSlot < 0) return;
        if (rawSlot >= top.getSize()) {
            if (rawSlot >= top.getSize() + 36) return;
            int slot = player.getOpenInventory().convertSlot(rawSlot);
            if (slot >= 0 && slot < 36) toggle(player, holder, slot, left);
            return;
        }
        if (!left) return;
        switch (rawSlot) {
            case SaleScreen.ALL -> collect(player, holder, null);
            case SaleScreen.CLEAR -> clear(holder);
            case SaleScreen.QUOTE -> { /* 估价图标只提供点击反馈。 */ }
            case SaleScreen.PREVIOUS, SaleScreen.NEXT -> {
                int page = holder.page + (rawSlot == SaleScreen.NEXT ? 1 : -1);
                if (page < 0 || page >= screen.pages(holder)) return;
                holder.page = page;
                screen.draw(holder);
            }
            case SaleScreen.CLOSE -> {
                if (holder.confirmation) {
                    holder.confirmation = false;
                    screen.draw(holder);
                } else {
                    holder.committed = true;
                    tasks.later(player, () -> { if (viewing(player, holder)) player.closeInventory(); });
                }
            }
            case SaleScreen.SELL -> {
                confirm(player, holder);
                return;
            }
            default -> {
                var slot = screen.selectedSlot(holder, rawSlot);
                if (slot == null) return;
                holder.selected.remove(slot);
                estimate(player, holder);
            }
        }
        FishingAudio.menuClick(player, holder.settings);
    }

    private SaleLine read(SaleHolder holder, ItemStack original) {
        if (original == null || original.getAmount() != 1) return null;
        var fish = data.read(original, ce).orElse(null);
        if (fish == null) return null;
        long cents = Math.round(FishValuation.unit(fish.rarity(), fish.stars(), fish.kg(), fish.cm(), holder.settings) * 100);
        return cents < 1 ? null : new SaleLine(original, UUID.fromString(fish.serial()), fish.id(), cents, fish.rarity().equals("hidden"));
    }

    private void toggle(Player player, SaleHolder holder, int slot, boolean single) {
        var original = player.getInventory().getItem(slot);
        var line = read(holder, original);
        if (line == null) {
            messages.send(player, original != null && original.getAmount() > 1 && data.read(original,ce).isPresent()
                    ? "sale.stacked" : "sale.invalid");
            return;
        }
        if (!single) {
            FishingAudio.menuClick(player, holder.settings);
            collect(player,holder,line.fishId());
            return;
        }
        if (holder.selected.remove(slot) == null) {
            if (holder.selected.values().stream().anyMatch(old -> old.serial().equals(line.serial()))) {
                messages.send(player,"sale.duplicate");
                return;
            }
            holder.selected.put(slot,line);
            holder.page = screen.pages(holder) - 1;
        }
        FishingAudio.menuClick(player, holder.settings);
        estimate(player, holder);
    }

    private void collect(Player player, SaleHolder holder, String species) {
        var inventory = player.getInventory();
        if (species == null) holder.selected.clear();
        holder.page = 0;
        var serials = new java.util.HashSet<UUID>();
        holder.selected.values().forEach(line -> serials.add(line.serial()));
        int ignored = 0;
        // 仅接纳单件且签发编号唯一的真实鱼。右键按物种选择，各条独立计价。
        for (int index = 0; index < 36; index++) {
            int slot = (index + 9) % 36;
            if (holder.selected.containsKey(slot)) continue;
            var item = inventory.getItem(slot);
            var line = read(holder,item);
            if (line == null) {
                if (item != null && item.getAmount() > 1 && data.read(item,ce).isPresent()) ignored++;
                continue;
            }
            if (species != null && !species.equals(line.fishId())) continue;
            if (serials.add(line.serial())) holder.selected.put(slot,line);
            else ignored++;
        }
        estimate(player, holder);
        if (ignored > 0) messages.send(player,"sale.skipped",Map.of("amount",ignored));
        else if (holder.selected.isEmpty()) messages.send(player, "sale.none");
    }

    private boolean viewing(Player player, SaleHolder holder) {
        return !closed && !holder.disposed.get() && holder.settings == config.current()
                && player.isOnline() && !player.isDead() && holder.player.equals(player.getUniqueId())
                && sessions.get(holder.player) == holder
                && player.getOpenInventory().getTopInventory().getHolder(false) == holder;
    }

    private void clear(SaleHolder holder) {
        holder.expireQuote();
        holder.selected.clear();
        holder.page = 0;
        screen.draw(holder);
    }

    private void estimate(Player player, SaleHolder holder) {
        holder.expireQuote();
        if (holder.selected.isEmpty()) {
            screen.draw(holder);
            return;
        }
        holder.estimating = true;
        holder.seconds = 3;
        long revision = holder.revision;
        long start = System.nanoTime();
        screen.draw(holder);
        holder.estimateTask = tasks.entity(player, () -> {
            if (revision != holder.revision) return;
            if (!viewing(player, holder)) { discard(holder); return; }
            long remaining = 3_000_000_000L - (System.nanoTime() - start);
            if (remaining > 0) {
                int seconds = (int) Math.ceilDiv(remaining, 1_000_000_000L);
                if (seconds != holder.seconds) {
                    holder.seconds = seconds;
                    screen.updateControls(holder);
                }
                return;
            }
            holder.cancelEstimate();
            var serials = holder.selected.values().stream().map(SaleLine::serial).toList();
            settlement.check(player, serials, taken -> {
                if (holder.revision != revision || !viewing(player,holder)) return;
                if (taken == null) { clear(holder); messages.send(player,"sale.ledger"); return; }
                if (!revalidate(player,holder)) { reset(player, holder); return; }
                if (!taken.isEmpty()) {
                    holder.selected.values().removeIf(line -> taken.contains(line.serial()));
                    messages.send(player,"sale.skipped",Map.of("amount",taken.size()));
                }
                if (holder.selected.isEmpty()) { clear(holder); return; }
                holder.cents = holder.total();
                holder.estimating = false;
                holder.estimated = true;
                holder.seconds = 0;
                holder.quoteNanos = System.nanoTime();
                screen.draw(holder);
            });
        }, () -> discard(holder), 1, 2);
        if (holder.disposed.get()) holder.cancelEstimate();
    }

    private boolean revalidate(Player player, SaleHolder holder) {
        var inventory = player.getInventory();
        if (holder.selected.isEmpty()) return false;
        for (var entry : holder.selected.entrySet()) {
            var current = inventory.getItem(entry.getKey());
            if (!entry.getValue().matches(current) || data.read(current, ce).isEmpty()) return false;
        }
        return true;
    }

    private void reset(Player player, SaleHolder holder) {
        clear(holder);
        messages.send(player, "sale.changed");
    }

    private void confirm(Player player, SaleHolder holder) {
        if (holder.selected.isEmpty()) { messages.send(player, "sale.empty"); return; }
        if (!holder.estimated) return;
        long now = System.nanoTime();
        if (holder.confirmClicked && now - holder.confirmClickAt < 300_000_000L) return;
        FishingAudio.menuClick(player, holder.settings);
        holder.confirmClicked = true;
        holder.confirmClickAt = now;
        if (now - holder.quoteNanos > 30_000_000_000L || !revalidate(player, holder)) {
            reset(player, holder);
            return;
        }
        if (!holder.confirmation) {
            holder.confirmation = true;
            screen.draw(holder);
            return;
        }
        if (holder.cents <= 0) { messages.send(player, "sale.zero"); return; }
        if (!economy.available()) { messages.send(player, "sale.no-economy"); return; }
        if (!viewing(player, holder)) return;
        holder.committed = true;
        int count = holder.amount();
        long cents = holder.cents;
        var transaction = UUID.randomUUID();
        var batch = new SaleLedger.Batch(transaction,holder.player,
                holder.selected.values().stream().map(SaleLine::serial).toList(),cents);
        settlement.reserve(player,batch,holder.settings,() -> {
            if (!viewing(player,holder) || !holder.committed || !holder.confirmation
                    || System.nanoTime() - holder.quoteNanos > 30_000_000_000L || !access.use(player)) return null;
            return holder.selected;
        }, result -> complete(player,holder,result,transaction,count,cents));
    }

    private void complete(Player player, SaleHolder holder, SaleTransactionService.Result result,
                          UUID transaction, int count, long cents) {
        // Vault 可以回调其他插件并关闭菜单。此时只反馈结果，不再重绘已关闭的界面。
        if (viewing(player, holder)) {
            if (result == SaleTransactionService.Result.UNCERTAIN) {
                tasks.later(player, () -> { if (viewing(player, holder)) player.closeInventory(); });
            } else {
                holder.balance = displayedBalance(player);
                clear(holder);
                holder.committed = false;
            }
        }
        switch (result) {
            case UNCERTAIN -> messages.send(player, "sale.uncertain", Map.of("transaction", transaction));
            case REJECTED -> messages.send(player, "sale.failed");
            case STALE -> { if (viewing(player,holder)) messages.send(player,"sale.changed"); }
            case DUPLICATE -> messages.send(player,"sale.duplicate");
            case UNAVAILABLE -> messages.send(player,"sale.ledger");
            case PAID -> {
                messages.send(player, "sale.sold", Map.of("amount", count, "price", FishDataService.number(cents / 100.0)));
                player.playSound(player.getLocation(), "minecraft:entity.experience_orb.pickup", .5f, 1f);
            }
        }
    }

    private void dispose(SaleHolder holder) {
        holder.disposed.set(true);
        holder.cancelEstimate();
    }

    private void discard(SaleHolder holder) {
        sessions.remove(holder.player, holder);
        dispose(holder);
    }

    public void close(Player player, Inventory top) {
        if (top.getHolder(false) instanceof SaleHolder holder && holder.player.equals(player.getUniqueId())) {
            discard(holder);
            holder.selected.clear();
            top.clear();
        }
    }

    public void quit(Player player) {
        var holder = sessions.remove(player.getUniqueId());
        if (holder != null) {
            dispose(holder);
            holder.selected.clear();
        }
    }

    public void invalidateAll() {
        sessions.forEach((id, holder) -> {
            discard(holder);
            tasks.global(() -> {
                var player = Bukkit.getPlayer(id);
                if (player != null) tasks.later(player, () -> {
                    if (player.getOpenInventory().getTopInventory().getHolder(false) == holder) player.closeInventory();
                });
            });
        });
    }

    @Override public void close() {
        closed = true;
        settlement.close();
        sessions.values().forEach(this::dispose);
        sessions.clear();
    }
}
