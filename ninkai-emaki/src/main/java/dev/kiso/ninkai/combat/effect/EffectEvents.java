package dev.kiso.ninkai.combat.effect;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.fx.Fx;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 状態異常がゲームの各所へ及ぼす影響。自作の状態異常が付いている相手以外には何もしない。 */
public final class EffectEvents {
    /** 残り時間の付け直し中 */
    static boolean quiet;

    private EffectEvents() {}

    public static void register(IEventBus bus) {
        bus.addListener(MobEffectEvent.Added.class, e -> changed(e.getEntity(), e.getEffectInstance().getEffect(), e.getEffectInstance().getAmplifier()));
        bus.addListener(EventPriority.LOWEST, MobEffectEvent.Expired.class, e -> {
            if (e.getEffectInstance() != null) removed(e.getEntity(), e.getEffectInstance().getEffect());
        });
        bus.addListener(EventPriority.LOWEST, MobEffectEvent.Remove.class, e -> {
            if (e.getEffectInstance() != null) removed(e.getEntity(), e.getEffect());
        });
        bus.addListener(LivingChangeTargetEvent.class, EffectEvents::changeTarget);
        bus.addListener(EventPriority.HIGH, LivingIncomingDamageEvent.class, EffectEvents::incoming);
        bus.addListener(LivingHealEvent.class, e -> {
            if (e.getEntity().hasEffect(NkEffects.SCORCH)) e.setAmount(e.getAmount() * 0.5F);
        });
        bus.addListener(EntityTeleportEvent.EnderEntity.class, e -> cancelIfHeld(e, e.getEntityLiving()));
        bus.addListener(EntityJoinLevelEvent.class, e -> {
            // 封術: 火の玉や呪いの牙など「術」に当たる飛び道具を出せない。矢は手の技なので撃てる
            if (!e.loadedFromDisk() && !e.getLevel().isClientSide && e.getEntity() instanceof TraceableEntity t && !(e.getEntity() instanceof AbstractArrow)
                && !(e.getEntity() instanceof LivingEntity) && t.getOwner() instanceof Mob m && m.hasEffect(NkEffects.SEALED)) {
                e.setCanceled(true);
                if (e.getLevel() instanceof ServerLevel) Fx.on(m, "core/sealed_fizzle").send();
            }
        });
        bus.addListener(AttackEntityEvent.class, e -> cancelIfDisabled(e, e.getEntity()));
        bus.addListener(PlayerInteractEvent.LeftClickBlock.class, e -> cancelIfDisabled(e, e.getEntity()));
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> cancelIfDisabled(e, e.getEntity()));
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> cancelIfDisabled(e, e.getEntity()));
        bus.addListener(PlayerInteractEvent.EntityInteract.class, e -> cancelIfDisabled(e, e.getEntity()));
        bus.addListener(LivingEntityUseItemEvent.Start.class, e -> cancelIfDisabled(e, e.getEntity()));
    }

    private static void cancelIfHeld(ICancellableEvent e, LivingEntity who) {
        if (CombatState.immobile(who)) e.setCanceled(true);
    }

    private static void cancelIfDisabled(ICancellableEvent e, LivingEntity who) {
        if (CombatState.incapacitated(who)) e.setCanceled(true);
    }

    private static void changed(LivingEntity who, Holder<MobEffect> effect, int amplifier) {
        if (!who.level().isClientSide && NkEffects.bit(effect) != 0) CombatState.setEffect(who, effect, amplifier);
    }

    private static void removed(LivingEntity who, Holder<MobEffect> effect) {
        int bit = NkEffects.bit(effect);
        if (bit == 0 || quiet || !(who.level() instanceof ServerLevel level)) return;
        CombatState.setEffect(who, effect, -1);
        if (bit == NkEffects.bit(NkEffects.FROZEN) && who.isAlive()) {
            Fx.on(who, "core/ice_break").pos(who.position().add(0, who.getBbHeight() * 0.5, 0)).scale(Math.max(who.getBbWidth(), who.getBbHeight() * 0.5F)).send();
            level.playSound(null, who.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.7F, 1.3F);
        }
        if (who instanceof Mob mob && (bit == NkEffects.bit(NkEffects.CONFUSION) || bit == NkEffects.bit(NkEffects.TERROR))) mob.setTarget(null);
    }

    private static void changeTarget(LivingChangeTargetEvent e) {
        LivingEntity who = e.getEntity();
        LivingEntity next = e.getNewAboutToBeSetTarget();
        if (next == null) return;
        if (who.hasEffect(NkEffects.TERROR) || who.hasEffect(NkEffects.SLUMBER)) {
            e.setNewAboutToBeSetTarget(null);
        } else if (who.hasEffect(NkEffects.CONFUSION) && next.getId() == CombatState.of(who).mindSource) {
            e.setNewAboutToBeSetTarget(null); // 術者だけは見えなくなっている
        }
    }

    private static void incoming(LivingIncomingDamageEvent e) {
        LivingEntity who = e.getEntity();
        CombatState s = CombatState.get(who);
        if (s == null || s.effectBits() == 0 || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (who.hasEffect(NkEffects.SLUMBER) && e.getAmount() > 0) {
            e.setAmount(e.getAmount() * 1.5F);
            who.removeEffect(NkEffects.SLUMBER);
        }
        if (who.hasEffect(NkEffects.STAGGER)) e.setAmount(e.getAmount() * 1.15F);
        if (who.hasEffect(NkEffects.WET) && e.getSource().is(DamageTypeTags.IS_FIRE)) e.setAmount(e.getAmount() * 0.7F);
    }
}
