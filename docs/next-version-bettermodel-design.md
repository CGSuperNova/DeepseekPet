# DeepseekPet 下一版本设计大纲：统一模型层到 BetterModel

> 版本：Draft v0.1
> 状态：设计评审用大纲（未开始编码）
> 关联模块：`avatar`（化身板块）、`interaction`（交互板块）、`platform/config`（配置）、`deepseekpet-{free,premium}/pom.xml`

---

## 1. 背景与目标

### 1.1 现状（为什么要迁）

当前鲸鱼娘的实体身体由 `PetBody` 接口抽象，存在三个后端实现，按可用性降级：

| 后端 | 依赖 | 能力 | 主要痛点 |
|---|---|---|---|
| `ItemsAdderBody` | ItemsAdder（`CustomEntity`，type=WOLF） | 狼 AI 跟随、ItemsAdder 动画、自定义模型 | **闭源付费**；模型/动画绑定 ItemsAdder 资源格式；部署门槛高 |
| `CitizensBody` | Citizens（`NPC`，EntityType.PLAYER） | 导航跟随 | **无动画**；玩家模型只有皮肤，无法表达鲸鱼娘形象；NPC 交互需额外 listener 处理 |
| `ArmorStandBody` | 无（原版盔甲架） | 传送跟随、无动画 | 形象简陋（皮革衣服+头颅）；无动画；无真实 Hitbox 语义 |

三者在**渲染、动画、交互命中判定**三方面能力割裂，导致：
- 动画能力只有 ItemsAdder 后端有，且被 premium 的 `animation` 配置引用，其他后端一律 `playAnimation` 返回 `false`；
- 交互命中（`PetInteractListener`）依赖 `byEntity(底层实体)`，Citizens 需 `CitizensInteractListener` 特判，盔甲架需 `PlayerArmorStandManipulateEvent` 额外取消装备操作；
- 跟随逻辑三套（狼 AI / NPC 导航 / 传送），维护成本高、体验不一致。

### 1.2 目标

1. **移除对 ItemsAdder 与 Citizens 的强依赖**，模型统一由 **BetterModel** 渲染与驱动动画。
2. 保留并归一化现有全部玩家可见功能：生成/消失、跟随、传送（`/dp pet-to-player` / `/dp player-to-pet`）、显隐（`/dp hide` / `/dp show`）、右键交互（喂食/打开 GUI）、攻击反馈、头顶名字与悬浮字、骑乘"背起"。
3. 用**锚点实体 + BetterModel 渲染体**的分层，把「移动/占位/实体身份」与「视觉/动画/命中框」解耦。

### 1.3 明确保留的功能（Do）

- 鲸鱼娘的生成 / 消失 / 自动生成（`auto-spawn-on-join`）。
- 跟随（`/dp follow`）与原地等待。
- 传送两类命令。
- 右键 / 左键交互、喂食双击确认、打开交互 GUI。
- 攻击反馈（`PetDamageListener` 冷却台词）。
- 头顶名字标签 + 临时悬浮字（随机台词）。
- 骑乘"背起"（`carry` 互动）。
- 动画（idle / walk / pat / hug），并保证**后端不支持时静默降级**（不报错、不阻断其它逻辑）。
- Free / Premium 双版本均可工作（BetterModel 作为 `provided` 可选依赖）。

### 1.4 明确的非目标（Do Not）

- **不**实现 BetterModel 模型制作 / 自动建模，模型资源由美术侧用 Blockbench 产出 `.bbmodel` 后放置进指定目录。
- **不**保留 ItemsAdder / Citizens 后端作为"可选共存"（目标是移除强依赖；如确有历史服务器需要，可在过渡期以 `provider` 配置项软保留，但代码不承诺长期维护）。
- **不**重做喂食 / 心情 / 记忆 / RAG 等其它板块，本版本仅动 `avatar` 与受影响的 `interaction`/`config`/依赖。
- **不**在本版本实现 BetterModel 的复杂 IK / Molang 玩法，仅使用其基础渲染 + 动画 + Hitbox 能力。

