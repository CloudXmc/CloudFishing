"""原生 26.3 物品几何。局部坐标以竿底为零，Y 为竿轴，Z 为轮轴。"""
import math
from rod_materials import uv
from rod_surfaces import wrap_uv
from functools import lru_cache

FACES = ("north", "south", "east", "west", "up", "down")
PANELS = {"drive": (0, 0), "eye": (8, 0), "fly": (0, 8), "screw": (8, 8)}


def transform(rotation, position, scale):
    return {"rotation": rotation, "translation": position, "scale": [scale]*3}


# 一格按一米计。先以握柄和轮组的物理单位建模，再统一压到 JSON 合法坐标内。
LENGTH={"lure":2.10,"fly":2.74,"surf":3.90,"pole":4.50,"iso":5.30}
UNIT={"lure":.028,"fly":.027,"surf":.030,"pole":.026,"iso":.028}
SEAT={"lure":4.1,"fly":4.0,"surf":4.85,"pole":3.45,"iso":4.37}
DROP={"lure":.38,"fly":.29,"surf":.44,"pole":.47,"iso":.46}


# 与 CastPose 的站姿一致。物品层只绕握点转动，两个视角共用竿身、轮座及实际长度。
HELD={"lure":(35,10),"fly":(31,12),"surf":(27,9),"pole":(25,8),"iso":(24,9)}
OPEN={"lure":(30,6),"fly":(24,8),"surf":(19,10),"pole":(17,11),"iso":(15,12)}


# 第一人称单独使用手部投影。握把留在右下方，朝后过肩也能看到握把与轮座。
CAMERA_GRIP=(.442,-.434,-.766)


def camera_angles(kind, elevation):
    # 在默认手部投影下，将竿梢对准站姿导环所在的视线。沿这条视线解等长竿的球面交点。
    angle,side=map(math.radians,(elevation,HELD[kind][1]))
    span=LENGTH[kind]-SEAT[kind]*UNIT[kind]
    x,y,z=CAMERA_GRIP
    forward=span*math.cos(angle)
    # 与 CastPose.handFrame 的肩轴、手掌深度和自然外摆中位一致。
    unit = .9375 / 16
    arm = math.radians(18)
    across = unit + math.sin(side)*forward
    rise = -8.5*unit*math.cos(arm) + span*math.sin(angle)
    ray = (4.75*unit + across*math.cos(.05) - rise*math.sin(.05),
           (1.501-2/16)*.9375 - 1.62 + across*math.sin(.05) + rise*math.cos(.05),
           -8.5*unit*math.sin(arm) - math.cos(side)*forward)
    d=sum(a*b for a,b in zip(ray,CAMERA_GRIP))
    r2=sum(v*v for v in ray)
    k=(d+math.sqrt(d*d+r2*(span*span-x*x-y*y-z*z)))/r2
    dx,dy,dz=[k*a-b for a,b in zip(ray,CAMERA_GRIP)]
    # 使用连续的有向俯仰角，防止竿梢越过头顶时模型瞬间绕 Y 轴翻面。
    # 在目标射线的水平投影偏短时逐渐锁定外展角，避免顶部转动轮组。
    lateral = math.sin(side)*dx - math.cos(side)*dz
    if lateral < .24 * span:
        t = max(0, lateral / (.24 * span))
        side += (math.atan2(dx, -dz) - side) * t*t*(3-2*t)
    else:
        side = math.atan2(dx, -dz)
    return math.degrees(math.atan2(dy, math.sin(side)*dx - math.cos(side)*dz)), math.degrees(side)


