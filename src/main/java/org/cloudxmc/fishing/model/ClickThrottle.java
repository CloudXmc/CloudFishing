package org.cloudxmc.fishing.model;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 有界的纯数值输入限频器；不持有玩家、不创建任务，拒绝包不延长冷却。 */
public final class ClickThrottle {
    private static final int CAPACITY=4096;
    private static final long IDLE_NANOS=30_000_000_000L;
    private final ConcurrentHashMap<UUID,Long> accepted=new ConcurrentHashMap<>();
    public synchronized boolean acquire(UUID player,long now,long intervalNanos){
        if(intervalNanos<1||intervalNanos>IDLE_NANOS)throw new IllegalArgumentException("interval");
        var previous=accepted.get(player);
        if(previous!=null&&now-previous<intervalNanos)return false;
        if(previous==null&&accepted.size()>=CAPACITY){accepted.entrySet().removeIf(e->now-e.getValue()>=IDLE_NANOS);if(accepted.size()>=CAPACITY)return false;}
        accepted.put(player,now);return true;
    }
    public synchronized void forget(UUID player){accepted.remove(player);}
    public synchronized void clear(){accepted.clear();}
}
