package org.buzizi.deepseekpet.status;

import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.platform.util.JsonStore;

import java.util.UUID;

/** 心情值持久化（plugins/DeepseekPet/data/mood.json）。 */
public final class MoodStore extends JsonStore<Integer> {

    public MoodStore(JavaPlugin plugin) {
        super(plugin, "data/mood.json", Integer.class);
    }

    public int get(UUID id, int def) {
        Integer value = get(id.toString(), null);
        return value == null ? def : value;
    }

    public void set(UUID id, int value) {
        set(id.toString(), value);
    }
}
