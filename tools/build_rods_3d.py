"""在 cloudx_fishing_rods 副本上生成 25 把双状态立体竿。"""
from pathlib import Path
import json
import re
import sys
from rod_materials import FINISH, KINDS, metal_atlas
from rod_surfaces import surfaces, machine_faces
from rod_geometry import Rod, mounts
from rod_flex import BENDS, bend_shaft
from rod_icons import icon
from line_assets import build_line


def display_models(source):
    # 仅替换每个物品的模型段，保留物品数据。
    def wrap(match):
        kind,tier=match.group(1,2)
        base=f"cloudx_fishing:item/rods/{kind}/{tier}"
        gui=base.replace("rods/","rods/gui/")
        def frames(prefix,index,values):
            lines=["          - type: minecraft:range_dispatch",
                   "            property: minecraft:custom_model_data",
                   f"            index: {index}",
                   "            fallback:",
                   "              type: minecraft:model",
                   f"              path: {base}_{prefix}0",
                   "            entries:"]
            for v in values:
                lines.extend([f"              - threshold: {210+v}",
                              "                model:",
                              "                  type: minecraft:model",
                              f"                  path: {base}_{prefix}{v}"])
            return lines
        # 会话帧同时控制图标、第一和第三人称。判定钩只留在服务端。
        def dispatch(idle, active, held=False):
            # 209 只隐藏已交给世界展示的主手。背包图标和掉落物沿用未抛竿模型。
            waiting = (["  - threshold: 209","    model:","      type: minecraft:model",
                        "      path: cloudx_fishing:item/rod_hidden"] if held else [])
            return ["type: minecraft:range_dispatch","property: minecraft:custom_model_data",
                    "index: 1","entries:",*waiting,"  - threshold: 210","    model:",
                    *["      "+line for line in active],
                    "  - threshold: 221","    model:","      type: minecraft:model","      path: "+idle,
                    "fallback:","  type: minecraft:model","  path: "+idle]

        composite=["type: minecraft:composite",
                   "# 浮点索引 1 控制竿梢弯曲，2 控制轮轴角度。",
                   "models:","  - type: minecraft:model","    path: "+base+"_cast"]
        for prefix,index,count in [("tip",1,11),
                                   ("wheel",2,0 if kind=="pole" else 12)]:
            if count:
                composite.extend(line[8:] for line in frames(prefix,index,range(count)))
        lines=["    # 禁止模型帧变化时客户端重复压低手臂。布尔值。",
               "    hand-animation-on-swap: false",
               "    # 背包与快捷栏固定使用单独的 48 像素图标。",
               "    model:", "      type: minecraft:select", "      property: minecraft:display_context",
               "      cases:", "        - when: [gui]", "          model:"]
        lines.extend("            "+line for line in dispatch(gui,["type: minecraft:model","path: "+gui+"_cast"]))
        # 世界展示成功才让手持模型让位，GUI 与展示实体共用原物品 ID。
        lines.extend(["        # 手持索引 209 为已接管的待机竿，210 至 220 为动作。其他值回退到原握姿。",
                      "        - when: [firstperson_righthand, firstperson_lefthand, thirdperson_righthand, thirdperson_lefthand]",
                      "          model:"])
        lines.extend("            "+line for line in dispatch(base,["type: minecraft:model","path: cloudx_fishing:item/rod_hidden"],held=True))
        lines.extend(["      # 展示竿索引 1 为 210 至 220 的动作帧，索引 2 为独立轮组。","      fallback:"])
        lines.extend("        "+line for line in dispatch(base,composite))
        return "\n".join(lines)+"\n"
    pattern=r"(?ms)^    # (?:原版抛线条件|按显示场景|禁止模型帧).*?path: cloudx_fishing:item/rods/(?:gui/)?(\w+)/(platinum|gold|diamond|alloy|crystal)\s*\n.*?(?=\n  # |\Z)"
    source,count=re.subn(pattern,wrap,source)
    assert count==5
    return source


def motion(kind,tier):
    rod=Rod(kind,tier,True)
    rod.handle()
    rod.reel()
    start,end=rod._moving_start,rod._moving_end
    yield "_cast",rod.model(rod.parts[:start]+rod.parts[end:])
    normal = 11 if rod.telescopic else 6
    for step in range(normal):
        rod.parts=[]
        if step>=6:
            # 保留旧资源索引，兼容旧手持数据。未启用的套节帧直接引用直竿。
            yield "_tip"+str(step), {"parent": f"cloudx_fishing:item/rods/{kind}/{tier}_tip0"}
            continue
        rod.flex=step/5
        rod.shaft()
        yield "_tip"+str(step),rod.model(rod.parts)
    # 每类竿共用一份挠曲几何，其他四个品阶只替换贴图，避免重复分发大模型。
    for index, bend in enumerate(BENDS, normal):
        suffix = "_tip" + str(index)
        if tier == "platinum":
            rod.parts = []
            rod.flex = 0
            rod.shaft()
            bend_shaft(rod, bend)
            yield suffix, rod.model(rod.parts)
        else:
            yield suffix, {"parent": f"cloudx_fishing:item/rods/{kind}/platinum{suffix}",
                           "textures": rod.model([])["textures"]}
    if kind!="pole":
        for step in range(12):
            rod.parts=[]
            rod.phase=step
            rod.reel()
            yield "_wheel"+str(step),rod.model(rod.parts[rod._moving_start:rod._moving_end])


