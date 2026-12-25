package org.cloudxmc.fishing.command;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.config.*;
import org.cloudxmc.fishing.manager.*;
import org.cloudxmc.fishing.gui.ValuationMenu;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.Map;
import java.util.function.Consumer;

public final class FishingCommand implements CommandExecutor {
    private final AtlasCommand atlas;
    private TutorialCommand tutorial;
    public void attachTutorial(TutorialCommand command) { tutorial = command; }
    private CareerCommand career;
    public void attachCareer(CareerCommand command) { career=command; }
    private org.cloudxmc.fishing.gui.FishingHub hub;
    public void attachHub(org.cloudxmc.fishing.gui.FishingHub hub) { this.hub = hub; }
    private final CommandAccess access;private final ConfigurationManager config;private final CraftEngineAccess ce;
    private final FishingManager game;private final RodService rods;private final ValuationMenu menu;private final Messages messages;
    private final TaskScheduler scheduler;private final Consumer<CommandSender> reload;
    public FishingCommand(ConfigurationManager config,CraftEngineAccess ce,FishingManager game,RodService rods,ValuationMenu menu,Messages messages,TaskScheduler scheduler,Consumer<CommandSender> reload){
        this(config,ce,game,rods,menu,messages,scheduler,reload,null);
    }
    public FishingCommand(ConfigurationManager config,CraftEngineAccess ce,FishingManager game,RodService rods,ValuationMenu menu,Messages messages,TaskScheduler scheduler,Consumer<CommandSender> reload, AtlasCommand atlas){
        this.atlas=atlas;
        this.config=config;this.ce=ce;this.game=game;this.rods=rods;this.menu=menu;this.messages=messages;this.scheduler=scheduler;this.reload=reload;access=new CommandAccess(messages);
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        String action=args.length==0?"help":args[0].toLowerCase(java.util.Locale.ROOT);
        if (tutorial != null && (action.equals("tutorial") || action.equals("教程"))) return tutorial.execute(sender,args);
        if (hub != null && (args.length == 0 && sender instanceof Player || action.equals("menu") || action.equals("菜单"))) {
            Player player = access.player(sender);
            if (player != null) scheduler.player(player, () -> hub.open(player));
            return true;
        }
        if (career!=null && java.util.Set.of("rank","排行榜","career","生涯").contains(action)) return career.execute(sender,action);
        if(atlas!=null && AtlasCommand.matches(action)) return atlas.execute(sender,args);
        if(java.util.Set.of("info","cancel","sell").contains(action)){
            Player p=access.player(sender);if(p==null)return true;
            scheduler.player(p,()->{
                if(!access.use(p))return;
                if(action.equals("cancel")){game.cancel(p);return;}
                if(action.equals("sell")){if(game.active(p)){messages.send(p,"busy");return;}scheduler.later(p,()->menu.open(p));return;}
                var item=p.getInventory().getItemInMainHand();var rod=config.current().rods().get(ce.id(item));
                if(rod==null){messages.send(p,"no-rod");return;}
                messages.send(p,"info",Map.of("rod",org.cloudxmc.fishing.text.RodNames.display(rod,messages),"uses",rods.remaining(item),"bonus",config.current().bonuses().get(rod.tier())));
            });return true;
        }
        if(action.equals("reload")){if(access.admin(sender))reload.accept(sender);return true;}
        if(action.equals("give")||action.equals("bait")){
            if(!access.admin(sender))return true;
            if((action.equals("give")&&args.length!=4)||(action.equals("bait")&&args.length!=3)){messages.send(sender,"help");return true;}
            String name=args[1],id;
            if(action.equals("give")){
                if(!FishingSettings.TYPES.contains(args[2])||!FishingSettings.TIERS.contains(args[3])){messages.send(sender,"unknown-type");return true;}
                id="cloudx_fishing:rod_"+args[2]+"_"+args[3];
            }else{id=args[2].contains(":")?args[2]:"cloudx_fishing:bait_"+args[2];
                if(config.current().baits().stream().noneMatch(b->b.id().equals(id))){messages.send(sender,"unknown-type");return true;}}
            scheduler.global(()->{
                var target=Bukkit.getPlayerExact(name);
                if(target==null){reply(sender,"offline",Map.of());return;}
                scheduler.player(target,()->{
                    var item=ce.build(id,target);if(item==null){reply(sender,"missing-item",Map.of("id",id));return;}
                    item.setAmount(1);if(action.equals("give"))item=rods.initialize(item);else rods.styleBait(item);
                    if(target.getInventory().firstEmpty()<0){reply(sender,"full",Map.of());return;}
                    target.getInventory().addItem(item);
                    if (action.equals("give")) game.refreshHeld(target);
                    String itemName=action.equals("give")?org.cloudxmc.fishing.text.RodNames.display(config.current().rods().get(id),messages):config.current().baits().stream().filter(b->b.id().equals(id)).map(FishingSettings.Bait::name).findFirst().orElse(id);
                    reply(sender,action.equals("give")?"given":"bait-given",Map.of("rod",itemName,"bait",itemName));
                });
            });return true;
        }
        messages.send(sender,"help");
        if(tutorial!=null)messages.send(sender,"tutorial.help");
        if(atlas!=null)messages.send(sender,"atlas.help");
        if(career!=null)messages.send(sender,"career.help");
        return true;
    }
    private void reply(CommandSender sender,String key,Map<String,?> values){if(sender instanceof Player p)scheduler.player(p,()->messages.send(p,key,values));else messages.send(sender,key,values);}
}
