"""绕竿轴展开的材质。各贴片使用同一条周向光带，避免分面重复反射。"""
import numpy as np
from PIL import Image, ImageColor
from rod_materials import FINISH, NAMES


def wrap_uv(material, index, sides, v0=0, v1=1):
    row=NAMES.index(material)
    return [round(16*index/sides,5),round(row+.042+v0*.916,5),
            round(16*(index+1)/sides,5),round(row+.042+v1*.916,5)]


def surfaces(kind,tier):
    accent,paint,shade=FINISH[tier]
    colors=["#2a3440",paint,accent,"#e0e6ec","#33383c","#deb783",
            {"iso":"#d5b178","surf":"#529fa7","fly":"#c37236"}.get(kind,"#84a586"),
            "#c98750",shade,"#8393a4","#aa6134","#e44021","#a4b5b8","#f7ebcc","#11161e","#404854"]
    rng=np.random.default_rng(206)
    result=Image.new("RGB",(512,1024))
    y,x=np.mgrid[0:64,0:512]
    u,v=x/512,y/63
    for i,(name,c) in enumerate(zip(NAMES,colors)):
        base=np.array(ImageColor.getrgb(c))
        n=rng.normal(0,1,x.shape)
        def ridge(center,width):
            return np.exp(-(((u-center+.5)%1-.5)/width)**2)
        gloss = ridge(.927,.019)+ridge(.406,.028)*.67+ridge(.163,.012)*.29
        curve=.53+.26*np.cos(4*np.pi*(u+.043))+.115*np.cos(2*np.pi*(u+.013))
        reflect=np.interp(u%0.5,[0,.048,.08,.125,.181,.228,.237,.293,.326,.363,.426,.47,.5],
                         [.54,.28,.42,.27,.76,.66,.29,.41,.15,.39,.91,.77,.54])
        if name in ("metal","bright","steel","copper"):
            light=reflect+.013*n
            shine=gloss*105+ridge(.475,.006)*63+ridge(.87,.011)*58
        elif name=="cork":
            light=.45+.54*np.maximum(.06,curve)**.62+.023*n+rng.normal(0,.021,(64,1))
            for _ in range(260):
                a,b=rng.integers(0,510),rng.integers(1,62)
                light[b:b+1,a:a+rng.integers(1,7)]*=rng.uniform(.45,.95)
            for b in [9,17,26,33,42,50,57]:
                light[b,:]*=.88
            shine=6*gloss
        elif name=="cable":
            light=.28+.76*curve+.035*np.cos(y*2.17+.045*x)+n*.019
            shine=gloss*13
        elif name=="bamboo":
            light=.28+.78*curve+.032*np.sin(x*.34+np.sin(y*.07+x*.21))+.019*n
            shine=gloss*16
        else:
            light=.23+.78*curve+.019*n
            shine=(11 if name in ("rubber","wrap","black") else 42)*gloss
        rgb=light[:,:,None]*base+shine[:,:,None]*[.91,.97,1.0]
        result.paste(Image.fromarray(np.clip(rgb,0,255).astype('uint8')),(0,64*i))
    return result


def machine_faces(tier):
    """轮轴盖、螺帽和空心轮框，正背面之间由模型圆周连接。"""
    result=Image.new("RGBA",(512,512))
    y,x=np.mgrid[0:256,0:256]-127.5
    x,y=x/128,y/128
    r=np.hypot(x,y)
    a=np.arctan2(y,x)
    accent=np.array(ImageColor.getrgb(FINISH[tier][0]))
    for quadrant in range(4):
        img=np.zeros((256,256,4),'uint8')
        light=.60+.21*np.cos(2*a+.71)+.16*np.cos(4*a+1.3)+.08*np.cos(a+2.1)
        light+=.28*np.maximum(0,np.cos(a+2))**54
        def mask(sel,col,depth=1.0):
            if isinstance(col,str):
                col=ImageColor.getrgb(col)
            val=(light*.87+.23)*depth
            img[sel,:3]=np.clip(val[sel,None]*col,0,255)
            img[sel,3]=255
        def band(inner,outer,color):
            mask((r>inner)&(r<=outer),color)
        band(0,.994,"#192431")
        band(.944,.982,"#dae4ec")
        band(.91,.945,"#454d53")
        band(.865,.906,accent)
        if quadrant==1:
            band(0,.992,"#302524")
            mask((r<.971)&(r>.592),[190,119,61],.80+.125*np.sin(r*105+a))
            band(.942,.959,"#c29965")
            band(.569,.614,"#141b24")
        elif quadrant==2:
            img[r<.722]=0
            band(.774,.861,"#283141")
            band(.727,.76,"#a2b1bd")
            phase=((a+np.pi/18)%(np.pi/9))-np.pi/18
            slit=np.hypot(r-.811,np.maximum(0,np.abs(phase)-.068))
            mask(slit<.043,"#788798")
            img[slit<.032]=0
        elif quadrant==3:
            band(.06,.79,"#a5aeb5")
            mask((r<.51)&(np.abs(x*.79+y*.61)<.095),"#242731")
        else:
            band(.58,.818,"#394451")
            band(.522,.58,"#a7b4bd")
            band(.395,.506,"#20262e")
            band(.306,.363,accent)
            band(0,.274,"#8a96a1")
            for k in range(6):
                q=k*np.pi/3
                dist=np.hypot(x-.699*np.sin(q),y-.699*np.cos(q))
                mask(dist<.087,"#0e151e")
                mask(dist<.06,"#b8c4ce")
                mask(dist<.031,"#29313b")
        result.paste(Image.fromarray(img),((quadrant%2)*256,(quadrant//2)*256))
    return result
