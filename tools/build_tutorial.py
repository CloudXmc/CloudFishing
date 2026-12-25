"""离线生成全屏教程的夜景、动态精灵和可点击字形。python tools/build_tutorial.py HUD目录 教程目录，需要 Pillow 和 numpy。"""
import json
import tutorial_practice
import math
import random
import re
import sys
import numpy as np
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

hud, dest = map(Path, sys.argv[1:3])
base = Path("resourcepack/assets/cloudx_fishing")
assets = dest / base
textures = assets / "textures/font"
sprites = assets / "textures/gui/sprites/tutorial"
shaders = assets.parent / "minecraft/shaders/core"
for folder in (textures, sprites, shaders, assets/"font"):
    folder.mkdir(exist_ok=True, parents=True)
(dest / "pack.yml").write_text("""# 资源包名称，单行文本。
name: CloudFishing Tutorial
# 作者名称，单行文本。
author: xiaota888
# 资源版本，语义化版本号。
version: 1.5.1
# 命名空间，与教程精灵一致。
namespace: cloudx_fishing
# 内容说明，单行文本。
description: 钓鱼教程、动态聚光灯、操作练习与配乐
""", "utf8")
messages = (Path(__file__).resolve().parents[1] / "src/main/resources/messages.yml").read_text("utf8")
lessons = re.findall(r"^  (?:title|action|detail)-[0-9]: '<(#[a-fA-F0-9]+)>([^']+)'", messages, re.M)
assert len(lessons) == 30
events = re.findall(r"^  '[0-4]': '([^']+)'", messages.split("encounters:\n")[1], re.M)[:5]
waiting = re.search(r"^  waiting: '([^']+)'", messages.split("prompts:\n")[1], re.M)[1]
font_file = "C:/Windows/Fonts/msyhbd.ttc"
gold, mint = "#ffdf93", "#7bf6ce"
tiles = {}
for key in ["line", "cue"]:
    for provider in json.loads((hud / base / ("font/" + key + ".json")).read_text("utf8"))["providers"]:
        if provider["type"] != "bitmap":
            continue
        raw = Image.open(hud / base / "textures" / provider["file"].split(":")[1]).convert("RGBA")
        rows = provider["chars"]
        w, h = raw.width // len(rows[0]), raw.height // len(rows)
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                tile = raw.crop((w*x, h*y, w*x+w, h*y+h))
                tile.putpixel((w-1, 0), (0, 0, 0, 0))
                tiles[key, ord(c)] = tile

