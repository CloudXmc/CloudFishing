"""沿抛投平面弯曲竿节、导环和过环线。全部计算只在构建资源包时执行。"""
import math
import numpy as np

# 与 RodMotion.tip 对应。正值为握把先向前，负值为反向惯性。
BENDS = (1, 2, 3, -1, -2)
STEP_DEGREES = {"lure": 1.55, "fly": 2.1, "surf": 1.45, "pole": 1.8, "iso": 1.65}


def rotation(axis, angle):
    c, s = math.cos(angle), math.sin(angle)
    m = np.eye(3)
    a, b = (axis + 1) % 3, (axis + 2) % 3
    m[a, a], m[b, b], m[a, b], m[b, a] = c, c, -s, s
    return m


def orientation(r):
    if "axis" in r:
        return rotation("xyz".index(r["axis"]), math.radians(r["angle"]))
    x, y, z = (math.radians(r.get(k, 0)) for k in "xyz")
    return rotation(2, z) @ rotation(1, y) @ rotation(0, x)


def angles(m):
    # 26.3 模型按局部 X、Y、Z 顺序旋转。接近垂直切面时合并 X/Z 角。
    c = math.hypot(m[0, 0], m[1, 0])
    y = math.atan2(-m[2, 0], c)
    if c < 1e-8:
        x, z = math.atan2(-m[1, 2], m[1, 1]), 0
    else:
        x, z = math.atan2(m[2, 1], m[2, 2]), math.atan2(m[1, 0], m[0, 0])
    return {k: round(math.degrees(v), 5) for k, v in zip("xyz", (x, y, z))}


def bend_shaft(rod, step):
    # 以握把接缝和末环为弦的两端，细竿梢处曲率更大。局部 +Z 经展示物旋转后指向上方。
    base = rod.shaft_base()
    end = rod.length if rod.kind == "pole" else rod.length - .13
    span = end - base
    gain = math.tan(math.radians(STEP_DEGREES[rod.kind] * step))

    def curve(y):
        t = min(1, max(0, (y - base) / span))
        return span * gain * t * (t ** 1.5 - 1)

    for part in rod.parts:
        lo, hi = np.array(part["from"]), np.array(part["to"])
        center, half = (lo + hi) / 2, (hi - lo) / 2
        y, z = center[1] + 5, center[2] - 8
        original = orientation(part.get("rotation", {}))
        dy = half[1] * original[1, 1]
        if abs(dy) > .30:
            # 长节和细线按两个端点连成弦，补回倾斜产生的长度差，避免接缝透光。
            a, b = curve(y - dy), curve(y + dy)
            slope = (b - a) / (2 * dy)
            shift = (a + b) * .5
            half[1] = math.hypot(half[1], (b - a) * .5)
        else:
            # 导环和金属箍整体随切线旋转，不拉扁环孔。
            t = min(1, max(0, (y - base) / span))
            slope = gain * (2.5 * t ** 1.5 - 1)
            shift = curve(y)
        angle = math.atan(slope)
        center[1] -= z * math.sin(angle)
        center[2] = 8 + shift + z * math.cos(angle)
        part["from"] = (center - half).tolist()
        part["to"] = (center + half).tolist()
        part["rotation"] = {"origin": center.tolist(), **angles(rotation(0, angle) @ original)}
