package org.cloudxmc.fishing.text;

import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.config.FishingSettings;

import java.util.List;
import java.util.Map;

/** 遍历实际标题配置，验证文字内容、字号分流和投影。 */
public final class PromptChecks {
    private PromptChecks() {}

    public static void run(FishingSettings cfg) {
        var config = new ConfigurationManager(null);
        config.publish(cfg);
        var messages = new Messages(config);
        var values = Map.of("fish", "鲫鱼", "stars", "⭑⭑⭑", "weight_display", "1.25kg", "length_display", "32cm");
        for (String key : List.of("pole", "surf", "lure", "fly", "iso", "landing", "cancelled",
                "escaped", "timeout", "line-broken", "changed", "caught", "reward-details")) {
            boolean title = key.equals("caught");
            var input = messages.component("prompts." + key, values);
            var output = FishingPrompts.format(input, title);
            String font = "cloudx_fishing:" + (title ? "prompt_title" : "prompt_small");
            var serializer = PlainTextComponentSerializer.plainText();
            var actual = serializer.serialize(output);
            if (actual.isBlank() || actual.startsWith("prompts.") || !actual.equals(serializer.serialize(input))
                    || !font.equals(output.font().asString()) || !ShadowColor.shadowColor(0).equals(output.shadowColor())) {
                throw new AssertionError(key);
            }
        }
        System.out.println("CLOUDFISHING_PROMPTS PASS 13");
    }
}
