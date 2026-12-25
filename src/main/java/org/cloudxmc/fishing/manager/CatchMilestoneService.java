package org.cloudxmc.fishing.manager;

import org.bukkit.plugin.Plugin;
import net.kyori.adventure.text.Component;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.function.Consumer;
import org.cloudxmc.fishing.model.FishRecord;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** 只接收不可变数值快照；单工作线程先落盘再公告，不缓存离线Player。 */
public final class CatchMilestoneService implements AutoCloseable {
    public record Catch(UUID player,String playerName,String fishId,String fishName,String rarity,int stars,double kg,double cm,String rodName){}
    private record Record(double kg,double cm,String playerName){}
    private final Path root;private final Plugin plugin;private final Messages messages;private final TaskScheduler tasks;
    private final PlayerCatchStore players;private final org.cloudxmc.fishing.config.ConfigurationManager configuration;
    // 只由单IO工作线程持有，鱼种数量有硬上限；不是跨Region共享可变集合。
    private final Map<String,Record> records=new HashMap<>();private volatile boolean closed;
    private final ThreadPoolExecutor io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(512),r->{var t=new Thread(r,"CloudFishing-RecordsIO");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    public CatchMilestoneService(Plugin plugin,Messages messages,TaskScheduler tasks,org.cloudxmc.fishing.config.ConfigurationManager configuration)throws Exception{
        this.plugin=plugin;this.messages=messages;this.tasks=tasks;root=plugin.getDataFolder().toPath().resolve("history");Files.createDirectories(root.resolve("players"));
        this.configuration=configuration;players=new PlayerCatchStore(root.resolve("players"));
        var file=root.resolve("records.tsv");
        if(Files.exists(file))for(String line:Files.readAllLines(file,StandardCharsets.UTF_8)){
            if(line.isBlank()||line.startsWith("#"))continue;var a=line.split("\t",-1);if(a.length!=4||records.size()>=4096)throw new IllegalArgumentException("records.tsv");
            double kg=Double.parseDouble(a[1]),cm=Double.parseDouble(a[2]);if(!Double.isFinite(kg)||!Double.isFinite(cm)||kg<=0||cm<=0)throw new IllegalArgumentException("record size");
            records.put(a[0],new Record(kg,cm,new String(Base64.getDecoder().decode(a[3]),StandardCharsets.UTF_8)));
        }
    }
    // 图鉴读取与成功钓获先进先出，保留写入容量，不让反复开菜单挤满队列。
    public boolean loadAlbum(UUID id, Consumer<Optional<Map<String, FishRecord>>> callback) {
        if (closed || io.getQueue().remainingCapacity() < 256) return false;
        try {
            io.execute(() -> {
                if (closed) return;
                Optional<Map<String, FishRecord>> snapshot;
                try {
                    snapshot = Optional.of(players.album(id));
                } catch (Exception error) {
                    plugin.getLogger().warning("无法读取个人鱼类图鉴 " + id + " " + error.getMessage());
                    snapshot = Optional.empty();
                }
                if (!closed) callback.accept(snapshot);
            });
            return true;
        } catch (RejectedExecutionException ignored) {
            return false;
        }
    }

    public void caught(Catch snapshot){caught(snapshot,null);}
    // 只把不可变的名字组件带到记录线程，避免跨区读取物品或玩家。
    void caught(Catch snapshot,Component hiddenName){if(closed)return;var date=LocalDate.now();try{io.execute(()->persist(snapshot,date,hiddenName));}catch(RejectedExecutionException e){plugin.getLogger().warning("钓获里程碑队列已满，本次公告未处理："+snapshot.player());}}
    private void persist(Catch fish, LocalDate date,Component hiddenName){
        try{
            var advance = players.record(fish.player(), fish.fishId(), date, fish.kg(), fish.cm(),
                    configuration.current().catchMilestones(),fish.playerName(),fish.rarity());
            boolean first = advance.first();
            var previous=records.get(fish.fishId());boolean record=previous!=null&&fish.kg()>previous.kg();
            if(previous==null&&records.size()<4096||record){
                records.put(fish.fishId(),new Record(fish.kg(),fish.cm(),fish.playerName()));saveRecords();
            }
            if(closed||!tasks.active())return;
            Map<String,Object> values=new HashMap<>();values.put("player",fish.playerName());values.put("fish",hiddenName==null?fish.fishName():hiddenName);values.put("stars","⭑".repeat(fish.stars()));
            values.put("weight",FishDataService.number(fish.kg()));values.put("length",FishDataService.number(fish.cm()));
            values.put("weight_display",org.cloudxmc.fishing.text.FishMeasurements.weight(fish.kg()));values.put("length_display",org.cloudxmc.fishing.text.FishMeasurements.length(fish.cm()));
            values.put("rod",fish.rodName());
            if(advance.milestone()>0){values.put("count",advance.milestone());announce("milestones.catch-count",values);}
            // 次数公告独立；主公告优先级为首次 > 全服纪录 > 神话/传说/隐藏，避免叠加刷屏。
            if(first)announce("milestones.first-catch",values);
            else if(record){values.put("previous",FishDataService.number(previous.kg()));values.put("previous_weight_display",org.cloudxmc.fishing.text.FishMeasurements.weight(previous.kg()));values.put("previous-player",previous.playerName());announce("milestones.record",values);}
            else if(fish.rarity().equals("mythic")||fish.rarity().equals("legendary")||fish.rarity().equals("hidden"))announce("catch-broadcast",values);
        }catch(Exception error){plugin.getLogger().severe("钓获纪录保存失败，未发送里程碑公告："+error.getMessage());}
    }
    private void announce(String key,Map<String,?> values){
        var text=messages.component(key,values);
        String details=key.equals("milestones.record")?"milestones.record-details":"milestones.catch-details";
        if(!key.equals("milestones.catch-count"))text=text.hoverEvent(messages.component(details,values));
        tasks.broadcast(messages.component("public-prefix",Map.of()).append(text));
    }
    private void saveRecords()throws Exception{
        var text=new StringBuilder("# 鱼种ID\t最大重量kg\t长度cm\t纪录玩家名Base64；仅由插件写入。\n");
        records.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e->{var r=e.getValue();text.append(e.getKey()).append('\t').append(r.kg()).append('\t').append(r.cm()).append('\t').append(Base64.getEncoder().encodeToString(r.playerName().getBytes(StandardCharsets.UTF_8))).append('\n');});
        Path temporary=root.resolve("records.tmp"),target=root.resolve("records.tsv");Files.writeString(temporary,text,StandardCharsets.UTF_8);
        try{Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING);}
    }
    public void close(){closed=true;io.shutdown();}
}
