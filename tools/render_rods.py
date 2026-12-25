"""按资源包的几何、材质、旋转和深度离线绘制检查图。"""
from pathlib import Path
import math
import json
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
from rod_materials import FINISH, KINDS


def matrix(axis, angle):
    v = math.radians(angle)
    c,s = math.cos(v),math.sin(v)
    m = np.eye(3)
    a,b = (axis+1)%3,(axis+2)%3
    m[a,a],m[b,b],m[a,b],m[b,a] = c,c,-s,s
    return m


def render(assets,kind,tier,cast=False,size=800,view=None,focus=None,hand=False,phase=None,full_height=False):
    model = json.loads((assets/"models/item/rods"/kind/(tier+("_cast" if cast else "")+".json")).read_text("utf-8"))
    if phase is not None:
        # 从实际分发的基础、竿身和线轮 JSON 合成收线帧。
        if not cast:
            raise ValueError("轮组预览需要抛线模型")
        for part in (["tip0"] if kind=="pole" else ["tip0","wheel"+str(phase%12)]):
            source=assets/"models/item/rods"/kind/(tier+"_"+part+".json")
            model["elements"].extend(json.loads(source.read_text("utf-8"))["elements"])
    images = {}
    for key in ("finish","detail","surface"):
        if key not in model["textures"]: continue
        path = assets/"textures"/(model['textures'][key].split(':')[1]+'.png')
        images["#"+key]=np.asarray(Image.open(path).convert("RGBA"))
    display = model["display"]["firstperson_righthand" if hand else "gui"]
    rot = view or display["rotation"]
    mat = matrix(0,rot[0]) @ matrix(1,rot[1]) @ matrix(2,rot[2])
    scale = size*model["display"]["gui"]["scale"][0]/16
    origin = np.array([8,8,8])
    if focus:
        from rod_geometry import UNIT,LENGTH
        ratio=26*UNIT[kind]/LENGTH[kind]
        scale = size/(focus[0]*ratio)
        origin = np.array([8,-5,8])+(np.array(focus[1:])-[8,-5,8])*ratio
    if hand:
        # 模拟原版右手静止时的相机、透视除法及 2560×1417 客户区裁切。
        zoom = size/(1417 if full_height else 1280)
        factor = 708.5/math.tan(math.radians(35))*zoom
        shift = np.array([.56,-.52,-.72])+np.array(display["translation"])/16
        unit = display["scale"][0]/16
        offset = np.array([0,708.5] if full_height else [-80,388.5])*zoom
    buf = np.zeros((size,size,4),dtype=np.uint8)
    zmap = np.full((size,size),-1000.)
    for part in model['elements']:
        lo,hi = np.array(part['from']),np.array(part['to'])
        axis = part.get("rotation")
        tr = np.eye(3)
        if axis and "x" in axis:
            tr = matrix(2,axis["z"]) @ matrix(1,axis["y"]) @ matrix(0,axis["x"])
        elif axis:
            tr = matrix("xyz".index(axis["axis"]),axis["angle"])
        center=mat@((hi+lo)*.5-origin)
        local=mat@tr
        for face,data in part["faces"].items():
            i,side,u,us,v,vs={"south":(2,1,0,1,1,-1),"north":(2,-1,0,-1,1,-1),
                    "east":(0,1,2,-1,1,-1),"west":(0,-1,2,1,1,-1),
                    "up":(1,1,0,1,2,1),"down":(1,-1,0,1,2,-1)}[face]
            normal=local[:,i]*side
            if not hand and normal[2]<=1e-5:continue
            ext=hi-lo
            pos=center+normal*ext[i]/2
            a,b=local[:,u]*us*ext[u],local[:,v]*vs*ext[v]
            vec=np.array([scale,-scale,1])
            p=(pos-(a+b)/2)*vec+[size/2,size/2,0]
            a,b=a*vec,b*vec
            q=np.array([p,p+a,p+b,p+a+b])
            if hand:
                pos = pos*unit+shift
                if normal@pos>=0:continue
                a,b = a*unit/vec,b*unit/vec
                corners=np.array([pos-(a+b)/2,pos+(a-b)/2,pos+(b-a)/2,pos+(a+b)/2])
                q = corners[:,:2]/(-corners[:,2:])*[factor,-factor]+offset
            x0,y0=np.maximum(np.floor(q.min(axis=0)[:2]).astype(int),0)
            x1,y1=np.minimum(np.ceil(q.max(axis=0)[:2]).astype(int),size)
            if x0>=x1 or y0>=y1:continue
            yy,xx=np.ogrid[y0:y1,x0:x1]
            if hand:
                dx=(xx+.5-offset[0])/factor
                dy=(offset[1]-yy-.5)/factor
                distance = (pos@normal)/(normal[0]*dx+normal[1]*dy-normal[2])
                def coord(axis):
                    return .5+(distance*(axis[0]*dx+axis[1]*dy-axis[2])-pos@axis)/(axis@axis)
                su,sv,z=coord(a),coord(b),-distance
            else:
                xx=xx+.5-p[0]
                yy=yy+.5-p[1]
                det=a[0]*b[1]-a[1]*b[0]
                su=(xx*b[1]-yy*b[0])/det
                sv=(yy*a[0]-xx*a[1])/det
                z=p[2]+a[2]*su+b[2]*sv
            depth=zmap[y0:y1,x0:x1]
            ok=(su>=0)&(su<1)&(sv>=0)&(sv<1)&(z>depth)
            if not ok.any():continue
            u0,v0,u1,v1=data["uv"]
            if data.get("rotation")==90:
                su,sv=sv,1-su
            atlas=images[data["texture"]]
            tx=((u0+(u1-u0)*su[ok])*atlas.shape[1]/16).astype(int)
            ty=((v0+(v1-v0)*sv[ok])*atlas.shape[0]/16).astype(int)
            pixels=images[data["texture"]][ty,tx].copy()
            pixels[:,:3]=np.clip(pixels[:,:3]*(.77+.24*normal[2]+.13*normal[1]-.10*normal[0]),0,255)
            sy,sx=np.where(ok)
            visible=pixels[:,3]>100
            sy,sx=sy[visible],sx[visible]
            depth[sy,sx]=z[sy,sx]
            buf[y0+sy,x0+sx]=pixels[visible]
    return Image.fromarray(buf)


