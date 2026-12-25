package org.cloudxmc.fishing.config;

import org.bukkit.configuration.file.YamlConfiguration;
import java.util.List;
import java.util.Map;

/** 只替换曾随插件发布过的默认文案，保留服主自定义值和已停用的旧键。 */
final class BaitMigration {
    private BaitMigration() {}

    private static final Map<String, List<String>> PREVIOUS = Map.of(
            "no-bait", List.of("<#f9e2af>请持竿右键地上的鱼饵罐头上饵。</#f9e2af>"),
            "tutorial.action-0", List.of("<#eafaff>右键地面放饵罐，拿鱼竿右键上饵", "<#eafaff>主手拿鱼竿，副手放鱼饵"),
            "tin.label", List.of("<#ffdf93><bait>罐头  <#92ffe0><left><#729eaf>/<capacity>",
                    "<#ffdf93><bait>  <#92ffe0><left><#729eaf>/<capacity>"),
            "tin.picked", List.of("<#99f6e4>已收回 <bait>罐头  <left>/<capacity>"),
            "tin.owner", List.of("<#f9e2af>只有放置者能收回这罐鱼饵。"),
            "tin.invalid", List.of("<#f9e2af>这罐鱼饵暂不可用，请联系服主。"),
            "tin.full", List.of("<#f9e2af>背包已满，请空出一格再收回饵罐。"));

    static boolean update(String name, YamlConfiguration yaml, YamlConfiguration defaults) {
        if (name.equals("config.yml")) {
            boolean changed = replaceComment(yaml, defaults, "system", List.of(
                    "CloudFishing：只用白名单特殊竿，普通原版竿保留原钓获，但同样每竿需要副手特殊鱼饵。",
                    "CloudFishing：只用白名单特殊竿，普通竿保留原钓获，支持罐头挂饵或副手供饵。"));
            changed |= replaceComment(yaml, defaults, "baits", List.of(
                    "每罐16份，主手右键地面放置。持竿右键取一份，抛竿成功消耗竿上饵。兼容副手按成功钓获扣一份。"));
            changed |= replaceComment(yaml, defaults, "rod-durability.loss-weights.0", List.of(
                    "不扣耐久，默认25%。竿上饵与耐久独立结算。"));
            return changed;
        }
        if (!name.equals("messages.yml")) return false;
        boolean changed = false;
        for (var entry : PREVIOUS.entrySet()) {
            String key = entry.getKey();
            if (!entry.getValue().contains(yaml.getString(key, ""))) continue;
            yaml.set(key, defaults.getString(key));
            changed = true;
        }
        return changed;
    }

    private static boolean replaceComment(YamlConfiguration yaml, YamlConfiguration defaults,
                                          String key, List<String> previous) {
        var lines = yaml.getComments(key);
        if (lines.size() != 1 || lines.getFirst() == null || !previous.contains(lines.getFirst())) return false;
        yaml.setComments(key, defaults.getComments(key));
        return true;
    }
}