@lru_cache(maxsize=10)
def hand_mount(kind, third=False):
    pitch,side=HELD[kind] if third else camera_angles(kind,HELD[kind][0])
    # 基准姿态 Ry(-外展) Rx(仰角-90°)，左右手由客户端镜像 Y/Z 和平移 X。
    a,b=map(math.radians,(pitch-90,-side))
    rx=math.atan2(math.sin(a),math.cos(a)*math.cos(b))
    ry=math.asin(math.sin(b)*math.cos(a))
    rz=math.atan2(-math.sin(a)*math.sin(b),math.cos(b))
    reach=LENGTH[kind]/2-SEAT[kind]*UNIT[kind]
    scale=LENGTH[kind]*16/26
    x=math.sin(b)*math.sin(a)*reach
    y=math.cos(a)*reach
    z=math.cos(b)*math.sin(a)*reach
    if third:
        # 26.3 手臂静止持物为 -18°，再叠加物品层的 -90°、Y 半周和角色模型轴翻转。
        # 抵消手腕坐标系的 72° 偏转。角色层的 15/16 缩放也要折算到模型。
        arm=math.radians(72)
        rx+=arm
        y,z=y*math.cos(arm)-z*math.sin(arm),y*math.sin(arm)+z*math.cos(arm)
        # ItemInHandLayer 的默认支点在手腕末端外侧 (±1, 2, -10)。
        # 移回掌心 (±1, 0, -8.5)，细手臂的半像素差由 PlayerModel 自行处理。
        translation=[x/.9375,y/.9375-2/16,z/.9375+1.5/16]
        scale/=.9375
    else:
        cx,cy,cz=CAMERA_GRIP
        translation=[cx+x-.56,cy+y+.52,cz+z+.72]
    return transform([round(math.degrees(v),6) for v in (rx,ry,rz)],
                     [round(v*16,6) for v in translation],scale)


def mounts(kind,cast=False):
    # 物品栏仍用独立像素图。
    view={"gui":transform([6,-14,-44],[0,0,0],.73),
          "ground":transform([0,0,-78],[0,2.3,0],.42),
          "fixed":transform([0,180,-44],[0,0,0],.74),
          "head":transform([0,0,0],[0,7,0],.50)}
    for hand in ("righthand","lefthand"):
        view["firstperson_"+hand]=hand_mount(kind)
        view["thirdperson_"+hand]=hand_mount(kind,True)
    return view


def xyz(x, y, z):
    return [round(x+8, 4), round(y-5, 4), round(z+8, 4)]


