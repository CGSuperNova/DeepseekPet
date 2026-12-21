package org.buzizi.deepseekpet.platform.event;

/**
 * 事件自动触发配置：让 {@link PetEvent} 不仅能被管理员手动 {@code /dp execute} 触发，
 * 还能由系统在满足条件时自动执行。
 *
 * @param type   触发类型（见 {@link Type}）
 * @param param  类型相关参数（如 PERIODIC 的间隔秒数、MOOD_BELOW 的心情阈值），可为 null
 * @param cooldownSeconds 两次自动触发之间的最小间隔（秒），避免刷屏
 */
public record EventTrigger(Type type, Integer param, int cooldownSeconds) {

    public EventTrigger(Type type, Integer param, int cooldownSeconds) {
        this.type = type;
        this.param = param;
        this.cooldownSeconds = Math.max(0, cooldownSeconds);
    }

    /** 触发类型。 */
    public enum Type {
        /** 定时触发：每 param 秒一次。 */
        PERIODIC,
        /** 玩家饱食度归零时触发。 */
        HUNGER_ZERO,
        /** 玩家饱食度低于 param 时触发。 */
        HUNGER_BELOW,
        /** 玩家心情值低于 param（0-100）时触发。 */
        MOOD_BELOW,
        /** 玩家心情值高于 param（0-100）时触发。 */
        MOOD_ABOVE,
    }
}
