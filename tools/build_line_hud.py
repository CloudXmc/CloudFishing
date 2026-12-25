"""用 Pillow 为已有的 CE HUD 包生成横向鱼线。参数为 HUD 包的副本目录。"""
import json
import re
import sys
from pathlib import Path
from PIL import Image, ImageDraw

root = Path(sys.argv[1])
assets = root / "resourcepack/assets/cloudx_fishing"
font = assets / "font"
textures = assets / "textures/font"
ink = "#312434"
cream = "#fff2b1"
deep = "#142937"
width, height = 96, 30
glyphs = {}


def write(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", "utf-8")


def canvas(code):
    im = Image.new("RGBA", (width, height))
    # 位图字体按最右非透明列加字距。此定位点低于游戏片元显示阈值。
    im.putpixel((95, 0), (255, 255, 255, 1))
    glyphs[code] = im
    return ImageDraw.Draw(im)


def draw_line():
    d = canvas(0xE000)
    d.rectangle((6, 11, 90, 13), "#0e2734c0")
    d.line((6, 12, 90, 12), "#d9f2dabb")
    for x in range(8, 89, 10):
        d.line((x, 10, x, 14), deep)
        d.line((x, 11, x, 13), cream)
    for frame in range(2):
        d = canvas(0xE001 + frame)
        fish = [
            ".....###.....",
            "....#oo####..",
            "##.##ywwyyy#.",
            "#o#oyyywy#yo#",
            "#yyoyyoyyyyo#",
            "#o#ooooowww#.",
            "##.##rr####..",
            ".....##......",
        ]
        colors = {"#": ink, "o": "#ff9034", "y": "#ffcc52", "w": "#fff8cc", "r": "#d34a2c"}
        for y, row in enumerate(fish):
            for x, c in enumerate(row):
                if c in colors:
                    d.point((4 + x, 8 + y), colors[c])
        if frame:
            d.line((8, 4, 12, 4), cream)
            d.line((10, 2, 10, 6), cream)
            d.point((14, 2), "#ffc356")
        d = canvas(0xE003 + frame)
        y = 7 - frame * 2
        for color, weight in ((deep, 3), ("#fff8dc", 1)):
            d.line([(44, y + 4), (48, y), (52, y + 4)], color, weight)
            d.line((48, y, 48, y + 9), color, weight)


def draw_progress():
    for count in range(5):
        d = canvas(0xE010 + count)
        for n in range(4):
            x = 39 + 6 * n
            for dy in range(-2, 3):
                d.line((x - 2 + abs(dy), 22 + dy, x + 2 - abs(dy), 22 + dy), ink)
            tint = "#ffca55" if n < count else "#52646a"
            d.line((x - 1, 22, x + 1, 22), tint)
            d.line((x, 21, x, 23), tint)
            if n < count:
                d.point((x, 21), "#fffad5")
    for n in range(21):
        d = canvas(0xE020 + n)
        d.rectangle((37, 21, 58, 23), deep)
        if n:
            d.line((38, 22, 37 + n, 22), cream)
            d = canvas(0xE040 + n)
            d.rectangle((38, 27, 57, 28), "#101820cc")
            d.line((38, 27, 37 + n, 27), "#ff6349" if n >= 15 else "#ffb668")


def draw_targets():
    for code, bg, fg in [(0xE080, "#24613fe0", "#69eb99"),
                         (0xE0C0, "#237645ed", "#adff94"),
                         (0xE100, "#425653cc", "#99a8a6")]:
        for span in range(37):
            d = canvas(code + span)
            right = 10 + span
            d.rectangle((10, 9, right, 15), bg)
            d.rectangle((10, 11, right, 13), fg)
            for x, toward in [(10, 1), (right, -1)]:
                d.line((x, 7, x, 17), fg)
                for y in [7, 17]:
                    d.line((x, y, x + toward * min(3, span), y), fg)


def save_font():
    # 与 LineHud.layer 保持一致，图层净位移为零。
    offsets = {chr(0xF100 + n): n - 48 for n in range(77)}
    offsets.update({chr(0xF200 + n): -49 - n for n in range(77)})
    assert all(offsets[chr(0xF100+n)] + 97 + offsets[chr(0xF200+n)] == 0 for n in range(77))
    codes = sorted(glyphs)
    assert len(codes) == 162
    sheet = Image.new("RGBA", (9 * width, 18 * height))
    for i, code in enumerate(codes):
        assert glyphs[code].getchannel("A").getbbox()[2] == width
        sheet.paste(glyphs[code], (i % 9 * width, i // 9 * height))
    sheet.save(textures / "line.png")
    rows = ["".join(map(chr, codes[n:n+9])) for n in range(0, len(codes), 9)]
    write(font / "line.json", {"providers": [
        {"type": "space", "advances": offsets},
        {"type": "bitmap", "file": "cloudx_fishing:font/line.png",
         "height": height, "ascent": 9, "chars": rows}]})
    hud = json.loads((font / "hud.json").read_text("utf-8"))
    hud["providers"][0]["advances"].update({chr(0xF007+i): v for i, v in enumerate((-40, 40, -12, 12))})
    write(font / "hud.json", hud)


draw_line()
draw_progress()
draw_targets()
save_font()
meta = root / "pack.yml"
s = meta.read_text("utf-8").replace("version: 1.5.0", "version: 1.6.0")
meta.write_text(re.sub(r"(?m)^description: .*", "description: 横向鱼线、动态绿区、矶钓四颗菱形、浮漂动画与原有动作音效", s), "utf-8")
if len(sys.argv) > 2:
    preview = Image.new("RGBA", (120, 136), "#375b71")
    for i, (code, shift, fish, meter) in enumerate([(0xE096, 23, 13, 0xE010),
            (0xE0D0, 32, 40, 0xE013), (0xE110, 28, 66, 0xE02A), (0xE003, 0, None, 0xE014)]):
        y = 34 * i + 2
        for icon, off in [(0xE000, 0), (code, shift), (0xE002 if i == 1 else 0xE001, fish),
                          (meter, 0), (0xE050, 0 if i == 2 else None)]:
            if off is not None:
                preview.alpha_composite(glyphs[icon], (12 + off, y))
    preview.resize((600, 680), Image.Resampling.NEAREST).save(sys.argv[2])
