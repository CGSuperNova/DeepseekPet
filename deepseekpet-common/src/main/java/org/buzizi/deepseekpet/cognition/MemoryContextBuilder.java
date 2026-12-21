package org.buzizi.deepseekpet.cognition;

import org.buzizi.deepseekpet.platform.config.ConfigManager;

import java.util.List;

/**
 * 记忆上下文构建：把「较旧对话的摘要」与「长期记忆摘要」拼成一段注入 system prompt 的文本，
 * 让鲸鱼娘在对话窗口截断后仍能记住之前聊过的重要内容。
 *
 * <p>短期记忆采用规则式压缩（非 LLM）：把超出窗口的消息压缩成「要点列表」。
 * 长期记忆读取 {@link MemorySummaryStore} 里沉淀的摘要（Free 规则式 / Premium 大模型式）。
 * 二者合并为一段【关于主人的记忆】注入，避免遗忘。</p>
 */
public final class MemoryContextBuilder {

    /** 短期摘要保留的最大字符数，防止 prompt 过长。 */
    private static final int MAX_SHORT_CHARS = 400;
    /** 长期摘要保留的最大字符数。 */
    private static final int MAX_LONG_CHARS = 600;

    private final ConfigManager config;
    private final MemorySummaryStore summaryStore;

    public MemoryContextBuilder(ConfigManager config, MemorySummaryStore summaryStore) {
        this.config = config;
        this.summaryStore = summaryStore;
    }

    /**
     * 构建记忆上下文文本；无内容时返回空字符串。
     *
     * @param prior 本次对话之前的历史（不含当前输入）
     * @return 记忆上下文（可能为空串）
     */
    public String build(java.util.UUID playerId, List<Message> prior) {
        StringBuilder sb = new StringBuilder();

        String shortMemory = buildShortMemory(prior);
        if (!shortMemory.isEmpty()) {
            sb.append("- 最近的对话要点：").append(shortMemory).append('\n');
        }

        String longMemory = summaryStore.read(playerId);
        if (longMemory != null && !longMemory.isBlank()) {
            sb.append("- 更早之前的记忆：")
                    .append(truncate(longMemory, MAX_LONG_CHARS))
                    .append('\n');
        }

        return sb.toString().strip();
    }

    /**
     * 规则式短期摘要：把超出保留窗口的消息压缩为「要点」。
     * 窗口内（最近 {@code memory-max-turns * 2} 条）的消息仍以完整 history 传递，
     * 这里只处理「更早」的消息，把它们合并成要点，避免对话连贯性断裂。
     *
     * <p>由于 {@link MemoryStore} 本身已把历史裁剪到上限，此处主要作用是对
     * 超出 rag-bridge 侧 {@code MAX_HISTORY_TURNS}（12 轮）的消息做压缩提示。</p>
     */
    private String buildShortMemory(List<Message> prior) {
        if (prior == null || prior.isEmpty()) {
            return "";
        }
        int keepTurns = Math.max(2, config.memoryMaxTurns());
        int keepMessages = keepTurns * 2;
        if (prior.size() <= keepMessages) {
            return "";
        }

        // 超出窗口的旧消息
        List<Message> overflow = prior.subList(0, prior.size() - keepMessages);
        StringBuilder sb = new StringBuilder();
        int chars = 0;
        for (Message m : overflow) {
            String who = "assistant".equals(m.getRole()) ? "鲸鱼娘" : "主人";
            String line = who + "：" + m.getContent();
            if (chars + line.length() > MAX_SHORT_CHARS) {
                sb.append("…");
                break;
            }
            if (sb.length() > 0) {
                sb.append('；');
            }
            sb.append(line);
            chars += line.length();
        }
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
