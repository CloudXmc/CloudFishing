"""生成等待和途中提示字体。用法为 python tools/build_cue_hud.py HUD包目录 [预览路径] [背景截图]。"""
import json
import re
import sys
from pathlib import Path
from hud_alignment import align_hanzi
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageColor

root = Path(sys.argv[1])
base = root / "resourcepack/assets/cloudx_fishing"
textures = base / "textures/font"
messages = (Path(__file__).resolve().parents[1] / "src/main/resources/messages.yml").read_text("utf-8")
events = re.findall(r"^  '[0-4]': '([^']+)'", messages.split("encounters:\n")[1], re.M)[:5]
waiting = re.search(r"^  waiting: '([^']+)'", messages.split("prompts:\n")[1], re.M)[1]
assert len(events) == 5
labels = [waiting] + events
colors = [re.search(r"<(#[a-fA-F0-9]+)>", s)[1] for s in labels]
plain = [re.sub(r"<[^>]+>", "", s) for s in labels]
providers = [{"type": "space", "advances": {chr(0xF000): -53, chr(0xF001): 3, " ": 2}}]
frames = {}
ink = "#102331"
cream = "#fff2d1"


def register(name, tiles, columns, scale=1):
    w, h = next(iter(tiles.values())).size
    keys = list(tiles)
    rows = [keys[i:i+columns] for i in range(0, len(keys), columns)]
    sheet = Image.new("RGBA", (w * columns, h * len(rows)))
    for i, code in enumerate(keys):
        tile = tiles[code]
        assert tile.size == (w, h)
        tile.putpixel((w-1, 0), (255, 255, 255, 1))
        sheet.paste(tile, (i % columns*w, i // columns*h))
        frames[code] = tile.resize((w*3//scale, h*3//scale), Image.Resampling.NEAREST)
    sheet.save(textures / (name + ".png"))
    providers.append({"type": "bitmap", "file": "cloudx_fishing:font/" + name + ".png",
                      "height": 10, "ascent": 8,
                      "chars": ["".join(map(chr, row)).ljust(columns, "\0") for row in rows]})


def outlined(im):
    border = Image.new("RGBA", im.size, ink)
    border.putalpha(im.getchannel("A").filter(ImageFilter.MaxFilter(3)))
    border.alpha_composite(im)
    return border


# 从实际搏鱼图层中取鱼，同一色板和轮廓。尾鳍、鱼身和末尾的三个水泡独立运动。
bitmap = json.loads((base / "font/line.json").read_text("utf-8"))["providers"][1]
idx = "".join(bitmap["chars"]).index(chr(0xE001))
x, y = idx % 9 * 96 + 4, idx // 9 * 30 + 8
fish = Image.open(textures / "line.png").convert("RGBA").crop((x, y, x+13, y+8))
icons, bubbles, timers = {}, {}, {}
for i in range(8):
    tile = Image.new("RGBA", (17, 20))
    dx, dy = [0, 1, 1, 2, 2, 1, 1, 0][i], [0, 0, -1, -1, 0, 0, 1, 1][i]
    tile.alpha_composite(fish.crop((0, 0, 3, 8)), (dx, 5 + dy + (i % 3 - 1)))
    tile.alpha_composite(fish.crop((3, 0, 13, 8)), (dx + 3, 5 + dy))
    icons[0xE000+i] = tile
    im = Image.new("RGBA", (14, 20))
    d = ImageDraw.Draw(im)
    for n in range(3):
        a = (i - 2*n) % 8
        x, y = 2 + 4*n, 11 - [0, 1, 2, 1, 0, 0, 0, 0][a]
        d.rectangle((x, y, x+1, y+1), "#fff4bd" if a in [1, 2, 3] else "#8db9bf")
    bubbles[0xE010+i] = outlined(im)

for k in range(5):
    im = Image.new("RGBA", (17, 20))
    d = ImageDraw.Draw(im)
    fg = colors[k+1]
    if k in (0, 3):
        def row(y):
            return y if k == 0 else 17-y
        for i in range(5):
            d.line((7-i, row(3+i), 8+i, row(3+i)), fg)
        d.rectangle((6, min(row(8), row(12)), 9, max(row(8), row(12))), fg)
        d.line((5, row(14), 10, row(14)), cream)
        d.line((7, row(4), 7, row(10)), cream)
    elif k == 1:
        for x in (3, 10):
            d.rectangle((x, 4, x+2, 11), fg)
            d.line((x, 4, x+2, 4), cream)
        d.line((4, 14, 11, 14), cream)
    elif k == 2:
        d.rounded_rectangle((3, 3, 12, 14), 3, cream)
        d.line((3, 8, 12, 8), ink)
        d.line((7, 3, 7, 8), ink)
        d.rectangle((8, 3, 11, 7), "#ff9c28")
        d.line((12, 5, 12, 7), fg)
        d.point((14, 2), fg)
    else:
        d.rectangle((2, 8, 13, 9), cream)
        for i in range(4):
            d.line((1+i, 8-i, 1+i, 9+i), fg)
            d.line((14-i, 8-i, 14-i, 9+i), fg)
    icons[0xE020+k] = outlined(im)

for n in range(21):
    im = Image.new("RGBA", (98, 20))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((2, 17, 97, 19), 1, "#0d283ada")
    if n:
        end = 3 + round(n * 92 / 20)
        d.line((4, 18, end, 18), "#ff805e" if n <= 5 else "#ffd47c" if n <= 10 else "#79ebbc")
        d.point((end, 18), "#fffee0")
    timers[0xE040+n] = im
register("cue_icon", icons, 8)
register("cue_bubbles", bubbles, 8)
register("cue_clock", timers, 3)

# 中文使用 3 倍采样和深蓝轮廓，避免原版阴影与水面反光重叠。
face = ImageFont.truetype("C:/Windows/Fonts/msyhbd.ttc", 30)
letters = {}
for c in sorted(set("".join(plain))):
    w = 5 if c == "·" else 12
    tile = Image.new("RGBA", (3*w, 60))
    d = ImageDraw.Draw(tile)
    l, t, r, b = d.textbbox((0, 0), c, font=face)
    d.text(((w*3-l-r)//2, (54-t-b)//2), c, "white", font=face, stroke_width=2, stroke_fill="#192935")
    letters[ord(c)] = align_hanzi(tile, c, 27)
register("cue_letters", {k:v for k,v in letters.items() if v.width==36}, 8, 3)
register("cue_dot", {k:v for k,v in letters.items() if v.width==15}, 1, 3)
providers.append({"type": "reference", "id": "minecraft:default"})
(base / "font/cue.json").write_text(json.dumps({"providers":providers}, ensure_ascii=False, indent=2), "utf-8")
pack = root / "pack.yml"
s = re.sub(r"(?m)^version: .*", "version: 1.9.0", pack.read_text("utf-8"))
pack.write_text(re.sub(r"(?m)^description: .*", "description: 准星下方鱼讯与五种事件倒计时、横向搏鱼、描边标题与原有动作音效", s), "utf-8")
if len(sys.argv) > 2:
    view = Image.new("RGBA", (390, 480), "#375971")
    if len(sys.argv) > 3:
        bg = Image.open(sys.argv[3]).convert("RGBA").crop((680, 657, 1110, 1157))
        view = bg.resize(view.size)
    for i, label in enumerate(plain):
        layer = Image.new("RGBA", (350, 60))
        if i:
            layer.alpha_composite(frames[0xE040 + [0, 19, 15, 10, 6, 4][i]], (18, 0))
        layer.alpha_composite(frames[0xE020+i-1 if i else 0xE002], (0, 0))
        x = 60
        for n, c in enumerate(label):
            tile = frames[ord(c)].copy()
            color = ImageColor.getrgb(cream if n >= 2 else colors[i])
            from PIL import ImageChops
            tile = ImageChops.multiply(tile, Image.new("RGBA", tile.size, color+(255,)))
            layer.alpha_composite(tile, (x, 0))
            x += (int(tile.width/6+.5)+1)*6
        if not i:
            layer.alpha_composite(frames[0xE012], (x, 0))
            x += 48
        print(label, x)
        view.alpha_composite(layer, (195-x//2, 9+80*i))
    view.convert("RGB").save(sys.argv[2])
