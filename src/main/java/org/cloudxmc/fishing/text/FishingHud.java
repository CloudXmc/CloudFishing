package org.cloudxmc.fishing.text;

import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.GameState;
import org.bukkit.entity.Player;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import java.util.Map;

/** 26.3字形HUD：零总advance锚定屏幕中心右侧，位置由资源字体ascent控制。 */
public final class FishingHud {
    private final Messages messages;
    public FishingHud(Messages messages){this.messages=messages;}
    private Component glyph(int code){return Component.text(String.valueOf((char)code)).font(Key.key("cloudx_fishing:hud")).color(NamedTextColor.WHITE).shadowColor(net.kyori.adventure.text.format.ShadowColor.shadowColor(0));}
    private Component anchored(int code,int reset,boolean small){return glyph(small?0xF004:0xF000).append(glyph(code)).append(glyph(reset)).append(glyph(small?0xF005:0xF003));}
    private Component bar(int value,FishingSettings cfg){int n=Math.max(0,Math.min(cfg.segments(),Math.round(value*cfg.segments()/100f)));
        return Component.text(cfg.filled().repeat(n),NamedTextColor.AQUA).append(Component.text(cfg.empty().repeat(cfg.segments()-n),NamedTextColor.DARK_GRAY));}
    public void waiting(Player p,FishingSettings cfg,String bait,double chance,int uses,int age){
        if(cfg.fontHud()){p.sendActionBar(anchored(age<16?0xE120+Math.min(3,age/4):0xE100+(age/6)%4,0xF002,false));return;}
        p.sendActionBar(messages.component("waiting",Map.of("bait",bait,"chance",org.cloudxmc.fishing.manager.FishDataService.number(chance),"uses",uses)));
    }
    public void game(Player p,FishingSettings cfg,GameState game,int uses){
        if(cfg.fontHud()){
            var text=anchored(0xE000+Math.min(20,game.progress()/5),0xF001,false);
            int signal=game.landing()?3+(game.age()/8)%2:game.type().equals("lure")?(game.pull()?0:1):game.type().equals("pole")||game.type().equals("surf")?(game.surge()?1:0):2;
            text=text.append(anchored(0xE140+signal,0xF006,true));
            if(game.encounter().active())text=text.append(anchored(0xE500+game.encounter().kind()*21+game.encounter().remaining(),0xF001,false));
            else if(game.type().equals("pole")||game.type().equals("surf"))text=text.append(anchored(0xE040+Math.min(20,game.tension()/5),0xF001,false));
            else if(game.type().equals("iso")||game.type().equals("fly")){
                int target=Math.clamp((int)Math.round(game.target()*20),0,20),half=Math.clamp((int)Math.round(game.halfWidth()*20),1,7);
                text=text.append(anchored(0xE200+(half-1)*21+target,0xF001,false));
                text=text.append(anchored(0xE080+(int)Math.round(game.cursor()*20),0xF001,false));
            }
            p.sendActionBar(text);return;
        }
        Component text=messages.component("modes."+game.type(),Map.of()).append(Component.space()).append(bar(game.progress(),cfg)).append(Component.text(" "+game.progress()+"% ",NamedTextColor.WHITE));
        if(game.landing())text=text.append(messages.component("signals.landing",Map.of()));
        else if(game.encounter().active())text=text.append(messages.component("encounters."+game.encounter().kind(),Map.of()));
        else if(game.type().equals("pole")||game.type().equals("surf"))text=text.append(bar(game.tension(),cfg)).append(messages.component(game.surge()?"signals.surf-release":"signals.pole",Map.of()));
        else if(game.type().equals("lure"))text=text.append(messages.component(game.pull()?"signals.lure-pull":"signals.lure-pause",Map.of()));
        else text=text.append(messages.component("signals.random-target",Map.of("cursor",Math.round(game.cursor()*100),"target",Math.round(game.target()*100),"width",Math.round(game.halfWidth()*100))));
        p.sendActionBar(text);
    }
}
