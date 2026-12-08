package org.cloudxmc.fishing.text;

import org.bukkit.entity.Player;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.GameState;
import java.util.concurrent.ThreadLocalRandom;

/** 阶段音效只借用现有玩家循环；每局状态独占，声音不影响数值判定。 */
public final class FishingFeedback {
    public static final class State {
        private FishingAudio.Origin origin;
        private boolean water,surge,sneaking,landing;private int nextAmbient=100,lastInput=-1000,lastReel=-1000,lastWarning=-1000,lastRelease=-1000,milestone,lastFast=-1000,encounterRevision;
    }
    private final FishingAudio audio;
    public FishingFeedback(FishingAudio audio){this.audio=audio;}
    public void origin(State state,FishingAudio.Origin origin){state.origin=origin;}
    public void waiting(Player p,FishingSettings cfg,State state,int age,boolean water){
        if(water&&!state.water){state.water=true;audio.playAt(p,cfg,"water_entry",state.origin);}
        if(water&&age>=state.nextAmbient){state.nextAmbient=age+ThreadLocalRandom.current().nextInt(80,141);audio.playAt(p,cfg,"wait",state.origin);}
    }
    public void game(Player p,FishingSettings cfg,State state,GameState game,boolean sneaking){
        int age=game.age();
        if(game.landing()){if(!state.landing){state.landing=true;audio.play(p,cfg,"landing");}return;}
        if(game.encounter().revision()!=state.encounterRevision){state.encounterRevision=game.encounter().revision();
            if(game.encounter().active())audio.playAt(p,cfg,game.encounter().kind()==0?"water_entry":game.encounter().kind()==1?"release":"run",state.origin);
            else audio.play(p,cfg,game.encounter().success()?"timing_hit":"timing_miss");
        }
        if(game.surge()&&!state.surge)audio.playAt(p,cfg,"run",state.origin);state.surge=game.surge();
        if(game.surge()&&age-state.lastFast>=10){state.lastFast=age;audio.play(p,cfg,"wheel_fast");}
        if(game.tension()>=70&&age-state.lastWarning>=30){state.lastWarning=age;audio.play(p,cfg,"strain");audio.play(p,cfg,"line_creak");}
        if(state.sneaking&&!sneaking&&game.tension()>15&&age-state.lastRelease>=20){state.lastRelease=age;audio.play(p,cfg,"release");}state.sneaking=sneaking;
        if(sneaking&&(game.type().equals("pole")||game.type().equals("surf"))&&age-state.lastReel>=12){state.lastReel=age;audio.play(p,cfg,"reel");}
        int milestone=game.progress()/25;if(milestone>state.milestone){state.milestone=milestone;audio.play(p,cfg,"progress");}
    }
    public void input(Player p,FishingSettings cfg,State state,GameState game,int beforeProgress,int beforeMistakes){
        if(game.age()-state.lastInput<4)return;state.lastInput=game.age();
        if(game.type().equals("lure"))audio.play(p,cfg,game.mistakes()>beforeMistakes?"timing_miss":"twitch");
        else if(game.type().equals("iso")||game.type().equals("fly"))audio.play(p,cfg,game.progress()>beforeProgress?"timing_hit":"timing_miss");
    }
}
