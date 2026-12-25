package org.cloudxmc.fishing.text;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Map;

/** 统一钓鱼标题字体。主标题放大四倍，副标题放大两倍，共用同一套描边字形。 */
public final class FishingPrompts {
    private static final Key SUBTITLE = Key.key("cloudx_fishing:prompt_small");
    private static final Key TITLE = Key.key("cloudx_fishing:prompt_title");
    private static final Title.Times PROMPT_TIME = Title.Times.times(
        Duration.ofMillis(60), Duration.ofMillis(1250), Duration.ofMillis(150));
    // 动态提示不做逐帧淡入。短暂保留以覆盖低频配置，切回搏鱼时主动清理。
    private static final Title.Times CUE_TIME = Title.Times.times(
        Duration.ZERO, Duration.ofMillis(850), Duration.ZERO);
    private static final Title.Times REWARD_TIME = Title.Times.times(
        Duration.ofMillis(80), Duration.ofMillis(2200), Duration.ofMillis(250));

    private FishingPrompts() {}

    // 位图已自带深色描边，关闭客户端的偏移阴影，避免重影。
    static Component format(Component message, boolean mainTitle) {
        return message.font(mainTitle ? TITLE : SUBTITLE).shadowColor(ShadowColor.shadowColor(0));
    }

    static void cue(Player player, Component content) {
        player.showTitle(Title.title(Component.empty(), content.shadowColor(ShadowColor.shadowColor(0)), CUE_TIME));
    }

    public static void show(Player player, Messages messages, String key, Map<String, ?> values) {
        Component subtitle = format(messages.component(key, values), false);
        player.showTitle(Title.title(Component.empty(), subtitle, PROMPT_TIME));
    }

    public static void reward(Player player, Messages messages, Map<String, ?> values) {
        Component name = format(messages.component("prompts.caught", values), true);
        Component details = format(messages.component("prompts.reward-details", values), false);
        player.showTitle(Title.title(name, details, REWARD_TIME));
    }
}
