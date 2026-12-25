package org.cloudxmc.fishing.command;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.cloudxmc.fishing.config.*;
import java.util.*;

public final class FishingTabCompleter implements TabCompleter {
    private final ConfigurationManager config;public FishingTabCompleter(ConfigurationManager config){this.config=config;}
    public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args){
        List<String> values=new ArrayList<>();boolean admin=sender.hasPermission("cloudfishing.admin");
        if(args.length==1){values.addAll(List.of("menu","菜单","tutorial","教程","rank","排行榜","career","生涯","help","info","cancel","sell","atlas","图鉴"));if(admin)values.addAll(List.of("give","bait","reload"));}
        else if(args[0].equalsIgnoreCase("tutorial")||args[0].equals("教程")){
            if(args.length==2) values.addAll(List.of("auto","manual","practice"));
            else if(args.length==3 && args[1].equalsIgnoreCase("practice"))values.add("4");
            else if(args.length==3&&(args[1].equalsIgnoreCase("auto")||args[1].equalsIgnoreCase("manual")))
                for(int i=1;i<=org.cloudxmc.fishing.model.TutorialPlayback.PAGES;i++)values.add(Integer.toString(i));
        }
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
