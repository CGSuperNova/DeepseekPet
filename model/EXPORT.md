# 鲸鱼娘 3D 模型 · 生成与导入指南

本目录包含鲸鱼娘的 **Minecraft 风格方块模型**（Blockbench 源文件）、像素贴图与生成流程。

- `whalechan.bbmodel` — Blockbench 模型源文件（39 个方块 / 19 根骨骼，正面朝北 -Z）
- `whalechan.png` — 512×512 像素贴图（`img2blockbench` 按材质自动生成）
- `whalechan-preview.png` — 参考图 vs 模型渲染对比图
- `embed-texture.py` — 把 png 以 base64 写入 bbmodel 的 textures[].source（并补齐宽高）
- `img2blockbench/` — 生成流程：`reference.webp`（参考图）、`model-spec.json`（模型规格）、
  `build_spec.py`（规格生成脚本）、`finalize_model.py`（转为 BetterModel 可用模型）、
  `render_preview.py`（渲染预览）、`build/`（img2blockbench 构建产物）、`renders_final/`（最终渲染）
- `generate-texture.ps1` — 旧版 64×64 纯色贴图脚本（已废弃，仅留档）

## 视觉标准（来自 deepseek-whalechan）

| 部位 | 设计 |
|---|---|
| 头发 | 深海蓝 → 中层蓝 → 发尾青的渐变长发；两侧垂发 + 后长发；齐刘海分缝 |
| 头部装饰 | 白色荷叶边女仆头饰、头顶呆毛、左侧蓝色蝴蝶结 |
| 鳍耳 | 头两侧的鲸类鳍耳（深蓝，下侧白） |
| 脸 | 大号蓝色渐变眼睛（深蓝描边/亮蓝虹膜/高光）、腮红、小嘴 |
| 服装 | 深蓝女仆裙 + 白色围裙（带鲸鱼徽章）+ 白色领口/腰封 + 深蓝蝴蝶结 + 金色裙边与金色蝴蝶结 |
| 手臂 | 深蓝长袖 + 白色袖口 + 肤色手 |
| 腿脚 | 白色长袜 + 深蓝玛丽珍鞋 |
| 鲸尾 | 身后深蓝鲸尾，尾鳍呈 V 形 |

配色：深海蓝 `#1a2d63`、中层蓝 `#2f63cf`、发尾青 `#49c0e2`、围裙白 `#f8f8fc`、
装饰金 `#c9a24b`、肤色 `#f8dccb`。

## 骨骼结构（19 根）

```
root
└─ body
   ├─ head ─┬─ hair_back        (长发/发尾)
   │        ├─ ear_l / ear_r    (鳍耳，可摆动)
   │        └─ ahoge            (呆毛)
   ├─ arm_l → forearm_l → hand_l      arm_r → forearm_r → hand_r
   ├─ skirt                    (裙子/裙边/金边)
   ├─ leg_l / leg_r            (袜子 + 鞋)
   └─ tail → tail_mid → tail_fluke    (鲸尾，尾鳍两瓣)
```

> 骨骼名可自由用于动画；`config.yml` 的 `model.hitbox-bones` 留空时交互回退到
> 「锚点实体右键」，不依赖特定骨骼名。
>
> **内置动画（已由 `model/add-animations.py` 生成）**：`idle`（2.4s 呼吸/尾巴轻摆）、
> `walk`（0.8s 四肢交替）、`run`（0.5s 大幅摆臂迈腿 + 前倾）。
> 插件侧：锚点为被驯服的狼实体（狼 AI 跟随），`idle`/`walk` 由 BetterModel 按实体移动状态
> 自动驱动，`run` 由 `BetterModelPetBody` 按移动速度采样叠加；逻辑动作 `pat` / `hug` 仍对应
> `model.animations.*`（模型未内置时静默降级）。

## 方向说明（重要）

`img2blockbench` 以 **+Z（south）为正面** 输出；而 BetterModel 会把 Blockbench 模型
做 `invertXZ()`（Blockbench 实体模型正面为 **-Z / north**）。因此
`img2blockbench/finalize_model.py` 会把模型绕 Y 轴旋转 180°（同时镜像各面 UV），
最终 `model/whalechan.bbmodel` 的**正面在 -Z 一侧**，可直接被 BetterModel 正确渲染。
贴图分辨率 512×512，模型的 `resolution` 与 `textures[]` 的 `width/height/uv_width/uv_height` 均已写好。

## 重新生成（img2blockbench）

```bash
cd model/img2blockbench
py build_spec.py                         # 写出 model-spec.json（39 cubes / 19 bones / 17 landmarks）
py ../.dsh/.../img2blockbench.py validate model-spec.json --strict
py ../.dsh/.../img2blockbench.py build model-spec.json --output build
py finalize_model.py                     # 旋转 180° + 写贴图字段 → model/whalechan.bbmodel + png
py render_preview.py ../../model/whalechan.bbmodel renders_final   # 渲染正/侧/背/等距视图
```

`img2blockbench.py` 位于 `.dsh/skills/img2blockbench/skill/img2blockbench/scripts/`。
规格里的方块（位置/尺寸/材质/面部标记）都在 `build_spec.py` 里，改完重新构建即可。

## 导入 BetterModel 的步骤

1. 把 `model/whalechan.bbmodel` 复制到服务器 `plugins/BetterModel/models/whalechan.bbmodel`
   （文件名即模型 id，对应 `config.yml` 的 `model.bettermodel-id: whalechan`）。
2. **贴图必须内嵌为 base64 dataURI**（BetterModel 的 `ModelTexture.toBlueprint()` 要求）。
   本仓库的 bbmodel 已写入 `source`（`data:image/png;base64,...`）。
   替换 `whalechan.png` 后执行：
   ```bash
   python model/embed-texture.py        # 重新把 png 编码写入 bbmodel 的 source 与宽高
   ```
3. 服务器内重载：`/bettermodel reload`，再 `/dp reload`（或 `/dp hide` → `/dp show` 重新生成鲸鱼娘）。
4. 相关配置在 `plugins/DeepseekPet/config.yml` 的 `model:` 段：
   `provider`（bettermodel / fallback）、`bettermodel-id`、`float-text-height`、
   `hitbox-bones`、`animations`（idle / walk / pat / hug）。
   新模型约 2.3 格高，`float-text-height` 默认已调到 `2.5`（旧服务器请手动改或删 config 重新生成）。
5. 动画：在 Blockbench 里为骨骼加 `idle` / `walk` / `pat` / `hug` 动画后保存导出，
   动画名与 `model.animations.*` 对应即可；缺失动画时静默降级。
6. 模型缺失 / BetterModel 未安装 / 加载失败时，插件自动回退到原版盔甲架兜底。

## 旧版 ItemsAdder 说明（已废弃）

早期版本使用 ItemsAdder 实体（`itemsadder-content/whalechan/`）。该目录仍保留一份同步的
`whalechan.bbmodel` / `whalechan.png`，但当前渲染层已统一为 BetterModel，无需再导出
`.iaentitymodel`。
