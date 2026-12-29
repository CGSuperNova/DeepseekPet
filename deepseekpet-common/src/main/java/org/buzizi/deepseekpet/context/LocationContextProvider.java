package org.buzizi.deepseekpet.context;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.buzizi.deepseekpet.platform.util.McNames;

/**
 * 位置 / 所处环境上下文读取器（free 可用）。
 *
 * <p>让鲸鱼娘知道主人「在哪个世界、大概什么坐标、什么生物群系」，
 * 从而能说「你跑到下界去啦？小心岩浆哦」之类贴合场景的话。</p>
 *
 * <p>数据来源：{@link Player#getLocation()} 与 {@link Location#getBlock()} 的生物群系；
 * 更新机制：由 {@link PlayerContextBuilder} 统一按 {@code info.cache-seconds} 缓存。</p>
 */
public final class LocationContextProvider implements PlayerContextProvider {

    @Override
    public String id() {
        return "location";
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public String provide(Player player) {
        Location loc = player.getLocation();
        String worldName = loc.getWorld() == null ? "未知世界" : worldDisplay(loc.getWorld().getName());
        String biome;
        try {
            biome = McNames.biome(loc.getWorld().getBiome(loc).getKey().getKey());
        } catch (Exception e) {
            biome = "未知生物群系";
        }
        return "- 主人在" + worldName + "（" + (int) loc.getX() + ", " + (int) loc.getY() + ", "
                + (int) loc.getZ() + "），生物群系：" + biome;
    }

    private static String worldDisplay(String worldName) {
        return switch (worldName) {
            case "world" -> "主世界";
            case "world_nether" -> "下界";
            case "world_the_end" -> "末地";
            default -> worldName;
        };
    }
}
