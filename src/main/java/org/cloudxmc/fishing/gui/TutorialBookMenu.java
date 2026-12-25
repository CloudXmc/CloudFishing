package org.cloudxmc.fishing.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.view.LecternView;
import org.cloudxmc.fishing.command.CommandAccess;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.manager.TutorialMusic;
import org.cloudxmc.fishing.model.TutorialPlayback;
import org.cloudxmc.fishing.text.FishingAudio;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** 虚拟讲台只承载教程书。更新第 0 格刷新书页，保留原窗口、焦点和鼠标位置。 */
public final class TutorialBookMenu implements AutoCloseable {
    @FunctionalInterface
    public interface Navigate {
        void accept(Player player, String action, int value);
    }

    private static final ClickCallback.Options OPTIONS = ClickCallback.Options.builder()
            .lifetime(Duration.ofMinutes(10)).uses(ClickCallback.UNLIMITED_USES).build();
    private static final long RENEW = 5 * 60 * 20L;
    private final ConcurrentHashMap<UUID, Panel> active = new ConcurrentHashMap<>();
    private final TaskScheduler tasks;
    private final TutorialMusic music;
    private final Messages messages;
    private final CommandAccess access;
    private final Navigate navigate;
    private volatile boolean closed;

    public TutorialBookMenu(TaskScheduler tasks, TutorialMusic music, Messages messages, Navigate navigate) {
        this.tasks = tasks;
        this.music = music;
        this.messages = messages;
        this.access = new CommandAccess(messages);
        this.navigate = navigate;
    }

    private final class Panel implements TutorialMenu.Buttons {
        final UUID id;
        final LecternView view;
        final FishingSettings settings;
        final AtomicBoolean disposed = new AtomicBoolean();
        final ConcurrentHashMap<String, ClickEvent<?>> buttons = new ConcurrentHashMap<>();
        volatile TaskScheduler.Handle renewal;
        boolean switching;
        boolean manual;
        boolean guided;
        int first;
        int token;

        Panel(UUID id, LecternView view) {
            this.id = id;
            this.view = view;
            this.settings = messages.settings();
        }

        @Override public ClickEvent<?> bind(String action, int value) {
            // 自动模式复用本页的三个按钮。时间戳只从当前窗口读取，不接受客户端自报的页码。
            int index = manual ? value - 1 : first;
            return buttons.computeIfAbsent(action + index, key -> callback(new WeakReference<>(this), action, index));
        }

        private void accept(Player player, String action, int index) {
            if (disposed.get()) return;
            tasks.player(player, () -> {
                if (!current(player, this) || !access.use(player)) return;
                boolean manualButton = action.equals("auto") || action.equals("practice") || action.equals("done");
                if (manual != manualButton || (manual ? manualPage() : first) != index) return;
                FishingAudio.menuClick(player, settings);
                navigate.accept(player, action, manual ? index + 1 : token);
            });
        }

        private int manualPage() {
            return Math.floorMod(first + view.getPage(), TutorialPlayback.PAGES);
        }

        private void draw(Player player, boolean manual, int page, boolean guided) {
            this.first = page;
            this.manual = manual;
            this.guided = guided;
            int stamp = TutorialPlayback.stamp(player.getWorld().getGameTime(), page);
            token = stamp + (guided ? TutorialPlayback.STAMPS : 0);
            var book = manual ? TutorialMenu.manual(page, this) : TutorialMenu.automatic(stamp, guided, this);
            var item = new ItemStack(Material.WRITTEN_BOOK);
            var meta = (BookMeta) item.getItemMeta();
            meta.title(Component.empty()).author(Component.empty()).pages(book.pages());
            item.setItemMeta(meta);
            view.getTopInventory().setItem(0, item);
        }

        void cancel() {
            disposed.set(true);
            buttons.clear();
            var task = renewal;
            if (task != null) task.cancel();
        }
    }

    // Adventure 在有效期内保留回调。这里只捕获弱引用和按钮参数，退出后不会保留玩家、视图或插件。
    private static ClickEvent<?> callback(WeakReference<Panel> reference, String action, int index) {
        return ClickEvent.callback(audience -> {
            var panel = reference.get();
            if (panel != null && audience instanceof Player player) panel.accept(player, action, index);
        }, OPTIONS);
    }

