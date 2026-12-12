package org.buzizi.deepseekpet.status;

import org.buzizi.deepseekpet.DeepseekPetCore;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 心情反应机制：在日常对话（陪玩）模式下，根据玩家发送的内容判定心情增减，
 * 每次变化范围限制在 -3 ~ +5。提问（答疑）场景不改变心情。
 *
 * <p>判定采用「可配置关键词规则」：命中规则后取 delta 绝对值最大者（避免多条规则
 * 过度累积）。规则来自 config.yml 的 {@code mood.reactions.rules}，服主可自定义。</p>
 */
public final class MoodReactionService {

    /** 单次变化的上下限。 */
    private static final int MIN_DELTA = -3;
    private static final int MAX_DELTA = 5;

    private final DeepseekPetCore core;

    public MoodReactionService(DeepseekPetCore core) {
        this.core = core;
    }

    /**
     * 根据玩家本次消息判定心情变化并应用到该玩家。
     *
     * @param playerId 玩家 UUID
     * @param message  玩家发送的内容
     * @param isQuestion 是否为提问（答疑场景）——提问时不改心情
     * @return 实际应用的心情 delta（0 表示无变化）
     */
    public int react(UUID playerId, String message, boolean isQuestion) {
        if (!core.config().moodReactionEnabled() || isQuestion) {
            return 0;
        }
        String text = message == null ? "" : message.toLowerCase(Locale.ROOT);
        if (text.isBlank()) {
            return 0;
        }

        int best = 0;
        List<Map<?, ?>> rules = core.config().moodReactionRules();
        for (Map<?, ?> rule : rules) {
            Object kwObj = rule.get("keywords");
            if (!(kwObj instanceof List<?> keywords)) {
                continue;
            }
            int delta = (int) number(rule.get("delta"), 0);
            if (delta == 0) {
                continue;
            }
            for (Object kw : keywords) {
                String keyword = String.valueOf(kw).toLowerCase(Locale.ROOT);
                if (!keyword.isBlank() && text.contains(keyword)) {
                    // 取绝对值最大的 delta（负面优先用更负的值）
                    if (Math.abs(delta) > Math.abs(best)) {
                        best = delta;
                    }
                    break;
                }
            }
        }

        if (best == 0) {
            return 0;
        }
        int clamped = Math.max(MIN_DELTA, Math.min(MAX_DELTA, best));
        core.mood().adjust(playerId, clamped);
        return clamped;
    }

    private static long number(Object raw, long def) {
        return raw instanceof Number n ? n.longValue() : def;
    }

    /** 供调试 / 外部查询：当前规则是否为空。 */
    public boolean hasRules() {
        return !core.config().moodReactionRules().isEmpty();
    }
}
