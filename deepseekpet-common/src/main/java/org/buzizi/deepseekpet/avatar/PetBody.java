package org.buzizi.deepseekpet.avatar;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * 鲸鱼娘「实体身体」的抽象。
 *
 * <p>不同后端对应不同实现：
 * <ul>
 *   <li>{@code BetterModelPetBody}：BetterModel 模型（锚点实体 + 渲染体，含动画与 Hitbox）；</li>
 *   <li>{@link ArmorStandBody}：原版盔甲架（兜底，无动画，传送跟随）。</li>
 * </ul>
 * 这样 PetInstance 只依赖本接口，不直接依赖 BetterModel 等第三方类。</p>
 */
public interface PetBody {

    /** 生成实体，失败返回 false。 */
    boolean spawn();

    void despawn();

    boolean isValid();

    /** 底层实体（锚点实体，用于右键点击识别、传送、名字标签等）。 */
    LivingEntity entity();

    /** 播放模型动画；不支持动画的后端返回 false。 */
    boolean playAnimation(String animation, Runnable onFinish);

    /** 开启 / 关闭跟随。 */
    void setFollow(boolean follow);

    /** 每个跟随周期调用一次（主线程）。 */
    void followTick(Player owner);

    /**
     * 受击反馈：按方向击退（direction 为指向远离攻击者的水平单位向量），
     * 后端可同时叠加模型受击效果；默认无操作。
     */
    default void applyKnockback(Vector direction, double strength) {
    }

    /**
     * 头顶悬浮字的锚定高度（相对 {@link #entity()} 位置的 Y 轴偏移，格）。
     *
     * <p>默认返回 {@code -1}，表示由调用方使用 {@code entity().getHeight()} 估算；
     * BetterModel 的锚点是不可见盔甲架（高度约 0），需要显式返回配置高度，
     * 避免悬浮字贴地。</p>
     */
    default double floatTextAnchor() {
        return -1.0;
    }
}
