package org.cloudxmc.fishing.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.io.InputStreamReader;
import java.util.*;

/** 启动或有界IO工作线程读取；完整校验后原子发布，不裸用getConfig。 */
public final class ConfigurationManager {
    private final JavaPlugin plugin;private volatile FishingSettings settings;
    public ConfigurationManager(JavaPlugin plugin){this.plugin=plugin;}
    public java.nio.file.Path salesDatabase() {
        return plugin.getDataFolder().toPath().resolve("fish-sales.sqlite");
    }
    public java.nio.file.Path atlasResourceRoot() {
        return plugin.getDataFolder().toPath().resolveSibling("CraftEngine")
                .resolve("resources/cloudx_fishing_atlas/resourcepack/assets/cloudx_fishing");
    }
    public boolean tutorialInstalled() {
        var root = plugin.getDataFolder().toPath().resolveSibling("CraftEngine")
                .resolve("resources/cloudx_fishing_tutorial/resourcepack/assets/cloudx_fishing");
        var sprites = root.resolve("textures/gui/sprites/tutorial");
        for (int i = 0; i < 10; i++) {
            if (!Files.isRegularFile(sprites.resolve("lesson_" + i + ".png"))
                    || !Files.isRegularFile(sprites.resolve("lesson_" + i + ".png.mcmeta"))
                    || !Files.isRegularFile(sprites.resolve("labels_" + i + ".png"))) return false;
        }
        for (var name : List.of("previous","disabled","next","done","elapsed","pause","practice",
                "practice_tray","practice_board_0","practice_board_1","practice_board_2","practice_fish",
                "practice_controls","practice_mouse","practice_ready","practice_early","practice_late",
                "practice_hit","practice_finished","practice_right_only","practice_now","practice_guide","practice_exit","practice_left"))
            if (!Files.isRegularFile(sprites.resolve(name + ".png"))) return false;
        return Files.isRegularFile(sprites.resolve("night.png"))
                && Files.isRegularFile(root.resolve("font/tutorial.json"))
                && Files.isRegularFile(root.resolve("textures/font/tutorial_player.png"))
                && Files.isRegularFile(root.resolve("textures/font/tutorial_bounds.png"))
                && Files.isRegularFile(root.resolveSibling("minecraft").resolve("shaders/core/text.vsh"));
    }
    public FishingSettings current(){return Objects.requireNonNull(settings);}
    public void publish(FishingSettings next){settings=next;}
    public record Loaded(FishingSettings settings, SaleRetention retention) {}
    private volatile SaleRetention retention = SaleRetention.defaults();
    public SaleRetention retention() { return retention; }
    public void publish(Loaded loaded) {
        retention = loaded.retention();
        publish(loaded.settings());
    }
    public FishingSettings load() throws Exception { return loadBundle().settings(); }
    public Loaded loadBundle() throws Exception {
        Map<String,YamlConfiguration> files=new HashMap<>();
        for(String name:List.of("config.yml","messages.yml","rods.yml","pools.yml","gui.yml","atlas/menu.yml","atlas/waters.yml","atlas/icons.yml")){
            var path=plugin.getDataFolder().toPath().resolve(name);boolean first=!Files.exists(path);
            if(first)plugin.saveResource(name,false);
            var yaml=new YamlConfiguration();yaml.options().parseComments(true);yaml.load(path.toFile());
            var defaults=YamlConfiguration.loadConfiguration(new InputStreamReader(Objects.requireNonNull(plugin.getResource(name)),StandardCharsets.UTF_8));
            boolean changed=false;
            if (!first && name.equals("config.yml")) {
                // 只更新原版注释，保留服主自定义说明和所有既有声音参数。
                var comments = Map.of(
                        "audio.sounds", "支持 minecraft 和自定义声音。动作音效音高随机变化 ±0.035，教程配乐固定原速。",
                        "audio.sounds.tutorial_music", "新手教程配乐《星落浅湾》，80 秒，原速播放一次。客户端由音乐音量控制。");
                for (var entry : comments.entrySet()) {
                    String key = entry.getKey();
                    var original = yaml.getComments(key);
                    boolean legacy = key.equals("audio.sounds")
                            && original.equals(List.of("key也可填minecraft原版声音ID；音高会在±0.035内轻微变化。"));
                    if (!legacy && !original.equals(List.of(entry.getValue()))) continue;
                    yaml.setComments(key, defaults.getComments(key));
                    changed = true;
                }
            }
            if (!first && (name.equals("gui.yml") || name.equals("messages.yml"))) {
                changed = SaleMenuMigration.update(name, yaml, defaults);
            }
            if (name.equals("atlas/menu.yml") && first) {
                // 只在首次生成时迁移旧文案，不修改原配置备份或覆盖独立文件。
                var old = files.get("messages.yml").getConfigurationSection("atlas");
                if (old != null) for (String key : old.getKeys(true)) {
                    if (old.isString(key)) { yaml.set("atlas." + key, old.getString(key)); changed=true; }
                }
            }
            if (!first) changed |= BaitMigration.update(name, yaml, defaults);
            if (name.equals("messages.yml")) {
                var oldTutorial = Map.of(
                        "tutorial.detail-3", "<#97d6d6>灰色表示已出手，等下一轮变绿",
                        "tutorial.usage", "<#ffe8a7>/cf 教程 [auto|manual] [页码 1–10]");
                for (var entry : oldTutorial.entrySet()) {
                    if (!entry.getValue().equals(yaml.getString(entry.getKey()))) continue;
                    yaml.set(entry.getKey(), defaults.getString(entry.getKey()));
                    yaml.setComments(entry.getKey(), defaults.getComments(entry.getKey()));
                    changed = true;
                }
            }
            // 只迁移此前的默认广播头，避免重载覆盖服主自行配置的内容。
            if (name.equals("messages.yml") && "<#555555>[<#89dceb>钓鱼系统</#89dceb>]</#555555> ".equals(yaml.getString("public-prefix"))) {
                yaml.set("public-prefix", defaults.getString("public-prefix"));
                changed = true;
            }
            for (String key : defaults.getKeys(true)) {
                if (yaml.contains(key, true)) continue;
                if (defaults.isConfigurationSection(key)) yaml.createSection(key);
                else yaml.set(key, defaults.get(key));
                yaml.setComments(key, defaults.getComments(key));
                changed = true;
            }
            if(changed)yaml.save(path.toFile());files.put(name,yaml);
        }
        return new Loaded(FishingSettings.parse(files),SaleRetention.parse(files.get("config.yml")));
    }
}
