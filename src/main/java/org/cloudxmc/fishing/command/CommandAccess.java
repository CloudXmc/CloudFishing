package org.cloudxmc.fishing.command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.cloudxmc.fishing.text.Messages;

/** 权限与控制台判断统一入口。 */
public final class CommandAccess {
    private final Messages messages;public CommandAccess(Messages messages){this.messages=messages;}
    public Player player(CommandSender sender){if(sender instanceof Player p)return p;messages.send(sender,"only-player");return null;}
    public boolean use(Player player) {
        if (player.hasPermission("cloudfishing.use")) return true;
        messages.send(player, "no-permission");
        return false;
    }
    public boolean canAdmin(CommandSender sender){return sender.hasPermission("cloudfishing.admin");}
    public boolean admin(CommandSender sender){if(canAdmin(sender))return true;messages.send(sender,"no-permission");return false;}
}