---

## 2. 架构调整

### 2.1 原结构 vs 新结构对照

**原结构（三后端平铺）**：

```
PetInstance
  └─ PetBody (接口)
       ├─ ItemsAdderBody   — 渲染+动画+狼AI 一体
       ├─ CitizensBody     — 玩家模型 NPC，导航跟随，无动画
       └─ ArmorStandBody   — 盔甲架，传送跟随，无动画，无动画
```

**新结构（锚点 + 渲染分离，四层）**：

```
PetInstance
  ├─ AnchorEntity   (锚点实体：负责「移动、占位、实体身份、名字标签」)
  │     └─ 原版不可见实体（如 ArmorStand/Interaction，用于挂名与作为 entity() 载体）
  ├─ PetBody        (接口保留，作为渲染层抽象)
  │     └─ BetterModelPetBody  — BetterModel 渲染体（.bbmodel + 动画 + Hitbox）
  └─ FallbackBody   (兜底：保留 ArmorStand 兜底渲染，供未装 BetterModel 时降级)
```

四层职责（渲染 / 锚点 / 兜底 / 交互）：

| 层 | 职责 | 备注 |
|---|---|---|
| **渲染层** | BetterModel 负责模型渲染、动画播放、命中框（Hitbox） | `BetterModelPetBody` |
| **锚点层** | 锚点实体负责移动（跟随/传送）、占用世界位置、作为 `entity()` 的统一载体、挂名字标签 | 不负责"长什么样" |
| **兜底层** | 未装 BetterModel 时退回盔甲架渲染，保证插件仍可用 | 复用现有 `ArmorStandBody` 或精简版 |
| **交互层** | 监听器通过「锚点 + Hitbox」双重识别命中，路由到喂食 / GUI / 攻击 | 见第 3 节 |

### 2.2 核心原则

> **锚点实体负责移动，BetterModel 负责渲染与交互。**

具体含义：

1. **移动**（跟随、传送、`/dp pet-to-player`）只操作锚点实体，`BetterModel` 的 Tracker 通过 `BetterModel.model(id).getOrCreate(anchor)` 绑定到锚点，**自动跟随锚点同步移动与朝向**，无需手动同步渲染体位置。
2. **渲染与动画**全部委托给 BetterModel Tracker（`tracker.animate(...)`）。
3. **交互命中**由 BetterModel 的 Hitbox 承载（左/右键），锚点仅作为"谁被点中了"的实体身份来源，避免再写 Citizens 特判 / 盔甲架装备取消。

这样，`PetInstance.entity()` 返回锚点实体，所有上层逻辑（悬浮字定位、音效定位、伤害取消、传送）**无需改动**，只把"身体"从旧三后端换成"锚点 + BetterModel 渲染"。

---

## 3. 模块设计

### 3.1 `BetterModelPetBody` 的职责

实现 `PetBody` 接口，内部持有：
- `anchor`：锚点实体（`LivingEntity`，建议用不可见 `ArmorStand`，`setVisible(false)` + `setMarker(true)`，避免物理与渲染干扰，但保留可挂名能力）；
- `tracker`：`BetterModel.model(config.bettermodelId()).map(r -> r.getOrCreate(anchor))` 得到的 `EntityTracker`/`Tracker`。

各方法职责：

