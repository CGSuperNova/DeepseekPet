"""Author the Whale-chan (鲸鱼娘) model spec for img2blockbench (Route 2)."""
import json
import pathlib

HERE = pathlib.Path(__file__).resolve().parent

bones = [
    {"name": "root", "parent": None, "pivot": [0, 0, 0]},
    {"name": "body", "parent": "root", "pivot": [0, 15, 0]},
    {"name": "head", "parent": "body", "pivot": [0, 22, 0]},
    {"name": "hair_back", "parent": "head", "pivot": [0, 29, -4]},
    {"name": "ear_l", "parent": "head", "pivot": [5.4, 29, 0]},
    {"name": "ear_r", "parent": "head", "pivot": [-5.4, 29, 0]},
    {"name": "ahoge", "parent": "head", "pivot": [0, 33.4, 0]},
    {"name": "arm_l", "parent": "body", "pivot": [4.6, 20.6, 0]},
    {"name": "forearm_l", "parent": "arm_l", "pivot": [5.2, 15.8, 0]},
    {"name": "hand_l", "parent": "forearm_l", "pivot": [5.9, 12.6, 0]},
    {"name": "arm_r", "parent": "body", "pivot": [-4.6, 20.6, 0]},
    {"name": "forearm_r", "parent": "arm_r", "pivot": [-5.2, 15.8, 0]},
    {"name": "hand_r", "parent": "forearm_r", "pivot": [-5.9, 12.6, 0]},
    {"name": "skirt", "parent": "body", "pivot": [0, 15.2, 0]},
    {"name": "leg_l", "parent": "body", "pivot": [2.7, 9.6, 0]},
    {"name": "leg_r", "parent": "body", "pivot": [-2.7, 9.6, 0]},
    {"name": "tail", "parent": "body", "pivot": [0, 11.0, -3.6]},
    {"name": "tail_mid", "parent": "tail", "pivot": [1.8, 10.2, -5.6]},
    {"name": "tail_fluke", "parent": "tail_mid", "pivot": [4.6, 7.0, -7.4]},
]
pivot = {b["name"]: b["pivot"] for b in bones}

