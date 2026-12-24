package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.combat.CombatConfig;
import dev.kiso.ninkai.ninja.NinjaStatus;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** 得物を持ったバニラの敵にも、忍モードの相手とは弾き合わせる（設定で切れる） */
final class ExchangeMobs {
    private ExchangeMobs() {}

    @Nullable
    static Rank rank(Entity e) {
        EntityType<?> t = e.getType();
        if (t == EntityType.VINDICATOR || t == EntityType.WITHER_SKELETON) return Rank.CHUUNIN;
        if (t == EntityType.PIGLIN_BRUTE) return Rank.JOUNIN;
        if (t == EntityType.ZOMBIE || t == EntityType.HUSK || t == EntityType.ZOMBIFIED_PIGLIN || t == EntityType.ZOMBIE_VILLAGER) return Rank.GENIN;
        return null;
    }

    static void join(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || !(e.getEntity() instanceof Mob mob)) return;
        Rank r = rank(mob);
        if (r == null) return;
        mob.goalSelector.addGoal(1, new ExchangeGoal(mob, r, () -> CombatConfig.vanillaExchange() && mob.getTarget() instanceof Player p && NinjaStatus.of(p).ninjaMode) {
            @Override
            public void tick() {
                super.tick();
                // ピグリンは goal ではなく brain で殴る。打ち合いの間はその拳を止める
                if (mob instanceof PiglinBrute) {
                    mob.getBrain().setMemoryWithExpiry(MemoryModuleType.ATTACK_COOLING_DOWN, true, 6L);
                    mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
                }
            }
        });
    }
}
