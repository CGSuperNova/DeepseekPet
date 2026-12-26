package org.buzizi.deepseekpet.platform.extension;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * 鲸鱼娘背包桥接扩展点（Premium 专有能力）。
 *
 * <p>Free 版没有实现（{@link org.buzizi.deepseekpet.DeepseekPetCore#petBag()} 返回 {@code null}），
 * 命令与 GUI 通过本接口调用；Premium 版实现并注册，从而在不改动 Free 骨架的前提下注入背包能力。</p>
 */
public interface PetBagBridge {

    /** 该功能是否可用（仅 premium 提供）。 */
    boolean available();

    /** 当前背包等级（1-4）。 */
    int level(Player player);

    /** 当前背包容量（9/18/27/36）。 */
    int size(Player player);

    /** 背包内的物品列表（只读副本）。 */
    List<ItemStack> contents(Player player);

    /** 存入一个物品，返回剩余未存入的数量（0 表示全部存入）。 */
    int deposit(Player player, ItemStack stack);

    /** 取出指定槽位的物品（-1 表示空）。 */
    ItemStack withdraw(Player player, int slot);

    /** 升级背包；返回结果描述（是否成功及原因）。 */
    UpgradeResult upgrade(Player player);

    /** 最高等级（默认 4 级，对应 9/18/27/36 格）。 */
    default int maxLevel() {
        return 4;
    }

    /** 升到下一级需要的金币（已最高级或无需金币返回 0）。 */
    default int nextUpgradeCost(Player player) {
        return 0;
    }

    /** 升到下一级需要的自定义变量占位符（无要求返回空字符串）。 */
    default String nextUpgradeRequirement(Player player) {
        return "";
    }

    /** 升到下一级后的容量（已最高级返回当前容量）。 */
    default int nextLevelSize(Player player) {
        return size(player);
    }

    /** 打开背包 GUI。 */
    void openGui(Player player);

    /** 背包内食物的文本描述（供鲸鱼娘「感知」自身背包，注入 AI 上下文）。 */
    String describeForAi(Player player);

    /**
     * 升级结果。
     *
     * @param success 是否成功
     * @param message 给玩家看的提示
     * @param newLevel 升级后的等级（成功时）
     */
    record UpgradeResult(boolean success, String message, int newLevel) {
    }
}
