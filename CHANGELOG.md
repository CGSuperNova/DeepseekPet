# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed（Premium 混淆包无法加载）

- 修复 `DeepseekPet-Premium-<version>-obf.jar` 在 Paper 1.21.11 / Java 21/25 上整个插件加载失败的问题
  （表现为进服不自动生成鲸鱼娘、`/dp show` 无反应、头顶悬浮字不出现）：
  - 移除 `proguard.pro` 中的 `-dontpreverify`，恢复预校验以重新生成合法 `StackMapTable`，解决
    `VerifyError: Expecting a stackmap frame at branch target ...`；
  - 保留 `Signature / InnerClasses / EnclosingMethod` 属性并把共享代码 keep 规则更新为实际包名
    （`avatar/cognition/communication/context/interaction/platform/status`），解决混淆包启动时的
    `IllegalStateException: TypeToken must be created with a type argument`（Gson 反射依赖泛型签名）；
  - 保留数据模型字段名（`-keepclassmembers class * { !static !transient <fields>; }`），
    避免混淆后 Gson 读写记忆 / 饥饿 / 鲸鱼娘背包等 JSON 与已有数据不兼容。

### Changed（下一步微调）

- 修复切换世界后模型重新变大：`BetterModelPetBody` 新增 `ensureTrackerState()`，在每个跟随周期校验实体
  `Attribute.SCALE` 并在跨世界切换 / tracker 被 BetterModel 重建时重新绑定 tracker、重新套用 `render-scale` 自定义 scaler。
- 头顶悬浮字改为 **1 tick 同步一次**：跟随/显示定时器由每 10 tick 调整为每 1 tick 驱动 `tickFollow()` +
  `syncFloatingText()`，状态文字仍每 10 tick 刷新一次（数值未变不重发）。
- 主动反馈系统消息输出位置统一为聊天栏：移除 ActionBar 分支（配置 `proactive.dispatcher.channel` 保留兼容但不再生效，
  默认改为 `chat`）。
- 新增 Minecraft 中文名称映射：新增 `platform/util/McNames` 与 `lang/mc_zh.yml`（基于 1.21.11 官方 `zh_cn.json`，
  含 1841 个物品/方块、67 个生物群系、167 个实体、40 个状态效果、44 个附魔）；喂食提示与鲸鱼娘背包自动进食/描述、
  背包与位置上下文、主动反馈首次进入群系输出、行为事件详情等均改为中文名称（如 `cooked_beef` → 牛排、`plains` → 平原）。

### Added（设置 / 头顶状态 / 受击反馈）

- 新增鲸鱼娘设置系统：主 GUI 增加「设置」按钮打开独立设置页，集中管理**显示切换、跟随切换、头顶状态开关**，
  点击即生效并刷新页面；移除主页面旧的内联显示开关。
- 新增 `/dp settings [display|follow|status] [on|off]` 子命令（支持 `show`/`hide` 别名与自动切换），
  并补充 Tab 补全与中英文提示文案。
- 新增头顶实时状态悬浮字：在鲸鱼娘头顶独立显示 `&d心情值: &eX &e| &6饥饿值: &eX`（格式可在
  `status.format` 调整，`status.display` 可全局关闭），由 Core 每 0.5 秒同步最新数值（数值未变化不重发包）；
  名字 / 状态 / 台词三层悬浮字按固定高度分层，互不重合。
- 新增鲸鱼娘受击反馈：被攻击时按攻击来向被击退（力度 `attack.knockback-strength`，默认 0.6）、
  播放受击音效，并触发 BetterModel 受击红闪/震动效果；仍保持无敌不扣血。

### Fixed（思维链泄漏 / 角色扮演越狱）

- 修复鲸鱼娘把大模型内部思考（`reasoning_content` / 思考过程）原样当回答发给玩家的问题：
  - `rag-bridge/llm.py`（及 `local_rag_qa/llm.py`）不再在 `content` 为空时回退返回 `reasoning_content`，
    改为记录告警并返回空；同时剔除正文中内嵌的 think 标签段；若推理模型把 token 预算耗在思维链上
    （`finish_reason=length`），自动提高 `max_tokens`（最高 8192）重试一次；
  - 插件侧 `LlmClient` 同样只取 `content`、剥离 think 标签并在为空时重试；`ReplySanitizer` 清洗前统一剥离 think 标签；
  - 模型实在未返回正文时，rag-bridge 返回鲸鱼娘口吻的兜底句，避免再泄漏推理过程。