def cue(layer,kind,f):
    # 鱼讯文字在原始分辨率下单独画，图标和时钟保留动画。
    if kind < 0:
        layer.alpha_composite(tiles["cue",0xE000+(f//3)%8].resize((34,40),Image.Resampling.NEAREST),(55,35))
        layer.alpha_composite(tiles["cue",0xE010+(f//3)%8].resize((28,40),Image.Resampling.NEAREST),(164,35))
    else:
        layer.alpha_composite(tiles["cue",0xE020+kind].resize((26,30),Image.Resampling.NEAREST),(45,32))
        layer.alpha_composite(tiles["cue",0xE040+20-round(19*f/63)].resize((147,30),Image.Resampling.NEAREST),(49,40))

def draw_hud(layer, page, f, kind):
    if page in (0,7,8):
        cue(layer,kind,f)
        if page==0:return (48,36,195,71)
        if page==7:return (34,33,214,61)
        return (47,61,203,73)
    def add(code,offset=0):
        layer.alpha_composite(tiles["line",code].resize((192,60),Image.Resampling.NEAREST),(28+offset*2,25))
    wave = -math.cos(f*math.pi/32)
    fish = 38+round(wave*23)
    center = 38+round(wave*19)
    used = False
    progress = 11
    tension = 7
    add(0xE000)
    if page==1:
        fish = round(np.interp(f, [0,12,22,31,40,52,63], [13,20,43,57,39,64,15]))
        center = 38
    if page==3:
        # 鱼入区时慢放，到出手的瞬间再恢复速度。
        fish = round(np.interp(f,[0,14,21,29,36,48,63],[6,19,27,30,34,62,72]))
        center = 38
        used = f>=30
        progress = 10 if used else 6
    if page==4:progress = min(20,2+round(f*.35))
    if page==6:
        center = 64 if f<34 else max(13,fish-6)
        tension = round(np.interp(f,[0,31,38,63],[5,19,19,6]))
    if page==9:
        progress,tension = 20,0
        add(0xE003+(f//6)%2)
    else:
        radius = 15 if page==2 else 12
        inside = abs(fish-center)<=radius
        add((0xE100 if used else 0xE0C0 if inside else 0xE080)+2*radius,center-radius)
        add(0xE002 if inside and not used else 0xE001, fish)
    add(0xE010+min(4,(f+8)//15) if page==5 else 0xE020+progress)
    if tension:add(0xE040+tension)
    if page==1:return (31+2*fish,28,66+2*fish,61)
    if page in (2,3):return (43+2*(center-radius),28,54+2*(center+radius),64)
    return {4:(97,64,151,76),5:(97,62,151,78),6:(97,75,151,85),9:(107,29,141,65)}[page]


from functools import lru_cache

@lru_cache(None)
def face(n):
    return ImageFont.truetype(font_file,n)

def entry(key):
    match = re.search(r"^  "+re.escape(key)+r": '<(#[A-Fa-f0-9]+)>([^']+)'",messages.split("\ntutorial:\n")[1],re.M)
    return match[1], match[2]

def label(d,xy,recipe,n,limit):
    tint,words=recipe
    while d.textlength(words,font=face(n))>limit and n>15:n-=1
    d.text(xy,words,font=face(n),fill=tint,anchor="mm")

def write(path,obj):
    path.write_text(json.dumps(obj,separators=(",",":"),ensure_ascii=False),"utf8")

sky = Image.new("RGBA",(248,128),"#0b2030")
d = ImageDraw.Draw(sky)
rng = random.Random(17)
for y in range(24,88):
    t = (y-24)/32 if y<56 else (88-y)/32
    d.line((0,y,247,y),tuple(round(a+(b-a)*t) for a,b in zip((9,26,45),(44,87,105))))
for i in range(64):
    d.point((rng.randrange(248),rng.randrange(25,48)),rng.choice(["#497994","#83acb7"]))
d.ellipse((202,29,214,41),"#83abb5")
d.ellipse((198,27,210,39),"#244660")
for phase,color in [(3,"#25475c"),(8,"#1a394a")]:
    for x in range(248):
        wave = 4*math.cos(x/16+phase)+3*math.sin(x/6+phase)+2*math.cos(x/9)
        y = int(46+phase*.7+wave)
        if y<=56:d.line((x,y,x,56),color)
for left in (True,False):
    for x in range(0,63,4):
        cx = x if left else 247-x
        h = rng.randint(8,20)*(70-x)//70
        for j in range(h):
            a = int(j*.27)
            y = 57-h+j
            d.line((cx-a,y,cx+a,y),"#10283a")
for i in range(156):
    x,y = rng.randrange(247),rng.randrange(58,86)
    d.line((x,y,x+rng.randint(1,12),y),rng.choice(["#25495b","#375f70","#132e44"]))
for j in range(9):
    x = 209+rng.randint(-6,6)
    d.line((x-3,58+j*3,x+4,58+j*3),"#4e7582")
sky=Image.blend(sky,Image.new("RGBA",sky.size,"#031221"),.36)

def scene(page,f,kind):
    layer=Image.new("RGBA",sky.size)
    a,b,c,e=draw_hud(layer,page,f,kind)
    color="#ff846d" if page==6 and 22<=f<48 else mint if page in (2,3,8) else gold
    im=sky.copy()
    focus = Image.new("L",im.size)
    ImageDraw.Draw(focus).rounded_rectangle((a,b,c,e),4,255)
    glow = focus.filter(ImageFilter.GaussianBlur(6))
    # 只恢复目标区域的亮度，外围保留低亮度轮廓，便于辨认位置。
    lit = Image.composite(im,Image.blend(im,Image.new("RGBA",im.size,"#031221"),.09),glow)
    light = Image.new("RGBA",im.size,color)
    pulse = (1+math.cos(f*math.pi/16))/2
    light.putalpha(glow.point(lambda x:x*(.16+.12*pulse)))
    lit.alpha_composite(light)
    dim = Image.new("RGBA",im.size)
    dim.alpha_composite(layer)
    dim.putalpha(layer.getchannel("A").point(lambda x:x*.35))
    lit.alpha_composite(Image.composite(layer,dim,focus))
    d=ImageDraw.Draw(lit)
    d.rounded_rectangle((a,b,c,e),4,outline=color)
    for x,s in ((a,1),(c,-1)):
        d.line((x+4*s,b,x+9*s,b),"#fff7d7")
        d.line((x+4*s,e,x+9*s,e),"#fff7d7")
    # 跟随鱼与绿区的光标；贴近顶边的目标改为侧向指示。
    if b>=38 and page not in (4,5,6,8):
        x=(a+c)//2
        y=b-4-round(2*pulse)
        d.polygon([(x-4,y-4),(x+4,y-4),(x,y)],color)
    else:
        for x,s in ((a,1),(c,-1)):
            x-=s*(4+round(2*pulse))
            y=(b+e)//2
            d.polygon([(x,y),(x-4*s,y-3),(x-4*s,y+3)],color)
    out=lit.crop((0,21,248,89)).resize((496,136),Image.Resampling.NEAREST)
    draw=ImageDraw.Draw(out)
    if page==0:
        label(draw,(250,65),("#fff7d6",re.sub("<[^>]+>","",waiting)),31,142)
    if page in (7,8):
        parts=re.findall(r"<(#[A-Fa-f0-9]+)>([^<]+)",events[kind])
        if page==8: parts=[("#668696",words) for _,words in parts]
        label(draw,(182,49),parts[0],31,67)
        draw.ellipse((222,47,228,53),fill="#a5afad" if page==7 else "#577080")
        label(draw,(299,49),parts[1],31,132)
    return out.convert("RGB")

# 不把汉字和背景一起缩小。三层共用 992×512 的设计坐标。
def labels(page):
    im=Image.new("RGB",(992,512),"#0b2131")
    d=ImageDraw.Draw(im)
    d.rectangle((0,0,991,89),fill="#112f40")
    d.line((0,89,991,89),fill="#355a6b",width=4)
    d.line((0,364,991,364),fill="#355465",width=3)
    d.rounded_rectangle((36,19,121,73),radius=12,fill="#20545a")
    label(d,(79,43),(mint,"%02d"%(page+1)),39,78)
    tint,title=lessons[page*3]
    d.text((149,42),title,font=face(45),fill=tint,anchor="lm")
    for j in range(10):
        x=652+31*j
        d.rounded_rectangle((x,24,x+21,35),radius=4,fill=gold if j==page else mint if j<page else "#375563")
    label(d,(896,59),entry("exit-tip"),25,141)
    label(d,(496,403),lessons[page*3+1],40,933)
    label(d,(496,462),lessons[page*3+2],36,933)
    return im

# 两段按钮共用一个点击事件，字形单段宽度不超过 30，兼容客户端的字宽过滤。
buttons=Image.new("RGBA",(120,640))
for i,k in enumerate(["previous","previous","next","done"]):
    fill,edge=("#15384a","#42788e") if i<2 else ("#10473f","#4cc8a3")
    ink=entry(k+"-button")
    for part in range(2):
        arrow=(part==0)==(i<2)
        w=68 if arrow else 120
        bit=Image.new("RGBA",(w,80))
        d=ImageDraw.Draw(bit)
        d.rounded_rectangle((0,0,w-1,79),radius=12,fill=fill,outline=edge,width=4)
        d.rectangle((w-14 if part==0 else 0,0,w-1 if part==0 else 13,79),fill=edge)
        d.rectangle((w-14 if part==0 else 0,4,w-1 if part==0 else 13,75),fill=fill)
        if arrow:
            x=33
            sign=-1 if i<2 else 1
            points=[(x-12*sign,23),(x+6*sign,40),(x-12*sign,57)] if i!=3 else [(14,41),(29,55),(52,24)]
            d.line(points,ink[0],7,joint="curve")
        else:
            label(d,(60,36),ink,33,110)
        if i==1:
            bit=Image.blend(bit,Image.new("RGBA",bit.size,"#091724"),.58)
        buttons.paste(bit,(0,i*160+part*80))
buttons.save(textures/"tutorial_controls.png")
# 客户端先按文字原始范围分层，再执行着色器。透明像素范围覆盖书页及原版按钮。
bounds=Image.new("RGBA",(29,204))
bounds.putpixel((28,0),(255,255,255,1))
bounds.save(textures/"tutorial_bounds.png")
write(assets/"font/tutorial.json",{"providers":[
    {"type":"bitmap","file":"cloudx_fishing:font/tutorial_bounds.png","height":204,"ascent":25,"chars":["\uE012"]},
    {"type":"space","advances":{"\uE010":7,"\uE011":8}},
    {"type":"bitmap","file":"cloudx_fishing:font/tutorial_controls.png","height":20,"ascent":20,
     "chars":[chr(0xE000+i) for i in (0,4,3,7,1,5,2,6)]}
]})
# 新版使用三枚宽度 30、字距 1 的按钮。保留旧字形，资源热切换期间已打开的书也能继续使用。
player_buttons=Image.new("RGBA",(120,640))
for i,k in enumerate(["previous","previous","next","done","pause","auto","practice"]):
    ink=entry(k+"-button")
    fill,edge=(("#15384a","#42788e") if i<2 else
               ("#10473f","#4cc8a3") if i<4 else ("#3a3427","#c6a05d"))
    bit=Image.new("RGBA",(120,80))
    d=ImageDraw.Draw(bit)
    d.rounded_rectangle((0,0,119,79),radius=12,fill=fill,outline=edge,width=4)
    label(d,(60,36),ink,32,108)
    if i==1:
        bit=Image.blend(bit,Image.new("RGBA",bit.size,"#091724"),.55)
    if i in (4,6):
        bit.save(sprites/(k+".png"))
    player_buttons.paste(bit,(0,(7 if i==6 else i)*80))
    if i<4:
        bit.save(sprites/(["previous","disabled","next","done"][i]+".png"))
# 原版字形宽度由最后一个非空列决定。透明按钮也必须拥有完整命中区域。
player_buttons.paste((255,255,255,1),(0,480,120,560))
player_buttons.save(textures/"tutorial_player.png")
Image.new("RGB",(8,8),mint).save(sprites/"elapsed.png")
providers=json.loads((assets/"font/tutorial.json").read_text("utf8"))["providers"]
providers[1]["advances"]["\uE013"]=6
providers.append({"type":"bitmap","file":"cloudx_fishing:font/tutorial_player.png",
                  "height":20,"ascent":20,"chars":[chr(0xE020+i) for i in range(8)]})
write(assets/"font/tutorial.json",{"providers":providers})
bg=Image.new("RGB",(320,180),"#061421")
d=ImageDraw.Draw(bg)
for y in range(180):
    glow=math.sin(y*math.pi/180)**2
    d.line((0,y,319,y),fill=(5+int(4*glow),17+int(21*glow),29+int(26*glow)))
for i in range(155):
    d.point((rng.randrange(320),rng.randrange(180)),rng.choice(["#163345","#284959","#385e69"]))
bg.save(sprites/"night.png")
# 26.3 客户端按每帧两刻循环，只上传当前图集区域。所有课均无需逐刻发送网络包。
for i in range(10):
    title=labels(i)
    title.save(sprites/("labels_%d.png"%i))
    count=80 if i==7 else 40
    strip=Image.new("RGB",(496*4,136*(count//4)))
    for n in range(count):
        kind=(n//16 if i==7 else 2 if i==8 else -1)
        f=round(63*(n%16)/15) if i==7 else round(63*n/39)
        frame=scene(i,f,kind)
        strip.paste(frame,(496*(n%4),136*(n//4)))
    name="lesson_%d.png"%i
    strip.save(sprites/name)
    write(sprites/(name+".mcmeta"),{"animation":{"frametime":2,"width":496,"height":136}})
(shaders/"text.vsh").write_bytes(Path(__file__).with_name("tutorial_text.vsh").read_bytes())

tutorial_practice.render(sprites,tiles,sky,entry,label,face)
# 只从已选定的现有音源转码，重建画面不改动原有声音文件。
if len(sys.argv) > 3:
    import subprocess
    sound_root=assets.parent/"cloudx_fishing_tutorial"
    song=sound_root/"sounds/tutorial/starlit_cove.ogg"
    song.parent.mkdir(parents=True,exist_ok=True)
    subprocess.run(["ffmpeg","-loglevel","error","-y","-i",sys.argv[3],"-vn",
                    "-c:a","libvorbis","-q:a","6",str(song)],check=True)
    write(sound_root/"sounds.json",{"starlit_cove":{"sounds":[
        {"name":"cloudx_fishing_tutorial:tutorial/starlit_cove","stream":True}]}})
