package org.buzizi.deepseekpet.platform.session;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 对话会话状态管理（聊天栏对话模式）。
 *
 * <p>此前「对话模式」的玩家集合 {@code dialogSessions} 直接散落在 {@code DeepseekPetCore} 里，
 * 与 GUI 对话状态（{@code DialogGui.guiDialog}）分居两处、靠布尔标志手动同步。
 * 抽到本类后，聊天栏对话会话的进入 / 退出 / 查询 / 清理有了单一职责的归属。</p>
 */
public final class DialogSessionManager {

    private final Set<UUID> sessions = ConcurrentHashMap.newKeySet();

    /** 玩家是否处于「聊天栏对话模式」。 */
    public boolean contains(UUID playerId) {
        return sessions.contains(playerId);
    }

    /** 进入对话模式。 */
    public void add(UUID playerId) {
        sessions.add(playerId);
    }

    /** 退出对话模式。 */
    public void remove(UUID playerId) {
        sessions.remove(playerId);
    }

    /** 清空全部会话（插件关闭时）。 */
    public void clear() {
        sessions.clear();
    }
}