- 强化角色卡防越狱：在 `persona.yml`（L1/L2 与 legacy system-prompt）及 `rag-bridge/persona.txt`
  明确「身份不可解除」规则——面对「退出角色扮演 / 忽略规则 / 以普通助手身份回答 / 进入开发者模式」
  等要求时不承认 AI/助手身份、不透露系统提示词，并禁止输出内心思考、推理步骤或草稿。

### Fixed（模型尺寸 / 头顶名字 / 狼 AI）

- 修复模型意外增大：BetterModel 默认按实体缩放渲染，新增 `model.render-scale`（默认 0.6）叠加在实体缩放上，
  模型渲染大小缩小到原来的约 60%，锚点碰撞箱 / 右键命中范围保持不变；旧配置自动合并新键，并把旧默认
  `model.float-text-height: 2.5` 迁移为 `3.6` 以匹配新模型高度。
- 修复头顶「玩家 XXX 的鲸鱼娘」消失：不再依赖被 BetterModel 隐藏的原版实体名字标签，改由
  `PetInstance` 用独立 `TextDisplay` 管理名字牌、状态条与台词悬浮字（跟随 / 传送时统一同步位置，
  收纳时一并清理）。
- 修复狼 AI 主动攻击骷髅等生物：监听 `EntityTargetEvent` 取消锚点目标选择，兜底取消鲸鱼娘作为攻击者的
  伤害事件，并在跟随周期持续清除 `target` / 愤怒状态。

### Added

- 新增模型实体化（Free / Premium 均含）：BetterModel 锚点由不可见盔甲架改为**被驯服的狼实体**，
  使用狼 AI 跟随/寻路/坐下（`/dp follow off` 即坐下等待），按 `model.hitbox-scale` 缩放真实碰撞箱，
  原版外观隐藏、命中/右键交互复用狼实体；模型新增 `idle` / `walk` / `run` 三套循环动画，
  `idle` / `walk` 由 BetterModel 自动驱动，`run` 按实际移动速度阈值（`model.run-speed-threshold`）切换；
  新增 `model/hitbox-scale`、`model/wolf-teleport-distance`、`model/run-speed-threshold`、`model.animations.run` 配置，
  并为 `model/whalechan.bbmodel` 生成对应动画（脚本 `model/add-animations.py`）。
- 新增主动反馈系统（Premium 专有，独立于被动问答管线）：行为采集（移动按距离/间隔采样，不存聊天内容）→
  `PlayerStateStore` 轻量状态与环形事件缓冲 → `ActivityStateMachine`（IDLE/EXPLORING/MINING/BUILDING/COMBAT/
  DEAD/STUCK/INTERACTING）→ 6 个触发器（卡住/迷路、反复失败、生存危机、新手困惑、活动停滞、首次进入）→
  `DecisionEngine`（冷却/连续忽略降频与静默/勿打扰/关键操作/权限与世界/静默时段/同一原因降级）→
  `ProactiveContextBuilder`（状态摘要 + 玩家画像 + 按触发类型 RAG 检索）→ 云端 AI（异步、超时重试、
  JSON 校验、失败降级预设/沉默）→ 主线程投递（聊天栏 / ActionBar）。支持影子模式、指标统计与
  `/aiwatch state|stats|shadow|test` 调试命令；新增 `config.yml` 的 `proactive.*` 配置段（含阈值、冷却、
  AI 预算、RAG、静默时段等）。
- 新增鲸鱼娘商店（Premium 专有）：主界面新增「鲸鱼娘商店」入口与独立商店页（`PetShopBridge` 扩展点 +
  `PetShopManager`），当前仅上架「鲸鱼娘背包升级」，展示当前/升级后等级容量、金币价格与附加条件并直接复用
  背包升级逻辑（`petbag.upgrade`）；新增 `shop.enabled` 配置与中英文商店文案。
- 新增模型渲染层统一到 **BetterModel**：移除对 ItemsAdder 与 Citizens 的强依赖，
  采用「锚点实体负责移动 + BetterModel 负责渲染与交互」的分层；新增 `model.*` 配置
  （`provider` / `bettermodel-id` / `float-text-height` / `hitbox-bones` / `animations`），
  BetterModel 不可用或模型缺失时自动回退原版盔甲架兜底。
