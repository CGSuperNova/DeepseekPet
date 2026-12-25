package org.buzizi.deepseekpet.avatar;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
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
    private EntityTracker tracker;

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
                // 归属标记：用于重启/区块重载后识别并清扫残留锚点
                PetAnchorTag.mark(as, owner.getUniqueId());
            });
            if (anchor == null) {
                return false;
            }
            // 2) 绑定 BetterModel 渲染体到锚点
            PlatformEntity platform = BukkitAdapter.adapt(anchor);
            this.tracker = BetterModel.model(config.betterModelId())
                    .map(r -> r.getOrCreate(platform))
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
        if (tracker != null) {
            try {
                // 用 close() 而非 despawn()：关闭 tracker 并由注册表清除实体上的 modelData，
                // 防止服务器重启后 BetterModel 从持久化数据里把模型重新恢复出来
                tracker.close();
            } catch (Throwable ignored) {
            }
            tracker = null;
        }
        if (anchor != null) {
            closeTrackers(anchor);
            if (anchor.isValid()) {
                PetAnchorTag.clear(anchor);
                anchor.remove();
            }
        }
        anchor = null;
    }

    /**
     * 关闭锚点上的 BetterModel tracker 注册表（同时清空实体的 modelData 持久化数据）。
     * 供 despawn 与孤儿清扫共用；BetterModel 不可用或异常时静默忽略。
     */
    static void closeTrackers(ArmorStand anchor) {
        if (anchor == null) {
            return;
        }
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("BetterModel")) {
                BetterModel.registry(BukkitAdapter.adapt(anchor)).ifPresent(EntityTrackerRegistry::close);
            }
        } catch (Throwable ignored) {
        }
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
            return tracker.animate(animation, AnimationModifier.DEFAULT_WITH_PLAY_ONCE,
                    onFinish == null ? () -> {
                    } : onFinish);
        } catch (Throwable t) {
            return false;
        }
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
