package org.buzizi.deepseekpet.avatar;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.platform.config.ConfigManager;
import org.buzizi.deepseekpet.platform.util.Text;

/**
 * 一只属于某玩家的鲸鱼娘。
 *
 * <p>实体后端按可用性选择：BetterModel 模型（锚点 + 渲染体，含动画与 Hitbox）→
 * 原版盔甲架（兜底，传送跟随，无动画）。
 * 悬浮字 / 点击音效 / 喂食 / 对话等通用逻辑都基于 {@link #entity()}，与后端无关。</p>
 */
public final class PetInstance {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final Player owner;
    private final PetBody body;
    private TextDisplay floatingText;
    private boolean follow;

    private PetInstance(JavaPlugin plugin, ConfigManager config, Player owner, PetBody body) {
        this.plugin = plugin;
        this.config = config;
        this.owner = owner;
        this.body = body;
        this.follow = config.followDefaultEnabled();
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
        String name = config.nameFormat().replace("%player%", owner.getName());
        body.setCustomName(name);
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
        World world = entity.getWorld();
        var loc = entity.getLocation().add(0, floatAnchor(), 0);
        TextDisplay display = world.spawn(loc, TextDisplay.class, d -> {
            d.text(Text.plain(line));
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
        });
        this.floatingText = display;
        Bukkit.getScheduler().runTaskLater(plugin, this::removeFloatingText, seconds * 20L);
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

    /** 让悬浮字跟随鲸鱼娘（传送 / 跟随移动时调用）。 */
    public void syncFloatingText() {
        if (floatingText == null || !floatingText.isValid()) {
            return;
        }
        LivingEntity entity = body.entity();
        if (entity == null || !entity.isValid()) {
            return;
        }
        floatingText.teleport(entity.getLocation().add(0, floatAnchor(), 0));
    }

    public void removeFloatingText() {
        if (floatingText != null && floatingText.isValid()) {
            floatingText.remove();
        }
        floatingText = null;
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
        body.despawn();
    }
}
