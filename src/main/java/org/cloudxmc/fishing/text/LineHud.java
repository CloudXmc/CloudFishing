package org.cloudxmc.fishing.text;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import org.cloudxmc.fishing.model.GameState;
import org.cloudxmc.fishing.model.LineMotion;

/** 多层位图共用一个原点。鱼与命中区按实际像素移位，浮标的屏幕投影不参与判定。 */
public final class LineHud {
    private static final Key FONT = Key.key("cloudx_fishing:line");
    private LineHud() {}

    // 每个图层宽 96 像素，加 1 像素字距。平移后先退回原点，再叠下一层。
    private static void layer(StringBuilder out, int glyph, int shift) {
        out.append((char) (0xF100 + shift)).append((char) glyph).append((char) (0xF200 + shift));
    }

    public static Component render(GameState game) {
        var line = game.line();
        var out = new StringBuilder(20);
        layer(out, 0xE000, 0);
        if (!game.landing()) {
            int left = Math.max(0, line.center() - line.radius());
            int right = Math.min(LineMotion.LENGTH, line.center() + line.radius());
            int band = line.used() ? 0xE100 : line.inside() ? 0xE0C0 : 0xE080;
            layer(out, band + right - left, left);
            layer(out, line.inside() && !line.used() ? 0xE002 : 0xE001, line.fish());
        } else {
            layer(out, 0xE003 + (game.age() / 8) % 2, 0);
        }
        layer(out, game.type().equals("iso") ? 0xE010 + game.progress() / 25 : 0xE020 + game.progress() / 5, 0);
        if (game.tension() > 0) layer(out, 0xE040 + (game.tension() + 4) / 5, 0);
        return Component.text(out.toString()).font(FONT).color(NamedTextColor.WHITE)
            .shadowColor(ShadowColor.shadowColor(0));
    }
}
