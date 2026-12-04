package org.buzizi.deepseekpet.platform.lang;

import org.bukkit.configuration.file.YamlConfiguration;
import org.buzizi.deepseekpet.platform.config.ConfigManager;
import org.buzizi.deepseekpet.platform.util.Text;

import net.kyori.adventure.text.Component;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 多语言管理器：按 {@code config.yml} 的 {@code language} 键加载对应的语言文件，
 * 面向玩家的文案统一走这里，避免散落硬编码。
 *
 * <p>语言文件位于 jar 内 {@code lang/messages_<lang>.yml}。当前支持 {@code zh} 与 {@code en}。
 * 查找顺序：语言文件 → {@code config.yml} 的 {@code messages.<key>}（向后兼容）→ 内置默认值。</p>
 */
public final class Lang {

    /** 支持的语言及对应文件后缀。 */
    private static final Map<String, String> SUPPORTED = Map.of(
            "zh", "zh",
            "zh_cn", "zh",
            "en", "en",
            "en_us", "en"
    );

    private final ConfigManager config;
    private final Map<String, String> entries = new HashMap<>();
    private String language = "zh";

    public Lang(ConfigManager config) {
        this.config = config;
        reload();
    }

    /** 重新加载语言文件（配置重载时调用）。 */
    public void reload() {
        entries.clear();
        language = normalize(config.getString("language", "zh"));
        load("zh"); // 始终加载中文作为兜底
        if (!"zh".equals(language)) {
            load(language);
        }
    }

    /** 当前生效的语言代码（zh / en）。 */
    public String language() {
        return language;
    }

    /** 取一条文案（原始字符串，可能含 {@code &} 颜色代码与 {@code %s} 占位符）。 */
    public String t(String key, String fallback) {
        String value = entries.get(key);
        if (value != null) {
            return value;
        }
        // 回退到 config.yml 的 messages.<key>
        String fromConfig = config.getString("messages." + key, null);
        if (fromConfig != null) {
            return fromConfig;
        }
        return fallback;
    }

    /** 取文案并格式化为组件（含颜色代码解析）。 */
    public Component c(String key, String fallback) {
        return Text.color(t(key, fallback));
    }

    /** 取文案 + 占位符替换，格式化为组件。 */
    public Component cf(String key, String fallback, Object... args) {
        return Text.color(String.format(t(key, fallback), args));
    }

    /** 取文案 + 占位符替换（返回原始字符串）。 */
    public String tf(String key, String fallback, Object... args) {
        return String.format(t(key, fallback), args);
    }

    private void load(String lang) {
        String path = "lang/messages_" + lang + ".yml";
        try (InputStream in = config.plugin().getResource(path)) {
            if (in == null) {
                return;
            }
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String key : yml.getKeys(true)) {
                if (yml.isConfigurationSection(key)) {
                    continue;
                }
                entries.put(key, yml.getString(key));
            }
        } catch (Exception ignored) {
            // 语言文件缺失 / 损坏时静默降级到默认语言
        }
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return "zh";
        }
        String lang = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return SUPPORTED.getOrDefault(lang, "zh");
    }
}
