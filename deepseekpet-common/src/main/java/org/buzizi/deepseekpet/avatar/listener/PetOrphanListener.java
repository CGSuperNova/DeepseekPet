package org.buzizi.deepseekpet.avatar.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.buzizi.deepseekpet.DeepseekPetCore;

/**
 * 区块实体加载时清扫残留的鲸鱼娘锚点。
 *
 * <p>覆盖异常停机 / 区块卸载后重新加载的场景：已加载的世界由 Core 启动延迟清扫，
 * 未加载区块里的残留锚点在区块首次加载时由这里清除。</p>
 */
public final class PetOrphanListener implements Listener {

    private final DeepseekPetCore core;

    public PetOrphanListener(DeepseekPetCore core) {
        this.core = core;
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        core.pets().cleanupOrphans(event.getEntities());
    }
}
