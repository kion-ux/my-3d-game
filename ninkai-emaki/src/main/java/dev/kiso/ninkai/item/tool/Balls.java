package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

/** 煙玉と閃光玉が割れた時のこと */
public final class Balls {
    private static final ResourceLocation SMOKE = NkId.of("item/smoke");
    public static final float SMOKE_RADIUS = 4.4F;
    private static final int SMOKE_LIFE = 180;
    /** 煙の中でも、手の届く近さなら気づかれる */
    private static final double TOUCH = 2.2;
    private static final double FLASH_RANGE = 13;

    private Balls() {}

    public static void smoke(ServerLevel level, LivingEntity owner, Vec3 at) {
        smoke(level, owner, at, SMOKE_RADIUS, SMOKE_LIFE);
    }

    public static void smoke(ServerLevel level, LivingEntity owner, Vec3 at, float radius, int life) {
        NkSounds.play(level, at, "item.kemuri_burst", 1.2F, 1F, 0.05F);
        Fx.at(level, "item/smoke/pop", at).send();
        JutsuZone.make(owner, "item/smoke").sphere(radius).grow(0.35F, 8).every(20).life(life).filter(t -> t != owner)
            .onHit((z, t) -> {
                if (Allies.canHarm(owner, t)) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false, false), owner);
            })
            .onTick(z -> {
                if (z.age() % 5 == 0) lose(level, z.position());
            }).place(at.add(0, 1.0, 0));
    }

    /** 煙の中の相手を、外にいる敵は見失う */
    private static void lose(ServerLevel level, Vec3 at) {
        for (Mob m : level.getEntitiesOfClass(Mob.class, AABB.ofSize(at, 48, 32, 48), m -> m.getTarget() != null)) {
            if (hides(m, m.getTarget())) {
                m.setTarget(null);
                m.setLastHurtByMob(null);
                m.getNavigation().stop();
            }
        }
    }

    private static boolean hides(Mob seeker, LivingEntity hidden) {
        return seeker.distanceToSqr(hidden) > TOUCH * TOUCH && inSmoke(hidden.level(), hidden.position().add(0, 1, 0), seeker) && !seeker.getType().is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES);
    }

    public static boolean inSmoke(Level level, Vec3 at) {
        return inSmoke(level, at, null);
    }

    /** seeker の仲間が張った煙は、seeker の目をくらませない */
    public static boolean inSmoke(Level level, Vec3 at, @Nullable LivingEntity seeker) {
        for (JutsuEntity e : JutsuEntity.all(level)) {
            if (e instanceof JutsuZone z && z.fxKind().equals(SMOKE) && !z.ending() && z.contains(at) && !(seeker != null && z.owner() != null && (z.owner() == seeker || Allies.isAlly(seeker, z.owner())))) return true;
        }
        return false;
    }

    public static void targeting(LivingChangeTargetEvent e) {
        LivingEntity t = e.getNewAboutToBeSetTarget();
        if (t != null && !t.level().isClientSide && e.getEntity() instanceof Mob m && hides(m, t)) e.setCanceled(true);
    }

    public static void flash(ServerLevel level, LivingEntity owner, Vec3 at) {
        Vec3 c = at.add(0, 0.4, 0);
        NkSounds.play(level, c, "item.hikari_burst", 1.4F, 1F, 0.04F);
        Fx.at(level, "item/flash", c).send();
        for (LivingEntity t : Targets.sphere(null, level, c, FLASH_RANGE)) {
            if (t != owner && !Allies.canHarm(owner, t) || !Targets.lineOfSight(level, c, t)) continue;
            Vec3 to = c.subtract(t.getEyePosition());
            double d = to.length(), facing = d < 1.2 ? 1 : to.normalize().dot(Vec3.directionFromRotation(t.getXRot(), t.getYHeadRot()));
            if (facing < 0.1) continue; // 背を向けていれば効かない
            int ticks = (int) ((d < 6 ? 90 : 60) * (0.5 + facing * 0.5));
            t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, t == owner ? ticks / 3 : ticks, 0, false, false, true), owner);
            if (t == owner) continue;
            NkEffects.apply(t, NkEffects.STAGGER, d < 6 ? 34 : 20, owner);
            if (t instanceof Mob m) {
                m.setTarget(null);
                m.getNavigation().stop();
            }
        }
    }
}
