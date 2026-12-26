package org.buzizi.deepseekpet.communication.post;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * 颜色净化：只放行白名单内的 {@code &} 代码，移除无效组合、
 * 末尾孤立 {@code &}，并限制 {@code &k} 混淆区长度。
 */
public final class ReplySanitizer {

    // 完整白名单：所有合法 Minecraft 颜色码（0-9, a-f）与格式码（k/l/m/n/o/r）
    private static final Set<Character> FULL = Set.of(
            '0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
            'a', 'b', 'c', 'd', 'e', 'f',
            'k', 'l', 'm', 'n', 'o', 'r');
    // 答疑模式：更保守的颜色白名单（次要信息/关键提醒/正文 + 加粗）
    private static final Set<Character> QA = Set.of('7', 'e', 'f', 'l', 'r');

    /** 模型偶尔把思考过程包在 think 标签里输出，这里统一剥离。 */
    private static final Pattern THINK_BLOCK = Pattern.compile("<think(?:ing)?>.*?</think(?:ing)?>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern THINK_OPEN = Pattern.compile("<think(?:ing)?>.*",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private final JavaPlugin plugin;

    public ReplySanitizer(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** @param qa 答疑模式使用更保守的颜色白名单 */
    public String sanitize(String raw, boolean qa) {
        if (raw == null) {
            return "";
        }
        String source = stripThinking(raw);
        Set<Character> allowed = qa ? QA : FULL;
        StringBuilder out = new StringBuilder(source.length());
        int kLeft = -1;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '&' && i + 1 < source.length()) {
                char next = Character.toLowerCase(source.charAt(i + 1));
                if (allowed.contains(next)) {
                    out.append('&').append(next);
                    if (next == 'k') {
                        kLeft = 3;
                    }
                    i++;
                    continue;
                }
                // 无效代码：去掉 &，保留原字符
                continue;
            }
            out.append(c);
            if (kLeft > 0) {
                kLeft--;
                if (kLeft == 0) {
                    out.append("&r");
                    kLeft = -1;
                }
            }
        }
        String result = out.toString();
        if (result.endsWith("&")) {
            plugin.getLogger().warning("[AI净化] 检测到末尾孤立 &，已移除");
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    /** 剥离完整 think 块与未闭合的 think 段。 */
    private static String stripThinking(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String cleaned = THINK_BLOCK.matcher(raw).replaceAll("");
        cleaned = THINK_OPEN.matcher(cleaned).replaceAll("");
        return cleaned;
    }
}
