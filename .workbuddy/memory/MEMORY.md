# DeepseekPet 项目长期约定

## 双仓库同步
- 主仓库 `DeepseekPet`（公开）与 Premium 私有仓库 `DeepseekPet-Premium`（本地 clone 到
  `Deepseek-Premium/`）是**两个独立 git 仓库**，各自持有 `deepseekpet-common` /
  `deepseekpet-premium` 副本。
- 每次修改 common 或 premium 的源码或模块 `pom.xml` 后，必须执行
  `bash sync-premium.sh` 同步到 `Deepseek-Premium/`，再进入该目录 git commit/push。
- `sync-premium.sh` 同步范围：`deepseekpet-common/src/**`、
  `deepseekpet-premium/src/**`、`deepseekpet-common/pom.xml`、`deepseekpet-premium/pom.xml`。
  根 `pom.xml` 因两仓库模块结构不同（公开版含 free 模块）**不同步**。
- `--diff` 参数只预览不复制。
- **注意**：`sync-premium.sh` 只增量复制、**不删除**目标里源已删的文件；删除源文件后需手动
  同步删除 `Deepseek-Premium/` 里的同名文件，否则 Premium 编译会因残留文件引用已移除依赖而失败。

## 依赖与环境
- Premium `PetBagManager` 使用 Vault `Economy`，`deepseekpet-premium/pom.xml` 必须保留
  `com.github.MilkBowl:VaultAPI:1.7`（scope=provided），否则 GitHub Actions 编译失败。
- 本机仅有 JRE 1.8，无 JDK 21 / Maven，构建验证依赖 GitHub Actions CI。
- **模型层已统一到 BetterModel**：Maven 坐标是
  `io.github.toxicity188:bettermodel-bukkit-api:2.1.0`（provided，Maven Central，传递依赖
  `bettermodel-api`）。**不是** `io.github.toxicity188:bettermodel`（那个坐标 Central 只到
  1.15.2，不支持 1.21.11）。版本号必须**直接写死在各子模块 pom**（根 pom 不同步到 Premium 仓库）。
  真实 Java 包是 `kr.toxicity.model.api.*`：`BetterModel.model(id)` → `Optional<ModelRenderer>`；
  `BukkitAdapter.adapt(entity)` → `PlatformEntity`；`getOrCreate(PlatformEntity)` → `EntityTracker`；
  `tracker.animate(name, AnimationModifier.DEFAULT_WITH_PLAY_ONCE, cb)`（`DEFAULT_WITH_PLAY_ONCE`
  是 record 静态字段，非枚举）；`tracker.despawn()`。
  已移除 ItemsAdder / Citizens 依赖与 `ItemsAdderBody`/`CitizensBody`/`CitizensInteractListener`。
  `BetterModelPetBody` 现在以「被驯服的狼实体」作锚点（狼 AI 跟随，`/dp follow off` 即坐下；
  `Attribute.SCALE` 按 `model.hitbox-scale` 缩放真实碰撞箱；隐藏原版渲染），BetterModel 负责渲染；
  动画：`idle`/`walk` 由 BetterModel 自动驱动，`run` 由 `BetterModelPetBody` 按速度阈值切换；
  不可用/模型缺失时回退 `ArmorStandBody` 兜底。新增 `model.*` 配置段（provider/bettermodel-id/
  float-text-height/hitbox-bones/hitbox-scale/wolf-teleport-distance/run-speed-threshold/animations）。
  `model/add-animations.py` 可往 bbmodel 写入 idle/walk/run 动画；`model/embed-texture.py` 重嵌贴图。

## Premium 扩展约定
- 主动反馈系统（`premium/proactive/*`，`/aiwatch` 命令在 premium `plugin.yml`）：独立于被动问答，
  配置在 `config.yml` 的 `proactive.*`；`BehaviorCollector` 主线程仅 O(1) 更新（聊天事件切主线程），
  AI/RAG 调用在异步线程、回主线程投递；影子模式、指标、预算/限流、失败降级预设/沉默。
- 鲸鱼娘商店（`premium/shop/PetShopManager` + common `PetShopBridge`）：`DialogGui` 主界面按
  `core.petShop()` 是否存在动态显示入口；当前仅 `petbag-upgrade`，复用 `PetBagBridge.upgrade`。

## 文案约定
- 面向玩家的 UI/系统文案走 `core.lang().c(key, fallback)` / `tf`，fallback 保持中文；
  鲸鱼娘角色台词保持中文，不随语言切换。
