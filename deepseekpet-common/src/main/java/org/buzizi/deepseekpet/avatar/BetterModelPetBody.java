package org.buzizi.deepseekpet.avatar;

import io.github.toxicity188.bettermodel.BetterModel;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.platform.config.ConfigManager;

import java.util.concurrent.ThreadLocalRandom;

/**
 * BetterModel 后端：锚点实体负责移动与实体身份，BetterModel 负责渲染与动画。
 *
 * <p>核心原则「锚点负责移动，BetterModel 负责渲染与交互」：
 * <ul>
 *   <li>锚点 = 不可见盔甲架（{@code setVisible(false)}，不设 marker 以保留右键交互命中），
 *       作为 {@link #entity()} 的统一载体，承接名字标签、传送、悬浮字定位、骑乘；</li>
 *   <li>渲染体 = {@code BetterModel.model(id)} 绑定到锚点得到的 EntityTracker，
 *       自动跟随锚点同步位置/朝向；动画经 {@code tracker.animate(...)} 播放；</li>
 *   <li>交互命中 = BetterModel Hitbox（可选，见 {@code hitbox-bones} 配置），
 *       未命中时回退到锚点实体右键。</li>
 * </ul>
 *
 * <p>所有 BetterModel API 调用都包在 try/catch 里：未安装 BetterModel、模型缺失、
 * 动画名缺失时静默降级（spawn 返回 false 由上层回退到 {@link ArmorStandBody}）。</p>
 */
public final class BetterModelPetBody implements PetBody {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final Player owner;

    private ArmorStand anchor;
    private Object tracker; // BetterModel EntityTracker（避免强类型，静态可读性换取版本宽容）

    public BetterModelPetBody(JavaPlugin plugin, ConfigManager config, Player owner) {
        this.plugin = plugin;
        this.config = config;
        this.owner = owner;
    }

    @Override
    public boolean spawn() {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) {
            return false;
        }
        Location loc = owner.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return false;
        }
        try {
            // 1) 锚点实体（不可见盔甲架，承载移动/身份/名字标签；不设 marker 以保留右键交互命中）
            this.anchor = world.spawn(loc, ArmorStand.class, as -> {
                as.setVisible(false);
                as.setMarker(false);
                as.setGravity(false);
                as.setPersistent(true);
                as.setRemoveWhenFarAway(false);
                as.setSilent(true);
                // 不设 invulnerable：让 EntityDamageEvent 能触发，由 PetDamageListener 取消伤害实现无敌
                as.setCollidable(false);
            });
            if (anchor == null) {
                return false;
            }
            // 2) 绑定 BetterModel 渲染体到锚点
            this.tracker = BetterModel.model(config.betterModelId())
                    .map(r -> r.getOrCreate(anchor))
                    .orElse(null);
            if (tracker == null) {
                // 模型不存在：释放锚点，交由上层回退兜底
                anchor.remove();
                anchor = null;
                plugin.getLogger().warning("BetterModel 模型不存在：" + config.betterModelId()
                        + "，已回退到盔甲架兜底");
                return false;
            }
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("生成 BetterModel 鲸鱼娘失败：" + t.getMessage() + "，已回退兜底");
            if (anchor != null && anchor.isValid()) {
                anchor.remove();
            }
            anchor = null;
            tracker = null;
            return false;
        }
    }

    @Override
    public void despawn() {
        // BetterModel Tracker 绑定锚点，移除锚点后渲染体随之移除（无需显式销毁 tracker）
        if (anchor != null && anchor.isValid()) {
            anchor.remove();
        }
        anchor = null;
        tracker = null;
    }

    @Override
    public boolean isValid() {
        return anchor != null && anchor.isValid() && tracker != null;
    }

    @Override
    public LivingEntity entity() {
        return anchor;
    }

    @Override
    public void setCustomName(String name) {
        if (anchor != null) {
            anchor.customName(Component.text(name));
            anchor.setCustomNameVisible(true);
        }
    }

    @Override
    public boolean playAnimation(String animation, Runnable onFinish) {
        if (tracker == null || animation == null || animation.isBlank()) {
            return false;
        }
        try {
            Object modifier = resolveAnimationModifier();
            // 反射调用 tracker.animate(animation, modifier, onFinish)，宽容匹配方法签名
            java.lang.reflect.Method animate = null;
            for (java.lang.reflect.Method m : tracker.getClass().getMethods()) {
                if (!m.getName().equals("animate") || m.getParameterCount() != 3) {
                    continue;
                }
                if (m.getParameterTypes()[0] != String.class) {
                    continue;
                }
                Class<?> second = m.getParameterTypes()[1];
                if (modifier != null && second.isInstance(modifier)) {
                    animate = m;
                    break;
                }
                if (modifier == null && second.isEnum()) {
                    animate = m;
                    break;
                }
            }
            if (animate == null) {
                return false;
            }
            animate.invoke(tracker, animation, modifier, onFinish == null ? (Runnable) () -> {
            } : onFinish);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 尽力解析 AnimationModifier.DEFAULT_WITH_PLAY_ONCE；失败返回 null。 */
    private Object resolveAnimationModifier() {
        try {
            Class<?> clazz = Class.forName("io.github.toxicity188.bettermodel.api.animation.AnimationModifier");
            for (Object constant : clazz.getEnumConstants()) {
                if (constant.toString().contains("DEFAULT_WITH_PLAY_ONCE")) {
                    return constant;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Override
    public void setFollow(boolean follow) {
        // 跟随统一由 followTick 手动驱动；此处仅记录语义，无实体 AI 需操作
    }

    @Override
    public void followTick(Player owner) {
        if (anchor == null || !anchor.isValid()) {
            return;
        }
        Location ownerLoc = owner.getLocation();
        if (!anchor.getWorld().equals(ownerLoc.getWorld())) {
            anchor.teleport(findSafe(ownerLoc));
            return;
        }
        double distance = config.armorStandFollowDistance();
        if (anchor.getLocation().distanceSquared(ownerLoc) > distance * distance) {
            anchor.teleport(findSafe(ownerLoc));
        }
    }

    /** 在玩家附近找安全落脚点（复用盔甲架兜底的逻辑）。 */
    private Location findSafe(Location around) {
        World world = around.getWorld();
        if (world == null) {
            return around;
        }
        double radius = config.armorStandTpDistance();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 24; i++) {
            double x = around.getX() + (rnd.nextDouble() * 2 - 1) * radius;
            double z = around.getZ() + (rnd.nextDouble() * 2 - 1) * radius;
            for (int dy = 2; dy >= -2; dy--) {
                Location candidate = new Location(world, x, around.getY() + dy, z);
                if (isSafe(candidate)) {
                    return candidate;
                }
            }
        }
        return around;
    }

    private boolean isSafe(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return false;
        }
        boolean feet = world.getBlockAt(loc).isPassable();
        boolean ground = !world.getBlockAt(loc.clone().add(0, -1, 0)).isPassable();
        return feet && ground;
    }

    @Override
    public double floatTextAnchor() {
        // 锚点是不可见盔甲架（高度约 0），用配置高度作为悬浮字头顶基准
        return config.floatTextHeight();
    }
}
