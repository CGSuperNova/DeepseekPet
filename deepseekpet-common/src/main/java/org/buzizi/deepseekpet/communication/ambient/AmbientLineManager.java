package org.buzizi.deepseekpet.communication.ambient;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.DeepseekPetCore;
import org.buzizi.deepseekpet.platform.config.ConfigManager;
import org.buzizi.deepseekpet.platform.event.EventRegistry;
import org.buzizi.deepseekpet.platform.event.PetEvent;
import org.buzizi.deepseekpet.avatar.PetInstance;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 定时 / 条件随机台词：满足条件时从固定文本里随机抽一句，
 * 以悬浮字显示在每只鲸鱼娘头顶，并播放客户端 UI 点击音效。
 */
public final class AmbientLineManager {

    /** 非 interval 规则的最小触发间隔，避免在时间段内刷屏。 */
    private static final long DEFAULT_COOLDOWN_MS = 30 * 60 * 1000L;

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final DeepseekPetCore core;

    private final List<AmbientRule> rules = new ArrayList<>();
    private final Map<String, Long> lastFire = new ConcurrentHashMap<>();
    private int taskId = -1;

    public AmbientLineManager(JavaPlugin plugin, ConfigManager config, DeepseekPetCore core) {
        this.plugin = plugin;
        this.config = config;
        this.core = core;
    }

    public void start() {
        if (!config.ambientEnabled()) {
            return;
        }
        reloadRules();
        long period = Math.max(5, config.ambientCheckIntervalSeconds()) * 20L;
        taskId = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, period, period).getTaskId();
    }

    public void reloadRules() {
        rules.clear();
        ConfigurationSection rulesSection = config.ambient().getConfigurationSection("rules");
        if (rulesSection == null) {
            return;
        }
        for (String key : rulesSection.getKeys(false)) {
            ConfigurationSection section = rulesSection.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            rules.add(AmbientRule.from(key, section));
        }
    }

    public void shutdown() {
        if (taskId != -1) {
            Bukkit.getScheduler().cancelTask(taskId);
        }
        taskId = -1;
    }

    private void tick() {
        LocalDateTime now = LocalDateTime.now();
        int tolerance = Math.max(5, config.ambientCheckIntervalSeconds());
        for (AmbientRule rule : rules) {
            if (!rule.enabled() || !rule.hasLines()) {
                continue;
            }
            long cooldown = rule.intervalSeconds() > 0
                    ? rule.intervalSeconds() * 1000L
                    : DEFAULT_COOLDOWN_MS;
            long last = lastFire.getOrDefault(rule.id(), 0L);
            if (System.currentTimeMillis() - last < cooldown) {
                continue;
            }
            if (!rule.matches(now, tolerance)) {
                continue;
            }
            lastFire.put(rule.id(), System.currentTimeMillis());
            fire(rule);
        }
    }

    private void fire(AmbientRule rule) {
        int seconds = Math.max(1, config.ambientFloatSeconds());
        for (PetInstance pet : core.pets().all()) {
            if (!pet.isValid()) {
                continue;
            }
            UUID ownerId = pet.owner().getUniqueId();
            if (!rule.matchesMood(core.mood().mood(ownerId))) {
                continue;
            }
            if (!rule.matchesHunger(core.feeding().hunger(ownerId))) {
                continue;
            }
            if (!rule.matchesMoodValue(core.mood().value(ownerId))) {
                continue;
            }
            // 事件状态条件：委托给事件系统判定（模块3提供自动触发与状态跟踪）
            if (rule.hasEventStates() && !core.events().matchesEventStates(ownerId, rule)) {
                continue;
            }
            String line = rule.randomLine();
            if (line == null || line.isBlank()) {
                continue;
            }
            pet.showFloatingText(line, seconds);
            pet.playClickSound();
        }
    }

    /** 把每条随机台词规则注册成可被 /dp execute 触发的事件。 */
    public void registerEvents(EventRegistry events) {
        for (AmbientRule rule : rules) {
            events.register(new PetEvent() {
                @Override
                public String id() {
                    return "ambient." + rule.id();
                }

                @Override
                public String description() {
                    return "随机台词：" + rule.id();
                }

                @Override
                public void execute(Player player) {
                    PetInstance pet = core.pets().byPlayer(player.getUniqueId());
                    if (pet == null || !pet.isValid()) {
                        return;
                    }
                    String line = rule.randomLine();
                    if (line == null || line.isBlank()) {
                        return;
                    }
                    pet.showFloatingText(line, Math.max(1, config.ambientFloatSeconds()));
                    pet.playClickSound();
                }
            });
        }
    }
}
