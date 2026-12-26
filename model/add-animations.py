#!/usr/bin/env python3
"""为鲸鱼娘 .bbmodel 补上 BetterModel 使用的 idle / walk / run 三套动画。

BetterModel 的 EntityTracker 会自动播放 "idle" 与 "walk"（依据实体移动状态），
"run" 由插件按移动速度采样播放（见 BetterModelPetBody#updateMoveAnimation）。

用法：python model/add-animations.py
会就地更新 model/whalechan.bbmodel、model/img2blockbench/build/whalechan.bbmodel、
itemsadder-content/whalechan/entity/whalechan/whalechan.bbmodel 三个副本。
"""
import json
import uuid

FILES = [
    "model/whalechan.bbmodel",
    "model/img2blockbench/build/whalechan.bbmodel",
    "itemsadder-content/whalechan/entity/whalechan/whalechan.bbmodel",
]


def find_groups(node, out):
    """递归收集 outliner 中的 group 节点：name -> uuid。"""
    if isinstance(node, dict):
        if node.get("name") and node.get("uuid"):
            out[node["name"]] = node["uuid"]
        for child in node.get("children", []) or []:
            find_groups(child, out)
    return out


def kf(channel, time, x=0.0, y=0.0, z=0.0):
    return {
        "channel": channel,
        "data_points": [{"x": str(x), "y": str(y), "z": str(z)}],
        "uuid": str(uuid.uuid4()),
        "time": time,
        "color": -1,
        "interpolation": "linear",
        "easing": "linear",
        "easingArgs": [],
    }


def animator(name, keyframes):
    return {"name": name, "type": "bone", "keyframes": keyframes}


