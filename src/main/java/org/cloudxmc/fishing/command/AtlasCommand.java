package org.cloudxmc.fishing.command;

import org.bukkit.command.CommandSender;
import org.cloudxmc.fishing.gui.AtlasMenu;
import org.cloudxmc.fishing.manager.FishingManager;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;

public final class AtlasCommand {
    private final AtlasMenu menu;
    private final FishingManager game;
    private final Messages messages;
    private final CommandAccess access;
    private final TaskScheduler tasks;

    public AtlasCommand(AtlasMenu menu, FishingManager game, Messages messages, TaskScheduler tasks) {
        this.menu = menu;
        this.game = game;
        this.messages = messages;
        this.access = new CommandAccess(messages);
        this.tasks = tasks;
    }

    static boolean matches(String action) { return action.equals("atlas") || action.equals("图鉴"); }

    boolean execute(CommandSender sender, String[] args) {
        var player = access.player(sender);
        if (player != null) tasks.player(player, () -> {
            if (!access.use(player)) return;
            if (args.length != 1) messages.send(player, "atlas.help");
            else if (game.active(player)) messages.send(player, "busy");
            else menu.open(player);
        });
        return true;
    }
}
