"""生成仅供两个 ItemDisplay 使用的线和浮漂。局部 Y 从竿尖指向浮漂。"""
import json
import math
from PIL import Image, ImageDraw


def build_line(assets):
    for folder in ("items","models/item","textures/item"):
        (assets/folder).mkdir(parents=True,exist_ok=True)
    atlas=Image.new("RGB",(64,16))
    for i,color in enumerate(("#afc8bc","#f13d21","#fffbe1","#263340")):
        ImageDraw.Draw(atlas).rectangle((i*16,0,i*16+15,15),fill=color)
    atlas.save(assets/"textures/item/leader.png")

    def box(x,y,w,h,d,color,angle=0,axis="z"):
        face={"texture":"#skin","uv":[4*color+.5,.5,4*color+3.5,3.5]}
        e={"from":[x-w/2,y-h/2,8-d/2],"to":[x+w/2,y+h/2,8+d/2],
           "faces":{k:face for k in ["up","down","west","east","north","south"]}}
        if angle:
            e["rotation"]={"angle":angle,"origin":[x,y,8],"axis":axis}
        return e

    def save(name,pieces):
        path="cloudx_fishing:item/"+name
        model={"ambientocclusion":False,"display":{"fixed":{"scale":[1,1,1]}},"textures":{"skin":"cloudx_fishing:item/leader","particle":"#skin"},
               "elements":pieces}
        (assets/f"models/item/{name}.json").write_text(json.dumps(model),"utf8")
        (assets/f"items/{name}.json").write_text(json.dumps({"model":{"type":"minecraft:model","model":path}}),"utf8")

    # 客户端绘制展示物品时绕 Y 轴旋转 180 度，局部负 X 经变换后朝向重力。
    def node(t):
        return 8-4*t*(1-t),8+16*t
    for name,diameter in (("leader",.071),("leader_taut",.145)):
        pieces=[]
        for i in range(16):
            x,y=node(i/16)
            u,v=node((i+1)/16)
            pieces.append(box((x+u)/2,(y+v)/2,diameter,math.hypot(u-x,v-y)+.017,1,0,
                              math.degrees(math.atan2(x-u,v-y))))
        save(name,pieces)
    pieces=[]
    for y,h,w,c in [(7.1,2,.26,1),(5.7,.8,.29,2),(5,.61,.29,3),(4.3,.8,.92,1),
                     (3.32,1.17,1.23,2),(2.42,.64,.94,3),(1.43,1.36,.25,3)]:
        for a in (0,45):
            pieces.append(box(8,y,w*.55,h,w,c,a,"y"))
            pieces.append(box(8,y,w,h,w*.55,c,a,"y"))
    save("float",pieces)