def make_animations(groups):
    """按组名生成三套动画；不存在的组自动跳过。"""
    a = {}

    def put(bone, channel, frames):
        if bone not in groups:
            return
        a.setdefault("__bones__" + bone, []).extend(kf(channel, t, *v) for t, v in frames)

    # ---------------- idle：呼吸 + 尾巴轻摆 + 呆毛晃动（2.4s 循环）
    put("body", "position", [(0, (0, 0, 0)), (1.2, (0, 0.35, 0)), (2.4, (0, 0, 0))])
    put("body", "rotation", [(0, (0, 0, 0)), (1.2, (0, 0, 1.2)), (2.4, (0, 0, 0))])
    put("head", "rotation", [(0, (0, 0, 0)), (0.8, (2.0, -2.5, 0)), (1.6, (-1.5, 2.0, 0)), (2.4, (0, 0, 0))])
    put("ahoge", "rotation", [(0, (0, 0, 0)), (0.7, (0, 0, 9)), (1.5, (0, 0, -7)), (2.4, (0, 0, 0))])
    put("hair_back", "rotation", [(0, (0, 0, 0)), (1.2, (2.5, 0, 0)), (2.4, (0, 0, 0))])
    put("tail", "rotation", [(0, (0, 0, 0)), (0.6, (0, 10, 0)), (1.2, (0, 0, 0)), (1.8, (0, -10, 0)), (2.4, (0, 0, 0))])
    put("tail_mid", "rotation", [(0, (0, 0, 0)), (0.6, (0, 14, 0)), (1.2, (0, 0, 0)), (1.8, (0, -14, 0)), (2.4, (0, 0, 0))])
    put("tail_fluke", "rotation", [(0, (0, 0, 0)), (0.6, (0, 18, 0)), (1.2, (0, 0, 0)), (1.8, (0, -18, 0)), (2.4, (0, 0, 0))])
    put("ear_l", "rotation", [(0, (0, 0, 0)), (1.2, (0, 0, -4)), (2.4, (0, 0, 0))])
    put("ear_r", "rotation", [(0, (0, 0, 0)), (1.2, (0, 0, 4)), (2.4, (0, 0, 0))])
    put("arm_l", "rotation", [(0, (0, 0, 0)), (1.2, (2.5, 0, 0)), (2.4, (0, 0, 0))])
    put("arm_r", "rotation", [(0, (0, 0, 0)), (1.2, (2.5, 0, 0)), (2.4, (0, 0, 0))])
    put("forearm_l", "rotation", [(0, (0, 0, 0)), (1.2, (2, 0, 0)), (2.4, (0, 0, 0))])
    put("forearm_r", "rotation", [(0, (0, 0, 0)), (1.2, (2, 0, 0)), (2.4, (0, 0, 0))])
    put("skirt", "rotation", [(0, (0, 0, 0)), (1.2, (0, 0, 1.2)), (2.4, (0, 0, 0))])
    idle = [animator(name[len("__bones__"):], frames) for name, frames in a.items()]
    a.clear()

    # ---------------- walk：四肢交替摆动 + 身体起伏（0.8s 循环，两步）
    put("leg_l", "rotation", [(0, (0, 0, 0)), (0.2, (-24, 0, 0)), (0.4, (0, 0, 0)), (0.6, (24, 0, 0)), (0.8, (0, 0, 0))])
    put("leg_r", "rotation", [(0, (0, 0, 0)), (0.2, (24, 0, 0)), (0.4, (0, 0, 0)), (0.6, (-24, 0, 0)), (0.8, (0, 0, 0))])
    put("arm_l", "rotation", [(0, (0, 0, 0)), (0.2, (20, 0, 0)), (0.4, (0, 0, 0)), (0.6, (-20, 0, 0)), (0.8, (0, 0, 0))])
    put("arm_r", "rotation", [(0, (0, 0, 0)), (0.2, (-20, 0, 0)), (0.4, (0, 0, 0)), (0.6, (20, 0, 0)), (0.8, (0, 0, 0))])
    put("forearm_l", "rotation", [(0, (-8, 0, 0)), (0.4, (-14, 0, 0)), (0.8, (-8, 0, 0))])
    put("forearm_r", "rotation", [(0, (-8, 0, 0)), (0.4, (-14, 0, 0)), (0.8, (-8, 0, 0))])
    put("body", "position", [(0, (0, 0, 0)), (0.2, (0, 0.35, 0)), (0.4, (0, 0, 0)), (0.6, (0, 0.35, 0)), (0.8, (0, 0, 0))])
    put("body", "rotation", [(0, (0, 0, 0)), (0.2, (0, 0, 2)), (0.4, (0, 0, 0)), (0.6, (0, 0, -2)), (0.8, (0, 0, 0))])
    put("head", "rotation", [(0, (0, 0, 0)), (0.2, (1.5, 0, 0)), (0.4, (0, 0, 0)), (0.6, (1.5, 0, 0)), (0.8, (0, 0, 0))])
    put("hair_back", "rotation", [(0, (0, 0, 0)), (0.2, (5, 0, 0)), (0.4, (0, 0, 0)), (0.6, (-3, 0, 0)), (0.8, (0, 0, 0))])
    put("ahoge", "rotation", [(0, (0, 0, 0)), (0.2, (0, 0, 12)), (0.4, (0, 0, -6)), (0.6, (0, 0, 12)), (0.8, (0, 0, 0))])
    put("tail", "rotation", [(0, (0, 0, 0)), (0.2, (0, 12, 0)), (0.4, (0, 0, 0)), (0.6, (0, -12, 0)), (0.8, (0, 0, 0))])
    put("tail_mid", "rotation", [(0, (0, 0, 0)), (0.2, (0, 16, 0)), (0.4, (0, 0, 0)), (0.6, (0, -16, 0)), (0.8, (0, 0, 0))])
    put("tail_fluke", "rotation", [(0, (0, 0, 0)), (0.2, (0, 20, 0)), (0.4, (0, 0, 0)), (0.6, (0, -20, 0)), (0.8, (0, 0, 0))])
    put("skirt", "rotation", [(0, (0, 0, 0)), (0.2, (0, 0, 3)), (0.4, (0, 0, 0)), (0.6, (0, 0, -3)), (0.8, (0, 0, 0))])
    put("ear_l", "rotation", [(0, (0, 0, 0)), (0.2, (0, 0, -6)), (0.4, (0, 0, 0)), (0.6, (0, 0, -2)), (0.8, (0, 0, 0))])
    put("ear_r", "rotation", [(0, (0, 0, 0)), (0.2, (0, 0, 2)), (0.4, (0, 0, 0)), (0.6, (0, 0, 6)), (0.8, (0, 0, 0))])
    walk = [animator(name[len("__bones__"):], frames) for name, frames in a.items()]
    a.clear()

    # ---------------- run：大幅摆臂迈腿 + 前倾 + 节奏更快（0.5s 循环）
    put("leg_l", "rotation", [(0, (0, 0, 0)), (0.125, (-40, 0, 0)), (0.25, (0, 0, 0)), (0.375, (40, 0, 0)), (0.5, (0, 0, 0))])
    put("leg_r", "rotation", [(0, (0, 0, 0)), (0.125, (40, 0, 0)), (0.25, (0, 0, 0)), (0.375, (-40, 0, 0)), (0.5, (0, 0, 0))])
    put("arm_l", "rotation", [(0, (0, 0, 0)), (0.125, (34, 0, 0)), (0.25, (0, 0, 0)), (0.375, (-34, 0, 0)), (0.5, (0, 0, 0))])
    put("arm_r", "rotation", [(0, (0, 0, 0)), (0.125, (-34, 0, 0)), (0.25, (0, 0, 0)), (0.375, (34, 0, 0)), (0.5, (0, 0, 0))])
    put("forearm_l", "rotation", [(0, (-18, 0, 0)), (0.25, (-28, 0, 0)), (0.5, (-18, 0, 0))])
    put("forearm_r", "rotation", [(0, (-18, 0, 0)), (0.25, (-28, 0, 0)), (0.5, (-18, 0, 0))])
    put("body", "position", [(0, (0, 0, 0)), (0.125, (0, 0.5, 0)), (0.25, (0, 0, 0)), (0.375, (0, 0.5, 0)), (0.5, (0, 0, 0))])
    put("body", "rotation", [(0, (-6, 0, 0)), (0.125, (-6, 0, 3)), (0.25, (-6, 0, 0)), (0.375, (-6, 0, -3)), (0.5, (-6, 0, 0))])
    put("head", "rotation", [(0, (3, 0, 0)), (0.125, (5, 0, 0)), (0.25, (3, 0, 0)), (0.375, (5, 0, 0)), (0.5, (3, 0, 0))])
    put("hair_back", "rotation", [(0, (8, 0, 0)), (0.125, (14, 0, 0)), (0.25, (8, 0, 0)), (0.375, (14, 0, 0)), (0.5, (8, 0, 0))])
    put("ahoge", "rotation", [(0, (0, 0, 0)), (0.125, (0, 0, 18)), (0.25, (0, 0, -10)), (0.375, (0, 0, 18)), (0.5, (0, 0, 0))])
    put("tail", "rotation", [(0, (0, 0, 0)), (0.125, (0, 24, 0)), (0.25, (0, 0, 0)), (0.375, (0, -24, 0)), (0.5, (0, 0, 0))])
    put("tail_mid", "rotation", [(0, (0, 0, 0)), (0.125, (0, 30, 0)), (0.25, (0, 0, 0)), (0.375, (0, -30, 0)), (0.5, (0, 0, 0))])
    put("tail_fluke", "rotation", [(0, (0, 0, 0)), (0.125, (0, 36, 0)), (0.25, (0, 0, 0)), (0.375, (0, -36, 0)), (0.5, (0, 0, 0))])
    put("skirt", "rotation", [(0, (0, 0, 0)), (0.125, (0, 0, 5)), (0.25, (0, 0, 0)), (0.375, (0, 0, -5)), (0.5, (0, 0, 0))])
    put("ear_l", "rotation", [(0, (0, 0, 0)), (0.125, (0, 0, -10)), (0.25, (0, 0, 0)), (0.375, (0, 0, -4)), (0.5, (0, 0, 0))])
    put("ear_r", "rotation", [(0, (0, 0, 0)), (0.125, (0, 0, 4)), (0.25, (0, 0, 0)), (0.375, (0, 0, 10)), (0.5, (0, 0, 0))])
    run = [animator(name[len("__bones__"):], frames) for name, frames in a.items()]

    def pack(name, length, animators):
        return {
            "uuid": str(uuid.uuid4()),
            "name": name,
            "loop": "loop",
            "override": False,
            "length": length,
            "snapping": 24,
            "selected": False,
            "saved": True,
            "path": "",
            "anim_time_update": "",
            "blend_weight": "",
            "start_delay": "",
            "loop_delay": "",
            "animators": {groups[a["name"]]: a for a in animators if a["name"] in groups},
        }

    return [
        pack("idle", 2.4, idle),
        pack("walk", 0.8, walk),
        pack("run", 0.5, run),
    ]


def main():
    for path in FILES:
        with open(path, "r", encoding="utf-8") as f:
            model = json.load(f)
        groups = {}
        for node in model.get("outliner", []):
            find_groups(node, groups)
        # Blockbench 5.0 格式：分组信息放在顶层 groups 数组（outliner 只存 uuid 引用）
        for node in model.get("groups", []) or []:
            find_groups(node, groups)
        model["animations"] = make_animations(groups)
        # 保证键顺序稳定（animations 放在 outliner 后即可，BetterModel 不关心顺序）
        with open(path, "w", encoding="utf-8") as f:
            json.dump(model, f, ensure_ascii=False, indent=2)
            f.write("\n")
        names = [a["name"] for a in model["animations"]]
        print(f"updated {path}: animations={names}, bones={len(groups)}")


if __name__ == "__main__":
    main()
