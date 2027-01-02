package org.buzizi.deepseekpet.avatar;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import kr.toxicity.model.api.tracker.ModelScaler;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.buzizi.deepseekpet.platform.config.ConfigManager;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * BetterModel 后端：真实实体化模型（狼 AI 锚点 + BetterModel 渲染体）。
 *
 * <p>核心原则「锚点负责移动与身份，BetterModel 负责渲染与动画」：
 * <ul>
 *   <li>锚点 = 被驯服的<b>狼</b>（隐藏原版渲染，保留真实实体命中箱），拥有原版狼 AI：
 *       跟随主人寻路、坐下/起身；玩家关闭跟随时狼会坐下原地等待；</li>
 *   <li>模型内置 hitbox 尺寸用于确定实体缩放（{@code model.hitbox-scale}），
 *       让狼的碰撞箱/右键命中范围与模型接近，而非沿用盔甲架的极小命中箱；</li>
 *   <li>渲染体 = {@code BetterModel.model(id)} 绑定到狼得到 EntityTracker，自动跟随同步；
 *       动画：模型内置 {@code idle} / {@code walk} / {@code run} 三套动画，
 *       idle / walk 由 BetterModel 按实体移动状态自动驱动，run 由本类按实际移动速度采样切换；</li>
 *   <li>交互命中 = 实体右键（狼作为真实实体可被点击，交互监听走 {@code PetInteractListener}）。</li>
 * </ul>
 *
 * <p>所有 BetterModel API 调用都包在 try/catch 里：未安装 BetterModel、模型缺失、
 * 动画名缺失时静默降级（spawn 返回 false 由上层回退到 {@link ArmorStandBody}）。</p>
 */
public final class BetterModelPetBody implements PetBody {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final Player owner;

    private Wolf anchor;
    private EntityTracker tracker;
    private boolean follow = true;
    /** 当前是否正在播放 run（奔跑）动画。 */
    private boolean running;
    /** 自定义渲染缩放 scaler（缓存实例，便于检测 tracker 被 BetterModel 重置后重新套用）。 */
    private ModelScaler renderScaler;
    /** 上次记录的锚点所在世界，用于检测跨世界切换（切换世界后重新绑定 tracker 与缩放）。 */
    private UUID lastWorldId;
    private Location lastSampleLoc;
    private long lastSampleMs;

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
            // 1) 真实实体锚点：被驯服的狼（原版狼 AI 跟随 / 寻路 / 坐下），隐藏原版渲染由 BetterModel 负责
            this.anchor = world.spawn(loc, Wolf.class, wolf -> {
                wolf.setTamed(true);
                wolf.setOwner(owner);
                wolf.setCollarColor(DyeColor.BLUE);
                wolf.setSitting(!follow);
                wolf.setAngry(false);
                wolf.setTarget(null);
                // 禁止繁殖：避免被玩家用肉类喂食后进入求偶/繁殖状态生出小狼
                wolf.setBreed(false);
                wolf.setPersistent(true);
                wolf.setRemoveWhenFarAway(false);
                wolf.setSilent(true);
                // 隐藏原版狼外观（模型由 BetterModel 渲染）；保留实体本身以提供真实命中箱与狼 AI
                wolf.setInvisible(true);
                // 归属标记：用于重启/区块重载后识别并清扫残留锚点
                PetAnchorTag.mark(wolf, owner.getUniqueId());
            });
            if (anchor == null) {
                return false;
            }
            // 依据模型 hitbox 尺寸缩放实体碰撞箱（狼默认 0.6×0.85，鲸鱼娘模型约 2.3 格高）
            applyHitboxScale(anchor);
            // 2) 绑定 BetterModel 渲染体到狼锚点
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
            // 渲染缩放：BetterModel 默认使用实体缩放（Attribute.SCALE = hitbox-scale），
            // 这里再乘以 render-scale（默认 0.6）把过大的模型按比例调小到约 60%，
            // 同时保留锚点碰撞箱 / 右键命中范围不变。
            this.renderScaler = ModelScaler.entity().multiply((float) config.modelRenderScale());
            tracker.scaler(renderScaler);
            this.lastWorldId = anchor.getWorld().getUID();
            this.lastSampleLoc = anchor.getLocation().clone();
            this.lastSampleMs = System.currentTimeMillis();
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

