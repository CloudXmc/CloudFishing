package org.cloudxmc.fishing.gui;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.command.CommandAccess;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.text.FishingAudio;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.Map;
import java.util.function.BiConsumer;

/** 总菜单使用展示物，操作始终经过原有指令的权限与业务检查。 */
public final class FishingHub {
    private static final class Panel implements InventoryHolder {
        final FishingSettings snapshot;
        final boolean admin;
        Inventory inventory;
        boolean queued;
        Panel(FishingSettings snapshot, boolean admin) { this.snapshot = snapshot; this.admin = admin; }
        public Inventory getInventory() { return inventory; }
    }

    private final Messages messages;
    private final CommandAccess access;
    private final TaskScheduler tasks;
    private final BiConsumer<Player,String> execute;
    private final AtlasIcons icons;

    public FishingHub(ConfigurationManager config, Messages messages, TaskScheduler tasks, BiConsumer<Player,String> execute) {
        this.messages = messages;
        this.tasks = tasks;
        this.execute = execute;
        access = new CommandAccess(messages);
        icons = new AtlasIcons(config.atlasResourceRoot());
    }

    public void open(Player player) {
        if (!TaskScheduler.owns(player) || !player.isOnline() || !access.use(player)) return;
        var panel = new Panel(messages.settings(), access.canAdmin(player));
        panel.inventory = Bukkit.createInventory(panel, 27, messages.component("hub.title", Map.of()));
        put(panel, 4, Material.WRITABLE_BOOK, "tutorial");
        put(panel, 10, Material.BOOK, "atlas");
        put(panel, 12, Material.EMERALD, "sell");
        put(panel, 14, Material.FISHING_ROD, "info");
        put(panel, 16, Material.STRING, "cancel");
        put(panel, 21, Material.GOLD_INGOT, "career");
        put(panel, 23, Material.GOLDEN_HELMET, "rank");
        if (panel.admin) put(panel, 26, Material.COMPARATOR, "admin");
        player.openInventory(panel.inventory);
    }

    private void put(Panel panel, int slot, Material material, String key) {
        var item = new ItemStack(material);
        var meta = item.getItemMeta();
        var model = icons.model(key.equals("tutorial") ? "guide" : "hub_" + key);
        if (model != null) meta.setItemModel(model);
        meta.displayName(messages.component("hub." + key, Map.of()).decoration(TextDecoration.ITALIC, false));
        meta.lore(java.util.List.of(messages.component("hub." + key + "-tip", Map.of()).decoration(TextDecoration.ITALIC, false)));
        item.setItemMeta(meta);
        panel.inventory.setItem(slot, item);
    }

    public boolean owns(Inventory top) { return top.getHolder() instanceof Panel; }

    public void click(Player player, Inventory top, int slot) {
        if (!TaskScheduler.owns(player) || !(top.getHolder() instanceof Panel panel) || panel.queued) return;
        String action = switch (slot) {
            case 4 -> "tutorial";
            case 10 -> "atlas";
            case 12 -> "sell";
            case 14 -> "info";
            case 16 -> "cancel";
            case 21 -> "career";
            case 23 -> "rank";
            case 26 -> panel.admin ? "admin" : null;
            default -> null;
        };
        if (action == null) return;
        panel.queued = true;
        tasks.later(player, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder() != panel) return;
            if (panel.snapshot != messages.settings() || !access.use(player)) {
                player.closeInventory();
                return;
            }
            FishingAudio.menuClick(player, panel.snapshot);
            // 教程直接接管窗口，避免先关菜单导致鼠标被游戏重新捕获。
            if (action.equals("tutorial")) {
                // 资源未装好或玩家正在钓鱼时，允许继续使用留在屏幕上的主菜单。
                panel.queued = false;
            } else player.closeInventory();
            if (!action.equals("admin")) {
                execute.accept(player, action);
            } else if (access.admin(player)) {
                for (String cmd : java.util.List.of("give", "bait", "reload")) {
                    String suggestion = "/cf " + cmd + (cmd.equals("reload") ? "" : " ");
                    player.sendMessage(messages.component("hub.prompt-" + cmd, Map.of())
                            .clickEvent(ClickEvent.suggestCommand(suggestion)));
                }
            }
        });
    }
}
