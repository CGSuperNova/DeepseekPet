package org.buzizi.deepseekpet.interaction.listener;

import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityEnterLoveModeEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.util.Vector;
import org.buzizi.deepseekpet.DeepseekPetCore;
import org.buzizi.deepseekpet.avatar.PetInstance;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 鲸鱼娘受击与目标行为控制：
 * <ul>
 *   <li>可被攻击但无敌（不扣血、不死亡）；受到攻击时产生受击反馈：按攻击来向被击退、
 *       播放受击音效与模型受击效果；</li>
 *   <li>被玩家攻击时按配置随机说一句反馈台词（悬浮字）；</li>
 *   <li>狼锚点 AI 禁止自行选择攻击目标（避免主动攻击骷髅等生物），也禁止其主动造成伤害。</li>
 * </ul>
 */
public final class PetDamageListener implements Listener {

    private final DeepseekPetCore core;
    /** 每个主人的鲸鱼娘最近一次反馈时间，用于冷却。 */
    private final Map<UUID, Long> lastReact = new ConcurrentHashMap<>();

    public PetDamageListener(DeepseekPetCore core) {
        this.core = core;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onDamage(EntityDamageEvent event) {
        PetInstance pet = core.pets().byEntity(event.getEntity());
        if (pet == null) {
            return;
        }
        // 无敌：取消一切伤害
        event.setCancelled(true);
        event.setDamage(0);

        if (!(event instanceof EntityDamageByEntityEvent byEntity)) {
            return;
        }
        Entity damager = byEntity.getDamager();
        // 其他鲸鱼娘造成的伤害同样忽略
        if (core.pets().byEntity(damager) != null) {
            return;
        }
        // 受击反馈：沿「攻击者 -> 鲸鱼娘」方向击退（水平），并播放受击音效 / 模型受击效果
        applyHurtFeedback(pet, damager);

        if (!(damager instanceof Player attacker)) {
            return;
        }
        if (!core.config().attackEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        long cooldown = Math.max(0, core.config().attackCooldownSeconds()) * 1000L;
        UUID key = pet.owner().getUniqueId();
        Long last = lastReact.get(key);
        if (last != null && now - last < cooldown) {
            return;
        }
        lastReact.put(key, now);

        List<String> lines = core.config().attackLines();
        if (!lines.isEmpty()) {
            String line = lines.get(ThreadLocalRandom.current().nextInt(lines.size()));
            pet.showFloatingText(line, Math.max(1, core.config().ambientFloatSeconds()));
        }
        core.log().event(attacker.getName(), "攻击鲸鱼娘", pet.owner().getName());
    }

    /** 受击生物化反馈：击退 + 音效（力度来自 attack.knockback-strength）。 */
    private void applyHurtFeedback(PetInstance pet, Entity damager) {
        if (pet.entity() == null || !pet.entity().isValid()) {
            return;
        }
        double strength = core.config().attackKnockbackStrength();
        if (strength > 0) {
            Vector direction = pet.entity().getLocation().toVector()
                    .subtract(damager.getLocation().toVector());
            direction.setY(0);
            if (direction.lengthSquared() < 1e-6) {
                // 位置几乎重合时退化为攻击者的朝向（由其指向鲸鱼娘）
                direction = damager.getLocation().getDirection().setY(0);
            }
            if (direction.lengthSquared() > 1e-6) {
                pet.applyKnockback(direction.normalize(), strength);
            }
        }
        try {
            pet.entity().getWorld().playSound(pet.entity().getLocation(),
                    Sound.ENTITY_GENERIC_HURT, 1.0f, 1.15f);
        } catch (Throwable ignored) {
        }
    }

    /** 禁止鲸鱼娘锚点（狼实体）主动选定攻击目标（如骷髅 / 其它生物）。 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTarget(EntityTargetEvent event) {
        if (core.pets().byEntity(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    /** 兜底：禁止鲸鱼娘实体主动攻击任何目标（如狼 AI 撕咬）。 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPetAttack(EntityDamageByEntityEvent event) {
        if (core.pets().byEntity(event.getDamager()) != null) {
            event.setCancelled(true);
        }
    }

    /**
     * 禁止鲸鱼娘的狼锚点进入求偶状态：
     * 原版狼可被任何玩家用肉类喂食进入 love mode，两只不同主人的鲸鱼娘会被喂到繁殖生出小狼。
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEnterLoveMode(EntityEnterLoveModeEvent event) {
        if (core.pets().byEntity(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    /** 兜底：阻止任何以鲸鱼娘为亲本的繁殖，避免产出野生小狼。 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreed(EntityBreedEvent event) {
        if (core.pets().byEntity(event.getMother()) != null
                || core.pets().byEntity(event.getFather()) != null) {
            event.setCancelled(true);
        }
    }

    /** 玩家下线时清理其反馈冷却记录，避免 Map 无限增长。 */
    public void clearPlayer(UUID playerId) {
        lastReact.remove(playerId);
    }
}
