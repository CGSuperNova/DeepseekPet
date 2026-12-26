package org.buzizi.deepseekpet.avatar;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.platform.config.ConfigManager;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理所有在线玩家与其鲸鱼娘实体之间的映射。
 */
public final class PetManager {

    private final JavaPlugin plugin;
    private final ConfigManager config;

    /** player uuid -> pet */
    private final Map<UUID, PetInstance> pets = new ConcurrentHashMap<>();
    /** entity uuid -> pet（用于快速反查点击的是谁的鲸鱼娘） */
    private final Map<UUID, PetInstance> byEntity = new ConcurrentHashMap<>();

    public PetManager(JavaPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
    }

    /** 生成鲸鱼娘；已存在则返回现有实例。失败返回 null。 */
    public PetInstance spawnPet(Player player) {
        UUID id = player.getUniqueId();
        PetInstance existing = pets.get(id);
        if (existing != null && existing.isValid()) {
            return existing;
        }
        if (existing != null) {
            existing.despawn();
            unregister(existing);
        }
        // 先清掉该玩家名下的残留旧锚点（异常停机/区块重载遗留），避免新旧模型重叠
        cleanupOrphansOf(id);

        PetInstance pet = PetInstance.spawn(plugin, config, player);
        if (pet == null) {
            return null;
        }
        pets.put(id, pet);
        byEntity.put(pet.entity().getUniqueId(), pet);
        return pet;
    }

    public void despawnPet(UUID playerId) {
        PetInstance pet = pets.remove(playerId);
        if (pet != null) {
            unregister(pet);
            pet.despawn();
        }
    }

    public void despawnAll() {
        // 必须先快照：pets.values() 是 ConcurrentHashMap 的实时视图，先 clear 会让 forEach 迭代不到任何元素，
        // 导致插件禁用/服务器重启时宠物实体没被收回（锚点持久化残留，重启后被 BetterModel 重新恢复）
        Collection<PetInstance> all = List.copyOf(pets.values());
        pets.clear();
        byEntity.clear();
        all.forEach(PetInstance::despawn);
    }

    /** 收起/释放切换。返回 true 表示当前为“显示”状态。 */
    public boolean toggle(Player player) {
        PetInstance pet = pets.get(player.getUniqueId());
        if (pet != null && pet.isValid()) {
            despawnPet(player.getUniqueId());
            return false;
        }
        return spawnPet(player) != null;
    }

    public PetInstance byPlayer(UUID playerId) {
        return pets.get(playerId);
    }

    public PetInstance byEntity(Entity entity) {
        return entity == null ? null : byEntity.get(entity.getUniqueId());
    }

    /** 清理失效（实体被移除/死亡）的条目，并尽量收回残留实体。 */
    public void sweepInvalid() {
        for (PetInstance pet : List.copyOf(pets.values())) {
            if (!pet.isValid()) {
                unregister(pet);
                pets.remove(pet.owner().getUniqueId(), pet);
                try {
                    pet.despawn();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    // ------------------------------------------------------------ 残留锚点清扫

    /** 清扫全部已加载世界中的残留锚点（启动延迟调用 + 低频兜底）。 */
    public void cleanupOrphans() {
        for (World world : Bukkit.getWorlds()) {
            cleanupOrphans(world.getEntitiesByClasses(ArmorStand.class, Wolf.class));
        }
    }

    /** 清扫一批实体中的残留锚点（EntitiesLoadEvent 区块加载时调用）。 */
    public void cleanupOrphans(Collection<? extends Entity> entities) {
        for (Entity entity : entities) {
            cleanupIfOrphan(entity);
        }
    }

    /** 清扫指定玩家名下的残留锚点（玩家重新生成鲸鱼娘前调用）。 */
    public void cleanupOrphansOf(UUID ownerId) {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntitiesByClasses(ArmorStand.class, Wolf.class)) {
                if (ownerId.equals(PetAnchorTag.owner(entity))) {
                    cleanupIfOrphan(entity);
                }
            }
        }
    }

    /**
     * 删除不属于任何存活宠物的锚点实体（含 BetterModel tracker 与实体 modelData）。
     * 支持 BetterModel 的狼锚点与兜底盔甲架锚点；无归属标记的实体直接跳过。
     */
    private void cleanupIfOrphan(Entity stand) {
        if (PetAnchorTag.owner(stand) == null) {
            return;
        }
        if (!(stand instanceof LivingEntity living)) {
            return;
        }
        PetInstance tracked = byEntity.get(stand.getUniqueId());
        if (tracked != null && tracked.isValid()) {
            return;
        }
        if (tracked != null) {
            unregister(tracked);
            pets.remove(tracked.owner().getUniqueId(), tracked);
        }
        BetterModelPetBody.closeTrackers(living);
        PetAnchorTag.clear(stand);
        if (stand.isValid()) {
            stand.remove();
        }
    }

    /** 每个跟随周期调用：让每只鲸鱼娘执行跟随逻辑（主线程）。 */
    public void tickFollow() {
        for (PetInstance pet : pets.values()) {
            if (pet.isValid()) {
                pet.followTick();
            }
        }
    }

    private void unregister(PetInstance pet) {
        if (pet.entity() != null) {
            byEntity.remove(pet.entity().getUniqueId());
        }
    }

    public Collection<PetInstance> all() {
        return pets.values();
    }
}
