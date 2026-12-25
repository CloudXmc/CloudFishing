package org.cloudxmc.fishing.gui;

import org.bukkit.NamespacedKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.HashMap;

/** 启动时索引图鉴模型。未安装或缺少文件的图标保留原版材质，打开箱子时不访问磁盘。 */
final class AtlasIcons {
    private final Map<String, NamespacedKey> models;

    AtlasIcons(Path root) {
        var loaded = new HashMap<String, NamespacedKey>();
        var directory = root.resolve("items/atlas");
        if (Files.isDirectory(directory)) {
            try (var files = Files.list(directory)) {
                for (var file : files.limit(128).toList()) {
                    String name = file.getFileName().toString();
                    if (!name.matches("[a-z0-9_]+[.]json") || !Files.isRegularFile(file)) continue;
                    String id = name.substring(0, name.length() - 5);
                    if (Files.isRegularFile(root.resolve("models/item/atlas/" + name))
                            && Files.isRegularFile(root.resolve("textures/item/atlas/" + id + ".png"))) {
                        loaded.put(id, new NamespacedKey("cloudx_fishing", "atlas/" + id));
                    }
                }
            } catch (IOException | java.io.UncheckedIOException ignored) {
                loaded.clear();
            }
        }
        models = Map.copyOf(loaded);
    }

    NamespacedKey model(String key) {
        return models.get(key.replace('.', '_'));
    }
}
