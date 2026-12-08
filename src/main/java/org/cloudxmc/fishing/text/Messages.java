package org.cloudxmc.fishing.text;

import org.cloudxmc.fishing.config.ConfigurationManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import java.util.Map;

/** 玩家值先转义，只有配置本身作为MiniMessage样式；旧菜单边框逐字兼容。 */
public final class Messages {
    private final ConfigurationManager config;private final MiniMessage mm=MiniMessage.miniMessage();
    public Messages(ConfigurationManager config){this.config=config;}
    public String raw(String key){return config.current().text().getOrDefault(key,key);}
    public Component render(String template,Map<String,?> values){String out=template;
        for(var e:values.entrySet())out=out.replace("<"+e.getKey()+">",mm.escapeTags(String.valueOf(e.getValue())));
        return out.indexOf('§')>=0?LegacyComponentSerializer.legacySection().deserialize(out):mm.deserialize(out);
    }
    public Component component(String key,Map<String,?> values){return render(raw(key),values);}
    public void send(CommandSender sender,String key){send(sender,key,Map.of());}
    public void send(CommandSender sender,String key,Map<String,?> values){sender.sendMessage(render(raw("prefix")+raw(key),values));}
}
