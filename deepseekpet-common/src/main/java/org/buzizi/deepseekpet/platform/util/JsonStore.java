package org.buzizi.deepseekpet.platform.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * 按玩家 UUID 持久化的 JSON 存储基类，统一「加载 / 写入 / 脏标记 / 定时落盘」逻辑。
 *
 * <p>此前 {@code HungerStore} / {@code MoodStore} / {@code PetBagStore} 各自复制了一份
 * 几乎相同的读写代码（load / save / flush / dirty 标记），这里收敛为一份。子类只需提供
 * 数据文件相对路径与 {@link Type}，并声明值类型即可。</p>
 *
 * <p>默认以 {@code String -> V} 作为磁盘结构（JSON object 的 key 只能是字符串），
 * 因此内部统一用 {@link String} 作 key；对外提供 {@code get/set(UUID, V)} 便捷方法。</p>
 *
 * @param <V> 每个玩家对应的值类型（如 {@code Integer}、{@code BagData}）
 */
public abstract class JsonStore<V> {

    private final JavaPlugin plugin;
    private final Gson gson;
    private final Path file;
    private final Type mapType;
    private final Map<String, V> data = new ConcurrentHashMap<>();
    private volatile boolean dirty = false;

    /**
     * @param plugin       插件实例（定位 data 目录）
     * @param relativePath 数据文件相对插件 data 目录的路径，如 {@code "data/hunger.json"}
     * @param valueType    值类型
     */
    protected JsonStore(JavaPlugin plugin, String relativePath, Class<V> valueType) {
        this.plugin = plugin;
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.file = plugin.getDataFolder().toPath().resolve(relativePath);
        this.mapType = TypeToken.getParameterized(Map.class, String.class, valueType).getType();
        load();
    }

    /** 磁盘结构（默认 {@code Map<String, V>}）。子类可用更复杂的 Type 覆盖。 */
    protected Type mapType() {
        return mapType;
    }

    /** 读取某个玩家的值；不存在时返回 {@code fallback}。 */
    protected V get(String key, V fallback) {
        V value = data.get(key);
        return value == null ? fallback : value;
    }

    /** 写入某个玩家的值并标记脏。 */
    protected void set(String key, V value) {
        data.put(key, value);
        dirty = true;
    }

    /** 是否存在该玩家的数据。 */
    protected boolean contains(String key) {
        return data.containsKey(key);
    }

    /** 删除某个玩家的数据并标记脏。 */
    protected void remove(String key) {
        if (data.remove(key) != null) {
            dirty = true;
        }
    }

    /** 全部数据（只读快照）。 */
    protected Map<String, V> snapshot() {
        return new LinkedHashMap<>(data);
    }

    /** 脏标记为 true 时才写盘。 */
    public void flushIfDirty() {
        if (dirty) {
            save();
            dirty = false;
        }
    }

    /** 无条件写盘。 */
    public void flush() {
        save();
        dirty = false;
    }

    // ------------------------------------------------------------------ 内部
    private void load() {
        try {
            Files.createDirectories(file.getParent());
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "[store] 无法创建数据目录 " + file.getParent(), e);
            return;
        }
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Map<String, V> loaded = gson.fromJson(reader, mapType());
            if (loaded != null) {
                data.clear();
                data.putAll(loaded);
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "[store] 读取数据失败：" + file, e);
        }
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "[store] 创建数据目录失败：" + file, e);
            return;
        }
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            gson.toJson(data, mapType(), writer);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "[store] 保存数据失败：" + file, e);
        }
    }
}
