package org.cloudxmc.fishing.manager;

import org.bukkit.entity.FishHook;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** 按原版抛竿事件关联玩家和钩，移除事件只用钩的 UUID，不跨区查询发射者。 */
final class VanillaHooks {
    private record Cast(UUID playerId, UUID hookId, FishHook hook, AtomicBoolean retracting) {}
    private final ConcurrentMap<UUID, Cast> byPlayer = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, Cast> byHook = new ConcurrentHashMap<>();

    void remember(UUID playerId, FishHook hook) {
        var cast = new Cast(playerId, hook.getUniqueId(), hook, new AtomicBoolean());
        var old = byPlayer.put(playerId, cast);
        if (old != null) byHook.remove(old.hookId(), old);
        byHook.put(cast.hookId(), cast);
    }

    void removed(UUID hookId) {
        var cast = byHook.remove(hookId);
        if (cast != null) byPlayer.remove(cast.playerId(), cast);
    }

    void forget(UUID playerId) {
        var cast = byPlayer.remove(playerId);
        if (cast != null) byHook.remove(cast.hookId(), cast);
    }

    boolean has(UUID playerId) { return byPlayer.containsKey(playerId); }

    boolean retract(UUID playerId, TaskScheduler scheduler) {
        var cast = byPlayer.get(playerId);
        if (cast == null) return false;
        if (!cast.retracting().compareAndSet(false, true)) return true;
        var hook = cast.hook();
        // 只移除捕获到的那一枚钩，不执行原版收竿结算。跨区期间保留索引以拦截立即右键。
        if (TaskScheduler.owns(hook)) {
            boolean valid = hook.isValid();
            removed(cast.hookId());
            if (valid) hook.remove();
            return valid;
        }
        scheduler.entity(hook, () -> {
            removed(cast.hookId());
            hook.remove();
        }, () -> removed(cast.hookId()), 1, 0);
        return true;
    }

    void clear() {
        byPlayer.clear();
        byHook.clear();
    }
}
