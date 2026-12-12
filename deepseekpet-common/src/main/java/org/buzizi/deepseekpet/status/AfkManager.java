package org.buzizi.deepseekpet.status;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.DeepseekPetCore;
import org.buzizi.deepseekpet.avatar.PetInstance;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AFK 挂机机制：玩家一段时间无操作后，鲸鱼娘进入「休眠」状态，
 * 该状态下饥饿值与心情值锁定，不再自然减少。
 *
 * <p>活动通过移动 / 聊天 / 交互 / 潜行等事件追踪；超时（默认 5 分钟）进入休眠，
 * 玩家恢复活动即自动唤醒。</p>
 */
public final class AfkManager implements Listener {

    private final JavaPlugin plugin;
    private final DeepseekPetCore core;
    private final Map<UUID, Long> lastActive = new ConcurrentHashMap<>();
    private final Set<UUID> sleeping = ConcurrentHashMap.newKeySet();
    private int taskId = -1;

    public AfkManager(JavaPlugin plugin, DeepseekPetCore core) {
        this.plugin = plugin;
        this.core = core;
    }

    public void start() {
        // 每 1 秒检测一次超时
        taskId = Bukkit.getScheduler().runTaskTimer(plugin, this::check, 20L, 20L).getTaskId();
    }

    public void disable() {
        if (taskId != -1) {
            Bukkit.getScheduler().cancelTask(taskId);
            taskId = -1;
        }
        lastActive.clear();
        sleeping.clear();
    }

    /** 玩家是否处于 AFK 休眠状态。 */
    public boolean isSleeping(UUID playerId) {
        return sleeping.contains(playerId);
    }

    /** 记录玩家活动（供其它模块在检测到活动时主动唤醒）。 */
    public void markActive(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        lastActive.put(id, System.currentTimeMillis());
        if (sleeping.remove(id)) {
            wake(player);
        }
    }

    private void check() {
        long now = System.currentTimeMillis();
        long thresholdMs = core.config().afkSeconds() * 1000L;
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            long last = lastActive.getOrDefault(id, now);
            if (!sleeping.contains(id) && now - last >= thresholdMs) {
                sleep(player);
            }
        }
    }

    private void sleep(Player player) {
        sleeping.add(player.getUniqueId());
        PetInstance pet = core.pets().byPlayer(player.getUniqueId());
        if (pet != null && pet.isValid()) {
            pet.showFloatingText("主人挂机啦，本鲸也睡一会儿～", Math.max(1, core.config().ambientFloatSeconds()));
        }
        core.log().event(player.getName(), "进入休眠", "AFK");
    }

    private void wake(Player player) {
        PetInstance pet = core.pets().byPlayer(player.getUniqueId());
        if (pet != null && pet.isValid()) {
            pet.showFloatingText("主人回来啦！本鲸也醒啦～", Math.max(1, core.config().ambientFloatSeconds()));
        }
        core.log().event(player.getName(), "解除休眠", "恢复活动");
    }

    // ------------------------------------------------------------ 活动追踪
    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        // 忽略纯视角转动（只有坐标变化才算移动）
        if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockY() != event.getTo().getBlockY()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
            markActive(event.getPlayer());
        }
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        markActive(event.getPlayer());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        markActive(event.getPlayer());
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        markActive(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        lastActive.remove(id);
        sleeping.remove(id);
    }
}