| 方法 | 实现要点 |
|---|---|
| `spawn()` | 生成锚点实体 → 用 BetterModel 创建/绑定 Tracker → 绑定 Hitbox 监听；任一失败则回退兜底 |
| `despawn()` | 移除 Tracker → 移除锚点实体；空指针安全 |
| `isValid()` | `anchor != null && anchor.isValid() && tracker != null` |
| `entity()` | 返回 `anchor`（**锚点即对外实体**） |
| `setCustomName(name)` | 设置锚点名字标签（沿用现有 `customName` 逻辑） |
| `playAnimation(anim, onFinish)` | `tracker.animate(anim, DEFAULT_WITH_PLAY_ONCE, onFinish)`；动画名不存在/未配置时返回 `false` 走静默降级 |
| `setFollow(follow)` | 无需操作实体 AI，仅切换内部标志（跟随由 `followTick` 统一驱动，见下） |
| `followTick(owner)` | 手动把锚点向主人移动（复用现有"超距传送 + 近距平滑"逻辑，可参考 `ArmorStandBody.followTick`） |

> **关键**：`entity()` 返回锚点，保证 `PetInteractListener`、`PetDamageListener`、`PetInstance.showFloatingText`/`syncFloatingText`/`playClickSound`、`teleportPetToPlayer` 等**零改动**。

### 3.2 PetManager 的新模型选择优先级

`PetInstance.chooseBody(...)` 改为按配置 + 插件可用性：

```
1. config.provider == "bettermodel" 且 Bukkit.isPluginEnabled("BetterModel")
     → new BetterModelPetBody(...)
2. 未装 BetterModel 或 BetterModel 生成失败
     → new ArmorStandBody(...)   // 兜底
```

- `provider` 配置项（默认 `bettermodel`）决定首选；`ItemsAdder`/`Citizens` 分支从 `chooseBody` **移除**。
- 移除 `CitizensInteractListener` 与盔甲架专用的装备取消分支（兜底盔甲架仍需保留 `PlayerArmorStandManipulateEvent` 取消，仅当兜底生效时）。

### 3.3 交互映射（左/右键 Hitbox）

利用 BetterModel 的多 Hitbox + `listenHitBox`：

- **右键命中 Hitbox** → 复用现有 `handleInteract` 逻辑（手持食物 → 喂食确认；否则 → 打开交互 GUI）。
- **左键命中 Hitbox** → 触发攻击反馈（`PetDamageListener` 的冷却台词），替代对实体 `EntityDamageByEntityEvent` 的依赖（或与实体伤害事件并存，取更可靠者）。
- Hitbox 命中事件里通过 `hitbox.source()` / 绑定的锚点反查 `PetInstance`，再校验"只有主人可交互"，逻辑与现状一致。

**配置化命中骨**：`hitbox-bones` 列出参与命中的骨骼名（见第 4 节），未命中任何 Hitbox 时（如模型漏配）回退到"锚点实体右键"，保证最低可用。

### 3.4 动画映射与静默降级

动画由配置 `animations` 段映射到 `.bbmodel` 内的动画名：

| 逻辑动作 | 配置键 | 触发时机 | 降级 |
|---|---|---|---|
| 待机 | `animations.idle` | 生成后默认循环 | 无 idle 名 → 不播放，仅静态模型 |
| 行走 | `animations.walk` | 跟随移动时（可选，按需） | 无 walk 名 → 保持 idle/静态 |
| 摸头 | `animations.pat` | 互动 `pat` | 返回 `false` → 走 `interact-success` 文本，不报错 |
| 抱抱 | `animations.hug` | 互动 `hug` | 同上 |

- 所有动画名缺失、BetterModel 未安装、模型文件缺失时，`playAnimation` 一律返回 `false`，调用方（`InteractionService.applyEffect`、`PetInstance`）**保持现状的 `false` 静默处理**，不抛异常、不阻断心情/音效/文本。
- 现有 premium 的 `action.animation()` 字段语义保持不变，值改为对应 `.bbmodel` 动画名。

### 3.5 骑乘"背起"的简化方案

现状 `carry` 通过 `player.addPassenger(entity)` 让玩家骑乘鲸鱼娘实体。迁移后：

