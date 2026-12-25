"""26.3 原生手持物品。手腕坐标由客户端提供，所有部件在原始模型空间共用同一个握点。"""
import math
from functools import lru_cache

import numpy as np
from rod_flex import rotation
from rod_geometry import HELD, LENGTH, UNIT, SEAT, camera_angles


def model(path):
    return {"type": "model", "model": path}


def dispatch(index, fallback, choices):
    return {"type": "range_dispatch", "property": "custom_model_data", "index": index,
            "fallback": fallback,
            "entries": [{"threshold": key, "model": value} for key, value in choices]}


@lru_cache(maxsize=3200)
def frame(kind, first, delta, left=False):
    # ItemTransform.apply 已执行中心平移，localTransform 作用在尚未减 0.5 的顶点上。
    # 左右手的局部 X 轴相同，镜像交给原生 display，不能再次翻转握点。
    seat = SEAT[kind] * UNIT[kind] * 26 / LENGTH[kind]
    pivot = np.array([.5, (seat - 5) / 16, .5])
    if first:
        # 第一人称相机离握把更远，按导环射线重算俯仰，过顶后仍保留后摆方向。
        home = HELD[kind][0]
        start, side = camera_angles(kind, home)
        pitch, target_side = camera_angles(kind, home + delta)
        # 客户端仅镜像 display，不会再镜像复合模型的局部矩阵。
        if left:
            side, target_side = -side, -target_side
        initial = rotation(1, math.radians(-side)) @ rotation(0, math.radians(start - 90))
        target = rotation(1, math.radians(-target_side)) @ rotation(0, math.radians(pitch - 90))
        turn = initial.T @ target
    else:
        turn = rotation(0, math.radians(delta))
    matrix = np.eye(4)
    matrix[:3, :3] = turn
    matrix[:3, 3] = pivot - turn @ pivot
    # 26.3 的 ExtraCodecs.MATRIX4F 按 (i >> 2, i & 3) 逐行解码。
    return [round(float(v), 7) for v in matrix.ravel()]


def hand_item(kind, tier):
    base = f"cloudx_fishing:item/rods/{kind}/{tier}"
    gui = base.replace("rods/", "rods/gui/")
    normal = 11 if kind in ("pole", "iso", "surf") else 6

    def part(name, index, values):
        return dispatch(index, model(base + "_" + name + "0"),
                        ((210+i, model(f"{base}_{name}{i}")) for i in values if i))

    parts = [model(base + "_cast"), part("tip", 1, [*range(6), *range(normal, normal+5)])]
    if kind != "pole":
        parts.append(part("wheel", 2, range(12)))
    contexts = [{"when": ["gui"], "model": dispatch(1, model(gui), [(210, model(gui + "_cast"))])}]
    # 两个第一人称视角有各自的水平投影。第三人称只有俯仰变化，左右手共用同一棵模型树。
    for views, index, start, low, high in [
            (["firstperson_righthand"], 3, 300, -95, 125),
            (["firstperson_lefthand"], 3, 300, -95, 125),
            (["thirdperson_righthand", "thirdperson_lefthand"], 4, 600, -65, 100)]:
        first = index == 3
        left = views[0] == "firstperson_lefthand"
        choices = []
        if not first:
            # 坐姿待机仍用带垂钩的整竿，18° 为乘坐角经过 ITEM 持物姿势折半后的差值。
            choices.append((418, {**model(base), "transformation": frame(kind, False, -18)}))
            choices.append((423, {**model(base), "transformation": frame(kind, False, 23)}))
        choices.extend((start+n, {"type": "composite", "transformation": frame(kind, first, n, left),
                                  "models": parts}) for n in range(low, high+1))
        contexts.append({"when": views,
                         "model": dispatch(index, model(base), choices)})
    return {"hand_animation_on_swap": False, "oversized_in_gui": True,
            "model": {"type": "select", "property": "display_context", "cases": contexts,
                      "fallback": model(base)}}
