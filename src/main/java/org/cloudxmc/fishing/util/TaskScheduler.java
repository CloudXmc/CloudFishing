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
    private static Boolean folia;
    private final Plugin plugin;
    private final AtomicBoolean active=new AtomicBoolean(true);
    private final Set<Ticket> tickets=ConcurrentHashMap.newKeySet();
    public TaskScheduler(Plugin plugin){this.plugin=plugin;initialize();}
    private static synchronized void initialize(){if(folia!=null)return;try{Class.forName("io.papermc.paper.threadedregions.RegionizedServer");folia=true;}catch(ClassNotFoundException e){folia=false;}}
    public static boolean owns(Entity entity){return Boolean.TRUE.equals(folia)?Bukkit.isOwnedByCurrentRegion(entity):Bukkit.isPrimaryThread();}
    public static boolean owns(org.bukkit.Location loc){return Boolean.TRUE.equals(folia)?Bukkit.isOwnedByCurrentRegion(loc):Bukkit.isPrimaryThread();}
    public boolean active(){return active.get()&&plugin.isEnabled();}
    public interface Handle{void cancel();}
    public Handle entity(Entity entity,Runnable action,Runnable retired,long delay,long period){
        var ticket=new Ticket();if(!active())return ticket;tickets.add(ticket);
        Runnable gone=()->{ticket.cancel();if(active())retired.run();};
        Runnable run=()->{
            if(!active()||ticket.cancelled.get())return;
            if(!entity.isValid()){gone.run();return;}
            if(period==0)ticket.finish();
            try{action.run();}catch(Throwable error){ticket.cancel();plugin.getLogger().severe("任务异常: "+error);retired.run();}
        };
        if(Boolean.TRUE.equals(folia)){
            var handle=period>0?entity.getScheduler().runAtFixedRate(plugin,t->run.run(),gone,Math.max(1,delay),Math.max(1,period))
                    :entity.getScheduler().runDelayed(plugin,t->run.run(),gone,Math.max(1,delay));
            if(handle==null)gone.run();else ticket.install(handle::cancel);
        }else{
            var handle=period>0?Bukkit.getScheduler().runTaskTimer(plugin,run,Math.max(1,delay),Math.max(1,period))
                    :Bukkit.getScheduler().runTaskLater(plugin,run,Math.max(1,delay));ticket.install(handle::cancel);
        }
        return ticket;
    }
    public void player(Player player,Runnable task){if(active()&&owns(player))task.run();else entity(player,task,()->{},1,0);}
    public void later(Entity entity,Runnable task){entity(entity,task,()->{},1,0);}
    public void global(Runnable action){
        if(!active())return;var ticket=new Ticket();tickets.add(ticket);
        Runnable run=()->{ticket.finish();if(active())action.run();};
        if(Boolean.TRUE.equals(folia)){var h=Bukkit.getGlobalRegionScheduler().run(plugin,t->run.run());ticket.install(h::cancel);}
        else {var h=Bukkit.getScheduler().runTask(plugin,run);ticket.install(h::cancel);}
    }
    public void broadcast(net.kyori.adventure.text.Component text){global(()->Bukkit.getOnlinePlayers().forEach(p->later(p,()->p.sendMessage(text))));}
    private final class Ticket implements Handle{
        final AtomicBoolean cancelled=new AtomicBoolean();private Runnable cancel;
        synchronized void install(Runnable fn){if(cancelled.get())fn.run();else cancel=fn;}
        synchronized void finish(){cancelled.set(true);tickets.remove(this);}
        public synchronized void cancel(){if(!cancelled.getAndSet(true)&&cancel!=null)cancel.run();tickets.remove(this);}
    }
    public void close(){active.set(false);tickets.forEach(Ticket::cancel);tickets.clear();}
}