class Rod:
    def __init__(self, kind, tier, cast):
        self.kind, self.tier, self.cast = kind, tier, cast
        self.parts = []
        self.length=LENGTH[kind]/UNIT[kind]
        self.side = -1 if kind == "lure" else 1
        self.surf = kind == "surf"
        self.phase = 0
        self.flex = .08 if cast else 0
        self.telescopic = kind in ("pole","iso","surf")
        self.grip = {"lure": 1.18, "pole": 1.31, "iso": 1.22, "surf": 1.46, "fly": 1.22}[kind]

    def box(self, x, y, z, w, h, depth, mat, angle=0, panel=None, faces=FACES, axis="z"):
        face = {"uv": uv(mat), "texture": "#finish"}
        sides = {f:face for f in faces}
        if panel:
            a,b = PANELS[panel]
            detail = {"uv":[a+.02,b+.02,a+7.98,b+7.98], "texture":"#detail"}
            for key in faces:
                if key in ("north","south"):
                    sides[key] = detail
        part = {"from":xyz(x-w/2,y-h/2,z-depth/2), "to":xyz(x+w/2,y+h/2,z+depth/2),
                "faces":sides}
        if angle:
            part["rotation"]={"origin":xyz(x,y,z), "axis":axis, "angle":round(angle,4)}
        self.parts.append(part)

    def link(self, point, other, d, mat, z=0, depth=None):
        x,y = point
        u,v = other
        angle = math.degrees(math.atan2(x-u, v-y))
        if angle > 90: angle -= 180
        if angle < -90: angle += 180
        self.box((x+u)/2, (y+v)/2, z, d, math.hypot(u-x,v-y)+.012, depth or d, mat, angle)

    def tube(self, x, y, z, width, height, material, *, bevel=False):
        sides=12 if bevel or width>1.32 else 8
        for n in range(sides//2):
            self.box(x,y,z,width*math.tan(math.pi/sides)*1.004,height*(1-.001*n),width,
                     material,360*n/sides,faces=("north","south","up","down"),axis="y")
            faces=self.parts[-1]["faces"]
            for label,index in (("south",n),("north",n+sides//2)):
                faces[label]={"texture":"#surface","uv":wrap_uv(material,index,sides)}
            for label in ("up","down"):
                faces[label]={"texture":"#surface","uv":wrap_uv(material,n,sides,.2,.8)}

    def shaped_grip(self,profile,material):
        # 在轮座两端收窄，连续取样同一块软木。
        for (lo,w0),(hi,w1) in zip(profile,profile[1:]):
            slope=math.atan2(w1-w0,2*(hi-lo))
            for n in range(12):
                angle=math.pi*n/6
                radius=(w0+w1)*.25-.005
                x,y,z=radius*math.sin(angle),(lo+hi)/2,radius*math.cos(angle)
                self.box(x,y,z,max(w0,w1)*.269,(hi-lo)/math.cos(slope)+.008,.01,
                         material,faces=("south",))
                e=self.parts[-1]
                e["rotation"]={"origin":xyz(x,y,z),"x":round(math.degrees(slope),5),"y":n*30,"z":0}
                span=profile[-1][0]-profile[0][0]
                e["faces"]["south"]={"texture":"#surface","uv":wrap_uv(material,n,12,
                    (profile[-1][0]-hi)/span,(profile[-1][0]-lo)/span)}

    def band(self, y, height, w, mat):
        self.tube(0,y,0,w,height,mat)

    def handle(self):
        k,d = self.kind,self.grip
        self.band(.16,.32,d*1.04,"rubber")
        self.band(.355,.095,d*1.055,"bright")
        self.band(.53,.26,d*1.03,"metal")
        self.band(.72,.13,d,"black")
        if k=="fly":
            self.band(1.62,1.72,.74,"bamboo")
            for y in (.92,2.05,2.3):
                self.band(y,.17,.91,"metal")
            self.band(2.43,.17,1.07,"black")
            self.shaped_grip([(2.46,1.05),(2.66,1.11),(3.26,1.02),(4.5,1.17),
                              (5.05,1.13),(5.61,.87),(5.74,.78)],"cork")
            self.band(5.81,.18,.87,"bright")
            self.band(6.03,.26,.79,"metal")
        elif k=="pole":
            self.tube(0,3.22,0,d,4.95,"wrap",bevel=True)
            for n in range(4):
                self.band(1.05+n*1.4,.056,d*1.018,"copper" if n==0 else "steel")
            self.band(5.82,.3,d*.97,"metal")
            self.band(6.08,.22,d*.91,"black")
            self.band(6.25,.14,d*.85,"bright")
        else:
            seat = {"lure":4.53,"iso":4.95,"surf":5.65}[k]
            self.band((.73+seat)/2,seat-.73,.68,"carbon")
            if k=="lure":
                self.tube(0,1.32,0,d,1.11,"cork",bevel=True)
                self.band(1.94,.14,d*.96,"metal")
                self.tube(0,3.49,0,d*.88,1.17,"rubber",bevel=True)
                self.link((.05,4.22),(.94,3.68),.27,"black",depth=.47)
            else:
                self.tube(0,(seat+.19)/2,0,d,seat-1.34,"rubber" if self.surf else "wrap",bevel=True)
                for y in (1.03,1.25,seat-.75):
                    self.band(y,.10,d*1.015,"metal")
            self.band(seat,1.79,d*.73,"steel")
            for delta,mat in [(-.82,"bright"),(-.63,"metal"),(.63,"black"),(.81,"metal")]:
                self.band(seat+delta,.17,d*.94,mat)
            self.tube(0,seat+1.39,0,d*.88,1.03,"cork" if k=="lure" else "rubber",bevel=True)
            self.band(seat+1.98,.16,d*.83,"bright")

    def disk(self,x,y,z,d,depth,mat,panel):
        self.box(x,y,z,d,d,depth,mat,panel=panel,faces=("north","south"))
        self.rim(x,y,z,d*.488,depth*.996,mat)

    def rim(self,x,y,z,radius,depth,material):
        # 切片仅保留外侧面，轮框前后使用带贯穿孔的端面。
        for n in range(12):
            self.box(x,y,z,radius*2,radius*.264,depth,material,15*n,faces=("east","west"))
            for face,i in (("east",n),("west",n+12)):
                a,b,c,d=wrap_uv(material,i,24)
                self.parts[-1]["faces"][face]={"texture":"#surface","uv":[a,b,c,d],"rotation":90}

    def knob(self,x,y,z,radius,mat):
        self.disk(x,y,z,radius*2,.39,mat,"screw")
        self.box(x,y,z+.213,radius*.91,radius*.91,.042,"metal",panel="screw",faces=("south",))

    def crank(self,x,y,z,r,double=False):
        self._moving_start=len(self.parts)
        self.box(x,y,z*.5,.34,.34,z,"steel")
        self.disk(x,y,z,.42,.19,"steel","screw")
        for side in ([1,-1] if double else [1]):
            a=math.radians(30*self.phase-44)
            end = (x+r*math.cos(a)*side, y+r*math.sin(a)*side)
            mid=(x+r*.65*math.cos(a+.2)*side, y+r*.65*math.sin(a+.2)*side)
            self.link((x,y),mid,.175,"steel",z=z,depth=.14)
            self.link(mid,end,.12,"bright",z=z,depth=.13)
            self.box(*end,z+.26,.18,.18,.62,"metal")
            self.knob(*end,z+.61,.248,"rubber")

        self._moving_end=len(self.parts)

    def fly_reel(self):
        # 双层开孔轮缘、独立辐条、绕线芯与偏心摇把，转动视角可以看穿轮辐。
        cx,cy=2.02,1.87
        self.box(.45,1.82,0,.29,1.34,.62,"steel")
        self.link((.35,2.12),(1.03,1.85),.27,"metal",depth=.68)
        # 机架固定，线轴和偏心把手在挡圈内转动。
        for sign in (-1,1):
            self.box(cx,cy,sign*.486,3.13,3.13,.176,"steel",panel="fly",faces=("north","south"))
            self.rim(cx,cy,sign*.486,1.527,.172,"steel")
            self.rim(cx,cy,sign*.486,1.112,.165,"black")
        self._moving_start=len(self.parts)
        self.rim(cx,cy,0,1.016,.79,"cable")
        self.box(cx,cy,0,2.044,2.044,.785,"cable",panel="eye",faces=("north","south"))
        for n in range(5):
            theta=math.radians(n*72+30*self.phase)
            self.box(cx+1.41*math.cos(theta),cy+1.41*math.sin(theta),0,.086,.086,.82,"black",n*72+30*self.phase)
        for i in range(5):
            angle=i*72+30*self.phase
            rad=math.radians(angle)
            def point(r,delta):
                a=rad+delta
                return cx+r*math.cos(a),cy+r*math.sin(a)
            for sign in (-1,1):
                self.link(point(.29,0),point(.77,.18),.24,"steel",z=.45*sign,depth=.14)
                for branch in (.03,.36):
                    self.link(point(.72,.18),point(1.27,branch),.132,"black",z=.45*sign,depth=.155)
                self.link(point(.32,0),point(.76,.18),.043,"metal",z=.531*sign,depth=.023)
        self.disk(cx,cy,0,.84,1.238,"black","drive")
        angle=math.radians(30*self.phase+4)
        hx,hy=cx+.92*math.cos(angle),cy+.92*math.sin(angle)
        self.box(hx,hy,.65,.16,.16,.5,"bright")
        self.knob(hx,hy,.99,.184,"bamboo")
        # 与摇把对置的黄铜平衡块，装在轮辐外端。
        bx,by=cx-.97*math.cos(angle),cy-.97*math.sin(angle)
        self.link((cx,cy),(bx,by),.124,"steel",z=.567,depth=.075)
        self.disk(bx,by,.637,.398,.14,"copper","screw")
        self.box(bx,by,.731,.244,.244,.057,"copper",30*self.phase+4,faces=("south",))
        for step in (-1,0,1):
            mark=angle+math.pi+step*.096
            self.box(cx+1.323*math.cos(mark),cy+1.323*math.sin(mark),.59,
                     .172,.079,.036,"copper" if step else "bright",math.degrees(mark))
        # 摇臂与轮心同步，保留握钮绕自身轴的自由度。
        self.link((cx,cy),(hx,hy),.115,"metal",z=.564,depth=.054)
        self.box(hx,hy,.794,.19,.19,.16,"copper")
        self._moving_end=len(self.parts)

    def wire(self, start, end, width, material):
        # 局部 Y 轴先绕 X 倾斜，再绕 Z 对准两端，避免分段接缝。
        dx,dy,dz=[b-a for a,b in zip(start,end)]
        x,y,z=[(a+b)*.5 for a,b in zip(start,end)]
        length=math.sqrt(dx*dx+dy*dy+dz*dz)
        self.box(x,y,z,width,length+.012,width,material)
        self.parts[-1]["rotation"]={"origin":xyz(x,y,z),
            "x":round(math.degrees(math.asin(dz/length)),5),
            "y":0,"z":round(math.degrees(math.atan2(-dx,dy)),5)}

    def reel(self):
        self._moving_start=self._moving_end=0
        if self.kind=="pole":
            return
        if self.kind=="fly":
            self.fly_reel()
        elif self.kind=="lure":
            self.tube(-.95,4.72,0,1.35,1.68,"paint",bevel=True)
            self.tube(-1.69,4.8,0,.55,1.16,"cable")
            self.box(-1.53,5.61,0,.146,.122,1.48,"steel")
            for side in (-1,1):
                self.box(-1.53,5.53,side*.705,.26,.38,.096,"black")
            self.box(-1.53,5.91,0,.105,.10,1.43,"bright")
            self.disk(-1.13,4.67,0,1.85,1.65,"metal","drive")
            self.crank(-1.13,4.67,1.09,1.18,True)
            # 滑块在两条固定导轨上轴向往复。出线口经短引线接回固定导环。
            travel=.524*math.sin(math.radians(30*self.phase))
            self.box(-1.53,5.73,travel,.31,.43,.242,"metal")
            self.box(-1.53,5.981,travel,.22,.1,.19,"bright")
            self.box(-1.53,6.049,travel,.116,.048,.137,"black")
            self.wire((-1.53,6.07,travel),(-1.53,6.74,0),.037,"line")
            # 线杯端盖的偏心止动销转速高于双摇臂。
            a=math.radians(60*self.phase)
            for offset in (0,math.pi):
                u,v=math.cos(a+offset),math.sin(a+offset)
                self.box(-1.13+.57*u,4.67+.57*v,.851,.26,.089,.045,
                         "copper" if offset==0 else "bright",math.degrees(a))
            self._moving_end=len(self.parts)
        else:
            # 纺车轮，海竿加大线杯和摇臂。
            m = 1.16 if self.surf else .94
            y = 5.65 if self.surf else 4.95
            x = 2.37*m
            self.link((.12,y+.56),(x*.76,y-.17),.34*m,"steel",depth=.57*m)
            self.box(.5,y,0,.27,1.52,.58,"black")
            self.tube(x-.18,y+.01,0,1.13*m,1.24*m,"paint",bevel=True)
            self.disk(x-.19,y-.17,0,1.51*m,1.38*m,"metal","drive")
            self.tube(x,y+.675*m,0,1.23*m,.53*m,"steel",bevel=True)
            self.tube(x,y+.918*m,0,1.65*m,.21*m,"black",bevel=True)
            self.tube(x,y+1.18*m,0,.66*m,.6*m,"bright")
            self.crank(x-.19,y-.17,.94*m,1.54*m,False)
            # 曲柄每转一周线杯前后走一次，速度在两端平滑过零。
            phase=math.radians(30*self.phase)
            lift=.23*(1-math.cos(phase))
            for offset,h,w,mat in [(1.137,.174,1.824,"metal"),(1.64,.852,1.47,"cable"),
                    (2.075,.076,1.735,"black"),(2.17,.137,1.85,"bright"),
                    (2.3,.128,1.708,"metal"),(2.414,.119,.89,"black")]:
                self.tube(x,y+(offset+lift)*m,0,w*m,h*m,mat,bevel=True)
            # 绕线转子每周扫过两次，导线滚轮与对侧支架用一根弧形钢丝连接。
            def radial(r,h,offset=0):
                theta=2*phase+offset
                return (x+r*m*math.cos(theta),y+h*m,-r*m*math.sin(theta))
            for angle in (0,math.pi):
                self.wire(radial(.726,.89,angle),radial(1.127,1.35,angle),.181*m,"paint")
                self.wire(radial(1.127,1.35,angle),radial(1.175,2.08,angle),.157*m,"steel")
                self.box(*radial(1.175,2.08,angle),.24*m,.25*m,.26*m,
                         "copper" if angle==0 else "metal",math.degrees(2*phase),axis="y")
            last=radial(1.175,2.08)
            for i in range(1,13):
                phi=math.pi*i/12
                pt=radial(1.175,2.08+.77*math.sin(phi),phi)
                self.wire(last,pt,.056*m,"bright")
                last=pt
            self._moving_end=len(self.parts)

    def spine(self, y):
        if not self.cast:
            return 0  # 与展示竿的直竿帧共用轴线和末环。
        # 沿握把到末端的弦线给出单向浅弧。靠尖端的细节弯曲较多，
        # 两端位移为零，避免收线换帧把导环从出线点上带走。
        base = self.shaft_base()
        end = self.length if self.kind=="pole" else self.length-.13
        t = (y-base)/(end-base)
        limit = {"fly":.145,"pole":.14,"lure":.105,"iso":.12,"surf":.08}[self.kind]
        load = (0,0,.12,.32,.61,1)[round(self.flex*5)]
        return limit*load*3.12*t*(1-t)*(1+.55*t)*min(2.2,self.length/44)

    def shaft_base(self):
        return {"lure":6.54,"pole":6.27,"iso":6.93,"surf":7.61,"fly":6.03}[self.kind]

    def blank(self,lo,hi,d0,d1,finish):
        # 每个切面独立绕 X 收锥、Y 展开，再绕 Z 沿竿尖的挠曲方向倾斜。
        dx=self.spine(hi)-self.spine(lo)
        length=math.hypot(dx,hi-lo)
        tilt=math.atan2(-dx,hi-lo)
        taper=math.atan2(d0-d1,2*length)
        cx=(self.spine(hi)+self.spine(lo))*.5
        cy=(lo+hi)*.5
        depth=.014
        radius=(d0+d1)*.25-depth*.5
        for n in range(8):
            theta=n*math.pi/4
            radial=radius*math.sin(theta)
            x=cx+radial*math.cos(tilt)
            y=cy+radial*math.sin(tilt)
            z=radius*math.cos(theta)
            self.box(x,y,z,d0*.416,length/math.cos(taper)+.018,depth,"carbon",faces=("south",))
            e=self.parts[-1]
            e["rotation"]={"origin":xyz(x,y,z),"x":round(-math.degrees(taper),5),
                           "y":45*n,"z":round(math.degrees(tilt),5)}
            u,v=2*n,15+.25*finish
            e["faces"]["south"]["uv"]=[u+.025,v+.07,u+1.975,v+.18]

    def blank_section(self,lo,hi,width,material):
        # 让长节的转角分散到更短的段，保留原导环数量。
        if self.cast and hi-lo>3.1:
            mid=(lo+hi)/2
            self.blank(lo,mid,width(lo),width(mid),material)
            self.blank(mid,hi,width(mid),width(hi),material)
        else:
            self.blank(lo,hi,width(lo),width(hi),material)

    def guide(self,x,y,r):
        # 钛框导环横向贯穿竿轴平面，保留孔洞和实际走线间隙。
        for i in range(8):
            a=math.pi*i/4
            self.box(x+r*math.sin(a),y,r*math.cos(a),.85*r,.114,.20*r,
                     "bright" if i in (0,1,6) else "steel",i*45,axis="y")

    def shaft(self):
        k=self.kind
        diameter={"lure":.81,"pole":1.03,"iso":.91,"surf":1.04,"fly":.78}[k]
        base=self.shaft_base()
        # 手持与展示使用相同的节长，鱼线由末环放出。
        span = (self.length-base)/(26-base)
        def width(y):
            return diameter*(1-.765*(y-base)/((26-base)*span))
        low=base-.04
        line=[]
        # 在靠近轮组处补上首个导环，逐段穿线，线径独立于竿长。
        levels=[11.75,16.41,20.27,23.48,26]
        if k!="pole":
            gy=base+min(12,(11.75-base)*span*.58)
            rr=.46 if self.surf else .33
            x=self.spine(gy)
            gx=x+self.side*(width(gy)*.5+1.50*rr)
            self.guide(gx,gy,rr)
            for sign in (-1,1):
                self.link((x+self.side*width(gy)*.41,gy-.8),(gx-self.side*.64*rr,gy),
                          .077,"steel",z=sign*rr*.55,depth=.081)
            line.append((gx,gy))
        for n,level in enumerate(levels):
            high=base+(level-base)*span
            mat = (3 if n!=1 else 0) if k=="pole" else (1 if n==0 else 0)
            if n==0 and k!="pole":
                joint=low+1.68
                self.blank(low,joint,width(low),width(joint),1)
                self.blank_section(joint,high,width,0)
                self.tube(self.spine(joint),joint,0,width(joint)+.035,.069,"copper")
            else:
                self.blank_section(low,high,width,mat)
            size=width(high)
            x,y=self.spine(high-.13),high-.13
            self.tube(x,y,0,size+.052,.235,"black")
            self.tube(x,y+.105,0,size+.073,.055,"bright" if n!=4 else "metal")
            if k!="pole":
                radius=(.385-.049*n)*(1.22 if self.surf else .95)
                gx=x+self.side*(size*.5+radius*1.50)
                for sign in (-1,1):
                    self.link((x+self.side*size*.44,y-.75),(gx-self.side*.59*radius,y),.081,
                              "steel",z=sign*radius*.57,depth=.095)
                self.guide(gx,y,radius)
                line.append((gx,y))
            low=high
        # 成对窄金属扣与一段香槟色刻度集中在轮座前方。
        for offset,h,material in [(.11,.20,"black"),(.265,.076,"bright"),(.43,.18,"metal"),
                                  (.605,.075,"bright"),(2.97,.049,"metal"),(3.1,.046,"bright")]:
            self.tube(self.spine(base+offset),base+offset,0,width(base+offset)+.074,h,material)
        if k=="pole":
            self.box(self.spine(high-.15),high-.15,0,.28,.48,.28,"red")
            return self.spine(high),high+.06
        start={"fly":(2.17,3.12),"iso":(2.37*.94,4.95+2.42*.94),"lure":(-1.53,6.74),"surf":(2.37*1.16,5.65+2.42*1.16)}[k]
        for pt in line:
            self.link(start,pt,.021 if pt==line[0] else .034,"line")
            start=pt
        return start

    def tackle(self,tip, *, detached=False):
        x,y=tip
        # 将竖直向下转回局部坐标。外展仅绕世界 Y 轴，因而左右手共用同一根垂线。
        a=0 if detached else math.radians(HELD[self.kind][0]-90)
        down=(0,-math.cos(a),math.sin(a))
        drop=0 if detached else DROP[self.kind]/UNIT[self.kind]
        def pt(t,side=0):
            return x+side,y+(drop+t)*down[1],(drop+t)*down[2]
        if not detached:
            self.wire((x,y,0),pt(0),.049,"line")
        def section(start,end,width,mat):
            self.wire(pt(start),pt(end),width,mat)
        if self.kind=="lure":
            section(0,.27,.21,"steel")
            section(.24,1.55,.54,"paint")
            section(1.53,1.91,.29,"metal")
            section(1.89,2.03,.55,"bright")
            bottom=2.03
        elif self.kind=="fly":
            section(0,.85,.21,"red")
            for n in range(4):
                self.wire(pt(.56),pt(.03+.15*n,.43+.065*n),.049,"white" if n<2 else "copper")
                self.wire(pt(.57),pt(.16+.13*n,-.28-.072*n),.043,"copper")
            section(.65,.89,.31,"black")
            bottom=.89
        else:
            section(0,.64,.16,"red")
            section(.63,.81,.17,"black")
            section(.80,1.41,.44,"white")
            section(1.40,1.73,.46,"metal" if self.surf else "red")
            section(1.72,2.02,.27,"black")
            bottom=2.02
        # 弯钩沿竖直钩柄连续收尖，所有分段共用垂线的同一组基向量。
        start=pt(bottom)
        for step in range(1,9):
            theta=math.radians(24*step)
            end=pt(bottom+.34*math.sin(theta),.295*(1-math.cos(theta)))
            self.wire(start,end,.060 if step<8 else .042,"steel")
            start=end
        self.wire(start,pt(bottom-.26,.49),.032,"bright")

    def hanging_model(self):
        # 垂挂小钩的原点放在线结上，NONE 展示模式下每 16 个模型单位为一格。
        self.tackle((0,0), detached=True)
        def local(p):
            return [round(8+(v-o)*16*UNIT[self.kind],6) for v,o in zip(p,(8,-5,8))]
        for elem in self.parts:
            for key in ("from","to"):
                elem[key]=local(elem[key])
            elem["rotation"]["origin"]=local(elem["rotation"]["origin"])
        return {"ambientocclusion":False,"textures":self.model([])["textures"],"elements":self.parts}

    def build(self):
        self.handle()
        self.reel()
        tip=self.shaft()
        if not self.cast:
            self.tackle(tip)
        return self.model(self.parts)

    def model(self, parts):
        path="cloudx_fishing:item/rods/"
        # 所有件使用同一个均匀变换，圆形轮子和曲柄不会被长轴缩放拉扁。
        factor=26*UNIT[self.kind]/LENGTH[self.kind]
        def map_point(v):
            return [round(8+(v[0]-8)*factor,6),round(-5+(v[1]+5)*factor,6),round(8+(v[2]-8)*factor,6)]
        for e in parts:
            for field in ("from","to"):
                e[field]=map_point(e[field])
            if "rotation" in e:
                e["rotation"]["origin"]=map_point(e["rotation"]["origin"])
        return {"ambientocclusion":False,"gui_light":"front",
                "textures":{"finish":path+self.kind+"/"+self.tier,"detail":path+"hardware/"+self.tier,
                            "surface":path+self.kind+"/"+self.tier+"_surface","particle":"#finish"},
                "display":mounts(self.kind,self.cast),"elements":parts}
