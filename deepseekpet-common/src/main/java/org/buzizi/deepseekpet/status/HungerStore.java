package org.buzizi.deepseekpet.status;

import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.platform.util.JsonStore;

import java.util.UUID;

/**
 * 饥饿值持久化：存到 plugins/DeepseekPet/data/hunger.json。
 * 读写 / 脏标记 / 落盘逻辑由 {@link JsonStore} 统一提供。
 */
public final class HungerStore extends JsonStore<Integer> {

    public HungerStore(JavaPlugin plugin) {
        super(plugin, "data/hunger.json", Integer.class);
    }

    public int get(UUID playerId, int initial) {
        Integer value = get(playerId.toString(), null);
        return value == null ? initial : value;
    }

    public void set(UUID playerId, int value) {
        set(playerId.toString(), value);
    }
}