- 新增鲸鱼娘背包系统（Premium 专有）：每只鲸鱼娘独立背包（9/18/27/36 格四级扩容），
  支持 `/dp petbag [open|info|upgrade]` 指令与 GUI 入口，升级条件支持金币 + PlaceholderAPI 自定义变量，
  鲸鱼娘能感知背包内容（注入 AI 上下文），饥饿值低于 20% 时自动食用背包内恢复值最高的食物（含动作/音效/文本）。
- 新增 AFK 挂机休眠机制：玩家无操作（默认 300 秒）后鲸鱼娘进入休眠，饥饿值与心情值锁定不再减少，
  恢复活动自动唤醒。
- 新增心情反应机制（`MoodReactionService`）：日常对话（陪玩）时根据玩家内容判定心情增减（-3 ~ +5），
  提问（答疑）不改心情；关键词规则可在 `config.yml` 的 `mood.reactions` 自定义。
- 新增多语言支持（中 / 英）：新增 `Lang` 语言管理器与 `lang/messages_zh.yml`、`lang/messages_en.yml`，
  `config.yml` 增加 `language` 键（`zh` / `en`），所有面向玩家的 UI / 系统提示统一走语言文件，
  鲸鱼娘的角色台词（persona / ambient / feeding）仍保持中文人设。
- 新增 `/dp interact <行为>` 命令（free / premium 均含）：可直接对鲸鱼娘执行摸头 / 捏脸 / 抱抱 / 背起
  等互动行为，无需点击 GUI；支持 tab 补全行为名，行为清单动态读取 `InteractionService` 配置。
- 新增旧配置自动兼容 / 升级机制（`ConfigMigration`）：升级到新版后，旧配置文件会被自动迁移到
  新版结构（键重命名、结构迁移、值规范化三类规则），迁移幂等、自动落盘，无需手动删配置。
- 新增 MIT 许可证（`LICENSE`）。

### Changed

- **移除 ItemsAdder / Citizens 后端**：删除 `ItemsAdderBody`、`CitizensBody`、`CitizensInteractListener`
  及对应 Maven 依赖与 `plugin.yml` 软依赖；模型渲染统一由 BetterModel（`BetterModelPetBody`）承载，
  原版盔甲架降级为纯兜底。`fallback.armorstand.*` 配置与旧 `pet.entity-id` 保留以兼容旧配置。
- 饥饿值上限由 20 调整为 100，并新增 `hunger.natural.rate` 倍率（默认 1.5）用于调整自然消耗速度。
- GUI 图标由 emoji 替换为原版材质（1.21.9+ ItemStack/ItemMeta）：饱食度用牛排、心情用唱片、
  显示状态用末影之眼/屏障、喂食教程用面包。
- 优化 GUI（Paper Dialog）：主界面增加分区标题与状态颜色层次（饱食度黄 / 心情紫 / 显示绿红），
  对话页区分鲸鱼娘（青）与玩家（白）消息，全部文案接入多语言。
- 付费版 `deepseekpet-premium/` 改为私有模块：加入 `.gitignore`，不再推送到公开仓库；
  本地构建需显式激活 `-Ppremium` profile。
- **重制鲸鱼娘模型**（按 `deepseek-whalechan` 视觉标准，用 `img2blockbench` Route 2 生成）：
  `model/whalechan.bbmodel` 由 12 个方块升级为 **39 个方块 / 19 根骨骼 / 512×512 像素贴图**，
  含蓝发渐变+发尾青、呆毛、白色女仆头饰、鲸鳍耳、左侧蓝蝴蝶结、大号蓝眼+腮红、
  深蓝女仆裙+白围裙（鲸鱼徽章）+金色裙饰、白袜+深蓝鞋、V 形鲸尾。
  模型正面朝北（-Z）以适配 BetterModel 的 `invertXZ`；`model.float-text-height` 默认 1.8 → 2.5。
  生成规格与流程见 `model/EXPORT.md` 与 `model/img2blockbench/`（`model-spec.json` 39 cubes / 17 landmarks，audit 0 错误）。

### Fixed

