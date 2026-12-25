"""Minimal orthographic bbmodel renderer (numpy + Pillow) for visual QA.

Usage: py render_preview.py <bbmodel> <out_dir>
Renders front / back / left / right / isometric views and a comparison sheet.
"""
import base64
import io
import json
import math
import pathlib
import sys

import numpy as np
from PIL import Image, ImageDraw

bb_path = pathlib.Path(sys.argv[1]).resolve()
out_dir = pathlib.Path(sys.argv[2]).resolve() if len(sys.argv) > 2 else bb_path.parent / "renders"
out_dir.mkdir(parents=True, exist_ok=True)

model = json.loads(bb_path.read_text(encoding="utf-8"))
tex_el = model["textures"][0]
src = tex_el.get("source") or ""
if src.startswith("data:"):
    tex_bytes = base64.b64decode(src.split(",", 1)[1])
    tex = Image.open(io.BytesIO(tex_bytes)).convert("RGBA")
else:
    tex = Image.open(bb_path.parent / (tex_el.get("path") or "whalechan.png")).convert("RGBA")
tex_np = np.asarray(tex).astype(np.uint8)
TEX_W, TEX_H = tex.size
print("texture", tex.size)


def euler_matrix(rx, ry, rz):
    rx, ry, rz = [math.radians(v) for v in (rx, ry, rz)]
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    mx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    my = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    mz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    # Blockbench: rotate around Z, then Y, then X -> R = Rx * Ry * Rz
    return mx @ my @ mz


elements = []
for el in model["elements"]:
    if el.get("type", "cube") != "cube":
        continue
    frm = np.array(el["from"], dtype=float)
    to = np.array(el["to"], dtype=float)
    origin = np.array(el.get("origin", [0, 0, 0]), dtype=float)
    rot = el.get("rotation", [0, 0, 0])
    R = euler_matrix(*rot)
    corners = np.array([[x, y, z] for x in (frm[0], to[0]) for y in (frm[1], to[1]) for z in (frm[2], to[2])])
    world = (corners - origin) @ R.T + origin
    # index mapping (x,y,z) bits -> world point
    idx = {}
    for xb, x in enumerate((frm[0], to[0])):
        for yb, y in enumerate((frm[1], to[1])):
            for zb, z in enumerate((frm[2], to[2])):
                idx[(xb, yb, zb)] = world[xb * 4 + yb * 2 + zb]
    elements.append({"name": el["name"], "from": frm, "to": to, "R": R, "idx": idx, "faces": el.get("faces", {})})

# face -> (base corner bits (x,y,z), right axis index, right sign, down axis index, down sign)
FACE_DEF = {
    "south": ((0, 1, 1), 0, +1, 1, -1),
    "north": ((1, 1, 0), 0, -1, 1, -1),
    "east": ((1, 1, 1), 2, -1, 1, -1),
    "west": ((0, 1, 0), 2, +1, 1, -1),
    "up": ((0, 1, 0), 0, +1, 2, +1),
    "down": ((0, 0, 1), 0, +1, 2, -1),
}
FACE_NORMAL = {
    "south": (0, 0, 1), "north": (0, 0, -1), "east": (1, 0, 0),
    "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0),
}
AXIS_IDX = {0: 0, 1: 1, 2: 2}


def build_face(el, face):
    base, rax, rs, dax, ds = FACE_DEF[face]

    def corner(rb, db):
        bits = [base[0], base[1], base[2]]
        bits[rax] += rs * rb
        bits[dax] += ds * db
        return el["idx"][tuple(bits)]

    p0 = corner(0, 0)
    p1 = corner(1, 0)
    p2 = corner(1, 1)
    p3 = corner(0, 1)
    uv = el["faces"].get(face, {}).get("uv")
    if not uv:
        return None
    u1, v1, u2, v2 = uv
    uvs = [(u1, v1), (u2, v1), (u2, v2), (u1, v2)]
    n = np.array(FACE_NORMAL[face], dtype=float)
    nw = el["R"] @ n
    return np.array([p0, p1, p2, p3]), uvs, nw


