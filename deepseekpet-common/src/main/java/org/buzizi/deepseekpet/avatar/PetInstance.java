package org.buzizi.deepseekpet.avatar;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.buzizi.deepseekpet.platform.config.ConfigManager;
import org.buzizi.deepseekpet.platform.util.Text;

/**
 * 一只属于某玩家的鲸鱼娘。
 *
 * <p>实体后端按可用性选择：BetterModel 模型（锚点 + 渲染体，含动画与 Hitbox）→
 * 原版盔甲架（兜底，传送跟随，无动画）。
 * 悬浮字 / 点击音效 / 喂食 / 对话等通用逻辑都基于 {@link #entity()}，与后端无关。</p>
 *
 * <p>头顶信息由本类统一用 {@link TextDisplay} 管理（不依赖锚点实体的原版名字标签，
 * 因为 BetterModel 锚点会隐藏原版实体 / 名字标签）：</p>
 * <ul>
 *   <li><b>名字</b>：玩家 XXX 的鲸鱼娘（基础高度）；</li>
 *   <li><b>状态</b>：心情值 / 饥饿值，实时刷新（名字上方）；</li>
 *   <li><b>台词</b>：临时悬浮字对话（最高一层，避免与名字、状态重合）。</li>
 * </ul>
 */
public final class PetInstance {

    /** 各层悬浮字相对头顶基准（floatAnchor）的额外偏移，保证互不重叠。 */
    private static final double NAME_OFFSET = 0.0;
    private static final double STATUS_OFFSET = 0.35;
    private static final double DIALOGUE_OFFSET = 0.78;

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final Player owner;
    private final PetBody body;
    private TextDisplay nameTag;
    private TextDisplay statusTag;
    private TextDisplay floatingText;
    private int floatingTaskId = -1;
    private String nameText;
    private String statusText = "";
    private boolean statusVisible;
    private boolean follow;

    private PetInstance(JavaPlugin plugin, ConfigManager config, Player owner, PetBody body) {
        this.plugin = plugin;
        this.config = config;
        this.owner = owner;
        this.body = body;
        this.follow = config.followDefaultEnabled();
        this.statusVisible = config.statusDisplayEnabled();
        body.setFollow(this.follow);
    }

    /** 在玩家身边生成鲸鱼娘。失败返回 {@code null}。 */
    public static PetInstance spawn(JavaPlugin plugin, ConfigManager config, Player owner) {
        PetBody body = chooseBody(plugin, config, owner);
        if (!body.spawn()) {
            // 首选后端生成失败（如 BetterModel 模型缺失），回退到盔甲架兜底
            body = new ArmorStandBody(plugin, config, owner);
            if (!body.spawn()) {
                return null;
            }
        }
        PetInstance pet = new PetInstance(plugin, config, owner, body);
        pet.applyName();
        pet.syncFloatingText();
        return pet;
    }

    private static PetBody chooseBody(JavaPlugin plugin, ConfigManager config, Player owner) {
        String provider = config.modelProvider();
        if ("bettermodel".equalsIgnoreCase(provider) && Bukkit.getPluginManager().isPluginEnabled("BetterModel")) {
            try {
                return new BetterModelPetBody(plugin, config, owner);
            } catch (Throwable ignored) {
                // 极端情况（BetterModel API 类加载失败）回退兜底
            }
        }
        return new ArmorStandBody(plugin, config, owner);
    }

    /** 刷新头顶悬浮字（玩家 XXX 的鲸鱼娘）。 */
    public void applyName() {
        this.nameText = config.nameFormat().replace("%player%", owner.getName());
        ensureDisplays();
        if (nameTag != null && nameTag.isValid()) {
            nameTag.text(Text.color(nameText));
        }
    }

    /** 在头顶显示一条临时的悬浮字（用于随机台词等），若干秒后消失；同时同步到聊天栏。 */
    public void showFloatingText(String line, int seconds) {
        removeFloatingText();
        LivingEntity entity = body.entity();
        if (entity == null || !entity.isValid()) {
            return;
        }
        // 聊天栏同步输出相同文本
        Player p = owner.getPlayer();
        if (p != null && p.isOnline()) {
            p.sendMessage(Text.plain(line));
        }
        this.floatingText = spawnDisplay(entity, DIALOGUE_OFFSET, Text.color(line));
        if (floatingText != null) {
            floatingTaskId = Bukkit.getScheduler()
                    .runTaskLater(plugin, this::removeFloatingText, Math.max(1, seconds) * 20L)
                    .getTaskId();
        }
    }

    /** 悬浮字锚定高度：优先后端显式提供的 {@link PetBody#floatTextAnchor()}，否则用实体高度估算。 */
    private double floatAnchor() {
        double anchor = body.floatTextAnchor();
        if (anchor > 0) {
            return anchor;
        }
        LivingEntity entity = body.entity();
        return entity == null ? 1.8 : entity.getHeight() + 0.45;
    }

