package org.buzizi.deepseekpet.context;

import org.bukkit.World;
import org.bukkit.entity.Player;

import java.time.LocalTime;

/**
 * 时间 / 天气上下文读取器（free 可用）。
 *
 * <p>让鲸鱼娘感知「现在是什么时候、天气如何」，从而能主动说
 * 「都这么晚啦还不睡」「下雨啦记得躲一躲」之类贴合情境的话。</p>
 *
 * <p>数据来源：{@link World#getTime()}（游戏内时间，0-24000 tick）与
 * {@link World#hasStorm()} / {@link World#isThundering()}（天气）；
 * 现实时间取自 {@link LocalTime#now()}。</p>
 *
 * <p>更新机制：由 {@link PlayerContextBuilder} 统一按 {@code info.cache-seconds}
 * （默认 3 秒）缓存，无需本类自行刷新。</p>
 */
public final class TimeContextProvider implements PlayerContextProvider {

    @Override
    public String id() {
        return "time";
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public String provide(Player player) {
        World world = player.getWorld();
        String dayPhase = dayPhase(world.getTime());
        String weather = weather(world);
        LocalTime now = LocalTime.now();
        return "- 当前是游戏里的" + dayPhase + "，现实时间 "
                + String.format("%02d:%02d", now.getHour(), now.getMinute())
                + "，天气" + weather;
    }

    private static String dayPhase(long ticks) {
        long t = ticks % 24000;
        if (t < 12000) {
            return "白天";
        }
        if (t < 13000) {
            return "傍晚";
        }
        return "夜晚";
    }

    private static String weather(World world) {
        if (world.isThundering()) {
            return "雷雨";
        }
        if (world.hasStorm()) {
            return "下雨";
        }
        return "晴朗";
    }
}
