package org.cloudxmc.fishing.manager;

import org.cloudxmc.fishing.model.CatchProgress;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 仅由里程碑单IO线程调用；无在线/离线玩家对象缓存。 */
final class PlayerCatchStore {
    private final Path directory;
    PlayerCatchStore(Path directory){this.directory=directory;}
    CatchProgress read(UUID player)throws Exception{
        Path file=directory.resolve(player+".dat");if(!Files.exists(file))return new CatchProgress(0,0);
        var saved=new Properties();try(var reader=Files.newBufferedReader(file,StandardCharsets.UTF_8)){saved.load(reader);}
        // 迁移早期仅有first-catch=true的文件，避免升级后再次播报首次。
        long count=Long.parseLong(saved.getProperty("catches",Boolean.parseBoolean(saved.getProperty("first-catch","false"))?"1":"0"));
        return new CatchProgress(count,Integer.parseInt(saved.getProperty("announced","0")));
    }
    void save(UUID player,CatchProgress progress)throws Exception{
        Path file=directory.resolve(player+".dat"),temporary=directory.resolve(player+".tmp");
        Files.writeString(temporary,"# 累计成功钓获次数、已公告最高档位；由插件维护。\ncatches="+progress.count()+"\nannounced="+progress.announced()+"\n",StandardCharsets.UTF_8);
        try{Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}
    }
}
