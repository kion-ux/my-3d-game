package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.combat.effect.EffectEvents;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuEntities;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.combat.terrain.TempBlocks;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.combat.terrain.TerrainEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 戦闘: ダメージ・状態異常・術の弾と領域・地形変化・体術 */
public final class CombatInit {
    private CombatInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, CombatConfig.SPEC, "ninkai/combat-common.toml");
        TempBlocks.register(CombatState.ATTACHMENTS);
        CombatState.ATTACHMENTS.register(modBus);
        NkEffects.EFFECTS.register(modBus);
        JutsuEntities.TYPES.register(modBus);
        Terrain.register(modBus);
        MeleeStyles.init();
        modBus.addListener(RegisterPayloadHandlersEvent.class, CombatNet::register);

        IEventBus bus = NeoForge.EVENT_BUS;
        WorldLeftovers.init(bus);
        dev.kiso.ninkai.combat.clash.ClashInit.init(modBus, bus);
        EffectEvents.register(bus);
        TerrainEvents.register(bus);
        bus.addListener(LevelTickEvent.Post.class, e -> {
            if (e.getLevel() instanceof ServerLevel level) {
                Later.tick(level);
                Melee.tick(level);
                Guard.tick(level);
                TerrainEvents.tick(level);
            }
        });
        bus.addListener(LevelEvent.Unload.class, e -> {
            if (e.getLevel() instanceof ServerLevel level) Later.clear(level);
        });
        bus.addListener(EventPriority.HIGH, LivingIncomingDamageEvent.class, CombatInit::incoming);
        bus.addListener(ProjectileImpactEvent.class, CombatInit::projectileImpact);
    }

    private static void incoming(LivingIncomingDamageEvent e) {
        LivingEntity who = e.getEntity();
        // 術の多段が、バニラの無敵時間を作ったり食われたりしないようにする
        if (e.getSource() instanceof NkDamage.Source) e.setInvulnerabilityTicks(who.invulnerableTime);
        if (e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        Guard.Result g = Guard.intercept(who, e.getSource(), e.getAmount());
        if (g == Guard.Result.PARRIED) {
            e.setCanceled(true);
            return;
        }
        if (g == Guard.Result.BROKEN) e.setAmount(e.getAmount() * 0.5F);
        if (g == Guard.Result.BLOCKED) e.setAmount(e.getAmount() * Guard.THROUGH);
        float left = Defense.apply(who, e.getSource(), e.getAmount());
        if (left < 0) e.setCanceled(true);
        else if (left != e.getAmount()) e.setAmount(left);
    }

    /** バニラの矢や火の玉は、当たってからでは打ち返せない（刺さる・爆ぜる）ので手前で弾く */
    private static void projectileImpact(ProjectileImpactEvent e) {
        Projectile p = e.getProjectile();
        if (p.level().isClientSide || !(e.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity who)) return;
        if (p.getOwner() == who) return;
        if (dev.kiso.ninkai.combat.clash.Defend.swats(who, p)) {
            e.setCanceled(true);
            return;
        }
        if (!Guard.parrying(who)) return;
        if (Guard.intercept(who, who.damageSources().thrown(p, p.getOwner()), 0) == Guard.Result.PARRIED) e.setCanceled(true);
    }

}
