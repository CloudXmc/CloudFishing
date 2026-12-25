package org.cloudxmc.fishing.text;

import org.cloudxmc.fishing.config.ConfigurationManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.CommandSender;
import java.util.Map;

/** 玩家值先转义，只有配置本身作为MiniMessage样式；旧菜单边框逐字兼容。 */
public final class Messages {
    private final ConfigurationManager config;private final MiniMessage mm=MiniMessage.miniMessage();
    public Messages(ConfigurationManager config){this.config=config;}
    public org.cloudxmc.fishing.config.FishingSettings settings() { return config.current(); }
    public String raw(String key){return config.current().text().getOrDefault(key,key);}
    public Component render(String template,Map<String,?> values){String out=template;
        // 隐藏鱼以不可变组件插入，沿用物品名逐字颜色。其余变量仍按纯文本转义。
        Component fish=values.get("fish") instanceof Component component ? component : null;
        for(var e:values.entrySet()){
            if(fish!=null && "fish".equals(e.getKey()))continue;
            out=out.replace("<"+e.getKey()+">",mm.escapeTags(String.valueOf(e.getValue())));
        }
        if(out.indexOf('§')>=0){
            var legacy=LegacyComponentSerializer.legacySection().deserialize(out);
            return fish==null ? legacy : legacy.replaceText(builder -> builder.matchLiteral("<fish>").replacement(fish));
        }
        return fish==null ? mm.deserialize(out) : mm.deserialize(out,Placeholder.component("fish",fish));
    }
    public Component component(String key,Map<String,?> values){return render(raw(key),values);}
    public void send(CommandSender sender,String key){send(sender,key,Map.of());}
    public void send(CommandSender sender,String key,Map<String,?> values){sender.sendMessage(render(raw("prefix")+raw(key),values));}
}