def telescopic_items(assets,kind,tier):
    # 长竿两件共用末环坐标系和等比缩放，握把、轮组和竿身一同转动。
    if kind not in ("pole","iso","surf"):
        return
    base=f"cloudx_fishing:item/rods/{kind}/{tier}"
    def model(key):
        return {"type":"minecraft:model","model":base+"_"+key}
    def frames(label,index,count):
        return {"type":"minecraft:range_dispatch","property":"minecraft:custom_model_data",
                "index":index,"fallback":model(label+"0"),
                "entries":[{"threshold":210+i,"model":model(label+str(i))} for i in range(count)]}
    grip=model("cast")
    if kind!="pole":
        grip={"type":"minecraft:composite","models":[grip,frames("wheel",2,12)]}
    root=assets/"items/rig"/kind
    root.mkdir(parents=True,exist_ok=True)
    for name,value in (("grip",grip),("shaft",frames("tip",1,11+len(BENDS)))):
        (root/f"{tier}_{name}.json").write_text(json.dumps({"model":value},separators=(",",":")),"utf8")


def build(root):
    assets = root/"resourcepack/assets/cloudx_fishing"
    models = assets/"models/item/rods"
    textures = assets/"textures/item/rods"
    (textures/"hardware").mkdir(parents=True, exist_ok=True)
    for tier in FINISH:
        machine_faces(tier).save(textures/"hardware"/(tier+".png"))
    for kind in KINDS:
        config = root/"configuration/rods"/(kind+".yml")
        s = config.read_text("utf-8").replace("不同2D贴图", "不同立体模型")
        # 26.3 中右键和攻击是两个组件，特殊竿的模型独立驱动右键动作。
        if "minecraft:interact_animation" not in s:
            s = s.replace("      unbreakable: true","""      unbreakable: true
      # 原版数据组件，仅更改本竿的右键动作，左键攻击保持原样。
      components:
        # 26.3 将交互动作和攻击动作分开。保留 minecraft 命名空间。
        minecraft:interact_animation:
          # none 交给插件甩竿，whack 使用原版挥手，stab 为刺击。
          type: none
          # 单位为刻，允许非负整数。使用 1 避免右键重复甩动手臂。
          duration: 1""")
        assert s.count("minecraft:interact_animation")==5
        s = display_models(s)
        config.write_text(s,"utf-8")
        for folder in (textures, models):
            (folder/"gui"/kind).mkdir(parents=True,exist_ok=True)
        for tier in FINISH:
            telescopic_items(assets,kind,tier)
            # 抛投前与回收末段复用静止竿的小钩造型，线长和方向由服务端驱动。
            tackle=f"{tier}_tackle"
            item=assets/"items/tackle"/kind
            item.mkdir(parents=True,exist_ok=True)
            path=f"cloudx_fishing:item/rods/{kind}/{tackle}"
            (item/(tier+".json")).write_text(json.dumps({"model":{"type":"minecraft:model","model":path}}),"utf8")
            (models/kind).mkdir(parents=True,exist_ok=True)
            shape=Rod(kind,tier,False).hanging_model()
            (models/kind/(tackle+".json")).write_text(json.dumps(shape,separators=(",",":")),"utf8")
            # 静止时只需一个实体。继承完整竿，仅将展示原点改到和动作模型相同的末环。
            item=assets/"items/held"/kind
            item.mkdir(parents=True,exist_ok=True)
            name=f"cloudx_fishing:item/rods/{kind}/{tier}"
            (item/(tier+".json")).write_text(json.dumps({"model":{"type":"minecraft:model","model":name+"_held"}}),"utf8")
            held={"parent":name,"display":{"fixed":mounts(kind,True)["fixed"]}}
            (models/kind/(tier+"_held.json")).write_text(json.dumps(held,separators=(",",":")),"utf8")
            surfaces(kind,tier).save(textures/kind/(tier+"_surface.png"))
            metal_atlas(kind,tier).save(textures/kind/(tier+".png"))
            for cast in (False,True):
                name = tier + ("_cast" if cast else "")
                assert f"cloudx_fishing:item/rods/{kind}/{name}" in s
                sprite = f"cloudx_fishing:item/rods/gui/{kind}/{name}"
                assert sprite in s
                icon(kind,tier,cast).save(textures/"gui"/kind/(name+".png"))
                flat = {"parent":"minecraft:item/generated","textures":{"layer0":sprite}}
                (models/"gui"/kind/(name+".json")).write_text(json.dumps(flat),"utf-8")
            for suffix,model in [("",Rod(kind,tier,False).build()),*motion(kind,tier)]:
                name=tier+suffix
                # 伸缩竿的抛投挠曲帧只由独立的 shaft 物品引用，手持标记仍保持原范围。
                if not (suffix.startswith("_tip") and int(suffix[4:]) >= 11):
                    assert f"cloudx_fishing:item/rods/{kind}/{name}" in s
                assert model.get("elements") or "parent" in model
                for e in model.get("elements", []):
                    assert all(-16 <= lo < hi <= 32 for lo,hi in zip(e["from"],e["to"]))
                    assert all(0<=v<=16 for f in e["faces"].values() for v in f["uv"])
                (models/kind/(name+".json")).write_text(json.dumps(model,separators=(",",":")),"utf-8")
    build_line(assets)
    hidden={"textures":{"particle":"cloudx_fishing:item/leader"},"elements":[]}
    (assets/"models/item/rod_hidden.json").write_text(json.dumps(hidden),"utf8")
    meta = root/"pack.yml"
    s = re.sub(r"(?m)^version: .*","version: 2.7.8",meta.read_text("utf-8"))
    meta.write_text(re.sub(r"(?m)^description: .*","description: 五类鱼竿、导环与动态线共用世界空间坐标，兼容不同视场角",s),"utf-8")


if __name__=="__main__":
    build(Path(sys.argv[1]))
