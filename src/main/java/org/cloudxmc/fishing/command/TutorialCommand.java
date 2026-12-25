package org.cloudxmc.fishing.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.cloudxmc.fishing.manager.TutorialService;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;

public final class TutorialCommand {
    private final TutorialService tutorial;
    private final TaskScheduler tasks;
    private final CommandAccess access;

    public TutorialCommand(TutorialService tutorial, Messages messages, TaskScheduler tasks) {
        this.tutorial = tutorial;
        this.tasks = tasks;
        this.access = new CommandAccess(messages);
    }

    public boolean execute(CommandSender sender) {
        return execute(sender,new String[]{"tutorial"});
    }

    public boolean execute(CommandSender sender,String[] args) {
        Player player = access.player(sender);
        if (player != null) tasks.player(player, () -> {
            if (!player.isOnline() || !access.use(player)) return;
            if (args.length <= 1) { tutorial.start(player); return; }
            String action = args[1].toLowerCase(java.util.Locale.ROOT);
            if (args.length == 2 && action.equals("practice")) {
                tutorial.open(player,action,4);
                return;
            }
            if (args.length == 2 && (action.equals("auto") || action.equals("manual"))) {
                tutorial.open(player,action,1);
                return;
            }
            if (args.length != 3 || args[2].length() > 4) { tutorial.invalid(player); return; }
            int value;
            try { value = Integer.parseInt(args[2]); }
            catch (NumberFormatException ignored) { tutorial.invalid(player); return; }
            tutorial.open(player,action,value);
        });
        return true;
    }
}