def render(view_name, forward, right, up, scale=16.0):
    f = np.array(forward, dtype=float)
    f = f / np.linalg.norm(f)
    r = np.array(right, dtype=float)
    r = r / np.linalg.norm(r)
    u = np.array(up, dtype=float)
    u = u / np.linalg.norm(u)

    W, H = 560, 760
    cx, cy = W / 2, H / 2 + 20
    center = np.array([0.0, 18.0, 0.0])

    faces = []
    for el in elements:
        for face in el["faces"]:
            built = build_face(el, face)
            if built is None:
                continue
            pts, uvs, nw = built
            # cull back faces
            if float(nw @ f) >= -1e-6:
                continue
            depth = float((pts.mean(axis=0) - center) @ f)
            faces.append((depth, pts, uvs))
    faces.sort(key=lambda t: -t[0])

    canvas = np.zeros((H, W, 4), dtype=np.uint8)

    def proj(p):
        d = p - center
        return np.array([cx + float(d @ r) * scale, cy - float(d @ u) * scale])

    for depth, pts, uvs in faces:
        scr = np.array([proj(p) for p in pts])  # 4x2
        uvpx = np.array(uvs, dtype=float)  # (u,v) in atlas pixels
        # two triangles: (0,1,2) and (0,2,3)
        for tri in ((0, 1, 2), (0, 2, 3)):
            sp = scr[list(tri)]
            tp = uvpx[list(tri)]
            xmin = int(math.floor(max(0, sp[:, 0].min())))
            xmax = int(math.ceil(min(W - 1, sp[:, 0].max())))
            ymin = int(math.floor(max(0, sp[:, 1].min())))
            ymax = int(math.ceil(min(H - 1, sp[:, 1].max())))
            if xmax < xmin or ymax < ymin:
                continue
            xs = np.arange(xmin, xmax + 1)
            ys = np.arange(ymin, ymax + 1)
            gx, gy = np.meshgrid(xs + 0.5, ys + 0.5)
            x1, y1 = sp[0]
            x2, y2 = sp[1]
            x3, y3 = sp[2]
            den = (y2 - y3) * (x1 - x3) + (x3 - x2) * (y1 - y3)
            if abs(den) < 1e-9:
                continue
            a = ((y2 - y3) * (gx - x3) + (x3 - x2) * (gy - y3)) / den
            b = ((y3 - y1) * (gx - x3) + (x1 - x3) * (gy - y3)) / den
            c = 1 - a - b
            inside = (a >= -1e-4) & (b >= -1e-4) & (c >= -1e-4)
            if not inside.any():
                continue
            uu = a * tp[0, 0] + b * tp[1, 0] + c * tp[2, 0]
            vv = a * tp[0, 1] + b * tp[1, 1] + c * tp[2, 1]
            uu = np.clip(np.floor(uu).astype(int), 0, TEX_W - 1)
            vv = np.clip(np.floor(vv).astype(int), 0, TEX_H - 1)
            col = tex_np[vv, uu]
            region = canvas[ymin:ymax + 1, xmin:xmax + 1]
            region[inside] = col[inside]
    img = Image.fromarray(canvas, "RGBA")
    # background
    bg = Image.new("RGBA", (W, H), (236, 240, 246, 255))
    bg.alpha_composite(img)
    bg = bg.convert("RGB")
    d = ImageDraw.Draw(bg)
    d.text((12, 10), view_name, fill=(20, 30, 60))
    return bg


VIEWS = {
    "front": ((0, 0, -1), (1, 0, 0), (0, 1, 0)),
    "back": ((0, 0, 1), (-1, 0, 0), (0, 1, 0)),
    "left": ((-1, 0, 0), (0, 0, -1), (0, 1, 0)),
    "right": ((1, 0, 0), (0, 0, 1), (0, 1, 0)),
    "iso": ((0.75, -0.55, -1.0), None, (0, 1, 0)),
    "iso_face": ((-0.75, -0.55, 1.0), None, (0, 1, 0)),
}

imgs = {}
for name, (fwd, rgt, up) in VIEWS.items():
    if rgt is None:
        f = np.array(fwd, dtype=float)
        f = f / np.linalg.norm(f)
        upv = np.array(up, dtype=float)
        r = np.cross(f, upv)
        r = r / np.linalg.norm(r)
        u = np.cross(r, f)
        u = u / np.linalg.norm(u)
        # ensure up points upward
        if u[1] < 0:
            u = -u
        img = render(name, f, r, u)
    else:
        img = render(name, fwd, rgt, up)
    imgs[name] = img
    img.save(out_dir / f"{name}.png")

# comparison sheet: reference + front + iso + back
ref_path = None
for cand in (
    bb_path.parent / (bb_path.stem + ".reference.webp"),
    bb_path.parent / "reference.webp",
    bb_path.parent.parent / "reference.webp",
    bb_path.parent / "reference.png",
    pathlib.Path(__file__).resolve().parent / "reference.webp",
):
    if cand.exists():
        ref_path = cand
        break
ref = Image.open(ref_path).convert("RGB") if ref_path else Image.new("RGB", (420, 420), (255, 255, 255))
ref = ref.resize((420, 420))
sheet = Image.new("RGB", (560 * 3 + 420, 760), (255, 255, 255))
sheet.paste(ref, (0, 120))
if model.get("img2blockbench", {}).get("front_axis") == "negative_z":
    # final BetterModel model: the face is on the -Z (north) side
    sheet.paste(imgs["back"], (420, 0))
    sheet.paste(imgs["iso_face"], (980, 0))
    sheet.paste(imgs["front"], (1540, 0))
else:
    sheet.paste(imgs["front"], (420, 0))
    sheet.paste(imgs["iso"], (980, 0))
    sheet.paste(imgs["back"], (1540, 0))
sheet.save(out_dir / "sheet.png")
print("rendered", list(imgs), "->", out_dir)
