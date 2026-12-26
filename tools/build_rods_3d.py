"""在 cloudx_fishing_rods 副本上生成 25 把双状态立体竿。"""
from pathlib import Path
import json
import re
import sys
from rod_materials import FINISH, KINDS, metal_atlas
from rod_surfaces import surfaces, machine_faces
from rod_geometry import Rod
from rod_hand import cast_item, hand_item
from rod_flex import BENDS, bend_shaft
from rod_icons import icon
from line_assets import build_line


def display_models(source):
    # 使用 CE 的原生物品组件指定独立定义，沿用原 ID，保留服主改过的名称及物品属性。
    pattern=r"(?ms)^    # (?:原版抛线条件|按显示场景|禁止模型帧).*?path: cloudx_fishing:item/rods/(?:gui/)?(\w+)/(platinum|gold|diamond|alloy|crystal)\s*\n.*?(?=\n  # |\Z)"
    def wrap(match):
        kind,tier=match.group(1,2)
        return ("        # 26.3 原生手持模型，固定为本竿对应的物品 ID。动作由插件填写，空值显示静止竿。\n"
                f"        minecraft:item_model: cloudx_fishing:rod_{kind}_{tier}\n")
    if source.count("minecraft:item_model: cloudx_fishing:rod_") != 5:
        source=re.sub(pattern,wrap,source)
    assert source.count("minecraft:item_model: cloudx_fishing:rod_")==5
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


def build(root):
    assets = root/"resourcepack/assets/cloudx_fishing"
    models = assets/"models/item/rods"
    # 0.1.46 的静态展示竿和 209 透明竿帧均已由物品模型替代。
    for kind in KINDS:
        for tier in FINISH:
            (assets/"items/held"/kind/(tier+".json")).unlink(missing_ok=True)
            (models/kind/(tier+"_held.json")).unlink(missing_ok=True)
    (assets/"models/item/rod_hidden.json").unlink(missing_ok=True)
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
            key=f"rod_{kind}_{tier}"
            assert "minecraft:item_model: cloudx_fishing:"+key in s
            (assets/"items").mkdir(parents=True,exist_ok=True)
            cast_dir = assets/"items/cast"/kind
            cast_dir.mkdir(parents=True, exist_ok=True)
            (cast_dir/(tier+".json")).write_text(json.dumps(cast_item(kind,tier),separators=(",",":")),"utf-8")
            item_model=hand_item(kind,tier)
            (assets/"items"/(key+".json")).write_text(json.dumps(item_model,separators=(",",":")),"utf-8")
            # 抛投前与回收末段复用静止竿的小钩造型，线长和方向由服务端驱动。
            tackle=f"{tier}_tackle"
            item=assets/"items/tackle"/kind
            item.mkdir(parents=True,exist_ok=True)
            path=f"cloudx_fishing:item/rods/{kind}/{tackle}"
            (item/(tier+".json")).write_text(json.dumps({"model":{"type":"minecraft:model","model":path}}),"utf8")
            (models/kind).mkdir(parents=True,exist_ok=True)
            shape=Rod(kind,tier,False).hanging_model()
            (models/kind/(tackle+".json")).write_text(json.dumps(shape,separators=(",",":")),"utf8")
            surfaces(kind,tier).save(textures/kind/(tier+"_surface.png"))
            metal_atlas(kind,tier).save(textures/kind/(tier+".png"))
            for cast in (False,True):
                name = tier + ("_cast" if cast else "")
                sprite = f"cloudx_fishing:item/rods/gui/{kind}/{name}"
                icon(kind,tier,cast).save(textures/"gui"/kind/(name+".png"))
                flat = {"parent":"minecraft:item/generated","textures":{"layer0":sprite}}
                (models/"gui"/kind/(name+".json")).write_text(json.dumps(flat),"utf-8")
            for suffix,model in [("",Rod(kind,tier,False).build()),*motion(kind,tier)]:
                name=tier+suffix
                assert model.get("elements") or "parent" in model
                for e in model.get("elements", []):
                    assert all(-16 <= lo < hi <= 32 for lo,hi in zip(e["from"],e["to"]))
                    assert all(0<=v<=16 for f in e["faces"].values() for v in f["uv"])
                (models/kind/(name+".json")).write_text(json.dumps(model,separators=(",",":")),"utf-8")
    build_line(assets)
    meta = root/"pack.yml"
    s = re.sub(r"(?m)^version: .*","version: 2.7.10",meta.read_text("utf-8"))
    meta.write_text(re.sub(r"(?m)^description: .*","description: 待机竿随手臂，出竿期间鱼竿末环与鱼线共用世界坐标",s),"utf-8")


if __name__=="__main__":
    build(Path(sys.argv[1]))
