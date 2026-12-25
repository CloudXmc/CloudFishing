package org.cloudxmc.fishing.text;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** 等待与途中事件共用准星下方的副标题。文字只在配置变更时解析，所有帧都不可变。 */
public final class CueHud {
    private static final Key FONT = Key.key("cloudx_fishing:cue");
    private final Map<String, String> text;
    private final List<Component> waiting;
    private final List<Component> actions;
    private final List<Component> timers;

    public CueHud(Messages messages, Map<String, String> text) {
        this.text = text;
        Component label = label(messages, "prompts.waiting");
        waiting = IntStream.range(0, 8).mapToObj(frame ->
            glyph(0xE000 + frame).append(label).append(glyph(0xE010 + frame))).toList();
        actions = IntStream.range(0, 5).mapToObj(kind ->
            glyph(0xE020 + kind).append(label(messages, "encounters." + kind))).toList();
        // 副标题放大两倍，98 像素横线的字宽为 50。前移 3 格让它在 56 格提示下居中。
        timers = IntStream.rangeClosed(0, 20).mapToObj(step ->
            glyph(0xF001).append(glyph(0xE040 + step)).append(glyph(0xF000))).toList();
    }

    private Component label(Messages messages, String key) {
        // 兼容旧配置中为双倍副标题准备的小字号标签。
        String value = text.getOrDefault(key, key)
            .replace("<font:cloudx_fishing:prompt_small>", "<font:cloudx_fishing:cue>");
        return messages.render(value, Map.of()).font(FONT);
    }

    private static Component glyph(int code) {
        return Component.text(String.valueOf((char) code), NamedTextColor.WHITE)
            .font(FONT).shadowColor(ShadowColor.shadowColor(0));
    }

    boolean matches(Map<String, String> snapshot) { return text == snapshot; }
    public Component waiting(int age) { return waiting.get((age / 4) % waiting.size()); }
    public Component event(int kind, int remaining) {
        return timers.get(remaining).append(actions.get(kind));
    }
}
