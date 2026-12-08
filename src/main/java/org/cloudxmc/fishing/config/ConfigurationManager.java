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
    public FishingSettings current(){return Objects.requireNonNull(settings);}
    public void publish(FishingSettings next){settings=next;}
    public FishingSettings load()throws Exception{
        Map<String,YamlConfiguration> files=new HashMap<>();
        for(String name:List.of("config.yml","messages.yml","rods.yml","pools.yml","gui.yml")){
            var path=plugin.getDataFolder().toPath().resolve(name);if(!Files.exists(path))plugin.saveResource(name,false);
            var yaml=new YamlConfiguration();yaml.options().parseComments(true);yaml.load(path.toFile());
            var defaults=YamlConfiguration.loadConfiguration(new InputStreamReader(Objects.requireNonNull(plugin.getResource(name)),StandardCharsets.UTF_8));
            boolean changed=false;for(String key:defaults.getKeys(true))if(!defaults.isConfigurationSection(key)&&!yaml.contains(key,true)){yaml.set(key,defaults.get(key));yaml.setComments(key,defaults.getComments(key));changed=true;}
            if(changed)yaml.save(path.toFile());files.put(name,yaml);
        }
        return FishingSettings.parse(files);
    }
}
