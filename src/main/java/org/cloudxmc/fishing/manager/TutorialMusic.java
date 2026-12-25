package org.cloudxmc.fishing.manager;

import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.cloudxmc.fishing.config.ConfigurationManager;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.model.TutorialPlayback;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.util.UUID;
import java.util.function.Predicate;
import java.util.concurrent.ConcurrentHashMap;

/** 仅向本人播放。打开新教程从头开始，换页不断音，收到关闭事件后撤销续播任务。 */
public final class TutorialMusic implements AutoCloseable {
    private static final SoundCategory CATEGORY = SoundCategory.MASTER;
    private static final long DURATION = (long) TutorialPlayback.PAGES * TutorialPlayback.TICKS_PER_PAGE;
    private final ConfigurationManager config;
    private final TaskScheduler tasks;
    private final ConcurrentHashMap<UUID, Track> playing = new ConcurrentHashMap<>();
    private volatile boolean closed;

    private static final class Track {
        final FishingSettings settings;
        final String sound;
        volatile TaskScheduler.Handle loop;
        Track(FishingSettings settings, String sound) {
            this.settings = settings;
            this.sound = sound;
        }
        void cancel() {
            var handle = loop;
            if (handle != null) handle.cancel();
        }
    }

    public TutorialMusic(ConfigurationManager config, TaskScheduler tasks) {
        this.config = config;
        this.tasks = tasks;
    }

    public void play(Player player) {
        play(player, ignored -> false);
    }

    void play(Player player, Predicate<Player> stillOpen) {
        if (closed || !TaskScheduler.owns(player)) return;
        var id = player.getUniqueId();
        var settings = config.current();
        var old = playing.get(id);
        if (old != null) {
            if (old.settings == settings) return;
            stop(player);
        }
        var cue = settings.sounds().get("tutorial_music");
        if (!settings.audio() || cue == null || cue.volume() <= 0) return;
        var track = new Track(settings, cue.key());
        if (playing.putIfAbsent(id, track) != null) return;
        // 曲终仍停留在教程才续播。只按曲长调度，不轮询窗口，不依赖客户端音乐滑块。
        track.loop = tasks.entity(player, () -> {
            if (playing.get(id) != track) { track.cancel(); return; }
            if (closed || !player.isOnline() || player.isDead() || config.current() != settings
                    || !stillOpen.test(player)) { stop(player); return; }
            player.stopSound(track.sound, CATEGORY);
            player.playSound(player.getEyeLocation(), track.sound, CATEGORY, cue.volume(), 1f);
        }, () -> playing.remove(id, track), DURATION, DURATION);
        if (closed || config.current() != settings || playing.get(id) != track) {
            playing.remove(id, track);
            track.cancel();
            return;
        }
        player.playSound(player.getEyeLocation(), track.sound, CATEGORY, cue.volume(), 1f);
    }

    public void stop(Player player) {
        if (playing.isEmpty() || !TaskScheduler.owns(player)) return;
        var track = playing.remove(player.getUniqueId());
        if (track == null) return;
        track.cancel();
        player.stopSound(track.sound, CATEGORY);
    }

    /** 全局只查目录，实际停声回到玩家所属线程，防止迟到的重载回调停掉新播放。 */
    public void invalidateOld() {
        var current = config.current();
        playing.forEach((id, track) -> {
            if (track.settings == current) return;
            var player = Bukkit.getPlayer(id);
            if (player == null) {
                if (playing.remove(id, track)) track.cancel();
                return;
            }
            tasks.entity(player, () -> {
                if (playing.get(id) == track) stop(player);
            }, () -> {
                if (playing.remove(id, track)) track.cancel();
            }, 1, 0);
        });
    }

    @Override public void close() {
        closed = true;
        playing.forEach((id, track) -> {
            track.cancel();
            var player = Bukkit.getPlayer(id);
            if (player != null && TaskScheduler.owns(player)) player.stopSound(track.sound, CATEGORY);
        });
        playing.clear();
    }
}
