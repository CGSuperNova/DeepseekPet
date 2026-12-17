package org.buzizi.deepseekpet.platform.extension;

import org.buzizi.deepseekpet.DeepseekPetCore;

/**
 * 板块扩展点（Extension Point）。
 *
 * <p>Free 版在这里定义接口，Premium（或未来的第三方扩展）通过
 * {@link BoardRegistry} 注册实现，从而在不改动 Free 代码的前提下扩展某个板块。
 * 每个扩展声明自己所属的板块（avatar / status / interaction / communication /
 * cognition / context / platform）。</p>
 *
 * <p>这是「唯一的生命周期扩展点」：负责 onEnable / onDisable。能力注入则按能力性质
 * 走三类类型化接口，二者边界如下（避免把语义不同的扩展强行塞进同一接口）：</p>
 * <ul>
 *   <li><b>字段注入</b>（如 {@code PetBagBridge}）：需要被 Free 侧命令 / GUI 反向调用，
 *       由 Premium 在 onEnable 里 {@code core.setPetBag(...)} 注入，onDisable 置空；</li>
 *   <li><b>回调扩展</b>（如 {@code FoodConsumeHandler}）：Free 侧在某个时机回调，
 *       由 Premium 在 onEnable 里 {@code registerHandler(...)}，onDisable 反注册；</li>
 *   <li><b>数据提供</b>（如 {@code PlayerContextProvider}）：Free 侧在构建上下文时聚合，
 *       由 Premium 在 onEnable 里 {@code register(...)}，onDisable 反注册。</li>
 * </ul>
 */
public interface BoardExtension {

    /** 所属板块名，对应 7 大板块之一。 */
    String board();

    /** 扩展名（用于日志）。 */
    String name();

    /** 启用（插件已启用时调用）。 */
    void onEnable(DeepseekPetCore core);

    /** 关闭。 */
    void onDisable(DeepseekPetCore core);
}
