package org.cloudxmc.fishing.command;

import org.bukkit.command.CommandSender;
import org.cloudxmc.fishing.gui.CareerMenu;
import org.cloudxmc.fishing.manager.FishingManager;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;

public record CareerCommand(CareerMenu menu,FishingManager game,Messages messages,TaskScheduler tasks) {
    boolean execute(CommandSender sender,String action) {
        var p=new CommandAccess(messages).player(sender);
        if (p!=null) tasks.player(p,() -> {
            if (game.active(p)) messages.send(p,"busy");
            else menu.open(p,action.equals("rank") || action.equals("排行榜"));
        });
        return true;
    }
}