    /** 在发出打开事件前就已登记，同时覆盖从主菜单切到教程的关闭事件。 */
    public boolean reading(Player player) {
        return TaskScheduler.owns(player) && active.containsKey(player.getUniqueId());
    }

    public boolean owns(Player player, InventoryView view) {
        if (!(view instanceof LecternView) || !TaskScheduler.owns(player)) return false;
        var panel = active.get(player.getUniqueId());
        return panel != null && panel.view == view;
    }

    private boolean current(Player player, Panel panel) {
        return !closed && !panel.disposed.get() && player.isOnline() && !player.isDead()
                && panel.settings == messages.settings() && panel.id.equals(player.getUniqueId())
                && active.get(panel.id) == panel && player.getOpenInventory() == panel.view;
    }

    public boolean show(Player player, boolean manual, int page, boolean guided, boolean fresh) {
        if (closed || !TaskScheduler.owns(player) || !player.isOnline() || player.isDead()) return false;
        var id = player.getUniqueId();
        var old = active.get(id);
        boolean reuse = old != null && current(player,old);
        if (reuse && !fresh) {
            old.draw(player,manual,page,guided);
            return true;
        }
        if (old == null && active.size() >= messages.settings().maximum()) {
            messages.send(player, "capacity");
            return false;
        }
        // 每次新建 builder，不指定 location。26.3 会创建独立的虚拟讲台，不读取也不写入脚下方块。
        var view = reuse ? old.view : MenuType.LECTERN.builder().checkReachable(false).build(player);
        var panel = new Panel(id,view);
        panel.draw(player,manual,page,guided);
        if (old != null) old.cancel();
        active.put(id, panel);
        try {
            if (!reuse) player.openInventory(view);
            if (!current(player,panel)) return false;
            // 长时间驻留时在原窗口换一组有效按钮，过期回调不积累，也不强制玩家退出。
            panel.renewal = tasks.entity(player, () -> {
                if (!current(player,panel)) { dismiss(player,panel); return; }
                int currentPage = panel.manual ? panel.manualPage()
                        : TutorialPlayback.controlPage(player.getWorld().getGameTime(),panel.token);
                show(player,panel.manual,currentPage,panel.guided,true);
            }, () -> discard(panel), RENEW, 0);
            if (panel.disposed.get()) panel.cancel();
            return current(player,panel);
        } finally {
            if (!current(player,panel)) dismiss(player,panel);
        }
    }

    /** 切换练习时保留音乐，普通 Esc、打开外部容器和死亡仍会停止。 */
    public void transition(Player player, Runnable open) {
        var panel = active.get(player.getUniqueId());
        if (panel == null) { open.run(); return; }
        panel.switching = true;
        try { open.run(); }
        finally { panel.switching = false; }
    }

    private void discard(Panel panel) {
        active.remove(panel.id,panel);
        panel.cancel();
    }

    public void leave(Player player, InventoryView view) {
        if (!owns(player, view)) return;
        var panel = active.get(player.getUniqueId());
        if (panel == null || panel.view != view) return;
        discard(panel);
        panel.view.getTopInventory().clear();
        if (!panel.switching) music.stop(player);
    }

    public void quit(Player player) {
        var panel = active.remove(player.getUniqueId());
        if (panel != null) panel.cancel();
    }

    private void dismiss(Player player, Panel panel) {
        if (active.get(panel.id) != panel) return;
        if (player.getOpenInventory() == panel.view) player.closeInventory();
        discard(panel);
    }

    public void invalidateOld() {
        active.forEach((id,panel) -> {
            if (!closed && panel.settings == messages.settings()) return;
            panel.cancel();
            var player = Bukkit.getPlayer(id);
            if (player == null) { discard(panel); return; }
            Runnable dismiss = () -> dismiss(player,panel);
            if (TaskScheduler.owns(player)) dismiss.run();
            else if (!closed) tasks.entity(player,dismiss,() -> discard(panel),1,0);
        });
    }

    @Override public void close() {
        closed = true;
        invalidateOld();
        active.clear();
    }
}
