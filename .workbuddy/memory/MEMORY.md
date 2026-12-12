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

## 依赖与环境
- Premium `PetBagManager` 使用 Vault `Economy`，`deepseekpet-premium/pom.xml` 必须保留
  `com.github.MilkBowl:VaultAPI:1.7`（scope=provided），否则 GitHub Actions 编译失败。
- 本机仅有 JRE 1.8，无 JDK 21 / Maven，构建验证依赖 GitHub Actions CI。

## 文案约定
- 面向玩家的 UI/系统文案走 `core.lang().c(key, fallback)` / `tf`，fallback 保持中文；
  鲸鱼娘角色台词保持中文，不随语言切换。
