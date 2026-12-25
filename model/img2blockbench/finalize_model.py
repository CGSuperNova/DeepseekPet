"""Finalize the img2blockbench build for BetterModel.

- img2blockbench authors the face on +Z (south), as seen in its demo viewer.
- BetterModel applies invertXZ() when converting a BlockBench model to the
  Minecraft entity space (BlockBench models face -Z north; the entity faces +Z
  at yaw 0).  So the finished model is rotated 180 deg around Y here, with the
  per-face UV rectangles mirrored so every face keeps its intended look.
- Texture metadata (width/height/uv_width/uv_height) is filled in for the
  BetterModel ModelTexture record, and the PNG is embedded as a base64 data URI.

Usage: py finalize_model.py
"""
import base64
import json
import pathlib
import shutil
import struct

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BUILD = HERE / "build"
OUT = ROOT / "model"
IA = ROOT / "itemsadder-content" / "whalechan" / "entity" / "whalechan"

faces = ("north", "east", "south", "west", "up", "down")
swap_face = {
    "north": "south", "south": "north",
    "east": "west", "west": "east",
    "up": "up", "down": "down",
}


def rot180(v):
    return [-v[0], v[1], -v[2]]


def fix_uv(face, uv):
    u1, v1, u2, v2 = uv
    if face in ("north", "south", "east", "west"):
        return [u2, v1, u1, v2]
    return [u2, v2, u1, v1]


def main():
    model = json.loads((BUILD / "whalechan.bbmodel").read_text(encoding="utf-8"))
    png = BUILD / "whalechan.png"
    png_bytes = png.read_bytes()
    if png_bytes[:8] != b"\x89PNG\r\n\x1a\n":
        raise SystemExit("not a PNG: " + str(png))
    w, h = struct.unpack(">II", png_bytes[16:24])

    # ---- rotate geometry 180 deg around Y (front -> -Z, Blockbench/Minecraft north) ----
    for el in model.get("elements", []):
        frm, to = el["from"], el["to"]
        el["from"] = [min(-frm[0], -to[0]), frm[1], min(-frm[2], -to[2])]
        el["to"] = [max(-frm[0], -to[0]), to[1], max(-frm[2], -to[2])]
        if "origin" in el:
            el["origin"] = rot180(el["origin"])
        if "rotation" in el:
            rx, ry, rz = el["rotation"]
            el["rotation"] = [-rx, ry, -rz]
        old_faces = el.get("faces", {})
        new_faces = {}
        for old_face in faces:
            f = old_faces.get(old_face)
            if not f:
                continue
            nf = dict(f)
            nf["uv"] = fix_uv(old_face, f["uv"])
            new_faces[swap_face[old_face]] = nf
        el["faces"] = new_faces

    def walk(node):
        if isinstance(node, dict):
            if "origin" in node:
                node["origin"] = rot180(node["origin"])
            if "rotation" in node:
                rx, ry, rz = node["rotation"]
                node["rotation"] = [-rx, ry, -rz]
            for child in node.get("children", []):
                walk(child)

    for g in model.get("outliner", []):
        walk(g)

    # ---- texture metadata for BetterModel ModelTexture ----
    data_uri = "data:image/png;base64," + base64.b64encode(png_bytes).decode("ascii")
    for tex in model.get("textures", []):
        tex["source"] = data_uri
        tex["width"] = w
        tex["height"] = h
        tex["uv_width"] = w
        tex["uv_height"] = h
        tex["frame_time"] = 1
        tex["frame_interpolate"] = False
        tex["particle"] = True
        tex["use_as_default"] = True
    model.setdefault("img2blockbench", {})["front_axis"] = "negative_z"
    model["img2blockbench"]["source_build"] = "img2blockbench Route 2; rotated 180deg Y for BetterModel invertXZ"

    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "whalechan.bbmodel").write_text(json.dumps(model, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    shutil.copyfile(png, OUT / "whalechan.png")
    IA.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(OUT / "whalechan.bbmodel", IA / "whalechan.bbmodel")
    shutil.copyfile(png, IA / "whalechan.png")
    print("finalized ->", OUT / "whalechan.bbmodel", "| texture", w, "x", h, "| elements", len(model["elements"]))


if __name__ == "__main__":
    main()
