package org.cloudxmc.fishing.config;

import org.bukkit.configuration.file.YamlConfiguration;

import java.util.List;
import java.util.Map;

/** 仅迁移 0.1.37 的原始文本，逐个配置项比较，保留服主的按钮样式及自定义文案。 */
final class SaleMenuMigration {
    private SaleMenuMigration() {}

    private static final Map<String,List<String>> OLD_LORE = Map.of(
            "estimate.lore", List.of("",
                    "<gray>▪ <aqua>已选鱼获</aqua> <dark_gray>»</dark_gray> <white><amount></white> 条</gray>",
                    "<gray>▪ <aqua>预计收益</aqua> <dark_gray>»</dark_gray> <white><price></white> 金币</gray>",
                    "<gray>▪ <aqua>金币余额</aqua> <dark_gray>»</dark_gray> <white><balance></white></gray>",
                    "",
                    "<dark_gray>每次回收1条，切换鱼获重新估价</dark_gray>"),
            "estimating.lore", List.of("",
                    "<gray>正在评估这条鱼的价值</gray>",
                    "<dark_gray>估价完成后即可回收，每次1条</dark_gray>"),
            "sell.lore", List.of("",
                    "<gray>仅回收选中鱼获中的1条</gray>",
                    "<gray>预计获得 <gold><price></gold> 金币</gray>",
                    "",
                    "<green>➥ 点击确认</green>"),
            "confirm.lore", List.of("",
                    "<gray>回收 <white><amount></white> 条鱼</gray>",
                    "<gray>获得 <gold><price></gold> 金币</gray>",
                    "<dark_gray>报价30秒内有效，回收无法撤销</dark_gray>",
                    "",
                    "<green>➥ 再次点击回收</green>"),
            "empty.lore", List.of("",
                    "<gray>点击背包鱼获，等待3秒估价</gray>",
                    "<dark_gray>仅回收真实钓获</dark_gray>",
                    "",
                    "<aqua>➥ 点击鱼获估价</aqua>"));

    static boolean update(String name, YamlConfiguration yaml, YamlConfiguration defaults) {
        boolean changed = false;
        if (name.equals("messages.yml")) {
            changed = replace(yaml, defaults, "sale.limit", "<#f9e2af>每次回收1条。</#f9e2af>");
            changed |= replace(yaml, defaults, "hub.sell-tip", "<#cbd5e1>选择鱼获，估价后确认出售");
        } else if (name.equals("gui.yml")) {
            changed = replace(yaml, defaults, "empty.name", "<aqua><bold>放入鱼获</bold></aqua>");
            for (var entry : OLD_LORE.entrySet())
                changed |= replace(yaml, defaults, entry.getKey(), entry.getValue());
            var comments = yaml.getComments("title");
            if (comments.contains("页面固定54格，点击背包鱼后等待3秒估价；每次仅出售1条，顶部仅展示副本。")) {
                yaml.setComments("title", comments.stream().map(line ->
                        "页面固定54格，点击背包鱼后等待3秒估价；每次仅出售1条，顶部仅展示副本。".equals(line)
                                ? "页面固定54格，选择变化后整批重新估价，顶部仅展示副本。" : line).toList());
                changed = true;
            }
        }
        return changed;
    }

    private static boolean replace(YamlConfiguration yaml, YamlConfiguration defaults, String key, Object old) {
        if (!old.equals(yaml.get(key))) return false;
        yaml.set(key, defaults.get(key));
        if (key.equals("sale.limit")) yaml.setComments(key, defaults.getComments(key));
        return true;
    }
}