- 骑乘目标改为**锚点实体**（`player.addPassenger(anchor)`），BetterModel Tracker 绑定锚点会自动跟随骑乘位移，视觉一致。
- 因锚点是不可见 ArmorStand，骑乘视角/偏移可能与旧狼模型不同：**本版本采用简化方案**——只保证"能上背 / 能下来"（`leaveVehicle`），不做精确坐姿锚定（如臀部骨骼吸附）。精确坐姿作为后续优化项。
- 风险与边界见第 6 节「骑乘不精确」。

### 3.6 头顶悬浮字的跟随目标迁移

- 悬浮字（`PetInstance.showFloatingText`/`syncFloatingText`）定位基于 `entity().getLocation()` 与 `entity().getHeight()`。
- 因 `entity()` 返回锚点（不可见 ArmorStand），需**统一悬浮字的高度基准**：给锚点设置一个稳定的 `getHeight()` 或改用配置的 `float-text-height`（默认取模型头顶估计高度，如 `1.8`），避免锚点高度（ArmorStand 约 0）导致悬浮字贴地。
- 迁移点：`PetInstance.showFloatingText` / `syncFloatingText` 中"头顶偏移"从 `entity.getHeight()` 改为读取锚点配置高度（或 `PetBody` 新增 `floatTextAnchor()` 默认方法返回偏移）。

---

## 4. 资源与配置

### 4.1 模型目录

BetterModel 约定（以官方为准，示例）：

```
<插件数据目录>/BetterModel/models/whalechan.bbmodel   # 通用模型
```

本项目建议统一：

```
plugins/BetterModel/models/whalechan.bbmodel
```

（BetterModel 自动生成资源包并分发，客户端无需装模组。）

> **贴图必须内嵌 `source`**：`textures[].source` 需是 `data:image/png;base64,...` 形式。
> BetterModel 的 `ModelTexture.toBlueprint()` 执行 `Base64.getDecoder().decode(source().substring(source().indexOf(',') + 1))`，
> 缺失 `source` 会加载失败：`Cannot invoke "String.indexOf(int)" because ... ModelTexture.source() is null`。
> 本仓库 `model/whalechan.bbmodel` 已内嵌；替换贴图后运行 `python model/embed-texture.py` 刷新。
> 另：`meta.format_version` 走 `Semver.coerce(...).getMajor()` 判断 Blockbench 格式（4.x 走 legacy 坐标转换）；
> `outliner` 的 `children` 用元素 `uuid` 字符串引用，`elements[].type` 支持 `cube`/`mesh`/`locator`/`null_object`。

### 4.2 命名骨骼要求

为让 Hitbox 与动画稳定可用，`.bbmodel` 需约定骨骼命名（设计约定，美术按此制作）：

| 骨骼 | 用途 | 必需 |
|---|---|---|
| `hitbox_body`（或 `hitbox` 前缀任意骨骼） | 右键交互命中 | 是 |
| `head` | 头顶悬浮字定位参考（可选） | 否 |
| 动画名 `idle` / `walk` / `pat` / `hug` | 动画映射 | 按需 |

> 具体骨骼命名以第 4.4 节 `hitbox-bones` 配置为准；文档只约定"命中骨可配置、动画名可配置"，不强绑定命名。

### 4.3 新增配置项（`config.yml`）

```yaml
model:
  provider: bettermodel          # bettermodel | fallback（armorstand）
  bettermodel-id: whalechan      # BetterModel.model(id) 的模型 id
  float-text-height: 1.8         # 悬浮字相对锚点的头顶偏移（替代 entity.getHeight()）
  hitbox-bones:                  # 参与交互命中的骨骼名列表（空 = 回退锚点右键）
    - hitbox_body
  animations:                    # 逻辑动作 → .bbmodel 动画名
    idle: idle
    walk: walk
    pat: pat
    hug: hug
```

- `provider`：首选渲染后端；`fallback` 或 BetterModel 不可用时走盔甲架兜底。
- `bettermodel-id`：对应 `BetterModel.model(id)`，须与 `models/` 下文件名一致（不含 `.bbmodel` 后缀）。
- `hitbox-bones`：BetterModel 命中骨；为空则命中退化为锚点实体右键。
- `animations`：四项逻辑动作到动画名的映射；缺省/空字符串表示该动作不播放动画（静默降级）。