# name, bone, center, size, rotation, material, faces
cube_table = [
    # ---------------- head & hair ----------------
    ("head", "head", [0, 27, 0], [10, 10, 10], [0, 0, 0], "skin", {}),
    ("hair_top", "head", [0, 31.6, -0.8], [11.6, 4.4, 10.8], [0, 0, 0], "hair_deep", {}),
    ("bang_l", "head", [3.35, 30.4, 5.5], [3.9, 3.6, 1.5], [0, 0, 0], "hair_deep", {}),
    ("bang_r", "head", [-3.35, 30.4, 5.5], [3.9, 3.6, 1.5], [0, 0, 0], "hair_deep", {}),
    ("hair_side_l", "head", [6.0, 26.2, 1.0], [2.2, 9.8, 5.6], [0, 0, 0], "hair_mid", {}),
    ("hair_side_r", "head", [-6.0, 26.2, 1.0], [2.2, 9.8, 5.6], [0, 0, 0], "hair_mid", {}),
    ("hair_back", "hair_back", [0, 23.4, -5.8], [11.6, 13.6, 4.2], [0, 0, 0], "hair_mid", {}),
    ("hair_back_tip", "hair_back", [0, 15.6, -5.6], [11.2, 4.4, 4.0], [0, 0, 0], "hair_cyan", {}),
    ("headband", "head", [0, 32.8, 0.4], [11.8, 1.5, 10.6], [0, 0, 0], "white_cloth", {}),
    ("ahoge", "ahoge", [0, 35.6, -0.6], [1.2, 3.2, 1.2], [0, 0, 12], "hair_deep", {}),
    ("ear_l", "ear_l", [7.6, 28.2, 0.2], [3.6, 2.2, 4.8], [0, 0, -22], "fin", {"down": {"material": "fin_white"}}),
    ("ear_r", "ear_r", [-7.6, 28.2, 0.2], [3.6, 2.2, 4.8], [0, 0, 22], "fin", {"down": {"material": "fin_white"}}),
    ("hair_bow", "head", [6.4, 30.4, 2.2], [2.2, 2.4, 2.6], [0, 0, 12], "bow_blue", {}),
    # ---------------- torso / dress ----------------
    ("torso", "body", [0, 18.2, 0], [8.6, 6.8, 5.6], [0, 0, 0], "navy", {}),
    ("collar", "body", [0, 21.7, 0.2], [7.8, 1.2, 6.0], [0, 0, 0], "white_cloth", {}),
    ("chest_bow", "body", [0, 20.4, 3.1], [2.8, 1.8, 1.2], [0, 0, 0], "navy_dark", {}),
    ("apron_bib", "body", [0, 18.4, 3.2], [4.6, 4.4, 0.8], [0, 0, 0], "white_cloth", {}),
    ("waistband", "body", [0, 15.5, 0.1], [9.0, 1.2, 6.2], [0, 0, 0], "white_cloth", {}),
    ("apron_skirt", "body", [0, 12.1, 5.1], [6.4, 5.4, 0.9], [0, 0, 0], "white_cloth", {}),
    ("back_bow", "body", [0, 15.8, -3.8], [3.4, 2.4, 1.6], [0, 0, 0], "white_cloth", {}),
    # ---------------- skirt ----------------
    ("skirt", "skirt", [0, 12.1, 0.2], [11.6, 5.8, 9.0], [0, 0, 0], "navy", {}),
    ("skirt_frill", "skirt", [0, 9.1, 0.2], [12.6, 1.6, 10.0], [0, 0, 0], "white_cloth", {}),
    ("skirt_trim", "skirt", [0, 10.6, 0.2], [12.0, 0.7, 9.4], [0, 0, 0], "gold", {}),
    # ---------------- legs ----------------
    ("leg_l", "leg_l", [2.7, 6.3, 0], [2.9, 7.4, 3.0], [0, 0, 0], "stocking", {}),
    ("shoe_l", "leg_l", [2.7, 1.3, 0.6], [3.2, 2.6, 4.2], [0, 0, 0], "shoe", {}),
    ("leg_r", "leg_r", [-2.7, 6.3, 0], [2.9, 7.4, 3.0], [0, 0, 0], "stocking", {}),
    ("shoe_r", "leg_r", [-2.7, 1.3, 0.6], [3.2, 2.6, 4.2], [0, 0, 0], "shoe", {}),
    # ---------------- arms ----------------
    ("arm_l_upper", "arm_l", [5.4, 18.2, 0], [2.8, 4.8, 3.0], [0, 0, 0], "navy", {}),
    ("arm_l_fore", "forearm_l", [5.8, 14.6, 0.2], [2.6, 4.6, 2.8], [0, 0, 0], "navy", {}),
    ("cuff_l", "forearm_l", [5.9, 12.5, 0.2], [3.0, 1.6, 3.2], [0, 0, 0], "white_cloth", {}),
    ("hand_l", "hand_l", [5.9, 11.0, 0.3], [2.3, 2.2, 2.5], [0, 0, 0], "skin", {}),
    ("arm_r_upper", "arm_r", [-5.4, 18.2, 0], [2.8, 4.8, 3.0], [0, 0, 0], "navy", {}),
    ("arm_r_fore", "forearm_r", [-5.8, 14.6, 0.2], [2.6, 4.6, 2.8], [0, 0, 0], "navy", {}),
    ("cuff_r", "forearm_r", [-5.9, 12.5, 0.2], [3.0, 1.6, 3.2], [0, 0, 0], "white_cloth", {}),
    ("hand_r", "hand_r", [-5.9, 11.0, 0.3], [2.3, 2.2, 2.5], [0, 0, 0], "skin", {}),
    # ---------------- whale tail ----------------
    ("tail_base", "tail", [0.6, 10.4, -4.8], [3.2, 4.2, 3.6], [-25, 0, -5], "tail_navy", {}),
    ("tail_mid", "tail_mid", [3.0, 7.6, -6.6], [2.8, 4.0, 2.8], [-30, 0, -25], "tail_navy", {}),
    ("fluke_l", "tail_fluke", [6.8, 8.2, -7.6], [5.0, 1.8, 2.2], [0, 0, 30], "tail_navy", {}),
    ("fluke_r", "tail_fluke", [6.8, 5.8, -7.6], [5.0, 1.8, 2.2], [0, 0, -30], "tail_navy", {}),
]