    /** 让所有头顶悬浮字跟随鲸鱼娘（传送 / 跟随移动时调用）。 */
    public void syncFloatingText() {
        LivingEntity entity = body.entity();
        if (entity == null || !entity.isValid()) {
            return;
        }
        ensureDisplays();
        Location base = entity.getLocation();
        double anchor = floatAnchor();
        if (nameTag != null && nameTag.isValid()) {
            nameTag.teleport(base.clone().add(0, anchor + NAME_OFFSET, 0));
        }
        if (statusTag != null && statusTag.isValid()) {
            statusTag.teleport(base.clone().add(0, anchor + STATUS_OFFSET, 0));
        }
        if (floatingText != null && floatingText.isValid()) {
            floatingText.teleport(base.clone().add(0, anchor + DIALOGUE_OFFSET, 0));
        }
    }

    /** 确保名字 / 状态悬浮字存在且文本最新（实体就绪后调用）。 */
    private void ensureDisplays() {
        LivingEntity entity = body.entity();
        if (entity == null || !entity.isValid()) {
            return;
        }
        if (config.showNameTag() && nameText != null && !nameText.isBlank()) {
            if (nameTag == null || !nameTag.isValid()) {
                nameTag = spawnDisplay(entity, NAME_OFFSET, Text.color(nameText));
            }
        } else {
            removeNameTag();
        }
        if (statusVisible && !statusText.isEmpty()) {
            if (statusTag == null || !statusTag.isValid()) {
                statusTag = spawnDisplay(entity, STATUS_OFFSET, Text.color(statusText));
            }
        } else {
            removeStatusTag();
        }
    }

    private TextDisplay spawnDisplay(LivingEntity entity, double offset, Component text) {
        World world = entity.getWorld();
        if (world == null) {
            return null;
        }
        Location loc = entity.getLocation().add(0, floatAnchor() + offset, 0);
        return world.spawn(loc, TextDisplay.class, d -> {
            d.text(text);
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
        });
    }

    private void removeNameTag() {
        if (nameTag != null && nameTag.isValid()) {
            nameTag.remove();
        }
        nameTag = null;
    }

    private void removeStatusTag() {
        if (statusTag != null && statusTag.isValid()) {
            statusTag.remove();
        }
        statusTag = null;
    }

    public void removeFloatingText() {
        if (floatingTaskId != -1) {
            Bukkit.getScheduler().cancelTask(floatingTaskId);
            floatingTaskId = -1;
        }
        if (floatingText != null && floatingText.isValid()) {
            floatingText.remove();
        }
        floatingText = null;
    }

    // ------------------------------------------------------------ 状态悬浮字
    /**
     * 更新头顶状态悬浮字（心情值 / 饥饿值）。由 Core 的定时器每 0.5 秒调用；
     * 数值未变化时不重建文本，避免无意义的包发送。
     */
    public void setStatus(int moodValue, int hungerValue) {
        String template = config.statusFormat();
        if (template == null || template.isBlank()) {
            return;
        }
        String rendered = template
                .replace("%mood%", Integer.toString(moodValue))
                .replace("%hunger%", Integer.toString(hungerValue));
        if (rendered.equals(statusText)) {
            return;
        }
        statusText = rendered;
        if (statusVisible) {
            if (statusTag != null && statusTag.isValid()) {
                statusTag.text(Text.color(statusText));
            } else {
                ensureDisplays();
            }
        }
    }

    /** 开关头顶状态悬浮字，返回切换后的状态。 */
    public boolean setStatusVisible(boolean visible) {
        this.statusVisible = visible;
        if (!visible) {
            removeStatusTag();
        } else {
            ensureDisplays();
            syncFloatingText();
        }
        return this.statusVisible;
    }

    public boolean isStatusVisible() {
        return statusVisible;
    }

    /** 给主人播放客户端 UI 点击音效。 */
    public void playClickSound() {
        LivingEntity entity = body.entity();
        if (entity == null || !entity.isValid()) {
            return;
        }
        Player p = owner.getPlayer();
        if (p != null && p.isOnline()) {
            p.playSound(entity.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 1.0f);
        }
    }

    /** 播放模型动画（仅 BetterModel 后端支持；兜底盔甲架返回 false）。 */
    public boolean playAnimation(String animation, Runnable onFinish) {
        return body.playAnimation(animation, onFinish);
    }

    public boolean playAnimation(String animation) {
        return body.playAnimation(animation, null);
    }

    /** 受击反馈：按方向击退并触发后端受击表现（由伤害监听调用）。 */
    public void applyKnockback(Vector direction, double strength) {
        body.applyKnockback(direction, strength);
    }

    // ------------------------------------------------------------ 跟随
    public boolean isFollowEnabled() {
        return follow;
    }

    public void setFollow(boolean follow) {
        this.follow = follow;
        body.setFollow(follow);
    }

    /** 每个跟随周期调用（主线程）。 */
    public void followTick() {
        if (follow) {
            body.followTick(owner);
        }
        syncFloatingText();
    }

    // ------------------------------------------------------------ 状态
    public boolean isValid() {
        return body != null && body.isValid();
    }

    public LivingEntity entity() {
        return body.entity();
    }

    public Player owner() {
        return owner;
    }

    public PetBody body() {
        return body;
    }

    public void despawn() {
        removeFloatingText();
        removeNameTag();
        removeStatusTag();
        body.despawn();
    }
}
