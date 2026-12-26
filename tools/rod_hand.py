"""26.3 原生手持物品。手腕坐标由客户端提供，所有部件在原始模型空间共用同一个握点。"""
import math
from functools import lru_cache

import numpy as np
from rod_flex import rotation
from rod_geometry import LENGTH, UNIT, SEAT


def model(path):
    return {"type": "model", "model": path}


def dispatch(index, fallback, choices):
    return {"type": "range_dispatch", "property": "custom_model_data", "index": index,
            "fallback": fallback,
            "entries": [{"threshold": key, "model": value} for key, value in choices]}


@lru_cache(maxsize=3200)
def frame(kind, delta):
    # ItemTransform.apply 已执行中心平移，localTransform 作用在尚未减 0.5 的顶点上。
    # 左右手的局部 X 轴相同，镜像交给原生 display，不能再次翻转握点。
    seat = SEAT[kind] * UNIT[kind] * 26 / LENGTH[kind]
    pivot = np.array([.5, (seat - 5) / 16, .5])
    turn = rotation(0, math.radians(delta))
    matrix = np.eye(4)
    matrix[:3, :3] = turn
    matrix[:3, 3] = pivot - turn @ pivot
    # 26.3 的 ExtraCodecs.MATRIX4F 按 (i >> 2, i & 3) 逐行解码。
    return [round(float(v), 7) for v in matrix.ravel()]


def cast_item(kind, tier):
    # NONE 场景下物品顶点先经局部变换再减去半格。将末环移到模型中心，
    # 使整个复合竿旋转、弯曲和换帧时都绕鱼线起点旋转。
    from rod_geometry import Rod
    rod = Rod(kind, tier, True)
    gx, gy = rod.shaft()
    scale = UNIT[kind] * 26 / (16 * LENGTH[kind])
    move = np.eye(4)
    move[:3, 3] = [-gx * scale, 13 / 16 - gy * scale, 0]
    base = f"cloudx_fishing:item/rods/{kind}/{tier}"
    normal = 11 if kind in ("pole", "iso", "surf") else 6

    def part(name, index, values):
        return dispatch(index, model(base + "_" + name + "0"),
                        ((210+i, model(f"{base}_{name}{i}")) for i in values if i))

    parts = [model(base + "_cast"), part("tip", 1, [*range(6), *range(normal, normal+5)])]
    if kind != "pole":
        parts.append(part("wheel", 2, range(12)))
    return {"model": {"type": "composite", "models": parts,
                      "transformation": [round(float(v), 8) for v in move.ravel()]}}


def hand_item(kind, tier):
    base = f"cloudx_fishing:item/rods/{kind}/{tier}"
    gui = base.replace("rods/", "rods/gui/")
    # 第六个数仅在三件展示均成功创建后写入，旧版姿态或背包图标不隐藏。
    idle = model(base)
    third = dispatch(4, idle, [(418, {**idle, "transformation": frame(kind, -18)}),
                               (423, {**idle, "transformation": frame(kind, 23)})])
    hidden = [(748, {"type": "empty"}), (749, idle)]
    contexts = [
        {"when": ["gui"], "model": dispatch(1, model(gui), [(210, model(gui + "_cast"))])},
        {"when": ["firstperson_righthand", "firstperson_lefthand"], "model": dispatch(5, idle, hidden)},
        {"when": ["thirdperson_righthand", "thirdperson_lefthand"], "model": dispatch(5, third, hidden)}]
    return {"hand_animation_on_swap": False, "oversized_in_gui": True,
            "model": {"type": "select", "property": "display_context", "cases": contexts,
                      "fallback": idle}}
