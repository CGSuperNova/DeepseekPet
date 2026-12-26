package org.buzizi.deepseekpet.platform.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 负责加载 / 重载三个配置文件：config.yml、persona.yml、ambient.yml。
 */
public final class ConfigManager {

    private final JavaPlugin plugin;
    private final ConfigMigration migration;

    private YamlConfiguration config;
    private YamlConfiguration persona;
    private YamlConfiguration ambient;
    private YamlConfiguration feeding;
    private YamlConfiguration feedingFoods;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.migration = new ConfigMigration(plugin);
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        this.config = (YamlConfiguration) plugin.getConfig();
        // 旧配置迁移 + 默认值合并（迁移在前，保证旧值优先、新默认值兜底）
        migrateAndSave(this.config, "config.yml");
        mergeDefaults(this.config, "config.yml");
        this.persona = load("persona.yml");
        this.ambient = load("ambient.yml");
        this.feeding = load("feeding/config.yml");
        this.feedingFoods = load("feeding/foods.yml");
    }

    private YamlConfiguration load(String name) {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) {
            plugin.saveResource(name, false);
        }
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(file);
        migrateAndSave(loaded, name);
        mergeDefaults(loaded, name);
        return loaded;
    }

    /** 执行旧配置迁移；有变更则立即落盘，实现「自动升级」。 */
    private void migrateAndSave(YamlConfiguration user, String name) {
        if (migration.apply(user, name)) {
            try {
                user.save(new File(plugin.getDataFolder(), name));
                plugin.getLogger().info("已将旧配置 " + name + " 自动升级到新版结构");
            } catch (Exception e) {
                plugin.getLogger().warning("保存迁移后的配置 " + name + " 失败：" + e.getMessage());
            }
        }
    }

    /**
     * 把 jar 内新版默认配置里「用户配置还没写的键」补进来并落盘，
     * 这样升级后新增的配置项（mood / interactions / chat / layers 等）会自动生效。
     */
    private void mergeDefaults(YamlConfiguration user, String name) {
        try (InputStream in = plugin.getResource(name)) {
            if (in == null) {
                return;
            }
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(in, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String key : defaults.getKeys(true)) {
                if (defaults.isConfigurationSection(key) || user.contains(key)) {
                    continue;
                }
                user.set(key, defaults.get(key));
                changed = true;
            }
            if (changed) {
                user.save(new File(plugin.getDataFolder(), name));
                plugin.getLogger().info("已把新版默认配置项合并进 " + name);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("合并默认配置 " + name + " 失败：" + e.getMessage());
        }
    }

    public JavaPlugin plugin() {
        return plugin;
    }

    public YamlConfiguration config() {
        return config;
    }

    public String language() {
        return config.getString(ConfigKeys.LANGUAGE, "zh");
    }

    /** 读取一个字符串配置（供 Lang 回退使用）。 */
    public String getString(String path, String def) {
        return config.getString(path, def);
    }

    public YamlConfiguration persona() {
        return persona;
    }

    public YamlConfiguration ambient() {
        return ambient;
    }

    public YamlConfiguration feeding() {
        return feeding;
    }

    public YamlConfiguration feedingFoods() {
        return feedingFoods;
    }

    // ---------------------------------------------------------------- pet
    public boolean autoSpawnOnJoin() {
        return config.getBoolean(ConfigKeys.PET_AUTO_SPAWN, true);
    }

    public String entityId() {
        return config.getString(ConfigKeys.PET_ENTITY_ID, "whalechan:whalechan");
    }

    public String nameFormat() {
        return config.getString(ConfigKeys.PET_NAME_FORMAT, "玩家 %player% 的鲸鱼娘");
    }

    public boolean showNameTag() {
        return config.getBoolean(ConfigKeys.PET_SHOW_NAME_TAG, true);
    }

    // ---------------------------------------------------------------- model（BetterModel 渲染层）
    /** 首选渲染后端：{@code bettermodel} 或 {@code fallback}（盔甲架）。 */
    public String modelProvider() {
        return config.getString(ConfigKeys.MODEL_PROVIDER, "bettermodel");
    }

    /** BetterModel 模型 id（对应 models/ 下 .bbmodel 文件名，不含后缀）。 */
    public String betterModelId() {
        return config.getString(ConfigKeys.MODEL_BM_ID, "whalechan");
    }

    /** 头顶悬浮字相对锚点的 Y 轴偏移（格）。 */
    public double floatTextHeight() {
        return config.getDouble(ConfigKeys.MODEL_FLOAT_HEIGHT, 1.8);
    }

    /** 参与交互命中的骨骼名列表；空列表表示回退到锚点实体右键。 */
    public List<String> hitboxBones() {
        return stringList(config, ConfigKeys.MODEL_HITBOX_BONES);
    }

    /** 逻辑动作 → .bbmodel 动画名映射（idle/walk/run/pat/hug）。 */
    public String animationName(String action) {
        return config.getString(ConfigKeys.MODEL_ANIMATIONS + "." + action, "");
    }

    /** 狼锚点按模型 hitbox 尺寸缩放的倍率（狼默认约 0.6×0.85 格）。 */
    public double modelHitboxScale() {
        return Math.max(0.1, config.getDouble(ConfigKeys.MODEL_HITBOX_SCALE, 2.4));
    }

    /** 模型渲染缩放倍率（相对锚点实体缩放；0.6 表示缩小到实体缩放的 60%）。 */
    public double modelRenderScale() {
        return Math.max(0.1, config.getDouble(ConfigKeys.MODEL_RENDER_SCALE, 0.6));
    }

    /** 狼跟随主人的兜底传送距离（格）；小于该距离交给狼 AI 自行寻路。 */
    public double modelWolfTeleportDistance() {
        return Math.max(8.0, config.getDouble(ConfigKeys.MODEL_WOLF_TELEPORT_DIST, 24.0));
    }

    /** 触发 run 动画的水平移动速度阈值（格/tick）。 */
    public double modelRunSpeedThreshold() {
        return Math.max(0.01, config.getDouble(ConfigKeys.MODEL_RUN_SPEED_THRESHOLD, 0.2));
    }

    // ---------------------------------------------------------------- ai
    public String ragUrl() {
        String url = config.getString(ConfigKeys.AI_RAG_URL, "http://127.0.0.1:8100");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public String ragApiKey() {
        return config.getString(ConfigKeys.AI_RAG_API_KEY, "");
    }

    public int timeoutSeconds() {
        return config.getInt(ConfigKeys.AI_TIMEOUT, 120);
    }

    public boolean fallbackToLlm() {
        return config.getBoolean(ConfigKeys.AI_FALLBACK_TO_LLM, true);
    }

    public String llmBaseUrl() {
        return config.getString(ConfigKeys.AI_LLM_BASE_URL, "https://api.deepseek.com");
    }

    public String llmApiKey() {
        return config.getString(ConfigKeys.AI_LLM_API_KEY, "");
    }

    public String llmModel() {
        return config.getString(ConfigKeys.AI_LLM_MODEL, "deepseek-chat");
    }

    public double llmTemperature() {
        return config.getDouble(ConfigKeys.AI_LLM_TEMPERATURE, 0.7);
    }

    public int llmMaxTokens() {
        return config.getInt(ConfigKeys.AI_LLM_MAX_TOKENS, 2048);
    }

    public int memoryMaxTurns() {
        return config.getInt(ConfigKeys.AI_MEMORY_MAX_TURNS, 20);
    }

    // ---------------------------------------------------------------- ambient
    public boolean ambientEnabled() {
        return config.getBoolean(ConfigKeys.AMBIENT_ENABLED, true);
    }

    /** AFK 休眠阈值（秒）。 */
    public int afkSeconds() {
        return Math.max(10, config.getInt(ConfigKeys.AFK_SECONDS, 300));
    }

    public int ambientFloatSeconds() {
        return config.getInt(ConfigKeys.AMBIENT_FLOAT_SECONDS, 4);
    }

    public int ambientCheckIntervalSeconds() {
        return config.getInt(ConfigKeys.AMBIENT_CHECK_INTERVAL, 30);
    }

    // ---------------------------------------------------------------- follow / fallback / info
    public boolean followDefaultEnabled() {
        return config.getBoolean(ConfigKeys.FOLLOW_DEFAULT, true);
    }

    public double armorStandFollowDistance() {
        return config.getDouble(ConfigKeys.FALLBACK_AS_FOLLOW_DIST, 10);
    }

    public double armorStandTpDistance() {
        return config.getDouble(ConfigKeys.FALLBACK_AS_TP_DIST, 2);
    }

    /** 盔甲架头颅的 base64 皮肤（textures 属性值）；留空则用默认头颅。 */
    public String armorStandHeadTexture() {
        return config.getString(ConfigKeys.FALLBACK_AS_HEAD, "");
    }

    // ---------------------------------------------------------------- attack
    public boolean attackEnabled() {
        return config.getBoolean(ConfigKeys.ATTACK_ENABLED, true);
    }

    public int attackCooldownSeconds() {
        return config.getInt(ConfigKeys.ATTACK_COOLDOWN, 3);
    }

    public List<String> attackLines() {
        return stringList(config, ConfigKeys.ATTACK_LINES);
    }

    /** 被攻击时鲸鱼娘受到的击退力度（0 表示不击退）。 */
    public double attackKnockbackStrength() {
        return Math.max(0.0, Math.min(2.0, config.getDouble(ConfigKeys.ATTACK_KNOCKBACK, 0.6)));
    }

    // ---------------------------------------------------------------- mood / interactions
    public int moodInitial() {
        return config.getInt(ConfigKeys.MOOD_INITIAL, 50);
    }

    public List<Map<?, ?>> moodRules() {
        return config.getMapList(ConfigKeys.MOOD_RULES);
    }

    public String moodStyle(String moodName) {
        return config.getString(ConfigKeys.MOOD_STYLES + "." + moodName, "");
    }

    /** 是否启用「日常对话按内容调整心情」机制。 */
    public boolean moodReactionEnabled() {
        return config.getBoolean(ConfigKeys.MOOD_REACTIONS_ENABLED, true);
    }

    /** 心情反应规则列表（每条含 keywords 与 delta）。 */
    public List<Map<?, ?>> moodReactionRules() {
        return config.getMapList(ConfigKeys.MOOD_REACTIONS_RULES);
    }

    public org.bukkit.configuration.ConfigurationSection interactionsSection() {
        return config.getConfigurationSection(ConfigKeys.INTERACTIONS);
    }

    // ---------------------------------------------------------------- status display
    /** 是否在头顶实时显示心情值 / 饥饿值悬浮字。 */
    public boolean statusDisplayEnabled() {
        return config.getBoolean(ConfigKeys.STATUS_DISPLAY, true);
    }

    /** 头顶状态悬浮字格式（%mood% / %hunger% 占位符）。 */
    public String statusFormat() {
        return config.getString(ConfigKeys.STATUS_FORMAT, "&d心情值: &e%mood% &e| &6饥饿值: &e%hunger%");
    }

    // ---------------------------------------------------------------- chat (post-processing)
    public int maxMessageLength() {
        return config.getInt(ConfigKeys.CHAT_MAX_LENGTH, 100);
    }

    public int replyDelayMinMs() {
        return config.getInt(ConfigKeys.CHAT_REPLY_DELAY_MIN, 300);
    }

    public int replyDelayMaxMs() {
        return config.getInt(ConfigKeys.CHAT_REPLY_DELAY_MAX, 600);
    }

    public boolean infoEnabled() {
        return config.getBoolean(ConfigKeys.INFO_ENABLED, true);
    }

    public boolean infoVault() {
        return config.getBoolean(ConfigKeys.INFO_VAULT, true);
    }

    public boolean infoInventory() {
        return config.getBoolean(ConfigKeys.INFO_INVENTORY, true);
    }

    public int infoCacheSeconds() {
        return config.getInt(ConfigKeys.INFO_CACHE_SECONDS, 3);
    }

    public String infoCustomPlaceholders() {
        return config.getString(ConfigKeys.INFO_CUSTOM_PLACEHOLDERS, "");
    }

    // ---------------------------------------------------------------- messages
    public String message(String key, String def) {
        return config.getString("messages." + key, def);
    }

    public List<String> stringList(YamlConfiguration section, String path) {
        Object raw = section.get(path);
        if (raw instanceof List<?> list) {
            List<String> out = new ArrayList<>(list.size());
            for (Object o : list) {
                out.add(String.valueOf(o));
            }
            return out;
        }
        String single = section.getString(path);
        return single == null ? List.of() : List.of(single);
    }
}