cubes = []
for name, bone, center, size, rotation, material, faces in cube_table:
    origin = center if name == "hair_bow" else pivot[bone]
    cubes.append({
        "name": name,
        "bone": bone,
        "center": center,
        "size": size,
        "rotation": rotation,
        "origin": origin,
        "role": name.replace("_", " "),
        "material": material,
        "faces": faces,
    })

materials = {
    "skin": {"base": "#f8dccb", "shade": "#eec0a8", "highlight": "#fff2e8", "pattern": "solid", "pattern_scale": 4},
    "hair_deep": {"base": "#1b3a80", "shade": "#0f2452", "highlight": "#2e5fb8", "pattern": "dither", "pattern_scale": 6},
    "hair_mid": {"base": "#2f63cf", "shade": "#1d3f8c", "highlight": "#5b97ea", "pattern": "gradient", "pattern_scale": 5},
    "hair_cyan": {"base": "#49c0e2", "shade": "#2c93b6", "highlight": "#a5ecfc", "pattern": "gradient", "pattern_scale": 5},
    "navy": {"base": "#1a2d63", "shade": "#0d1940", "highlight": "#2f4f99", "pattern": "dither", "pattern_scale": 6},
    "navy_dark": {"base": "#121e47", "shade": "#0a1028", "highlight": "#223b7c", "pattern": "solid", "pattern_scale": 4},
    "white_cloth": {"base": "#f8f8fc", "shade": "#d3d9e8", "highlight": "#ffffff", "pattern": "solid", "pattern_scale": 4},
    "gold": {"base": "#c9a24b", "shade": "#8f6e27", "highlight": "#f3db8d", "pattern": "dither", "pattern_scale": 3},
    "stocking": {"base": "#f3f3f9", "shade": "#cdd2e2", "highlight": "#ffffff", "pattern": "solid", "pattern_scale": 4},
    "shoe": {"base": "#16275c", "shade": "#0b1533", "highlight": "#2c4f99", "pattern": "solid", "pattern_scale": 4},
    "fin": {"base": "#1a2d63", "shade": "#0d1940", "highlight": "#2f4f99", "pattern": "dither", "pattern_scale": 6},
    "fin_white": {"base": "#e9f0fb", "shade": "#c2cfe7", "highlight": "#ffffff", "pattern": "solid", "pattern_scale": 4},
    "tail_navy": {"base": "#1c3878", "shade": "#0f2150", "highlight": "#3563b8", "pattern": "gradient", "pattern_scale": 5},
    "bow_blue": {"base": "#3aa7e0", "shade": "#1f6fae", "highlight": "#a6e4ff", "pattern": "solid", "pattern_scale": 4},
}

