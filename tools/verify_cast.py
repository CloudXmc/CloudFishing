"""从 CraftEngine 生成包独立测量末环、手竿红梢和两种线的几何端点。"""
import json
import sys
from zipfile import ZipFile

import numpy as np
from rod_flex import orientation


def check(pack):
    def asset(path):
        return json.loads(pack.read("assets/cloudx_fishing/" + path + ".json"))

    def geometry(node):
        data = node
        path = node["model"]
        for _ in range(8):
            data = asset("models/" + path.split(":")[1])
            if "elements" in data:
                return data["elements"]
            path = data["parent"]
        raise ValueError(path)

    def center(part):
        return (np.array(part["from"]) + part["to"]) / 2

    def endpoint(part, sign):
        r = part["rotation"]
        origin = np.array(r["origin"])
        pt = center(part)
        pt[1] = part["from" if sign < 0 else "to"][1]
        return ((orientation(r) @ (pt-origin) + origin) / 16 - .5) * [-1, 1, -1]

    wires = {}
    for name in ("leader", "leader_taut"):
        for entry in asset("items/"+name)["model"]["entries"]:
            parts = geometry(entry["model"])
            start, end = endpoint(parts[0], -1), endpoint(parts[-1], 1)
            assert np.linalg.norm(start) < 1e-6 and np.linalg.norm(end-1) < 1e-6
            wires[name, entry["threshold"]] = start
    assert len(wires) == 34
    tips = {}
    combinations = 0
    for kind in ("lure", "fly", "pole", "iso", "surf"):
        for tier in ("gold", "alloy", "platinum", "crystal", "diamond"):
            hand = asset(f"items/rod_{kind}_{tier}")["model"]
            views = set()
            for case in hand["cases"]:
                if "gui" in case["when"]:
                    continue
                views.update(case["when"])
                switch = case["model"]
                assert switch["index"] == 5 and switch["fallback"]["type"] != "empty"
                assert [(e["threshold"], e["model"]["type"]) for e in switch["entries"]] == [(748,"empty"),(749,"model")]
            assert len(views) == 4
            cast = asset(f"items/cast/{kind}/{tier}")["model"]
            transform = np.array(cast["transformation"], dtype=np.float32).reshape(4,4)
            base, tip, *reel = cast["models"]
            assert geometry(base) and tip["index"] == 1
            wheels = 1
            if kind != "pole":
                wheel, = reel
                assert wheel["index"] == 2 and geometry(wheel["fallback"])
                assert all(geometry(e["model"]) for e in wheel["entries"])
                wheels += len(wheel["entries"])
                assert wheels == 12
            else:
                assert not reel
            neutral = geometry(tip["fallback"])
            # 只在直竿上选最靠前的八片金属，弯曲帧按同一组零件追踪。
            metal = [i for i, e in enumerate(neutral) if next(iter(e["faces"].values()))["texture"] == "#finish"]
            ring = sorted(metal, key=lambda i: center(neutral[i])[1])[-8:]
            for entry in [{"threshold":210, "model":tip["fallback"]}, *tip["entries"]]:
                parts = geometry(entry["model"])
                if kind == "pole":
                    # 红梢是实心端件，检查出线点是否落在端件内部。
                    part = parts[-1]
                    pivot = center(part)
                    point = np.linalg.solve(transform, [.5,.5,.5,1])[:3]*16
                    local = orientation(part.get("rotation", {})).T @ (point-pivot) + pivot
                    assert np.all(local >= part["from"]) and np.all(local <= part["to"]), (kind,tier,local)
                    vertex = point
                else:
                    vertex = np.mean([center(parts[i]) for i in ring], axis=0)
                delta = ((transform @ np.r_[vertex/16,1])[:3] - .5)*[-1,1,-1]
                assert np.linalg.norm(delta) < 1e-6, (kind,tier,entry["threshold"],delta)
                tips[kind,tier,entry["threshold"]-210] = delta
                combinations += wheels
    assert combinations == 2695, combinations
    print("PASS", len(tips), "tips,", combinations, "combinations,", len(wires), "wires")
    return tips, wires


if __name__ == "__main__":
    with ZipFile(sys.argv[1]) as pack:
        check(pack)
