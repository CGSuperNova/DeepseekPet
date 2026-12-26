package org.buzizi.deepseekpet.platform.extension;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * 鲸鱼娘商店桥接扩展点（Premium 专有）。
 *
 * <p>主界面（{@code DialogGui}）通过本接口动态读取商品列表并触发购买，
 * Free 版没有实现（{@code DeepseekPetCore#petShop()} 返回 {@code null}），
 * 因此 Free 版不会显示商店入口。</p>
 */
public interface PetShopBridge {

    /** 商店是否可用。 */
    boolean available();

    /** 当前玩家可见的商品列表。 */
    List<ShopItem> items(Player player);

    /** 购买指定商品。 */
    PurchaseResult purchase(Player player, String itemId);

    /**
     * 商品条目。
     *
     * @param id          商品 id
     * @param icon        展示图标
     * @param name        商品名（已本地化）
     * @param description 说明行（已本地化）
     * @param status      当前状态行（已本地化，可空）
     * @param purchasable 当前是否可购买（按钮可用）
     * @param buttonLabel 购买按钮文案（已本地化）
     */
    record ShopItem(
            String id,
            Material icon,
            String name,
            List<String> description,
            String status,
            boolean purchasable,
            String buttonLabel
    ) {
    }

    /**
     * 购买结果。
     *
     * @param success 是否成功
     * @param message 给玩家看的提示
     */
    record PurchaseResult(boolean success, String message) {
    }
}