### 4.4 API 版本对齐要求

- **Java 21**（与项目现状一致，BetterModel 亦要求 Java 21）。
- **Maven 依赖**（`provided`，可选依赖，不随插件打包）：

```xml
<dependency>
    <groupId>io.github.toxicity188</groupId>
    <artifactId>bettermodel-bukkit-api</artifactId>
    <version>2.1.0</version>   <!-- 实际锁定版本；Maven Central 上 2.x 起改名为 bettermodel-bukkit-api -->
    <scope>provided</scope>
</dependency>
```

> 注：旧的 `io.github.toxicity188:bettermodel` 在 Maven Central 只到 1.15.2（不支持 1.21.11）；2.x 起发布为
> `bettermodel-bukkit-api`（传递依赖 `bettermodel-api`）。仓库为 Maven Central，无需额外 repository。

- 关键 API 对齐（已按 `bettermodel-bukkit-api:2.1.0` 字节码实测核对）：
  - 获取模型：`kr.toxicity.model.api.BetterModel.model(id)` → `Optional<ModelRenderer>`。
  - 绑定实体：`BukkitAdapter.adapt(bukkitEntity)` → `PlatformEntity`，再
    `ModelRenderer.getOrCreate(PlatformEntity)` → `EntityTracker`。
  - 动画：`EntityTracker.animate(String, AnimationModifier, Runnable)` → `boolean`；
    `AnimationModifier.DEFAULT_WITH_PLAY_ONCE` 是 **静态字段**（record，非枚举）。
  - 反注册：`Tracker.despawn()`（public）。
  - 命中框：`EntityTracker.hitbox(HitBoxListener, Predicate)` / `createHitBox(...)`；事件类 `kr.toxicity.model.api.nms.HitBox`（source 为锚点平台实体）。
  - 骨骼：`tracker.bone(name)`（可选，用于悬浮字/坐姿锚定）。
- **版本锁定**：BetterModel 2.x API 有演进（且 2.x 起 artifactId 改为 `bettermodel-bukkit-api`），需在 `pom.xml`
  明确锁定版本（当前 2.1.0）并在 README/CHANGELOG 记录最低支持版本，避免 CI 拉到不兼容新版。

---

## 5. 迁移步骤（按顺序）

1. **引入 API**：在 common/free/premium 三个模块 `pom.xml` 增加 `bettermodel-bukkit-api` 依赖
   （`provided`，版本写死 2.1.0，因根 pom 不同步到 Premium 仓库），Maven Central 可解析。
2. **实现 `BetterModelPetBody`**：新建 `avatar/BetterModelPetBody.java`，实现 `PetBody`（锚点生成 + Tracker 绑定 + Hitbox 监听 + 动画 + 兜底），并新增锚点配置高度读取。
3. **调整选择逻辑**：改写 `PetInstance.chooseBody` 为「`provider` 配置 + BetterModel 可用性 → 兜底」，移除 ItemsAdder/Citizens 分支。
4. **移除旧依赖**：删除 `ItemsAdderBody`、`CitizensBody`、`CitizensInteractListener` 及相关 `pom.xml` 依赖与 `plugin.yml` 软依赖；`ArmorStandBody` 降级为纯兜底保留。
5. **加载 `.bbmodel`**：把 `whalechan.bbmodel` 放入 `BetterModel/models/`，在 `config.yml` 写入第 4.3 节配置项。
6. **验证兼容性**：`/dp show`、跟随、传送、右键喂食/GUI、左键攻击反馈、动画触发逐项在未装 ItemsAdder/Citizens 的环境验证。
7. **测试兜底降级**：临时卸载/禁用 BetterModel，确认回退到盔甲架、全功能仍可用、动画静默降级。

