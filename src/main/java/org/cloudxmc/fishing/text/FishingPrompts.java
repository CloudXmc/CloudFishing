package org.cloudxmc.fishing.text;

import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import java.time.Duration;
import java.util.Map;

/** 原版副标题位于准星下方，自动过期；不依赖玩家GUI缩放推算字形坐标。 */
public final class FishingPrompts {
    private FishingPrompts(){}
    public static void show(Player player,Messages messages,String key,Map<String,?> values){
        player.showTitle(Title.title(Component.empty(),messages.component(key,values),Title.Times.times(Duration.ofMillis(60),Duration.ofMillis(1250),Duration.ofMillis(150))));
    }
    public static void reward(Player player,Messages messages,Map<String,?> values){
        var font=net.kyori.adventure.key.Key.key("cloudx_fishing:prompt_small");
        player.showTitle(Title.title(messages.component("prompts.caught",values).font(font),messages.component("prompts.reward-details",values).font(font),
            Title.Times.times(Duration.ofMillis(80),Duration.ofMillis(2200),Duration.ofMillis(250))));
    }
}
