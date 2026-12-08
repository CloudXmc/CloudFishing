package org.cloudxmc.fishing.text;

import org.bukkit.entity.Player;
import org.bukkit.SoundCategory;
import org.cloudxmc.fishing.config.FishingSettings;

/** 每玩家本地播放，不广播高频收线声；CE sounds.json负责素材。 */
public final class FishingAudio {
    public record Origin(java.util.UUID world,double x,double y,double z){}
    public void play(Player p,FishingSettings cfg,String action){if(!cfg.audio())return;
        playAt(p,cfg,action,null);
    }
    public void playAt(Player p,FishingSettings cfg,String action,Origin origin){if(!cfg.audio())return;
        var cue=cfg.sounds().get(action);if(cue==null)return;
        if(cue.volume()<=0)return;
        float pitch=(float)Math.clamp(cue.pitch()+java.util.concurrent.ThreadLocalRandom.current().nextDouble(-.035,.035),.5,2);
        var loc=p.getLocation();if(origin!=null&&loc.getWorld().getUID().equals(origin.world()))loc=new org.bukkit.Location(loc.getWorld(),origin.x(),origin.y(),origin.z());
        p.playSound(loc,cue.key(),SoundCategory.PLAYERS,cue.volume(),pitch);
    }
}
