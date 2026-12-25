"""使用 Pillow 离线构建钓鱼主副标题。参数为 CE 的 cloudx_fishing_hud 目录副本。"""
import json
import math
import re
import sys
from pathlib import Path
from hud_alignment import align_hanzi
from PIL import Image, ImageDraw, ImageFont

root = Path(sys.argv[1])
assets = root / "resourcepack/assets/cloudx_fishing"
resources = Path(__file__).resolve().parents[1] / "src/main/resources"
messages = (resources / "messages.yml").read_text("utf-8").split("\nprompts:\n", 1)[1]
pools = (resources / "pools.yml").read_text("utf-8")
names = re.findall(r"^      # (.+?) / [^/]+?。$", pools, re.M)
assert len(names) == 1000
values = re.findall(r"^  [\w-]+: '(.+)'$", messages, re.M)
labels = re.sub(r"<[^>]*>", "", "".join(values))
letters = set("".join(names) + labels + "⭑⭒↑↓↔…" + "".join(chr(i) for i in range(33, 127)))
letters = sorted(c for c in letters if not c.isspace())
columns, cell = 20, 36
face = ImageFont.truetype("C:/Windows/Fonts/msyhbd.ttc", 30)
sheet = Image.new("RGBA", (columns * cell, math.ceil(len(letters) / columns) * cell))
border = "#192935"


def glyph(c):
    # 和快捷栏提示使用同一套粗体与深蓝轮廓。星级和方向图标独立描绘，避免系统缺字。
    tile = Image.new("RGBA", (cell, cell))
    d = ImageDraw.Draw(tile)
    if c in "⭑⭒":
        points = []
        for i in range(10):
            angle = i * math.pi / 5
            radius = 15 if i % 2 == 0 else 7
            points.append((16 + round(radius * math.sin(angle)), 18 - round(radius * math.cos(angle))))
        d.polygon(points, "white" if c == "⭑" else border)
        d.line(points + [points[0]], border if c == "⭑" else "white", 3, joint="curve")
    elif c in "↑↓↔":
        if c == "↔":
            paths = [[(3, 18), (29, 18)], [(11, 10), (3, 18), (11, 26)], [(21, 10), (29, 18), (21, 26)]]
        else:
            paths = [[(16, 30), (16, 6)], [(6, 16), (16, 6), (26, 16)]]
        for color, width in [(border, 8), ("white", 4)]:
            for path in paths:
                d.line(path, color, width, joint="curve")
        if c == "↓":
            tile = tile.transpose(Image.Transpose.FLIP_TOP_BOTTOM)
    else:
        # 拉丁字母、数字、小数点按同一基线排版。全角逗号和感叹号压缩空白。
        mark = {"，": ",", "！": "!"}.get(c, c)
        left, top, right, bottom = d.textbbox((0, 0), mark, font=face)
        y = (cell - top - bottom) // 2
        if mark.isascii() or mark in "·…":
            y = 27 - face.getmetrics()[0]
        d.text((2 - left, y), mark, font=face, fill="white", stroke_width=2, stroke_fill=border)
    bbox = tile.getchannel("A").getbbox()
    assert bbox and bbox[2] > 3 and bbox[3] > 4, repr(c)
    return align_hanzi(tile, c, 18)


for i, c in enumerate(letters):
    sheet.paste(glyph(c), (i % columns * cell, i // columns * cell))
sheet.save(assets / "textures/font/prompt_small.png")
rows = ["".join(letters[n:n + columns]).ljust(columns, "\0") for n in range(0, len(letters), columns)]
# 原版主标题放大四倍，副标题放大两倍。独立调整字号，复用同一张材质。
for name, height in [("prompt_small", 6), ("prompt_title", 4)]:
    data = {"providers": [
        {"type": "space", "advances": {" ": 2}},
        {"type": "bitmap", "file": "cloudx_fishing:font/prompt_small.png",
         "height": height, "ascent": height, "chars": rows},
        {"type": "reference", "id": "minecraft:default"}]}
    (assets / ("font/" + name + ".json")).write_text(json.dumps(data, ensure_ascii=False, indent=2), "utf-8")
meta = root / "pack.yml"
s = re.sub(r"(?m)^version: .*", "version: 1.8.1", meta.read_text("utf-8"))
meta.write_text(re.sub(r"(?m)^description: .*", "description: 动态鱼讯、横向搏鱼、事件倒计时、描边操作提示与钓获标题、原有动作音效", s), "utf-8")
print(len(letters), "glyphs for", len(names), "fish")
