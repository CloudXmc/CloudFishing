package org.cloudxmc.fishing.manager;

import org.bukkit.entity.Player;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.config.SaleRetention;
import org.cloudxmc.fishing.model.SaleLine;
import org.cloudxmc.fishing.manager.SaleLedger.Batch;
import org.cloudxmc.fishing.manager.SaleLedger.Outcome;
import org.cloudxmc.fishing.manager.SaleTransactionService.Result;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** 单一异步队列串行操作 SQLite。玩家引用仅用于实体调度，领取结果和经济提交都在实体线程。 */
public final class SaleSettlement implements AutoCloseable {
    private final ArrayBlockingQueue<Runnable> jobs = new ArrayBlockingQueue<>(512);
    private final Set<UUID> pending = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean running = new AtomicBoolean();
    private final SaleLedger ledger;
    private final SaleTransactionService transactions;
    private final TaskScheduler tasks;
    private final Logger logger;
    private volatile boolean closed;
    private volatile TaskScheduler.Handle maintenance;
    private final AtomicBoolean cleaning = new AtomicBoolean();

    private volatile SaleRetention currentPolicy;

    public void refresh(SaleRetention policy) {
        currentPolicy = policy;
        if (maintenance != null) maintenance.cancel();
        maintenance = null;
        if (closed || !policy.enabled()) return;
        long ticks = 1200L * policy.intervalMinutes();
        maintenance = tasks.globalTimer(() -> {
            if (closed || currentPolicy != policy || jobs.remainingCapacity() < 384 || !cleaning.compareAndSet(false,true)) return;
            if (!enqueue(() -> {
                try {
                    // 旧计时器可能已投递到异步队列。开始清理前再核对配置快照。
                    if (closed || currentPolicy != policy) return;
                    long cutoff = System.currentTimeMillis() - 86_400_000L * policy.keepDays();
                    int count = ledger.compact(cutoff,policy.batchSize());
                    if (count > 0) logger.info("已清理回收明细 " + count + " 条，保留已兑付编号。");
                } catch (SQLException | RuntimeException | LinkageError error) {
                    logger.warning("回收明细清理失败 " + error.getMessage());
                } finally { cleaning.set(false); }
            })) cleaning.set(false);
        }, Math.min(200,ticks), ticks);
    }

    public SaleSettlement(SaleLedger ledger, SaleTransactionService transactions, TaskScheduler tasks, Logger logger) {
        this.transactions = transactions;
        this.ledger = ledger;
        this.tasks = tasks;
        this.logger = logger;
    }

    private boolean enqueue(Runnable job) {
        if (closed || !tasks.active() || !jobs.offer(job)) return false;
        if (closed || !tasks.active()) {
            jobs.remove(job);
            return false;
        }
        start();
        return true;
    }

    private void start() {
        if (!closed && running.compareAndSet(false,true)) tasks.async(() -> {
            try {
                Runnable job;
                while (!closed && (job = jobs.poll()) != null) job.run();
            } finally {
                running.set(false);
                if (!closed && !jobs.isEmpty()) start();
            }
        });
    }

    public void check(Player target, List<UUID> serials, Consumer<Set<UUID>> answer) {
        if (closed || serials.size() > 36) { answer.accept(null); return; }
        var snapshot = List.copyOf(serials);
        if (jobs.remainingCapacity() < 256 || !enqueue(() -> {
            try {
                var taken = ledger.taken(snapshot);
                if (!closed) tasks.later(target, () -> { if (!closed) answer.accept(taken); });
            } catch (SQLException | RuntimeException | LinkageError error) {
                logger.warning("回收账本读取失败，请检查 SQLite 和存储目录 " + error.getMessage());
                if (!closed) tasks.later(target, () -> { if (!closed) answer.accept(null); });
            }
        })) answer.accept(null);
    }

    public void reserve(Player target, Batch batch, FishingSettings settings,
                        Supplier<Map<Integer,SaleLine>> selection, Consumer<Result> done) {
        if (jobs.remainingCapacity() < 256 || pending.size() >= 256 || !pending.add(batch.player())) {
            done.accept(Result.UNAVAILABLE);
            return;
        }
        if (!enqueue(() -> {
            boolean reserved;
            try { reserved = ledger.reserve(batch); }
            catch (SQLException | RuntimeException | LinkageError error) {
                logger.warning("回收账本预约失败，已停止本次回收 " + batch.transaction() + " " + error.getMessage());
                pending.remove(batch.player());
                if (!closed) tasks.later(target, () -> { if (!closed) done.accept(Result.UNAVAILABLE); });
                return;
            }
            if (!reserved) {
                pending.remove(batch.player());
                if (!closed) tasks.later(target, () -> { if (!closed) done.accept(Result.DUPLICATE); });
                return;
            }
            if (closed) return;
            // 退休回调也可能由任务异常触发。只允许在从未进入结算时回退预约。
            var started = new AtomicBoolean();
            tasks.entity(target, () -> {
                if (closed || !started.compareAndSet(false,true)) return;
                Result result;
                try {
                    var selected = selection.get();
                    result = selected == null ? Result.STALE : transactions.commit(target,batch,settings,selected);
                }
                catch (RuntimeException | LinkageError error) {
                    logger.severe("回收中断，禁止再次兑付，请核账 " + batch.transaction() + " " + error);
                    result = Result.UNCERTAIN;
                }
                finish(batch, switch (result) {
                    case PAID -> Outcome.PAID;
                    case REJECTED, STALE -> Outcome.RELEASE;
                    default -> Outcome.UNKNOWN;
                });
                if (!closed) done.accept(result);
            }, () -> {
                if (started.compareAndSet(false,true)) finish(batch,Outcome.RELEASE);
            }, 1, 0);
        })) {
            pending.remove(batch.player());
            done.accept(Result.UNAVAILABLE);
        }
    }

    private void finish(Batch batch, Outcome result) {
        if (!enqueue(() -> {
            try { ledger.finish(batch,result); }
            catch (SQLException | RuntimeException | LinkageError error) {
                logger.severe("回收账本保留待核账记录 " + batch.transaction() + " " + result + " " + error.getMessage());
            } finally { pending.remove(batch.player()); }
        })) {
            pending.remove(batch.player());
            logger.severe("回收结果无法写回，编号保持锁定 " + batch.transaction() + " " + result);
        }
    }

    @Override public void close() {
        closed = true;
        currentPolicy = null;
        if (maintenance != null) maintenance.cancel();
        maintenance = null;
        jobs.clear();
        pending.clear();
    }
}
