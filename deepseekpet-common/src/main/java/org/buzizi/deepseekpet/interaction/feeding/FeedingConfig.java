package org.buzizi.deepseekpet.interaction.feeding;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.buzizi.deepseekpet.platform.config.ConfigKeys;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 喂食系统配置：读取 feeding/config.yml 与 feeding/foods.yml。
 */
public final class FeedingConfig {

    private final YamlConfiguration main;
    private final YamlConfiguration foods;
    private final Map<String, FoodEntry> entries = new HashMap<>();

    public FeedingConfig(YamlConfiguration main, YamlConfiguration foods) {
        this.main = main;
        this.foods = foods;
        parseFoods();
    }

    private void parseFoods() {
        if (foods == null) {
            return;
        }
        ConfigurationSection section = foods.getConfigurationSection("foods");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(key);
            if (entry == null) {
                continue;
            }
            Integer nutrition = entry.contains("hunger") ? entry.getInt("hunger") : null;
            String message = entry.getString("message");
            List<String> commands = entry.getStringList("commands");
            String animation = entry.getString("animation");
            String afterAnimation = entry.getString("after-animation");
            entries.put(key.toUpperCase(Locale.ROOT),
                    new FoodEntry(nutrition, message, commands, animation, afterAnimation));
        }
    }

    // ---------------------------------------------------------------- 总开关
    public boolean enabled() {
        return main.getBoolean(ConfigKeys.FEED_ENABLED, true);
    }

    // ---------------------------------------------------------------- 饥饿值
    public int maxHunger() {
        return Math.max(1, main.getInt(ConfigKeys.FEED_MAX, 20));
    }

    public int initialHunger() {
        return Math.min(maxHunger(), Math.max(0, main.getInt(ConfigKeys.FEED_INITIAL, maxHunger())));
    }

    public int naturalAmount() {
        return Math.max(0, main.getInt(ConfigKeys.FEED_NATURAL_AMOUNT, 1));
    }

    /** 自然消耗速度倍率（1.5 表示原速度的 1.5 倍，即间隔缩短为 1/1.5）。 */
    public double naturalRate() {
        return Math.max(0.1, main.getDouble(ConfigKeys.FEED_NATURAL_RATE, 1.0));
    }

    public int naturalIntervalSeconds() {
        return Math.max(1, main.getInt(ConfigKeys.FEED_NATURAL_INTERVAL, 30));
    }

    /** 按倍率折算后的实际自然消耗间隔（毫秒）。 */
    public long naturalIntervalMs() {
        return Math.max(1000L, (long) (naturalIntervalSeconds() * 1000L / naturalRate()));
    }

    public int dialogCost() {
        return Math.max(0, main.getInt(ConfigKeys.FEED_DIALOG_COST, 1));
    }

    /** 喊饿阈值（0-100 的百分比），低于该百分比时鲸鱼娘自主喊饿。 */
    public int hungryThresholdPercent() {
        return Math.max(0, Math.min(100, main.getInt(ConfigKeys.FEED_HUNGRY_THRESHOLD, 20)));
    }

    /** 喊饿阈值对应的绝对饥饿值。 */
    public int hungryThreshold() {
        return Math.max(0, Math.round(maxHunger() * hungryThresholdPercent() / 100.0f));
    }

    public int hungryIntervalSeconds() {
        return Math.max(5, main.getInt(ConfigKeys.FEED_HUNGRY_INTERVAL, 120));
    }

    public List<String> hungryLines() {
        return main.getStringList(ConfigKeys.FEED_HUNGRY_LINES);
    }

    public String refuseLine() {
        return main.getString(ConfigKeys.FEED_REFUSE_LINE, "本鲸鱼已经饿得没力气说话啦，先喂点东西吧……");
    }

    public String fullLine() {
        return main.getString(ConfigKeys.FEED_FULL_LINE, "本鲸鱼已经吃得饱饱的啦，谢谢主人～");
    }

    // ---------------------------------------------------------------- 喂食
    public double confirmWindowSeconds() {
        return Math.max(0.5, main.getDouble(ConfigKeys.FEED_CONFIRM_WINDOW, 3.0));
    }

    public String confirmLine() {
        return main.getString(ConfigKeys.FEED_CONFIRM_LINE, "&e再右键一次鲸鱼娘，确认喂食「%food%」");
    }

    public String successLine() {
        return main.getString(ConfigKeys.FEED_SUCCESS_LINE,
                "&b鲸鱼娘吃掉了「%food%」，饱食度 +%amount%（%hunger%/%max%）");
    }

    public boolean consumeWhenFull() {
        return main.getBoolean(ConfigKeys.FEED_CONSUME_WHEN_FULL, false);
    }

    public String fullFeedLine() {
        return main.getString(ConfigKeys.FEED_FULL_FEED_LINE, "&e鲸鱼娘已经吃饱啦，不用再喂了～");
    }

    // ---------------------------------------------------------------- 食物
    public FoodEntry entry(String materialName) {
        return materialName == null ? null : entries.get(materialName.toUpperCase(Locale.ROOT));
    }

    /** 该物品是否为可喂食的食物。 */
    public boolean isFood(Material material) {
        if (material == null || material.isAir()) {
            return false;
        }
        if (FoodTable.known(material)) {
            return true;
        }
        FoodEntry entry = entries.get(material.name());
        return entry != null && entry.nutrition() != null && entry.nutrition() > 0;
    }

    /** 该食物恢复的饱食度：优先 config 覆盖，否则用原版值。 */
    public int nutrition(Material material) {
        FoodEntry entry = entries.get(material.name());
        if (entry != null && entry.nutrition() != null) {
            return Math.max(0, entry.nutrition());
        }
        return FoodTable.vanilla(material);
    }
}
