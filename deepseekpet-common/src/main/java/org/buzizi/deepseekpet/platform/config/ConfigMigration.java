package org.buzizi.deepseekpet.platform.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * 旧配置自动兼容 / 升级机制。
 *
 * <p>目的：让「旧版插件配置文件」在升级到新版后无需手动删改即可继续工作，
 * 并自动迁移到新版结构。与 {@link ConfigManager#mergeDefaults} 的「补缺失键」不同，
 * 本类负责处理三类真实场景：</p>
 * <ol>
 *   <li><b>键重命名</b>：旧键 {@code a.b} 的值搬到新键 {@code c.d}，再删除旧键；</li>
 *   <li><b>结构迁移</b>：把扁平值搬进新增的嵌套 section（或整段 section 移动）；</li>
 *   <li><b>值规范化</b>：把旧格式 / 旧类型的值转成新版期望的格式（如字符串数字 → 整数）。</li>
 * </ol>
 *
 * <p>规则以「迁移记录」形式维护：每条规则只执行一次（迁移后删除旧键，下次不再命中），
 * 天然幂等，可安全地随插件反复重启。新增迁移时，向 {@link #rules()} 追加一条即可。</p>
 */
public final class ConfigMigration {

    private final JavaPlugin plugin;

    public ConfigMigration(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 对指定配置文件执行迁移；返回是否有任何变更。
     * 必须在 {@code mergeDefaults} 之前调用，保证「旧值优先、新默认值兜底」。
     */
    public boolean apply(YamlConfiguration user, String fileName) {
        List<Rule> applicable = rules().stream()
                .filter(r -> r.fileName().equals(fileName))
                .toList();
        if (applicable.isEmpty()) {
            return false;
        }

        boolean changed = false;
        for (Rule rule : applicable) {
            if (rule.apply(user)) {
                plugin.getLogger().info(
                        "[config-migrate] " + fileName + "：" + rule.describe());
                changed = true;
            }
        }
        return changed;
    }

    /** 所有迁移规则。新增迁移时在这里追加。 */
    private List<Rule> rules() {
        List<Rule> rules = new ArrayList<>();

        // ------------------------------------------------------------------
        // config.yml 示例规则（演示三类迁移；按需增补真实历史映射）
        // ------------------------------------------------------------------
        // 1) 键重命名：若旧版曾用 follow.enabled，现版改为 follow.default-enabled
        rules.add(rename("config.yml", "follow.enabled", "follow.default-enabled"));

        // 2) 结构迁移：把旧版顶层的 pet-name-format 搬进 pet.name-format（嵌套化）
        rules.add(rename("config.yml", "pet-name-format", "pet.name-format"));
        rules.add(rename("config.yml", "rag-url", "ai.rag-url"));
        rules.add(rename("config.yml", "rag-api-key", "ai.rag-api-key"));

        // 3) 值规范化：旧版若把 timeout-seconds 写成字符串，转成整数
        rules.add(coerceInt("config.yml", "ai.timeout-seconds"));

        // 4) 模型缩放修正：旧版因 hitbox-scale 直接放大实体，模型过大；
        //    新版本新增 model.render-scale（0.6）单独控制渲染缩放，头顶高度随之按 60% 修正。
        //    仅当旧配置里还没有 render-scale（升级前）且仍为旧默认 2.5 时迁移。
        rules.add(migrateModelFloatHeight("config.yml"));

        // ------------------------------------------------------------------
        // feeding/config.yml：结构从扁平迁移到 hunger.* / feeding.* 命名空间
        // ------------------------------------------------------------------
        rules.add(rename("feeding/config.yml", "max-hunger", "hunger.max"));
        rules.add(rename("feeding/config.yml", "initial-hunger", "hunger.initial"));
        rules.add(rename("feeding/config.yml", "hungry-threshold", "hunger.hungry-threshold"));
        rules.add(rename("feeding/config.yml", "dialog-cost", "hunger.dialog-cost"));
        rules.add(rename("feeding/config.yml", "confirm-window", "feeding.confirm-window-seconds"));

        return rules;
    }

    // ------------------------------------------------------------------ 规则类型
    /** 一条迁移规则。 */
    private interface Rule {
        String fileName();

        /** 执行迁移；有实际变更返回 true。 */
        boolean apply(YamlConfiguration user);

        String describe();
    }

    /** 键重命名 / 移动：把 old 的值搬到 new（new 未设置时），再删除 old。 */
    private static Rule rename(String file, String oldPath, String newPath) {
        return new Rule() {
            @Override
            public String fileName() {
                return file;
            }

            @Override
            public boolean apply(YamlConfiguration user) {
                if (!user.contains(oldPath, true)) {
                    return false;
                }
                // new 已有值则不动（用户可能已经手填了新键），只清理旧键
                if (!user.contains(newPath, true)) {
                    Object value = user.get(oldPath);
                    user.set(newPath, value);
                }
                user.set(oldPath, null);
                return true;
            }

            @Override
            public String describe() {
                return "键迁移 " + oldPath + " -> " + newPath;
            }
        };
    }

    /**
     * 模型缩放到 60% 后，头顶悬浮字默认高度从 2.5 调整为 3.6（仍按锚点上方格数）。
     * 仅当配置尚未包含 {@code model.render-scale}（即尚未升级模型缩放）且值为旧默认 2.5 时生效。
     */
    private static Rule migrateModelFloatHeight(String file) {
        return new Rule() {
            @Override
            public String fileName() {
                return file;
            }

            @Override
            public boolean apply(YamlConfiguration user) {
                if (user.contains("model.render-scale", true)) {
                    return false;
                }
                double current = user.getDouble("model.float-text-height", 0.0);
                if (Math.abs(current - 2.5) < 1e-6) {
                    user.set("model.float-text-height", 3.6);
                    return true;
                }
                return false;
            }

            @Override
            public String describe() {
                return "模型缩放适配：model.float-text-height 2.5 -> 3.6";
            }
        };
    }

    /** 值规范化：把指定路径的值强转为整数（字符串数字 → int，非法则删除）。 */
    private static Rule coerceInt(String file, String path) {
        return new Rule() {
            @Override
            public String fileName() {
                return file;
            }

            @Override
            public boolean apply(YamlConfiguration user) {
                Object raw = user.get(path);
                if (raw == null || raw instanceof Integer) {
                    return false;
                }
                if (raw instanceof Number number) {
                    user.set(path, number.intValue());
                    return true;
                }
                if (raw instanceof String s) {
                    try {
                        user.set(path, Integer.parseInt(s.trim()));
                        return true;
                    } catch (NumberFormatException e) {
                        // 非法值：删除，让 mergeDefaults 回填默认值
                        user.set(path, null);
                        return true;
                    }
                }
                return false;
            }

            @Override
            public String describe() {
                return "值规范化 " + path + "（转为整数）";
            }
        };
    }
}