landmarks = [
    # ---- big blue eyes on the head front (south) face ----
    {"name": "eye_l_dark", "cube": "head", "face": "south", "center_uv": [0.32, 0.45], "size": [5, 6], "color": "#14306e", "center_color": "#14306e"},
    {"name": "eye_l_blue", "cube": "head", "face": "south", "center_uv": [0.32, 0.47], "size": [3, 4], "color": "#2f7fe0", "center_color": "#7ed8f8"},
    {"name": "eye_l_light", "cube": "head", "face": "south", "center_uv": [0.32, 0.41], "size": [2, 2], "color": "#7ed8f8", "center_color": "#c8f4ff"},
    {"name": "eye_l_glint", "cube": "head", "face": "south", "center_uv": [0.27, 0.39], "size": [1, 1], "color": "#ffffff", "center_color": "#ffffff"},
    {"name": "eye_r_dark", "cube": "head", "face": "south", "center_uv": [0.68, 0.45], "size": [5, 6], "color": "#14306e", "center_color": "#14306e"},
    {"name": "eye_r_blue", "cube": "head", "face": "south", "center_uv": [0.68, 0.47], "size": [3, 4], "color": "#2f7fe0", "center_color": "#7ed8f8"},
    {"name": "eye_r_light", "cube": "head", "face": "south", "center_uv": [0.68, 0.41], "size": [2, 2], "color": "#7ed8f8", "center_color": "#c8f4ff"},
    {"name": "eye_r_glint", "cube": "head", "face": "south", "center_uv": [0.73, 0.39], "size": [1, 1], "color": "#ffffff", "center_color": "#ffffff"},
    {"name": "blush_l", "cube": "head", "face": "south", "center_uv": [0.21, 0.74], "size": [3, 1], "color": "#f4a9b0", "center_color": "#f4a9b0"},
    {"name": "blush_r", "cube": "head", "face": "south", "center_uv": [0.79, 0.74], "size": [3, 1], "color": "#f4a9b0", "center_color": "#f4a9b0"},
    {"name": "mouth", "cube": "head", "face": "south", "center_uv": [0.5, 0.68], "size": [2, 1], "color": "#b2515a", "center_color": "#b2515a"},
    # ---- gold bows on the skirt front ----
    {"name": "skirt_bow_l", "cube": "skirt", "face": "south", "center_uv": [0.86, 0.60], "size": [4, 3], "color": "#c9a24b", "center_color": "#f3db8d"},
    {"name": "skirt_bow_r", "cube": "skirt", "face": "south", "center_uv": [0.14, 0.60], "size": [4, 3], "color": "#c9a24b", "center_color": "#f3db8d"},
    # ---- whale emblem on the apron ----
    {"name": "whale_body", "cube": "apron_skirt", "face": "south", "center_uv": [0.52, 0.45], "size": [5, 3], "color": "#2f7fe0", "center_color": "#3f93ee"},
    {"name": "whale_tail", "cube": "apron_skirt", "face": "south", "center_uv": [0.73, 0.39], "size": [2, 2], "color": "#2f7fe0", "center_color": "#2f7fe0"},
    {"name": "whale_eye", "cube": "apron_skirt", "face": "south", "center_uv": [0.45, 0.43], "size": [1, 1], "color": "#ffffff", "center_color": "#ffffff"},
    {"name": "whale_spout", "cube": "apron_skirt", "face": "south", "center_uv": [0.50, 0.27], "size": [1, 1], "color": "#2f7fe0", "center_color": "#2f7fe0"},
]

spec = {
    "schema_version": 1,
    "id": "whalechan",
    "reference": {
        "image": "reference.webp",
        "sha256": "e27638afe71cbc7edfa770b2f21201b627c7fb10f92d532a91f5e99563d24824",
        "width": 1024,
        "height": 1024,
    },
    "subject": {
        "type": "character",
        "description": "A chibi whale-girl (Whale-chan) in a navy-and-white maid dress with a white apron, long blue hair fading to cyan, whale-fin ears, a white frilled headband, an ahoge, a blue hair bow, white stockings, navy shoes and a whale tail behind her",
        "symmetry": "bilateral",
        "uncertainties": [
            "The back of the hair and the far side of the tail are inferred from the front reference",
            "The skirt is approximated by one flared cuboid plus a frill and a gold trim band",
            "Hair strand volume is approximated by broad cuboids rather than individual strands",
        ],
    },
    "quality_contract": {
        "complexity": "complex",
        "target_cuboids": [30, 45],
        "identity_features": [
            "long blue hair fading to cyan tips",
            "big blue anime eyes",
            "white frilled maid headband with ahoge",
            "whale-fin ears on both sides of the head",
            "blue hair bow on the left side",
            "navy maid dress with white apron and whale emblem",
            "gold skirt trim and gold bows",
            "white stockings and navy shoes",
            "navy whale tail with fluke",
        ],
        "required_views": ["front", "back", "left", "right", "isometric"],
        "review_targets": ["silhouette", "face", "joints", "texture"],
    },
    "texture": {"density": 2, "palette_size": 32, "gutter": 2, "atlas_size": 256},
    "materials": materials,
    "bones": bones,
    "cubes": cubes,
    "landmarks": landmarks,
    "collision": {"width": 0.9, "height": 2.25, "eye_height": 1.75},
}

out = HERE / "model-spec.json"
out.write_text(json.dumps(spec, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print("wrote", out, "cubes:", len(cubes), "bones:", len(bones), "landmarks:", len(landmarks))
