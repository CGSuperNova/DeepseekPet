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
- **模型层已统一到 BetterModel**（`io.github.toxicity188:bettermodel`，provided，版本锁 2.1.0，
  Maven Central）：已移除 ItemsAdder / Citizens 依赖与 `ItemsAdderBody`/`CitizensBody`/
  `CitizensInteractListener`。`BetterModelPetBody` 用「不可见盔甲架锚点 + BetterModel Tracker」，
  动画经反射调用 `tracker.animate`，BetterModel 不可用/模型缺失时回退 `ArmorStandBody` 兜底。
  新增 `model.*` 配置段（provider/bettermodel-id/float-text-height/hitbox-bones/animations）。
  因本机无法编译验证 BetterModel API 签名，动画反射采用宽容方法匹配；CI 若报类/方法不存在需核对
  实际锁定版本的 API。

## 文案约定
- 面向玩家的 UI/系统文案走 `core.lang().c(key, fallback)` / `tf`，fallback 保持中文；
  鲸鱼娘角色台词保持中文，不随语言切换。
