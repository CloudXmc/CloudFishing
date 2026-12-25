package org.cloudxmc.fishing.text;

import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.GameState;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import java.util.Map;

/** 26.3字形HUD：横向鱼线居中，途中事件优先显示。 */
public final class FishingHud {
    private final Messages messages;
    public FishingHud(Messages messages){this.messages=messages;}
    // 仅保留一份不可变提示。重载后按配置快照替换，不缓存玩家或会话。
    private volatile CueHud currentCues;
    private CueHud cues(FishingSettings cfg) {
        CueHud current = currentCues;
        if (current == null || !current.matches(cfg.text())) {
            current = new CueHud(messages, cfg.text());
            currentCues = current;
        }
        return current;
    }
    private Component bar(int value,FishingSettings cfg){int n=Math.max(0,Math.min(cfg.segments(),Math.round(value*cfg.segments()/100f)));
        return Component.text(cfg.filled().repeat(n),NamedTextColor.AQUA).append(Component.text(cfg.empty().repeat(cfg.segments()-n),NamedTextColor.DARK_GRAY));}
    public void waiting(Player p,FishingSettings cfg,String bait,double chance,int uses,int age){
        if (cfg.fontHud()) {
            FishingPrompts.cue(p, cues(cfg).waiting(age));
            return;
        }
        FishingPrompts.cue(p, messages.component("waiting",Map.of("bait",bait,"chance",org.cloudxmc.fishing.manager.FishDataService.number(chance),"uses",uses)));
    }
    public void game(Player p,FishingSettings cfg,GameState game,int uses){
        if(cfg.fontHud()){
            if (game.encounter().active() && !game.landing()) {
                var event = game.encounter();
                FishingPrompts.cue(p, cues(cfg).event(event.kind(), event.remaining()));
            } else {
                p.sendActionBar(LineHud.render(game));
            }
            return;
        }
        Component text=messages.component("modes."+game.type(),Map.of()).append(Component.space()).append(bar(game.progress(),cfg)).append(Component.text(" "+game.progress()+"% ",NamedTextColor.WHITE));
        if(game.landing())text=text.append(messages.component("signals.landing",Map.of()));
        else if(game.encounter().active())text=text.append(messages.component("encounters."+game.encounter().kind(),Map.of()));
        else {
            text = text.append(Component.space()).append(messages.component("signals.random-target",
                Map.of("cursor", Math.round(game.cursor()*100), "target", Math.round(game.target()*100),
                    "width", Math.round(game.halfWidth()*100))));
            String hint = game.line().tracking() ? (game.cursor() > game.target() ? "signals.surf-pull" : "signals.surf-release")
                : game.targetUsed() ? "signals.lure-pause" : game.inTarget() ? "signals.lure-pull" : "signals.timing";
            text = text.append(Component.space()).append(messages.component(hint, Map.of()));
        }
        FishingPrompts.cue(p, text);
    }
}