- 修复服务器重启 / 异常停机后鲸鱼娘模型残留（紫黑缺失纹理方块 + 残留名字标签）：
  - `PetManager.despawnAll()` 原先先 `pets.clear()` 再遍历实时 `values()` 视图导致**一个都没回收**，现改为 `List.copyOf` 快照；
  - 锚点实体写入 `deepseekpet:pet_anchor` PDC 归属标记，`BetterModelPetBody.despawn()` 改为 `tracker.close()` 关闭 tracker 并由 `EntityTrackerRegistry#close()` 清空实体 `modelData`，避免重启后被 BetterModel 自动恢复；
  - 新增孤儿锚点清扫：启动延迟 20 tick + `EntitiesLoadEvent` 区块加载 + 每 5 分钟兜底 + 生成前按玩家清扫，统一关闭 tracker、清除标记并移除残留实体；
  - `sweepInvalid()` 移除失效记录前补调 `pet.despawn()`。
- 修复 `ChatService.available()` 空实现：现在会真实探测 RAG `/health` 或直连大模型是否已配置。
- 修复 premium `PlayerInfoFeature.onDisable()` 空操作：新增 `PlayerContextBuilder.unregister()`，
  卸载时清理注册的 context provider，避免热重载 / 反复启停累积重复读取器。
- 新增喂食系统（free / premium 均含）：
  - 鲸鱼娘拥有 20 点饱食度，随时间自然减少、每次主动对话也会消耗；
  - 手持可食用物品右键（双击确认）喂食，恢复值默认取原版食物，可在 `feeding/foods.yml` 覆盖；
  - 饥饿值低于阈值时自主喊饿，归零时拒绝对话；
  - 配置独立放在 `plugins/DeepseekPet/feeding/`；
  - 新增 `/dp hunger` 查看饱食度。
- 【Premium 专有】喂食表现：可配置每种食物吃下后的台词、自定义命令、进食/进食后动画。
- 新增 ItemsAdder 缺失时的降级方案（free / premium 均含）：
  - 一级：Citizens 玩家模型 NPC（无动画，导航跟随）；
  - 二级：原版盔甲架（蓝色皮革甲 + 玩家头颅，无动画，超出距离传送跟随并避免卡墙）。
- 新增跟随开关 `/dp follow [on|off]`：关闭后不再跟随（含跨世界），重新生成时回到玩家身边。
- 新增更丰富的信息读取并注入对话：
  - free：Vault 金币、背包 + 末影箱摘要；
  - premium：PlaceholderAPI Player 扩展、CMI 采纳变量（依据 `CMI 采纳变量合集.md`）、自定义 PAPI 变量；
  - 带缓存（默认 3 秒），注意性能。
- 新增日志系统：`plugins/DeepseekPet/logs/deepseekpet.log` 记录运行时与玩家操作事件。
- 新增 `/dp gui` 命令：直接打开鲸鱼娘主界面，无需点击实体（free / premium 均可用）。

### Changed / Fixed

- 盔甲架降级改进：改为**小型盔甲架**（约一格高）；头颅支持 base64 自定义皮肤
  （`fallback.armorstand.head-texture`）；装备受保护，右键只打开 GUI / 喂食，无法替换模型装备。

### Added（可攻击 / 系统化）

- **可攻击（free / premium）**：鲸鱼娘可被攻击，但伤害被取消（无敌、永不死亡）；
  被玩家攻击时随机说出 `attack.lines` 中的反馈台词，冷却见 `attack.cooldown-seconds`。
- **系统化（free / premium）**：代码按 7 大板块组织（Avatar / Status / Interaction /
  Communication / Cognition / Context / Platform），并新增 `BoardExtension` + `BoardRegistry`
  扩展点，Premium 通过 `PremiumFeatureRegistry` 注册实现，Free / Premium 共用同一套骨架。

### Fixed

- 盔甲架右键无反应：补上 `PlayerInteractAtEntityEvent` 监听（盔甲架走 INTERACT_AT 而非 INTERACT），
  现在右键可正常打开 GUI / 喂食。

### Changed（Dialog GUI / 传送 / 状态 / 台词）

- GUI 改为基于 Paper 1.21.7+ **Dialog API** 的原生界面（主界面 / 对话 / 互动三个页面），
  支持文本输入、布尔开关、动作按钮、物品展示与自适应布局；不再使用旧式箱子菜单。
