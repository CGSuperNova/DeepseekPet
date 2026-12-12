#!/usr/bin/env bash
# ============================================================
#  DeepseekPet -> DeepseekPet-Premium 同步脚本
# ------------------------------------------------------------
#  把主仓库（公开免费版）的 common 核心与 premium 源码，同步到
#  Deepseek-Premium（付费版私有仓库）对应的本地副本。
#
#  用法：在项目根目录执行
#    bash sync-premium.sh          # 仅同步（预览差异 + 复制 + 校验）
#    bash sync-premium.sh --apply  # 同上（默认就会 apply）
#    bash sync-premium.sh --diff   # 只显示差异，不复制
#
#  同步范围：
#     deepseekpet-common/src/**   -> Deepseek-Premium/deepseekpet-common/src/**
#     deepseekpet-premium/src/**  -> Deepseek-Premium/deepseekpet-premium/src/**
#     deepseekpet-common/pom.xml  -> Deepseek-Premium/deepseekpet-common/pom.xml
#     deepseekpet-premium/pom.xml -> Deepseek-Premium/deepseekpet-premium/pom.xml
#  注：两个仓库的根 pom.xml 结构不同（公开版含 free 模块），不同步。
# ============================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

SRC_COMMON="deepseekpet-common/src"
DST_COMMON="Deepseek-Premium/deepseekpet-common/src"
SRC_PREMIUM="deepseekpet-premium/src"
DST_PREMIUM="Deepseek-Premium/deepseekpet-premium/src"
SRC_COMMON_POM="deepseekpet-common/pom.xml"
DST_COMMON_POM="Deepseek-Premium/deepseekpet-common/pom.xml"
SRC_PREMIUM_POM="deepseekpet-premium/pom.xml"
DST_PREMIUM_POM="Deepseek-Premium/deepseekpet-premium/pom.xml"

MODE="${1:-}"

# 前置检查：目标目录必须存在
if [ ! -d "$DST_COMMON" ]; then
  echo "✗ 未找到目标目录 $DST_COMMON，请确认 Deepseek-Premium 仓库已 clone 到项目根目录。" >&2
  exit 1
fi

echo "============================================================"
echo " DeepseekPet 主仓库 -> Premium 私有仓库 同步"
echo "============================================================"

changed=0

# 同步一对目录：$1=源 $2=目标 $3=标签
sync_dir() {
  local src="$1" dst="$2" label="$3"
  echo ""
  echo "---- [$label] 差异文件 ----"

  # 收集源目录所有文件（排除构建产物）
  local files
  files=$(cd "$src" && find . -type f | sort)

  local diff_files=()
  for f in $files; do
    # 跳过构建产物
    case "$f" in
      *.class|*.jar) continue ;;
    esac
    local d="$dst/$f"
    if [ ! -f "$d" ] || ! cmp -s "$src/$f" "$d"; then
      diff_files+=("$f")
    fi
  done

  # 同时检查目标目录里多余的文件（源里没有的，提示但默认不删除）
  local extra=()
  local dfiles
  dfiles=$(cd "$dst" && find . -type f | sort)
  for f in $dfiles; do
    case "$f" in
      *.class|*.jar) continue ;;
    esac
    if [ ! -f "$src/$f" ]; then
      extra+=("$f")
    fi
  done

  if [ ${#diff_files[@]} -eq 0 ]; then
    echo "  （无差异）"
  else
    for f in "${diff_files[@]}"; do
      local status="修改"
      if [ ! -f "$dst/$f" ]; then status="新增"; fi
      echo "  [$status] $f"
    done
  fi

  if [ ${#extra[@]} -gt 0 ]; then
    echo "  （提示）目标目录存在源里没有的文件（未处理）："
    for f in "${extra[@]}"; do
      echo "      - $f"
    done
  fi

  if [ "$MODE" != "--diff" ]; then
    if [ ${#diff_files[@]} -gt 0 ]; then
      for f in "${diff_files[@]}"; do
        mkdir -p "$(dirname "$dst/$f")"
        cp "$src/$f" "$dst/$f"
      done
      echo "  ✓ 已同步 ${#diff_files[@]} 个文件"
    fi
  fi

  changed=$(( changed + ${#diff_files[@]} ))
}

# 同步单个文件（用于模块 pom.xml）：$1=源 $2=目标 $3=标签
sync_file() {
  local src="$1" dst="$2" label="$3"
  echo ""
  echo "---- [$label] 差异文件 ----"
  if [ ! -f "$src" ]; then
    echo "  ✗ 源文件不存在：$src" >&2
    exit 1
  fi

  if cmp -s "$src" "$dst" 2>/dev/null; then
    echo "  （无差异）"
    return
  fi

  local status="修改"
  if [ ! -f "$dst" ]; then status="新增"; fi
  echo "  [$status] $src"

  if [ "$MODE" != "--diff" ]; then
    mkdir -p "$(dirname "$dst")"
    cp "$src" "$dst"
    echo "  ✓ 已同步 1 个文件"
  fi
  changed=$(( changed + 1 ))
}

sync_dir "$SRC_COMMON" "$DST_COMMON" "deepseekpet-common"
sync_dir "$SRC_PREMIUM" "$DST_PREMIUM" "deepseekpet-premium"
sync_file "$SRC_COMMON_POM" "$DST_COMMON_POM" "deepseekpet-common/pom.xml"
sync_file "$SRC_PREMIUM_POM" "$DST_PREMIUM_POM" "deepseekpet-premium/pom.xml"

echo ""
echo "============================================================"
if [ "$MODE" = "--diff" ]; then
  echo " 预览完成：共 $changed 个文件有差异（未复制）。"
  echo " 执行 bash sync-premium.sh 即可应用同步。"
else
  echo " 同步完成：共 $changed 个文件已同步。"
  echo " 下一步：进入 Deepseek-Premium 目录执行 git add/commit/push。"
fi
echo "============================================================"