    /** 按模型 hitbox 尺寸缩放狼实体（影响真实碰撞箱与右键命中范围）。 */
    private void applyHitboxScale(Wolf wolf) {
        try {
            AttributeInstance scale = wolf.getAttribute(Attribute.SCALE);
            if (scale != null) {
                scale.setBaseValue(Math.max(0.1, config.modelHitboxScale()));
            }
        } catch (Throwable ignored) {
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
        running = false;
        lastSampleLoc = null;
    }

    /**
     * 关闭锚点上的 BetterModel tracker 注册表（同时清空实体的 modelData 持久化数据）。
     * 供 despawn 与孤儿清扫共用；BetterModel 不可用或异常时静默忽略。
     */
    static void closeTrackers(LivingEntity anchor) {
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
        this.follow = follow;
        // 狼 AI：坐下即原地等待，起身即恢复跟随主人
        if (anchor != null && anchor.isValid()) {
            try {
                anchor.setSitting(!follow);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void followTick(Player owner) {
        if (anchor == null || !anchor.isValid()) {
            return;
        }
        ensureTrackerState();
        // 禁止狼锚点自行选择攻击目标（骨架 / 骷髅等），否则会主动攻击周围的敌对生物
        if (anchor.getTarget() != null) {
            anchor.setTarget(null);
        }
        if (anchor.isAngry()) {
            anchor.setAngry(false);
        }
        // 兜底：清除求偶状态（正常情况下交互与事件已拦截，任何途径进入繁殖状态都立即复位）
        if (anchor.isLoveMode()) {
            anchor.setLoveModeTicks(0);
        }
        Location ownerLoc = owner.getLocation();
        if (!anchor.getWorld().equals(ownerLoc.getWorld())) {
            // 跨世界：原版狼需要主人跨维度时才会自行传送，这里直接兜底拉过来
            anchor.teleport(findSafe(ownerLoc));
            // 跨世界传送后 BetterModel 可能重建 tracker 或重置实体缩放，立刻重新绑定并套用缩放
            ensureTrackerState();
        } else {
            double distance = anchor.getLocation().distance(ownerLoc);
            // 普通距离交给狼 AI 寻路跟随（会产生真实的 walk / run 移动状态）；
            // 只有距离过远或卡住才兜底传送，避免退回「纯传送跟随」
            double teleportDistance = Math.max(8.0, config.modelWolfTeleportDistance());
            if (distance > teleportDistance) {
                anchor.teleport(findSafe(ownerLoc));
                running = false;
                lastSampleLoc = anchor.getLocation().clone();
                lastSampleMs = System.currentTimeMillis();
            }
        }
        updateMoveAnimation();
    }

    /**
     * 维持锚点实体缩放与 tracker 缩放状态：
     * 跨世界传送 / 区块重载后，实体 Attribute.SCALE 可能被重置，
     * BetterModel 也可能重建 tracker 并丢失自定义 scaler（表现为模型重新变大），
     * 因此每次跟随周期都校验并在需要时重新绑定 tracker / 重新套用 render-scale。
     */
    private void ensureTrackerState() {
        if (anchor == null || !anchor.isValid()) {
            return;
        }
        // 1) 确保箭头实体缩放属性未被跨世界重置（影响碰撞箱与 BetterModel 实体缩放基准）
        try {
            AttributeInstance scale = anchor.getAttribute(Attribute.SCALE);
            double target = Math.max(0.1, config.modelHitboxScale());
            if (scale != null && Math.abs(scale.getBaseValue() - target) > 1e-4) {
                scale.setBaseValue(target);
            }
        } catch (Throwable ignored) {
        }
        if (renderScaler == null) {
            renderScaler = ModelScaler.entity().multiply((float) config.modelRenderScale());
        }
        try {
            UUID worldId = anchor.getWorld().getUID();
            boolean worldChanged = !worldId.equals(lastWorldId);
            if (worldChanged) {
                lastWorldId = worldId;
            }
            if (tracker == null || tracker.isClosed() || worldChanged) {
                PlatformEntity platform = BukkitAdapter.adapt(anchor);
                EntityTracker fresh = BetterModel.model(config.betterModelId())
                        .map(r -> r.getOrCreate(platform))
                        .orElse(null);
                if (fresh != null) {
                    tracker = fresh;
                    tracker.scaler(renderScaler);
                }
            } else if (tracker.scaler() != renderScaler) {
                tracker.scaler(renderScaler);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 按真实移动速度驱动「奔跑」动画：模型内置 idle / walk / run 三套动画，
     * idle / walk 由 BetterModel 依据实体移动状态自动播放，run 在采样速度超过阈值时叠加。
     */
    private void updateMoveAnimation() {
        if (tracker == null || anchor == null || !anchor.isValid()) {
            return;
        }
        long now = System.currentTimeMillis();
        Location loc = anchor.getLocation();
        if (lastSampleLoc == null || lastSampleMs <= 0) {
            lastSampleLoc = loc.clone();
            lastSampleMs = now;
            return;
        }
        long dt = now - lastSampleMs;
        if (dt < 80L) {
            return;
        }
        double dx = loc.getX() - lastSampleLoc.getX();
        double dz = loc.getZ() - lastSampleLoc.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double ticks = Math.max(1.0, dt / 50.0);
        double speedPerTick = horizontal / ticks;
        lastSampleLoc = loc.clone();
        lastSampleMs = now;

        String runAnim = config.animationName("run");
        if (runAnim == null || runAnim.isBlank()) {
            runAnim = "run";
        }
        boolean fast = speedPerTick >= config.modelRunSpeedThreshold() && follow;
        if (fast && !running) {
            try {
                running = tracker.animate(runAnim, AnimationModifier.builder()
                        .type(AnimationIterator.Type.LOOP)
                        .build());
            } catch (Throwable ignored) {
                running = false;
            }
        } else if (!fast && running) {
            try {
                tracker.stopAnimation(runAnim);
            } catch (Throwable ignored) {
            }
            running = false;
        }
    }

    @Override
    public void applyKnockback(Vector direction, double strength) {
        if (anchor == null || !anchor.isValid() || direction == null || strength <= 0) {
            return;
        }
        try {
            Vector push = direction.clone().setY(0);
            if (push.lengthSquared() < 1e-6) {
                return;
            }
            push.normalize().multiply(strength);
            // 水平击退 + 轻微上抛，模拟生物受击
            push.setY(Math.max(0.22, strength * 0.45));
            anchor.setVelocity(push);
            // BetterModel 受击红闪 / 震动动画（TrackerModifier 默认开启）
            if (tracker != null) {
                tracker.damageTint();
            }
        } catch (Throwable ignored) {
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
        // 狼实体被隐藏且高度按模型缩放，使用配置高度作为悬浮字头顶基准
        return config.floatTextHeight();
    }
}
