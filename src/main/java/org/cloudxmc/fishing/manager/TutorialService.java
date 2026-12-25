package org.cloudxmc.fishing.manager;

import org.bukkit.entity.Player;
import org.cloudxmc.fishing.gui.PracticeMenu;
import org.cloudxmc.fishing.gui.TutorialBookMenu;
import org.cloudxmc.fishing.gui.TutorialMenu;
import org.cloudxmc.fishing.model.TutorialPractice;
import org.cloudxmc.fishing.model.TutorialPlayback;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;

import java.util.function.Consumer;

/** 外部入口重播配乐，内部翻页、练习和恢复共用同一次播放。 */
public final class TutorialService {
    private final FishingManager game;
    private final Messages messages;
    private final boolean installed;
    private final Consumer<Player> onComplete;
    private final TutorialMusic music;
    private PracticeMenu practice;
    private TutorialBookMenu books;

    public void attachPractice(PracticeMenu practice) { this.practice = practice; }
    public void attachBooks(TutorialBookMenu books) { this.books = books; }

    public TutorialService(FishingManager game, Messages messages, boolean installed) {
        this(game,messages,installed,p -> {});
    }

    public TutorialService(FishingManager game, Messages messages, boolean installed, Consumer<Player> onComplete) {
        this(game, messages, installed, onComplete, null);
    }

    public TutorialService(FishingManager game, Messages messages, boolean installed,
                           Consumer<Player> onComplete, TutorialMusic music) {
        this.music = music;
        this.game = game;
        this.messages = messages;
        this.installed = installed;
        this.onComplete = onComplete;
    }

    public void start(Player player) { open(player,"auto",1); }

    public void open(Player player,String action,int value) {
        dispatch(player,action,value,true);
    }

    public void navigate(Player player, String action, int value) {
        dispatch(player,action,value,false);
    }

    private void dispatch(Player player, String action, int value, boolean external) {
        if (!TaskScheduler.owns(player) || !player.isOnline() || player.isDead()) return;
        if (!installed) { messages.send(player,"tutorial.missing"); return; }
        if (game.hasCast(player)) { messages.send(player,"busy"); return; }
        if (action.equals("practice")) {
            if (value != TutorialPractice.PAGE + 1 || practice == null) { invalid(player); return; }
            exercise(player,false,external);
            return;
        }
        if (action.equals("auto") || action.equals("manual")) {
            if (value < 1 || value > TutorialPlayback.PAGES) { invalid(player); return; }
            show(player,action.equals("manual"),value-1,external);
            return;
        }
        if (!external && action.equals("done") && value == TutorialPlayback.PAGES) {
            complete(player);
            return;
        }
        if (value < 0 || value >= 2 * TutorialPlayback.STAMPS) { invalid(player); return; }
        int current = TutorialPlayback.controlPage(player.getWorld().getGameTime(),value);
        switch (action) {
            case "pause" -> {
                if (current == TutorialPractice.PAGE && practice != null) exercise(player,true,false);
                else show(player,true,current,false);
            }
            case "prev" -> show(player,false,Math.max(0,current-1),false);
            case "next" -> {
                if (current + 1 == TutorialPlayback.PAGES) complete(player);
                else show(player,false,current+1,false);
            }
            default -> invalid(player);
        }
    }

    private void show(Player player, boolean manual, int page, boolean fresh) {
        boolean guided = !manual && practice != null && page <= TutorialPractice.PAGE;
        if (books != null) {
            if (!books.show(player,manual,page,guided,fresh)) {
                if (music != null && !inTutorial(player)) music.stop(player);
                return;
            }
        } else {
            player.openBook(manual ? TutorialMenu.manual(page)
                    : TutorialMenu.automatic(TutorialPlayback.stamp(player.getWorld().getGameTime(),page),guided));
        }
        soundtrack(player,fresh);
    }

    private void exercise(Player player, boolean automatic, boolean fresh) {
        if (books == null) practice.open(player,automatic);
        else books.transition(player, () -> practice.open(player,automatic));
        if (PracticeMenu.owns(player.getOpenInventory().getTopInventory())) soundtrack(player,fresh);
    }

    private void soundtrack(Player player, boolean fresh) {
        if (music == null) return;
        if (fresh) music.stop(player);
        music.play(player,this::inTutorial);
    }

    private boolean inTutorial(Player player) {
        var view = player.getOpenInventory();
        return (books != null && books.owns(player,view)) || PracticeMenu.owns(view.getTopInventory());
    }

    private void complete(Player player) {
        if (music != null) music.stop(player);
        onComplete.accept(player);
    }

    public void resume(Player player, boolean automatic, int page) {
        if (!TaskScheduler.owns(player) || !player.isOnline() || player.isDead() || game.hasCast(player)) return;
        show(player,!automatic,page-1,false);
    }

    public void invalid(Player player) { messages.send(player,"tutorial.usage"); }
}
