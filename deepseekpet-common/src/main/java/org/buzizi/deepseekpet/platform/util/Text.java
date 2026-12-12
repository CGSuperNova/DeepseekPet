package org.buzizi.deepseekpet.platform.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * 文本工具：把 {@code &} 或 {@code §} 颜色代码转成 Adventure 组件。
 *
 * <p>同时兼容两种颜色前缀：{@code &}（配置 / 模型常用）与 {@code §}（Minecraft 原生）。
 * 模型输出若混用 {@code §}，也能被正确解析而不是以原始字符显示。</p>
 */
public final class Text {

    /** 解析 {@code &} 颜色码。 */
    private static final LegacyComponentSerializer AMPERSAND = LegacyComponentSerializer.legacyAmpersand();

    private Text() {
    }

    /** 将含 {@code &} 或 {@code §} 颜色代码的字符串转为组件。 */
    public static Component color(String text) {
        if (text == null) {
            return Component.empty();
        }
        // 优先按 & 解析；若原文含 §（模型混用了原生符号），先归一化为 & 再解析一次，
        // 避免 § 颜色码以原始字符显示。
        if (text.indexOf('§') >= 0) {
            String normalized = text.replace('§', '&');
            return AMPERSAND.deserialize(normalized);
        }
        return AMPERSAND.deserialize(text);
    }

    /** 将含 {@code &} 颜色代码 + {@code %s} 占位符的字符串转为组件。 */
    public static Component colorf(String format, Object... args) {
        return color(String.format(format, args));
    }

    /** 纯文本组件。 */
    public static Component plain(String text) {
        return Component.text(text == null ? "" : text);
    }
}
