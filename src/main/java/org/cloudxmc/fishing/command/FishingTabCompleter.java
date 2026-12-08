package org.cloudxmc.fishing.command;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.cloudxmc.fishing.config.*;
import java.util.*;

public final class FishingTabCompleter implements TabCompleter {
    private final ConfigurationManager config;public FishingTabCompleter(ConfigurationManager config){this.config=config;}
    public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args){
        List<String> values=new ArrayList<>();boolean admin=sender.hasPermission("cloudfishing.admin");
        if(args.length==1){values.addAll(List.of("info","cancel","sell"));if(admin)values.addAll(List.of("give","bait","reload"));}
        else if(admin&&(args[0].equalsIgnoreCase("give")||args[0].equalsIgnoreCase("bait"))){
            if(args.length==2)Bukkit.getOnlinePlayers().forEach(p->values.add(p.getName()));
            else if(args[0].equalsIgnoreCase("give")&&args.length==3)values.addAll(FishingSettings.TYPES);
            else if(args[0].equalsIgnoreCase("give")&&args.length==4)values.addAll(FishingSettings.TIERS);
            else if(args[0].equalsIgnoreCase("bait")&&args.length==3)config.current().baits().forEach(b->values.add(b.id()));
        }
        String prefix=args.length==0?"":args[args.length-1].toLowerCase(Locale.ROOT);
        return values.stream().filter(v->v.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted().toList();
    }
}
