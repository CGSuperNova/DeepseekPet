package org.buzizi.deepseekpet.platform.util;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Minecraft 内容 ID → 简体中文名称映射（数据源：官方 zh_cn 语言文件，打包为 lang/mc_zh.yml）。
 *
 * <p>用于所有「玩家可见文本 / AI 上下文」中的物品、生物群系、实体、效果等名称，
 * 避免出现 {@code cooked_beef}、{@code minecraft:plains} 这类英文 ID。
 * 映射表缺失时优雅回退为去掉命名空间的原始 ID。</p>
 */
public final class McNames {

    private static volatile Map<String, String> materials = Map.of();
    private static volatile Map<String, String> biomes = Map.of();
    private static volatile Map<String, String> entities = Map.of();
    private static volatile Map<String, String> effects = Map.of();
    private static volatile Map<String, String> enchantments = Map.of();

    private McNames() {
    }

    /** 从插件 jar 内加载映射表（在插件启用时调用一次）。 */
    public static void load(JavaPlugin plugin) {
        try (InputStream in = plugin.getResource("lang/mc_zh.yml")) {
            if (in == null) {
                plugin.getLogger().warning("[McNames] 未找到 lang/mc_zh.yml，Minecraft 名称将回退为原始 ID");
                return;
            }
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(in, StandardCharsets.UTF_8));
            materials = readSection(yml, "materials");
            biomes = readSection(yml, "biomes");
            entities = readSection(yml, "entities");
            effects = readSection(yml, "effects");
            enchantments = readSection(yml, "enchantments");
        } catch (Exception e) {
            plugin.getLogger().warning("[McNames] 加载 Minecraft 中文名称映射失败：" + e.getMessage());
        }
    }

    private static Map<String, String> readSection(YamlConfiguration yml, String name) {
        ConfigurationSection section = yml.getConfigurationSection(name);
        if (section == null) {
            return Map.of();
        }
        Map<String, String> map = new HashMap<>();
        for (String key : section.getKeys(false)) {
            String value = section.getString(key);
            if (value != null && !value.isBlank()) {
                map.put(key.toLowerCase(Locale.ROOT), value);
            }
        }
        return Map.copyOf(map);
    }

    /** 物品/方块中文名（如 COOKED_BEEF → 牛排）。 */
    public static String item(Material material) {
        if (material == null) {
            return "";
        }
        return item(material.name());
    }

    /** 物品/方块中文名（接受 Material 枚举名或命名空间 ID，如 cooked_beef / minecraft:cooked_beef）。 */
    public static String item(String id) {
        if (id == null || id.isBlank()) {
            return "";
        }
        String key = stripNamespace(id);
        return materials.getOrDefault(key, key);
    }

    /** 生物群系中文名（如 minecraft:snowy_plains / snowy_plains → 雪原）。 */
    public static String biome(String id) {
        if (id == null || id.isBlank()) {
            return "未知生物群系";
        }
        String key = stripNamespace(id);
        if ("unknown".equals(key)) {
            return "未知生物群系";
        }
        return biomes.getOrDefault(key, key);
    }

    /** 实体中文名（如 zombie → 僵尸）。 */
    public static String entity(String id) {
        if (id == null || id.isBlank()) {
            return "";
        }
        String key = stripNamespace(id);
        return entities.getOrDefault(key, key);
    }

    /** 状态效果中文名（如 speed → 迅捷）。 */
    public static String effect(String id) {
        if (id == null || id.isBlank()) {
            return "";
        }
        String key = stripNamespace(id);
        return effects.getOrDefault(key, key);
    }

    /** 附魔中文名（如 sharpness → 锋利）。 */
    public static String enchantment(String id) {
        if (id == null || id.isBlank()) {
            return "";
        }
        String key = stripNamespace(id);
        return enchantments.getOrDefault(key, key);
    }

    /** 去掉 minecraft: 之类的命名空间并转小写。 */
    public static String stripNamespace(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim().toLowerCase(Locale.ROOT);
        int idx = s.indexOf(':');
        return idx >= 0 ? s.substring(idx + 1) : s;
    }
}
