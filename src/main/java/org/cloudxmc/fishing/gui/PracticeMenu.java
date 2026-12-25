package org.cloudxmc.fishing.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.manager.TutorialMusic;
import org.cloudxmc.fishing.model.TutorialPractice;
import org.cloudxmc.fishing.model.TutorialPractice.Feedback;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.text.FishingAudio;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** 右键练习使用空的只读容器接收鼠标输入。全屏标题负责动画，鱼获和玩家背包不参与。 */
public final class PracticeMenu implements AutoCloseable {
    @FunctionalInterface
    public interface ContinuePage {
        void open(Player player, boolean automatic, int page);
    }

    private static final class Practice implements InventoryHolder {
        final UUID id;
        final boolean automatic;
        final FishingSettings settings;
        final long deadline;
        final int hits;
        final AtomicBoolean disposed = new AtomicBoolean();
        volatile TaskScheduler.Handle timer;
        Inventory inventory;
        long start;
        boolean queued;
        boolean switching;

        Practice(UUID id, boolean automatic, FishingSettings settings, long deadline, int hits) {
            this.id = id;
            this.automatic = automatic;
            this.settings = settings;
            this.deadline = deadline;
            this.hits = hits;
        }

        void cancel() {
            disposed.set(true);
            var handle = timer;
            if (handle != null) handle.cancel();
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final ConcurrentHashMap<UUID,Practice> active = new ConcurrentHashMap<>();
    private final TaskScheduler tasks;
    private final TutorialMusic music;
    private final Messages messages;
    private final ContinuePage pages;
    private volatile boolean closed;

    public PracticeMenu(TaskScheduler tasks, TutorialMusic music, Messages messages, ContinuePage pages) {
        this.tasks = tasks;
        this.music = music;
        this.messages = messages;
        this.pages = pages;
    }

    public static boolean owns(Inventory inventory) {
        return inventory.getHolder(false) instanceof Practice;
    }

    public void open(Player player, boolean automatic) {
        if (closed || !TaskScheduler.owns(player) || !player.isOnline() || player.isDead()) return;
        if (active.containsKey(player.getUniqueId())) return;
        if (active.size() >= messages.settings().maximum()) { messages.send(player,"capacity"); return; }
        long deadline = player.getWorld().getGameTime() + TutorialPractice.LIMIT;
        show(player, new Practice(player.getUniqueId(),automatic,messages.settings(),deadline,0), Feedback.READY);
    }

    private void show(Player player, Practice panel, Feedback feedback) {
        if (closed || panel.settings != messages.settings()) { music.stop(player); return; }
        panel.start = player.getWorld().getGameTime();
        long remaining = panel.deadline - panel.start;
        if (remaining < 1 || remaining > TutorialPractice.LIMIT) {
            player.closeInventory();
            music.stop(player);
            return;
        }
        panel.inventory = Bukkit.createInventory(panel,54,
                TutorialMenu.practice(TutorialPractice.stamp(panel.start),panel.hits,feedback));
        var old = active.put(panel.id, panel);
        if (old != null) {
            old.switching = true;
            old.cancel();
        }
        if (player.openInventory(panel.inventory) == null || !current(player,panel)) {
            discard(panel);
            music.stop(player);
            return;
        }
        boolean complete = feedback == Feedback.FINISHED;
        panel.queued = complete;
        panel.timer = tasks.entity(player, () -> {
            if (!current(player,panel)) { discard(panel); return; }
            if (complete) leave(player,panel,5);
            else player.closeInventory();
        }, () -> discard(panel), complete ? 26 : remaining, 0);
        if (panel.disposed.get()) panel.cancel();
    }

    public void click(Player player, Inventory top, int raw, boolean right) {
        if (!TaskScheduler.owns(player) || !(top.getHolder(false) instanceof Practice panel)
                || panel.queued || !current(player,panel)) return;
        // 下方两排左右为翻页键，中间为鼠标示意图。右键可在整个演示区操作。
        boolean onControls = raw >= 36 && raw < 54;
        if (!right && onControls && (raw % 9 < 2 || raw % 9 > 6)) {
            panel.queued = true;
            FishingAudio.menuClick(player,panel.settings);
            tasks.later(player, () -> {
                if (current(player,panel)) leave(player,panel,raw % 9 < 2 ? 3 : 5);
            });
            return;
        }
        if (!right && !onControls) return;
        long age = player.getWorld().getGameTime() - panel.start;
        if (age < 5) return;
        var result = right ? TutorialPractice.judge(age,player.getPing(),panel.hits) : Feedback.RIGHT_ONLY;
        int hits = panel.hits + (result == Feedback.HIT || result == Feedback.FINISHED ? 1 : 0);
        panel.queued = true;
        // 禁止在 InventoryClickEvent 内直接换视图。Esc、重载或其他窗口会使回调失效。
        tasks.later(player, () -> {
            if (!current(player,panel)) return;
            var next = new Practice(panel.id,panel.automatic,panel.settings,panel.deadline,hits);
            show(player,next,result);
        });
    }

    private void leave(Player player, Practice panel, int page) {
        panel.switching = true;
        discard(panel);
        // 让新视图直接替换旧容器。仅在目标页未能接管时关闭练习，不能遗留可操作的旧窗口。
        try {
            if (!closed && player.isOnline() && !player.isDead() && panel.settings == messages.settings())
                pages.open(player,panel.automatic,page);
        } finally {
            if (player.getOpenInventory().getTopInventory().getHolder(false) == panel) {
                player.closeInventory();
                music.stop(player);
            }
        }
    }

    private boolean current(Player player, Practice panel) {
        return !closed && !panel.disposed.get() && player.isOnline() && !player.isDead()
                && active.get(panel.id) == panel && panel.id.equals(player.getUniqueId())
                && panel.settings == messages.settings()
                && player.getOpenInventory().getTopInventory().getHolder(false) == panel;
    }

    private void discard(Practice panel) {
        active.remove(panel.id,panel);
        panel.cancel();
    }

    public void close(Player player, Inventory top) {
        if (top.getHolder(false) instanceof Practice panel && panel.id.equals(player.getUniqueId())) {
            discard(panel);
            if (!panel.switching) music.stop(player);
        }
    }

    public void quit(Player player) {
        var panel = active.remove(player.getUniqueId());
        if (panel != null) panel.cancel();
    }

    public void invalidateOld() {
        active.forEach((id, panel) -> {
            if (panel.settings == messages.settings()) return;
            discard(panel);
            var player = Bukkit.getPlayer(id);
            if (player != null) tasks.later(player, () -> {
                if (player.getOpenInventory().getTopInventory().getHolder(false) == panel) player.closeInventory();
            });
        });
    }

    @Override public void close() {
        closed = true;
        active.values().forEach(Practice::cancel);
        active.clear();
    }
}
