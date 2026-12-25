package org.cloudxmc.fishing.gui;

import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.object.ObjectContents;
import org.cloudxmc.fishing.model.TutorialPlayback;
import org.cloudxmc.fishing.model.TutorialPractice;

import java.util.stream.IntStream;
import static org.cloudxmc.fishing.model.TutorialPlayback.PAGES;

/** 教程图层与热区。自动页依赖客户端时钟，手动页使用原版翻页。 */
public final class TutorialMenu {
    private static final Key FONT = Key.key("cloudx_fishing", "tutorial");
    private static final Key ATLAS = Key.key("minecraft", "gui");
    private static final String COMMAND = "/cf tutorial ";
    private static final String BOUNDS = "\uE012";
    private TutorialMenu() {}

    @FunctionalInterface
    public interface Buttons {
        ClickEvent<?> bind(String action, int value);
    }

    public static Book book() { return manual(0); }

    public static Book manual(int first) {
        return manual(first, TutorialMenu::legacyAction);
    }

    static Book manual(int first, Buttons buttons) {
        return Book.book(IntStream.range(0,PAGES).mapToObj(i -> page((first + i) % PAGES,first,buttons)).toList());
    }

    public static Book automatic(int stamp) { return automatic(stamp, false); }

    public static Book automatic(int stamp, boolean guided) {
        return automatic(stamp, guided, TutorialMenu::legacyAction);
    }

    static Book automatic(int stamp, boolean guided, Buttons buttons) {
        int token = guided ? stamp + TutorialPlayback.STAMPS : stamp;
        Component result = header(glyph("\uE011\uE011"),button(buttons,"\uE026","prev",token),
                button(buttons,guided ? "\uE026" : "\uE024","pause",token),button(buttons,"\uE026","next",token));
        for (int i = 0; i < PAGES; i++) {
            if (i % 5 == 0) result = result.appendNewline();
            result = result.append(timed("labels_" + i, i*2, stamp, guided))
                    .append(timed("lesson_" + i, i*2+1, stamp, guided));
        }
        result = result.appendNewline();
        int slot = 20;
        for (String name : new String[]{"previous","disabled","next","done","elapsed"}) {
            result = result.append(timed(name,slot++,stamp,guided));
        }
        if (guided) result = result.append(timed("practice",25,stamp,true)).append(timed("pause",26,stamp,true));
        return Book.book(java.util.List.of(result));
    }

    private static Component timed(String name, int slot, int stamp, boolean guided) {
        return art(name,TutorialPlayback.tint(slot,stamp) + (guided ? 0x010000 : 0));
    }

    /** 所有图层都在同一个标题中，按客户端游戏时间平滑移动，不逐刻刷新窗口。 */
    static Component practice(int stamp, int hits, TutorialPractice.Feedback feedback) {
        String[] sprites = {"night", "practice_tray", "practice_board_" + hits,
                "practice_fish", "practice_controls", "practice_mouse",
                "practice_" + feedback.name().toLowerCase(java.util.Locale.ROOT), feedback == TutorialPractice.Feedback.FINISHED ? "practice_finished" : "practice_now",
                feedback == TutorialPractice.Feedback.FINISHED ? "practice_finished" : "practice_guide",
                "practice_exit", "practice_left"};
        Component result = Component.empty();
        for (int i = 0; i < sprites.length; i++)
            result = result.append(art(sprites[i], TutorialPractice.tint(i,stamp)));
        return result;
    }

    // 兼容直接获取独立书本的旧调用方。插件内所有实际入口都由虚拟讲台绑定回调。
    private static ClickEvent<?> legacyAction(String action, int value) {
        return ClickEvent.runCommand(action.equals("done") ? "/cf menu" : COMMAND + action + " " + value);
    }

    private static Component button(Buttons buttons, String text, String action, int value) {
        return glyph(text).clickEvent(buttons.bind(action, value));
    }

    private static Component art(String name, int tint) {
        return Component.object(ObjectContents.sprite(ATLAS, Key.key("cloudx_fishing", "tutorial/" + name)))
                .color(TextColor.color(tint)).shadowColor(ShadowColor.shadowColor(0));
    }

    private static Component glyph(String text) {
        return Component.text(text,TextColor.color(0xffffff)).font(FONT).shadowColor(ShadowColor.shadowColor(0));
    }

    /**
     * 26.3 的书页只按 9 像素行高查找点击事件。按钮跨两行，首行也要覆盖按钮中心。
     * 夜景和前两层各占 8 像素。首行三个热区从 8、44、81 起，行宽 111，保持在 114 以内。
     * 热区局部绑定，避免自动播放的后续图层继承按钮点击动作。
     */
    private static Component header(Component layers, Component previous, Component middle, Component next) {
        var upperLeft = Component.empty().append(layers).append(glyph("\uE010\uE010"))
                .clickEvent(previous.clickEvent());
        return Component.empty().append(art("night",0x19cd90)).append(upperLeft)
                .append(glyph("\uE013")).append(glyph(BOUNDS).clickEvent(middle.clickEvent()))
                .append(glyph("\uE010")).append(glyph(BOUNDS).clickEvent(next.clickEvent()))
                .appendNewline().append(glyph("\uE010")).append(previous).append(glyph("\uE013"))
                .append(middle).append(glyph("\uE013")).append(next);
    }

    private static Component page(int index,int first,Buttons buttons) {
        var previous = index == 0 ? glyph("\uE021") : glyph("\uE020").clickEvent(
                ClickEvent.changePage(Math.floorMod(index - 1 - first,PAGES) + 1));
        var next = index + 1 == PAGES ? glyph("\uE023").clickEvent(buttons.bind("done", index+1))
                : glyph("\uE022").clickEvent(ClickEvent.changePage(Math.floorMod(index + 1 - first,PAGES) + 1));
        var layers = art("labels_" + index,0x19cd91).append(art("lesson_" + index,0x19cd92));
        return header(layers,previous,index == TutorialPractice.PAGE ? button(buttons,"\uE027","practice",index+1)
                : button(buttons,"\uE025","auto",index+1),next);
    }
}