---

## 6. 风险与边界

| 风险 | 描述 | 缓解 |
|---|---|---|
| **锚点误删** | 锚点（不可见 ArmorStand）可能被清怪/世界清理插件误删，导致鲸鱼娘"消失" | 锚点 `setPersistent(true)`；`sweepInvalid` 定期检测 `isValid` 并自动重建锚点 + 重绑 Tracker |
| **Hitbox 覆盖不足** | 模型 Hitbox 配置缺失/过小，玩家点不到鲸鱼娘 | `hitbox-bones` 为空或未命中时回退"锚点实体右键"；文档约定必需命中骨 |
| **骑乘不精确** | 锚点为不可见 ArmorStand，`carry` 骑乘坐姿/位置与旧狼模型不一致 | 本版本仅保证上背/下背；精确坐姿锚定列为后续优化（骨骼 `bone()` 吸附） |
| **版本兼容** | BetterModel 2.x API 演进，签名变化导致编译/运行失败 | `pom.xml` 锁定版本；README/CHANGELOG 记录最低支持版本；CI 编译把关 |
| **悬浮字高度** | 锚点 `getHeight()` 与模型实际头顶不一致，悬浮字贴地/过高 | 新增 `float-text-height` 配置统一高度基准 |
| **双端资源包分发** | BetterModel 自动生成资源包，需保证玩家能收到（首次进服下载） | 依赖 BetterModel 自带资源包机制；需在验收时确认客户端模型可见 |

---

## 7. 验收标准（可验证项）

在**未安装 ItemsAdder 与 Citizens** 的服务器上逐项验证：

| # | 验收项 | 通过标准 |
|---|---|---|
| 1 | 生成/显示 | `/dp show` 后鲸鱼娘以 BetterModel 模型出现，头顶名字正确 |
| 2 | 跟随 | `/dp follow` 后跟随移动；关闭后原地等待 |
| 3 | 传送 | `/dp pet-to-player`、`/dp player-to-pet` 正常，悬浮字同步 |
| 4 | 显隐 | `/dp hide` 隐藏（Tracker + 锚点一起）、`/dp show` 恢复 |
| 5 | 右键交互 | 手持食物右键 → 喂食确认；空手右键 → 打开交互 GUI |
| 6 | 左键反馈 | 左键命中 Hitbox 触发攻击反馈台词（含冷却） |
| 7 | 动画 | `pat`/`hug` 触发对应动画；`idle` 默认待机 |
| 8 | 动画降级 | 配置动画名缺失或 `.bbmodel` 缺该动画时，静默不播、不报错、其余逻辑正常 |
| 9 | 骑乘背起 | `carry` 可上背/下背，不崩服 |
| 10 | 锚点恢复 | 手动移除锚点实体后，`sweepInvalid` 自动重建并重绑模型 |
| 11 | 兜底回退 | 禁用 BetterModel 后，回退盔甲架渲染，功能（生成/跟随/交互/传送）仍可用 |
| 12 | 无强依赖 | 未装 ItemsAdder/Citizens/BetterModel 时插件可正常加载，不因缺依赖报错崩溃 |

---

## 附：涉及改动文件清单（预估）

- 新增：`deepseekpet-common/.../avatar/BetterModelPetBody.java`
- 修改：`PetInstance.java`（chooseBody）、`PetBody.java`（可选新增 `floatTextAnchor()`）、`PetInteractListener.java`、`PetDamageListener.java`、`ConfigManager.java`、`config.yml`
- 删除：`ItemsAdderBody.java`、`CitizensBody.java`、`CitizensInteractListener.java`
- 修改依赖：`deepseekpet-common/pom.xml`、`deepseekpet-free/pom.xml`、`deepseekpet-premium/pom.xml`（增 bettermodel / 删 IA & Citizens）、`plugin.yml`（软依赖）
- 资源：`BetterModel/models/whalechan.bbmodel`
