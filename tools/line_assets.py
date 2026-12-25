"""生成仅供两个 ItemDisplay 使用的线和浮漂。对角线两端对应竿尖和浮漂。"""
import json
import math
import numpy as np
from rod_flex import rotation, angles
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

    # 对角线在展示物品的 Y 轴半周后为 (1,1,1)。两端共用固定坐标，
    # 中间按出手时的向前方向在局部坐标中预弯，短线及反向线保持直线。
    basis = rotation(0,math.asin(1/math.sqrt(3))) @ rotation(1,-math.pi/4)
    down = basis.T @ [0,-1,0]
    assert np.allclose(basis @ np.ones(3),[0,0,math.sqrt(3)])
    flip = np.array([-1,1,-1])
    bands = (.36,.54,.81,1.22,1.83,2.75,4.12,6.18,9.27,13.9,20.85,31.28,46.92,70.38)

    def line_model(name, distance, sag):
        def node(t):
            return 8+16*flip*(t+down*(sag*4*t*(1-t)*math.sqrt(3)/distance))
        count = 12 if sag else 4
        diameter = .009*16*math.sqrt(3)/distance
        pieces=[]
        for i in range(count):
            a,b=node(i/count),node((i+1)/count)
            center=(a+b)/2
            along=b-a
            side=np.cross(along,[0,0,1])
            side/=np.linalg.norm(side)
            length=np.linalg.norm(along)
            along/=length
            # 首尾严格落在接点。仅向模型内部补极短的接缝，防止弯曲处分段透光。
            pad=diameter*.14
            lo,hi=pad*(i>0),pad*(i<count-1)
            center+=along*((hi-lo)/2)
            half=np.array([diameter,length+lo+hi,diameter])/2
            rot=np.column_stack((side,along,np.cross(side,along)))
            face={"texture":"#skin","uv":[.5,.5,3.5,3.5]}
            pieces.append({"from":(center-half).tolist(),"to":(center+half).tolist(),
                "rotation":{"origin":center.tolist(),**angles(rot)},
                "faces":{k:face for k in ["up","down","west","east","north","south"]}})
            assert min(center-half)>=-16 and max(center+half)<=32
        model={"ambientocclusion":False,"textures":{"skin":"cloudx_fishing:item/leader","particle":"#skin"},
               "elements":pieces}
        (assets/f"models/item/{name}.json").write_text(json.dumps(model,separators=(",",":")),"utf8")
        return {"type":"minecraft:model","model":"cloudx_fishing:item/"+name}

    for tight, name in enumerate(("leader","leader_taut")):
        entries=[]
        for i,span in enumerate(bands):
            if tight and i<4: continue
            sag = min(span*.020,.26)*(.44 if tight else 1) if i>=4 else 0
            shape = line_model(name if i==8 else f"{name}_{i}",span,sag)
            entries.append({"threshold":i,"model":shape})
        if not tight:
            for i,span in enumerate(bands):
                if i>=4:
                    entries.append({"threshold":i+len(bands),"model":line_model(f"leader_flat_{i}",span,0)})
        dispatch={"type":"minecraft:range_dispatch","property":"minecraft:custom_model_data",
                  "index":0,"entries":entries,"fallback":{"type":"minecraft:model","model":"cloudx_fishing:item/"+name}}
        (assets/f"items/{name}.json").write_text(json.dumps({"model":dispatch},separators=(",",":")),"utf8")
    pieces=[]
    for y,h,w,c in [(7.1,2,.26,1),(5.7,.8,.29,2),(5,.61,.29,3),(4.3,.8,.92,1),
                     (3.32,1.17,1.23,2),(2.42,.64,.94,3),(1.43,1.36,.25,3)]:
        for a in (0,45):
            pieces.append(box(8,y,w*.55,h,w,c,a,"y"))
            pieces.append(box(8,y,w,h,w*.55,c,a,"y"))
    save("float",pieces)
