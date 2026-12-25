"""物品栏专用插画。按 48px 背包格绘制，线轮直径约为竿长的六分之一。"""
import math
from PIL import Image, ImageDraw
from rod_materials import FINISH


def icon(kind, tier, cast):
    accent, paint, shade = FINISH[tier]
    m=6
    im=Image.new("RGBA",(48*m,48*m))
    draw=ImageDraw.Draw(im)
    ink,white,steel="#101621","#fff9e1","#92a8ba"
    warm,red="#ffbc64","#ff5430"
    def line(a,b,w,color):
        draw.line(tuple(round((c+.5)*m) for c in (*a,*b)),color,round(w*m))
    def dot(x,y,r,c):
        draw.ellipse(tuple(round((v+.5)*m) for v in [x-r,y-r,x+r,y+r]),fill=c)
    def rod(start,end,w,c,off=0):
        line((start+off,47-start+off),(end+off,47-end+off),w,c)
    def ring(x,y,r):
        for s,c in [(1,ink),(.8,accent),(.57,shade),(.30,white),(.145,ink)]:
            dot(x,y,s*r,c)
        dot(x-.42*r,y-.48*r,.54,white)
    # 用向外弯的细线留出负空间，吊坠的比例按实际挂具缩小。
    if not cast:
        line((44,3),(40,21),1.44,ink)
        line((44,3),(40,21),.65,"#f5e6c8")
        line((40,20),(39,25),1.15,ink)
        line((39,25),(37,24),1,ink)
        line((37,24),(37,23),1,ink)
        if kind=="fly":
            line((38,16),(41,22),2.6,ink)
            line((43,16),(40,21),2.4,ink)
            line((38,16),(41,22),1.1,warm)
            line((43,16),(40,21),1.1,white)
            dot(40,21,1.45,red)
        elif kind=="lure":
            line((41.4,15),(39.5,22),4.1,ink)
            line((41.4,15),(39.5,22),2.5,accent)
            dot(41,16,.66,ink)
            line((40,17),(39,20),.7,white)
        else:
            line((41.6,13),(39.7,23),1.9,ink)
            line((41.6,13),(40.7,17),1.15,red)
            line((41,17),(40,21),3.9,ink)
            line((41,17),(40,21),2.5,white)
            line((40.5,19),(40,21),2.5,red)
    end=(46,6) if cast else (45,2)
    line((25,22),(36,10),3.6,ink)
    line((36,10),end,2.55,ink)
    line((36,10),end,1.05,accent)
    line((25,22),(36,10),1.94,accent)
    line((25,22),(36,10),.6,white)
    rod(2,27,4.8,ink)
    rod(9,27,3.1,paint)
    rod(10,27,1.6,accent,-.45)
    rod(11,23,.6,white,-.72)
    if kind=="pole":
        rod(16,23,2.7,warm)
        rod(16,23,.9,white,-.5)
    for x in (15,25,34):
        y=47-x if x!=34 else 12
        line((x-1.85,y-1.85),(x+1.85,y+1.85),2.1,ink)
        line((x-1.25,y-1.25),(x+1.25,y+1.25),.85,white)
    rod(2,12,6,ink)
    rod(2.8,11.6,4.1,"#af6738" if kind in ("pole","fly","lure") else "#425267")
    rod(3.7,11,2,warm if kind in ("pole","fly","lure") else steel,-.52)
    for x in (3,10,12):
        rod(x,x+.78,4.6,accent if x!=10 else ink)
    if kind=="lure":
        ring(9,31,4.45)
        line((4,30),(12,33),1.65,ink)
        line((4,30),(12,33),.72,white)
        for x,y in [(4,30),(12,33)]:dot(x,y,1.45,ink)
    elif kind=="fly":
        ring(12,41,4.97)
        for n in range(6):
            dot(12+2.84*math.cos(n*math.pi/3),41+2.84*math.sin(n*math.pi/3),.7,ink)
        dot(14,42,1.05,warm)
    elif kind in ("iso","surf"):
        x,y=(21,34) if kind=="surf" else (19,35)
        line((x-7,y-1),(x-3,y+4),2.35,ink)
        line((x-7,y-1),(x-3,y+4),.94,steel)
        ring(x-2,y+4,3.5)
        w=4 if kind=="surf" else 3.1
        for offset,length,width,col in [(0,w,6.7,ink),(0,w-.9,4.3,"#6cedf2" if kind=="surf" else warm),(-2.2,w-.4,.9,white),(2.2,w-.4,.9,accent)]:
            line((x-length+.6*offset,y-.75*offset-.6*length),(x+length+.6*offset,y-.75*offset+.6*length),width,col)
        line((x-2,y+4),(x+3,y+7),1.65,ink)
        line((x-2,y+4),(x+3,y+7),.7,white)
        dot(x+3,y+7,1.4,ink)
    im=im.resize((48,48),Image.Resampling.LANCZOS)
    im.putalpha(im.getchannel("A").point(lambda v:255 if v>90 else 0))
    return im
