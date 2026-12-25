"""在 cloudx_fishing_rods 副本上生成 25 把双状态立体竿。"""
from pathlib import Path
import json
import re
import sys
from rod_materials import FINISH, KINDS, metal_atlas
from rod_surfaces import surfaces, machine_faces
from rod_geometry import Rod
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
        def dispatch(idle, active):
            return ["type: minecraft:range_dispatch","property: minecraft:custom_model_data",
                    "index: 1","entries:","  - threshold: 210","    model:",
                    *["      "+line for line in active],
                    "  - threshold: 221","    model:","      type: minecraft:model","      path: "+idle,
                    "fallback:","  type: minecraft:model","  path: "+idle]

        composite=["type: minecraft:composite",
                   "# 浮点索引 1 控制弯曲或伸缩，2 控制轮轴角度。",
                   "models:","  - type: minecraft:model","    path: "+base+"_cast"]
        for prefix,index,count in [("tip",1,11 if kind in ("pole","iso","surf") else 6),
                                   ("wheel",2,0 if kind=="pole" else 12)]:
            if count:
                composite.extend(line[8:] for line in frames(prefix,index,range(count)))
        lines=["    # 禁止模型帧变化时客户端重复压低手臂。布尔值。",
               "    hand-animation-on-swap: false",
               "    # 背包与快捷栏固定使用单独的 48 像素图标。",
               "    model:", "      type: minecraft:select", "      property: minecraft:display_context",
               "      cases:", "        - when: [gui]", "          model:"]
        lines.extend("            "+line for line in dispatch(gui,["type: minecraft:model","path: "+gui+"_cast"]))
        # 只有会话期间的手持模型让位给展示竿，GUI 和展示实体共用原物品 ID。
        lines.extend(["        # 两只手的抛竿图像由世界展示实体绘制。未抛竿显示原握持模型。",
                      "        - when: [firstperson_righthand, firstperson_lefthand, thirdperson_righthand, thirdperson_lefthand]",
                      "          model:"])
        lines.extend("            "+line for line in dispatch(base,["type: minecraft:model","path: cloudx_fishing:item/rod_hidden"]))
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
    for step in range(11 if rod.telescopic else 6):
        rod.parts=[]
        rod.extension=1 if step<6 else (step-6)/5
        rod.flex=step/5 if step<6 else .04
        rod.shaft()
        yield "_tip"+str(step),rod.model(rod.parts)
    if kind!="pole":
        for step in range(12):
            rod.parts=[]
            rod.phase=step
            rod.reel()
            yield "_wheel"+str(step),rod.model(rod.parts[rod._moving_start:rod._moving_end])


def telescopic_items(assets,kind,tier):
    # 两个展示共用末环坐标系。竿节只沿竿轴拢缩，握把与轮座始终保持真实大小。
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
    for name,value in (("grip",grip),("shaft",frames("tip",1,11))):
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
        s = display_models(s)
        config.write_text(s,"utf-8")
        for folder in (textures, models):
            (folder/"gui"/kind).mkdir(parents=True,exist_ok=True)
        for tier in FINISH:
            telescopic_items(assets,kind,tier)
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
                assert model["elements"] and f"cloudx_fishing:item/rods/{kind}/{name}" in s
                for e in model["elements"]:
                    assert all(-16 <= lo < hi <= 32 for lo,hi in zip(e["from"],e["to"]))
                    assert all(0<=v<=16 for f in e["faces"].values() for v in f["uv"])
                (models/kind/(name+".json")).write_text(json.dumps(model,separators=(",",":")),"utf-8")
    build_line(assets)
    hidden={"textures":{"particle":"cloudx_fishing:item/leader"},"elements":[]}
    (assets/"models/item/rod_hidden.json").write_text(json.dumps(hidden),"utf8")
    meta = root/"pack.yml"
    s = re.sub(r"(?m)^version: .*","version: 2.7.6",meta.read_text("utf-8"))
    meta.write_text(re.sub(r"(?m)^description: .*","description: 五类鱼竿、导环与动态线共用世界空间坐标，兼容不同视场角",s),"utf-8")


if __name__=="__main__":
    build(Path(sys.argv[1]))
