"""统一标题、等待和事件的汉字字面。只在离线制作资源包时运行。"""
from PIL import Image, ImageDraw, ImageFont

# 在高分辨率下取实际笔画的边界，规避字体行高、字距和底部留白的差异。
FACE = ImageFont.truetype("C:/Windows/Fonts/msyhbd.ttc", 120)


def align_hanzi(tile, char, middle):
    if not "\u4e00" <= char <= "\u9fff":
        return align_symbol(tile, char)
    old = tile.getchannel("A").getbbox()
    width = old[2] - old[0]
    # 原字宽决定游戏中的字距，只统一纵向。单横保持自身粗细，中心对准字面中线。
    height = 8 if char == "一" else 32
    src = Image.new("RGBA", (192, 192))
    d = ImageDraw.Draw(src)
    d.text((96, 96), char, anchor="mm", font=FACE, fill="white",
           stroke_width=8, stroke_fill="#192935")
    src = src.crop(src.getchannel("A").getbbox()).resize((width, height), Image.Resampling.LANCZOS)
    result = Image.new("RGBA", tile.size)
    result.paste(src, (old[0], middle - height // 2))
    # 同时检查边缘透明度与实际可见像素，避免游戏的透明片元裁剪改变基线。
    for threshold in (26, 128):
        box = result.getchannel("A").point(lambda a: 255 if a >= threshold else 0).getbbox()
        assert (box[1], box[3]) == (middle - height // 2, middle + height // 2), (char, box)
    return result


def align_symbol(tile, char):
    # 数字和单位共享基线，为 g 的下伸部保留空间。句读保持原有语义位置。
    if char in "0123456789k!！":
        top, bottom = 4, 31
    elif char in "cm":
        top, bottom = 10, 31
    elif char == "g":
        top, bottom = 10, 35
    elif char in ",，":
        top, bottom = 23, 35
    elif char == ".":
        top, bottom = 22, 31
    elif char in "⭑⭒↑↓↔·":
        left, y, right, y2 = tile.getchannel("A").getbbox()
        top = (tile.height - (y2 - y)) // 2 if tile.height == 36 else 27 - (y2 - y) // 2
        bottom = top + y2 - y
    else:
        return tile
    if char in "kgcm0123456789!！,，.":
        # 重新绘制，避免直接使用超出原有小字格的下伸部分。
        src = Image.new("RGBA", (200, 200))
        mark = {"，": ",", "！": "!"}.get(char, char)
        ImageDraw.Draw(src).text((100, 100), mark, font=FACE, anchor="mm", fill="white",
                                 stroke_width=8, stroke_fill="#192935")
    else:
        src = tile
    left, _, right, _ = tile.getchannel("A").getbbox()
    crop = src.crop(src.getchannel("A").getbbox())
    result = Image.new("RGBA", tile.size)
    result.paste(crop.resize((right-left, bottom-top), Image.Resampling.LANCZOS), (left, top))
    return result
