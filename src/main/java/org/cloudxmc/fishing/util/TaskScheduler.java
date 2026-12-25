package org.cloudxmc.fishing.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** 启动缓存平台；官方调度API、最少1tick、所有句柄显式取消。 */
public final class TaskScheduler implements AutoCloseable {
    private static volatile Boolean folia;
    private final Plugin plugin;
    private final AtomicBoolean active=new AtomicBoolean(true);
    private final Set<Ticket> tickets=ConcurrentHashMap.newKeySet();
    public TaskScheduler(Plugin plugin){this.plugin=plugin;initialize();}
    private static synchronized void initialize(){if(folia!=null)return;try{Class.forName("io.papermc.paper.threadedregions.RegionizedServer");folia=true;}catch(ClassNotFoundException e){folia=false;}}
    public static boolean owns(Entity entity){return Boolean.TRUE.equals(folia)?Bukkit.isOwnedByCurrentRegion(entity):Bukkit.isPrimaryThread();}
    public static boolean owns(org.bukkit.Location loc){return Boolean.TRUE.equals(folia)?Bukkit.isOwnedByCurrentRegion(loc):Bukkit.isPrimaryThread();}
    public boolean active(){return active.get()&&plugin.isEnabled();}
    public interface Handle{void cancel();}

    /** 关闭与异步回调同时发生时，已登记的句柄仍须清理。 */
    private boolean register(Ticket ticket) {
        if (!active()) return false;
        tickets.add(ticket);
        if (active()) return true;
        ticket.cancel();
        return false;
    }

    private void schedule(Ticket ticket, Runnable submit) {
        if (!register(ticket)) return;
        try {
            submit.run();
        } catch (RuntimeException failure) {
            ticket.cancel();
            if (active()) throw failure;
        }
    }
    public Handle entity(Entity entity,Runnable action,Runnable retired,long delay,long period){
        var ticket=new Ticket();
        Runnable gone=()->{ticket.cancel();if(active())retired.run();};
        Runnable run=()->{
            if(!active()||ticket.cancelled.get())return;
            if(!entity.isValid()){gone.run();return;}
            if(period==0)ticket.finish();
            try{action.run();}catch(Throwable error){ticket.cancel();plugin.getLogger().severe("任务异常: "+error);retired.run();}
        };
        schedule(ticket, () -> {
            if(Boolean.TRUE.equals(folia)){
                var handle=period>0?entity.getScheduler().runAtFixedRate(plugin,t->run.run(),gone,Math.max(1,delay),Math.max(1,period))
                        :entity.getScheduler().runDelayed(plugin,t->run.run(),gone,Math.max(1,delay));
                if(handle==null)gone.run();else ticket.install(handle::cancel);
            }else{
                var handle=period>0?Bukkit.getScheduler().runTaskTimer(plugin,run,Math.max(1,delay),Math.max(1,period))
                        :Bukkit.getScheduler().runTaskLater(plugin,run,Math.max(1,delay));ticket.install(handle::cancel);
            }
        });
        return ticket;
    }
    public void player(Player player,Runnable task){if(active()&&owns(player))task.run();else entity(player,task,()->{},1,0);}
    public void later(Entity entity,Runnable task){entity(entity,task,()->{},1,0);}
    /** 只运行不访问世界、实体或背包的有界工作队列。 */
    public void async(Runnable action) {
        var ticket = new Ticket();
        Runnable run = () -> {
            try {
                if (active() && !ticket.cancelled.get()) action.run();
            } finally { ticket.finish(); }
        };
        schedule(ticket, () -> {
            if (Boolean.TRUE.equals(folia)) {
                var handle = Bukkit.getAsyncScheduler().runNow(plugin, task -> run.run());
                ticket.install(handle::cancel);
            } else {
                var handle = Bukkit.getScheduler().runTaskAsynchronously(plugin,run);
                ticket.install(handle::cancel);
            }
        });
    }
    public Handle globalTimer(Runnable action, long delay, long period) {
        var ticket = new Ticket();
        Runnable run = () -> {
            if (!active() || ticket.cancelled.get()) return;
            try { action.run(); }
            catch (RuntimeException error) { ticket.cancel(); plugin.getLogger().warning("全局定时任务失败 " + error); }
        };
        schedule(ticket, () -> {
            if (Boolean.TRUE.equals(folia)) {
                var handle = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin,t -> run.run(),
                        Math.max(1,delay),Math.max(1,period));
                ticket.install(handle::cancel);
            } else {
                var handle = Bukkit.getScheduler().runTaskTimer(plugin,run,Math.max(1,delay),Math.max(1,period));
                ticket.install(handle::cancel);
            }
        });
        return ticket;
    }
    public void global(Runnable action){
        var ticket=new Ticket();
        Runnable run=()->{ticket.finish();if(active())action.run();};
        schedule(ticket, () -> {
            if(Boolean.TRUE.equals(folia)){var h=Bukkit.getGlobalRegionScheduler().run(plugin,t->run.run());ticket.install(h::cancel);}
            else {var h=Bukkit.getScheduler().runTask(plugin,run);ticket.install(h::cancel);}
        });
    }
    public void broadcast(net.kyori.adventure.text.Component text){global(()->Bukkit.getOnlinePlayers().forEach(p->later(p,()->p.sendMessage(text))));}
    private final class Ticket implements Handle{
        final AtomicBoolean cancelled=new AtomicBoolean();private Runnable cancel;
        synchronized void install(Runnable fn){if(cancelled.get())fn.run();else cancel=fn;}
        synchronized void finish(){cancelled.set(true);cancel=null;tickets.remove(this);}
        public void cancel() {
            Runnable cleanup;
            synchronized (this) {
                if (cancelled.getAndSet(true)) return;
                cleanup = cancel;
                cancel = null;
                tickets.remove(this);
            }
            if (cleanup != null) cleanup.run();
        }
    }
    public void close(){active.set(false);tickets.forEach(Ticket::cancel);tickets.clear();}
}
