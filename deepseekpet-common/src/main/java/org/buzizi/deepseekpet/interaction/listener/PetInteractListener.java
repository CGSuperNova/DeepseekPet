package org.buzizi.deepseekpet.interaction.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.buzizi.deepseekpet.DeepseekPetCore;
import org.buzizi.deepseekpet.avatar.PetInstance;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 右键点击鲸鱼娘：
 * <ul>
 *   <li>手持可食用物品 → 喂食（双击确认，防误触）；</li>
 *   <li>否则 → 打开交互 GUI。</li>
 * </ul>
 *
 * <p>注意：盔甲架等实体右键触发的是 {@link PlayerInteractAtEntityEvent}（INTERACT_AT），
 * 而不是 {@link PlayerInteractEntityEvent}（INTERACT），所以两个事件都要监听。</p>
 */
public final class PetInteractListener implements Listener {

    private final DeepseekPetCore core;
    /** 同一玩家同一 tick 只处理一次交互（狼实体可能同时触发 INTERACT 与 INTERACT_AT）。 */
    private final Map<UUID, Integer> lastHandledTick = new ConcurrentHashMap<>();

    public PetInteractListener(DeepseekPetCore core) {
        this.core = core;
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        handleInteract(event);
    }

    @EventHandler
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        handleInteract(event);
    }

    private void handleInteract(PlayerInteractEntityEvent event) {
        // 跳过带 NPC 元数据的第三方实体（防御性，避免误判其它插件的 NPC）
        if (event.getRightClicked().hasMetadata("NPC")) {
            return;
        }
        PetInstance pet = core.pets().byEntity(event.getRightClicked());
        if (pet == null) {
            return;
        }
        Player player = event.getPlayer();
        // 非主人：取消原版实体交互。
        // 狼锚点仍是原版狼，若不取消，其他玩家拿肉类右键会触发原版喂食/求偶，
        // 给两只鲸鱼娘喂食就会进入繁殖并生出小狼；同时也会阻止改项圈 / 切换坐下等原版行为。
        if (!pet.owner().getUniqueId().equals(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        // 狼实体可能同时触发 PlayerInteractEntityEvent 与 PlayerInteractAtEntityEvent，
        // 同一 tick 内去重，避免一次右键重复打开 GUI / 重复进入喂食确认
        int tick = Bukkit.getServer().getCurrentTick();
        Integer last = lastHandledTick.put(player.getUniqueId(), tick);
        if (last != null && last == tick) {
            event.setCancelled(true);
            return;
        }
        event.setCancelled(true);

        boolean offHand = event.getHand() == EquipmentSlot.OFF_HAND;
        ItemStack item = offHand
                ? player.getInventory().getItemInOffHand()
                : player.getInventory().getItemInMainHand();

        if (core.feeding().isFood(item)) {
            core.feeding().handleFeedRequest(player, pet, item, offHand);
        } else {
            core.openInteractionGui(player);
        }
    }

    /**
     * 禁止任何人替换 / 取下盔甲架鲸鱼娘的装备
     * （右键只走上面的 GUI / 喂食逻辑）。
     */
    @EventHandler
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
        PetInstance pet = core.pets().byEntity(event.getRightClicked());
        if (pet != null) {
            event.setCancelled(true);
        }
    }
}
