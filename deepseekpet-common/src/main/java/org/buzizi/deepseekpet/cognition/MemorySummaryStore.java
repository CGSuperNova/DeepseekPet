package org.buzizi.deepseekpet.cognition;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 记忆摘要的存取：负责把「较旧对话的摘要」写入 / 读回，
 * 供 {@link MemoryContextBuilder} 注入 system prompt，让鲸鱼娘记得更久。
 *
 * <p>存储位置：plugins/DeepseekPet/memory/&lt;uuid&gt;.summary.txt。
 * Free 版写入「规则式短期摘要」，Premium 版由
 * {@code LongTermMemoryFeature} 用大模型覆盖写入更高质量的摘要。
 * 两个版本读写同一份文件，天然兼容。</p>
 */
public final class MemorySummaryStore {

    private final JavaPlugin plugin;
    private final Path dir;
    private final Map<UUID, String> cache = new ConcurrentHashMap<>();

    public MemorySummaryStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dir = plugin.getDataFolder().toPath().resolve("memory");
    }

    /** 读取某玩家的记忆摘要；无则返回 null。 */
    public String read(UUID playerId) {
        String cached = cache.get(playerId);
        if (cached != null) {
            return cached;
        }
        Path file = file(playerId);
        if (!Files.exists(file)) {
            return null;
        }
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8).strip();
            if (content.isEmpty()) {
                return null;
            }
            cache.put(playerId, content);
            return content;
        } catch (IOException e) {
            plugin.getLogger().warning("[memory] 读取摘要失败：" + e.getMessage());
            return null;
        }
    }

    /** 覆盖写入某玩家的记忆摘要。 */
    public void write(UUID playerId, String summary) {
        if (summary == null || summary.isBlank()) {
            return;
        }
        cache.put(playerId, summary.strip());
        try {
            Files.createDirectories(dir);
            Files.writeString(file(playerId), summary.strip(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().warning("[memory] 写入摘要失败：" + e.getMessage());
        }
    }

    /** 追加写入（保留历史摘要，供 LLM 摘要按时间累积）。 */
    public void append(UUID playerId, String summary) {
        if (summary == null || summary.isBlank()) {
            return;
        }
        String line = summary.strip();
        cache.put(playerId, line);
        try {
            Files.createDirectories(dir);
            Files.writeString(file(playerId), line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            plugin.getLogger().warning("[memory] 追加摘要失败：" + e.getMessage());
        }
    }

    private Path file(UUID playerId) {
        return dir.resolve(playerId.toString() + ".summary.txt");
    }
}