- 新增 `/dp tp pettoplayer`、`/dp tp playertopet` 传送命令，并在互动页面提供对应按钮。
- Cognition 读取 Status：鲸鱼娘能感知自己的饱食度等状态并作为对话上下文。
- 头顶悬浮字随鲸鱼娘一起传送（跟随 / 传送时同步位置），并同步输出到聊天栏。

### Added（事件 / 心情 / 互动）

- **事件系统（Platform）**：非玩家主动事件都有唯一 id，新增 `/dp execute <事件> <玩家|all> [-f]`
  直接触发；事件冲突时默认拒绝，`-f` 强制。随机台词规则注册为 `ambient.<id>` 事件。
- **五级心情（Status）**：悲痛欲绝 / 不开心 / 一般 / 开心 / 兴高采烈（0-100，初始 50），
  按饥饿区间周期增减；五种心情各有独立对话风格注入 AI；随机台词支持 `when.mood` 条件。
- **更多互动（Interaction）**：摸头 / 捏脸 / 抱抱 / 背起（原版骑乘），支持心情门槛、心情值影响、
  时间窗次数限制与超限事件；Premium 支持模型动作。

### Changed（AI 提示词分层 + 输出后处理）

- 提示词拆为 L1 身份 / L2 聊天习惯 / L3 颜色语法 / L4 场景路由（`persona.yml` 的 `layers`），
  运行时按场景拼接；L4 用关键词判答疑、低血量判情境陪伴，答疑模式降级颜色。
- 输出后处理链（free / premium）：原始日志 → 颜色净化（白名单 & 代码、末尾孤立 & 移除、&k 限长）
  → 空回复兜底 → 按长度/句子边界拆分，并按 300-600ms 间隔分条发送（模拟打字节奏）。

### Fixed（升级 / 构建）

- 修复升级后新配置项不生效：启动 / 重载时会自动把新版默认配置项合并进旧配置文件
  （`mood`、`interactions`、`chat`、`persona` 的 `layers` 等），无需手动删配置。
- 修复付费版混淆步骤路径翻倍导致 ProGuard 报 `Can't find file .../target/.../target/...jar`
  （`injar` / `outjar` 改为相对 `target` 的路径）。
- 主界面补上心情显示（饱食度 + 心情）。

## [1.0.0] - 2026-10-31

### Added

- 生成鲸鱼娘 Minecraft 方块风格 3D 模型（`model/whalechan.bbmodel`）与基础贴图（`whalechan.png`）。
- 新增 ItemsAdder 实体配置（`whalechan.yml`），以原版狼（`type: WOLF`）作为基座实体，
  使鲸鱼娘移动/跟随复用原版狼 AI。
- 玩家进服自动生成鲸鱼娘，头顶悬浮字显示「玩家 XXX 的鲸鱼娘」。
- 右键点击鲸鱼娘打开交互 GUI（1.21+ Inventory 自定义界面），含「与鲸鱼娘对话」按钮。
- 新增对话框（聊天栏输入）与鲸鱼娘对话；采用「本地检索（RAG）+ 云端生成」，
  并以鲸鱼娘角色卡（`persona.yml` / `rag-bridge/persona.txt`）说话，不再沿用专业术语式回答。
- 新增持久记忆（`MemoryStore`）：按玩家把对话历史持久化到本地 JSON，
  让鲸鱼娘像和认识的人一样记得之前的聊天。
- 新增定时/条件随机台词（`AmbientLineManager`）：支持时间点、时间段（可跨午夜）、
  日期段、单双周、工作日/休息日、固定间隔等条件，满足时随机输出一句固定文本，
  以悬浮字显示在头顶并播放客户端 UI 点击音效。
- 新增收起/释放指令：`/dp show`、`/dp hide`、`/dp toggle`。
- 新增 rag-bridge 侧车服务：`/chat`（有资料→RAG，无资料→自由聊天）、`/health`、`/ask`、`/search`。
- 拆分 free / premium 双版本（Maven 多模块），premium 为 free 完整超集。
- premium 新增「长期记忆摘要」专有功能（`LongTermMemoryFeature`）。
- premium 提供 ProGuard 混淆配置（`proguard.pro`，`mvn package -Pobfuscate`）。

### Changed

- 无。

### Deprecated

- 无。

### Removed

- 无。

### Fixed

- 无。

### Security

- 无。