def board(assets,out):
    im=Image.new('RGB',(1550,860),'#eeede8')
    d=ImageDraw.Draw(im)
    title=ImageFont.truetype('C:/Windows/Fonts/msyhbd.ttc',32)
    font=ImageFont.truetype('C:/Windows/Fonts/msyhbd.ttc',23)
    small=ImageFont.truetype('C:/Windows/Fonts/msyh.ttc',18)
    d.text((36,22),'CloudFishing   /   立体鱼竿',font=title,fill='#152931')
    d.text((1510,38),'持竿全貌与轮座细节   ·   模型渲染预览',anchor='ra',font=small,fill='#52656b')
    for i,(kind,tier) in enumerate(zip(KINDS,['diamond','gold','platinum','alloy','crystal'])):
        x=22+302*i
        d.rounded_rectangle((x,94,x+295,836),radius=12,fill='#fcfcfa')
        d.text((x+18,114),['路亚竿','手竿','矶钓竿','海钓竿','飞蝇竿'][i],font=font,fill='#19333d')
        d.text((x+271,118),['钻石','黄金','铂金','合金','水晶'][i],font=small,fill='#60787d',anchor='ra')
        rod=render(assets,kind,tier,size=1000,view=[6,-19,-26],focus=(27,8,8,8))
        box=rod.getbbox()
        rod=rod.crop(box)
        rod.thumbnail((272,370),Image.Resampling.LANCZOS)
        px,py=x+(295-rod.width)//2,160+(370-rod.height)//2
        im.paste('#c4c5c0',(px+3,py+6,px+3+rod.width,py+6+rod.height),rod.getchannel("A").filter(ImageFilter.GaussianBlur(4)))
        im.paste(rod,(px,py),rod)
        loc=[(7.45,-.4),(8,-1),(9,.75),(9,1.47),(8.85,-2.1)][i]
        zoom=render(assets,kind,tier,size=710,view=[-9,-27,-32],focus=(8.6,loc[0],loc[1],8))
        zoom=zoom.resize((275,275),Image.Resampling.LANCZOS)
        d.rectangle((x+10,548,x+284,822),fill='#d9dedc')
        im.paste(zoom,(x+10,548),zoom)
    im.save(out)


if __name__=="__main__":
    board(Path(sys.argv[1])/"resourcepack/assets/cloudx_fishing",sys.argv[2])
