package org.buzizi.deepseekpet.avatar;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

/**
 * 鲸鱼娘锚点实体的归属标记（PersistentDataContainer）。
 *
 * <p>锚点实体（BetterModel 的不可见盔甲架 / 兜底盔甲架）是 {@code setPersistent(true)} 的，
 * 服务器异常关闭或区块卸载后会留在存档里。写入归属玩家 UUID 后，插件可在启动、
 * 区块加载等时机识别并清扫不属于任何存活宠物的残留锚点。</p>
 */
final class PetAnchorTag {

    private static final NamespacedKey KEY = new NamespacedKey("deepseekpet", "pet_anchor");

    private PetAnchorTag() {
    }

    /** 给锚点实体写入归属玩家 UUID。 */
    static void mark(Entity entity, UUID owner) {
        if (entity == null || owner == null) {
            return;
        }
        entity.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, owner.toString());
    }

    /** 读取锚点归属玩家；非本插件生成的锚点返回 null。 */
    static UUID owner(Entity entity) {
        if (entity == null) {
            return null;
        }
        String raw = entity.getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 清除归属标记。 */
    static void clear(Entity entity) {
        if (entity == null) {
            return;
        }
        entity.getPersistentDataContainer().remove(KEY);
    }
}
