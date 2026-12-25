"""生成独立的竿身、握把、纺车轮与绕线材质。离线使用 Pillow 与 NumPy。"""
import math
import numpy as np
from PIL import Image, ImageDraw, ImageColor

# 金属饰圈、高光下漆色、涂装阴影
FINISH = {
    "platinum": ("#c3d2db", "#668294", "#23313e"),
    "gold": ("#f7be52", "#af5c30", "#482317"),
    "diamond": ("#5be3fa", "#0988a4", "#09324c"),
    "alloy": ("#df7440", "#555e62", "#232329"),
    "crystal": ("#d1a5fe", "#8450bd", "#321e55"),
}
KINDS = ["lure", "pole", "iso", "surf", "fly"]
NAMES = ["carbon", "paint", "metal", "bright", "rubber", "cork", "cable", "copper",
         "wrap", "steel", "bamboo", "red", "line", "white", "black", "thread"]


def uv(name):
    i = NAMES.index(name)
    # 色块四周留出一个像素，避免采样时串色。
    u, v = (i % 8) * 32, (i // 8) * 128
    return [(u + 1)/16, (v + 1)/16, (u + 31)/16, (v + 110)/16]


def metal_atlas(kind, tier):
    accent, paint, shade = FINISH[tier]
    wire = {"lure":"#96bf55", "pole":"#d5b680", "iso":"#e7bb62",
            "surf":"#428fa1", "fly":"#fd9137"}[kind]
    colors = ["#252f40", paint, accent, "#dbdfe2", "#2f3234", "#edbb80", wire, "#b26031",
              shade, "#9caab9", "#bc7936", "#ff4525", "#acbfba", "#eee5c2", "#12191e", accent]
    board = Image.new("RGBA", (256, 256))
    rng = np.random.default_rng(314 + KINDS.index(kind))
    yy, xx = np.mgrid[0:128, 0:32]
    u = xx/31
    side = .32 + .62*np.sin(np.pi*u)**.55
    chrome = np.interp(u, [0,.08,.21,.30,.37,.52,.62,.81,.94,1],
                        [.31,.7,.51,1.03,1.14,.73,.38,.68,.3,.18])
    for i, (name, color) in enumerate(zip(NAMES, colors)):
        base = np.array(ImageColor.getrgb(color))
        noise = rng.normal(0, 1, yy.shape)
        spec = np.exp(-((u-.33)/.035)**2)
        if name in ("metal","bright","steel","copper","red","white"):
            light = chrome + .023*noise
            shine = 65*spec + 19*np.exp(-((u-.78)/.04)**2)
        elif name == "cork":
            light = side + noise*.046 + rng.normal(0,.036,(128,1))
            light[yy % 16 == 0] *= .76
            for _ in range(85):
                y,x=rng.integers(0,126),rng.integers(1,29)
                light[y:y+rng.integers(1,3),x:x+rng.integers(1,6)] *= rng.uniform(.37,.75)
            shine = np.zeros_like(u)
        elif name in ("carbon", "paint", "bamboo"):
            # 竿身使用连续烤漆反射，避免纺织网格和重复短纹。
            pattern = 0
            if name == "bamboo":
                pattern = rng.normal(.05,.048,(1,32))
            light = side + pattern + noise*.011
            shine = 19*np.exp(-((u-.34)/.18)**2) + 25*spec
        else:
            light = side + noise*.023
            if name in ("wrap","rubber"):
                light = side + noise*.025
            if name=="cable":
                light[((yy+xx//9)%4)==0] *= .61
            if name=="line":
                light = .95 + .05*np.cos(yy/9)
            shine = 8*spec
        rgb = np.clip(base * light[..., None]+np.asarray(shine)[..., None],0,255).astype('uint8')
        board.paste(Image.fromarray(rgb), ((i%8)*32, (i//8)*128))
    # 底部十六像素存放按周向展开的八块竿身截面，每块单独取样。
    for i,col in enumerate(["#172235",paint,"#e7c486","#b57939"]):
        base = np.array(ImageColor.getrgb(col))
        u = np.linspace(0,1,256)
        brightness = np.interp(u,[0,.07,.13,.23,.31,.42,.55,.62,.75,.82,.89,.94,1],
                               [.72,.47,.28,.18,.48,.27,.39,.53,.24,.33,.68,.88,.72])
        spec = sum(amp*np.exp(-((u-pos)/width)**2) for amp,pos,width in
                   [(112,.854,.014),(49,.88,.054),(54,.041,.018),(138,.594,.014),(85,.365,.025)])
        rgb = np.clip(base*brightness[:,None]+spec[:,None]*np.array([.91,.97,1]),0,255).astype("uint8")
        board.paste(Image.fromarray(np.repeat(rgb[None,:,:],4,axis=0)),(0,240+i*4))
    return board
