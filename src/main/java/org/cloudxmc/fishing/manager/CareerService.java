package org.cloudxmc.fishing.manager;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.cloudxmc.fishing.api.EconomyAccess;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.config.CareerRules.Reward;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.cloudxmc.fishing.text.Messages;

public final class CareerService implements AutoCloseable {
    private final Plugin plugin;
    private final CareerLedger ledger;
    private final CareerRanking ranking;
    private final TaskScheduler tasks;
    private final EconomyAccess economy;
    private final Messages messages;
    private volatile boolean closed;
    private final ThreadPoolExecutor io = new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(256),r -> {
                Thread t = new Thread(r,"CloudFishing-CareerIO");
                t.setDaemon(true);
                return t;
            });

    public CareerService(Plugin plugin,TaskScheduler tasks,EconomyAccess economy,Messages messages) {
        this.plugin = plugin;
        this.tasks = tasks;
        this.economy = economy;
        this.messages = messages;
        var history = plugin.getDataFolder().toPath().resolve("history");
        ledger = new CareerLedger(history);
        ranking = new CareerRanking(history);
    }

    private boolean submit(Runnable job) {
        if (closed) return false;
        try { io.execute(job); return true; }
        catch (RejectedExecutionException ignored) { return false; }
    }

    private <T> void read(Player player,Callable<T> load,Consumer<T> done) {
        if (io.getQueue().remainingCapacity() < 128 || !submit(() -> {
            if (closed) return;
            try {
                T snapshot = load.call();
                if (!closed) tasks.later(player,() -> done.accept(snapshot));
            } catch (Exception e) {
                plugin.getLogger().warning("钓鱼档案读取失败 "+e);
                if (!closed) tasks.later(player,() -> done.accept(null));
            }
        })) done.accept(null);
    }

    public void rewards(Player p,FishingSettings cfg,Consumer<CareerLedger.Profile> callback) {
        UUID id = p.getUniqueId();
        read(p,() -> ledger.profile(id,cfg.career()),callback);
    }

    public void ranks(Player p,Consumer<List<List<CareerRanking.Entry>>> callback) {
        read(p,ranking::top,callback);
    }

    public void claim(Player p,FishingSettings cfg,Reward reward,Consumer<String> result) {
        if (!economy.available()) { result.accept("sale.no-economy"); return; }
        UUID id = p.getUniqueId();
        // 预约后若玩家离线，实体调度的退休回调释放尚未支付的预约。
        if (io.getQueue().remainingCapacity()<128 || !submit(() -> {
            if (closed) return;
            boolean reserved;
            try { reserved=ledger.reserve(id,cfg.career(),reward); }
            catch (Exception e) {
                plugin.getLogger().warning("预约奖励失败 "+id+" "+e);
                if (!closed) tasks.later(p,() -> result.accept("career.error"));
                return;
            }
            Runnable release=() -> {
                if (reserved) submit(() -> {
                    try { ledger.finish(id,reward,false); }
                    catch (Exception e) { plugin.getLogger().warning("请核对未支付预约 "+id+" "+reward.key()); }
                });
            };
            if (closed) return;
            tasks.entity(p,() -> pay(p,cfg,reward,result,id,reserved),release,1,0);
        })) result.accept("career.error");
    }

    private void pay(Player p,FishingSettings cfg,Reward reward,Consumer<String> result,UUID id,boolean reserved) {
            if (!reserved) { result.accept("career.changed"); return; }
            boolean paid;
            try {
                paid = !closed && messages.settings()==cfg && p.isOnline() && p.hasPermission("cloudfishing.use")
                        && economy.available() && economy.deposit(p,reward.coins());
            } catch (RuntimeException | LinkageError ex) {
                plugin.getLogger().severe("请核对生涯奖励入账 "+id+" "+reward.key()+" "+ex);
                result.accept("career.uncertain");
                return;
            }
            // 明确失败才允许重试，异常或中断保留待核对标记。
            if (!submit(() -> {
                try {
                    ledger.finish(id,reward,paid);
                    if (!closed) tasks.later(p,() -> result.accept(paid ? "career.success" : "career.failed"));
                } catch (Exception e) {
                    plugin.getLogger().severe("生涯奖励状态写入失败 "+id+" "+reward.key()+" "+e);
                    if (!closed) tasks.later(p,() -> result.accept("career.uncertain"));
                }
            })) result.accept("career.uncertain");
    }

    public void close() { closed=true; io.shutdown(); }
}
