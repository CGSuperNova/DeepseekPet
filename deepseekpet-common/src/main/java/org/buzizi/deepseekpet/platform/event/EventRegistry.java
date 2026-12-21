package org.buzizi.deepseekpet.platform.event;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.DeepseekPetCore;
import org.buzizi.deepseekpet.communication.ambient.AmbientRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 事件注册表：按唯一 id 注册 {@link PetEvent}，负责冲突检测、自动触发与事件状态跟踪。
 *
 * <p>冲突规则：同一玩家已有事件在执行时，新事件默认被拒绝；
 * {@code force=true} 时无视冲突强制执行。</p>
 *
 * <p>自动触发：调用 {@link #start(DeepseekPetCore)} 后，周期（每秒）检查每个声明了
 * {@link PetEvent#trigger()} 的事件，满足条件且未在冷却期则自动执行。</p>
 *
 * <p>事件状态跟踪：供随机台词（{@link AmbientRule}）的 {@code event-state} 条件、
 * 以及跨模块「某事件是否已发生 / 处于某状态」的查询使用。</p>
 */
public final class EventRegistry {

    private final JavaPlugin plugin;
    private final Map<String, PetEvent> events = new ConcurrentHashMap<>();
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    /** 玩家 -> (事件 id -> 最近自动触发时间戳)。用于自动触发冷却。 */
    private final Map<UUID, Map<String, Long>> lastAutoFire = new ConcurrentHashMap<>();
    /** 玩家 -> (事件 id -> 状态字符串)。用于 event-state 条件与状态查询。 */
    private final Map<UUID, Map<String, String>> eventStates = new ConcurrentHashMap<>();

    private DeepseekPetCore core;
    private int autoTaskId = -1;

    public EventRegistry(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void register(PetEvent event) {
        if (event != null && event.id() != null && !event.id().isBlank()) {
            events.put(event.id(), event);
        }
    }

    public void clear() {
        events.clear();
    }

    public PetEvent get(String id) {
        return events.get(id);
    }

    public Set<String> ids() {
        return Collections.unmodifiableSet(events.keySet());
    }

    public List<PetEvent> all() {
        return new ArrayList<>(events.values());
    }

    public boolean isBusy(Player player) {
        return busy.contains(player.getUniqueId());
    }

    /** 执行事件；返回 false 表示事件不存在或被冲突拒绝。 */
    public boolean execute(String id, Player player, boolean force) {
        PetEvent event = events.get(id);
        if (event == null) {
            return false;
        }
        UUID key = player.getUniqueId();
        if (!force && !busy.add(key)) {
            return false;
        }
        try {
            event.execute(player);
        } catch (Throwable t) {
            plugin.getLogger().warning("执行事件 " + id + " 失败：" + t.getMessage());
        } finally {
            if (!force) {
                int duration = event.durationTicks();
                if (duration <= 0) {
                    busy.remove(key);
                } else {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> busy.remove(key), duration);
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------ 事件状态
    /** 标记某玩家某事件的状态（供 event-state 条件与查询）。 */
    public void markEventState(UUID playerId, String eventId, String state) {
        if (eventId == null || state == null) {
            return;
        }
        eventStates.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>())
                .put(eventId, state);
    }

    /** 查询某玩家某事件的状态；未记录返回 null。 */
    public String eventState(UUID playerId, String eventId) {
        Map<String, String> states = eventStates.get(playerId);
        return states == null ? null : states.get(eventId);
    }

    /** 判断随机台词的 event-state 条件是否满足。 */
    public boolean matchesEventStates(UUID playerId, AmbientRule rule) {
        if (rule == null || !rule.hasEventStates()) {
            return true;
        }
        Map<String, String> states = eventStates.get(playerId);
        return rule.matchesEventState((eventId, expectedState) -> {
            if (states == null) {
                return false;
            }
            String actual = states.get(eventId);
            return expectedState.equals(actual);
        });
    }

    /** 玩家下线时清理其事件状态与冷却记录。 */
    public void clearPlayer(UUID playerId) {
        lastAutoFire.remove(playerId);
        eventStates.remove(playerId);
    }

    // ------------------------------------------------------------ 自动触发
    /** 启动自动触发调度（每秒检查一次）。 */
    public void start(DeepseekPetCore core) {
        this.core = core;
        if (autoTaskId != -1) {
            return;
        }
        autoTaskId = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAutoFire, 20L, 20L).getTaskId();
    }

    public void stop() {
        if (autoTaskId != -1) {
            Bukkit.getScheduler().cancelTask(autoTaskId);
            autoTaskId = -1;
        }
    }

    /** 每秒：检查所有声明了自动触发的事件，满足条件则执行。 */
    private void tickAutoFire() {
        if (core == null) {
            return;
        }
        for (PetEvent event : events.values()) {
            EventTrigger trigger = event.trigger();
            if (trigger == null) {
                continue;
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                try {
                    maybeAutoFire(event, trigger, player);
                } catch (Throwable ignored) {
                    // 单个玩家失败不影响其他
                }
            }
        }
    }

    private void maybeAutoFire(PetEvent event, EventTrigger trigger, Player player) {
        UUID id = player.getUniqueId();
        if (!triggerMatches(trigger, player)) {
            return;
        }
        // 冷却
        long now = System.currentTimeMillis();
        Map<String, Long> lastMap = lastAutoFire.computeIfAbsent(id, k -> new ConcurrentHashMap<>());
        Long last = lastMap.get(event.id());
        if (last != null && now - last < trigger.cooldownSeconds() * 1000L) {
            return;
        }
        lastMap.put(event.id(), now);
        execute(event.id(), player, false);
    }

    /** 判断触发条件是否满足。 */
    private boolean triggerMatches(EventTrigger trigger, Player player) {
        UUID id = player.getUniqueId();
        int param = trigger.param() == null ? 0 : trigger.param();
        return switch (trigger.type()) {
            case PERIODIC -> true; // 间隔由 cooldown 控制
            case HUNGER_ZERO -> core.feeding().hunger(id) <= 0;
            case HUNGER_BELOW -> core.feeding().hunger(id) < param;
            case MOOD_BELOW -> core.mood().value(id) < param;
            case MOOD_ABOVE -> core.mood().value(id) > param;
        };
    }
}
