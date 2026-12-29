package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/**
 * 忍法・微塵隠れ。
 * 題: 捕まえたつもりの相手が、紙吹雪になる。
 * 流れ: 足もとへ火薬玉を落とす(0〜8) → 姿ごと、紙・木っ端・黒い布に弾けて輪に広がる。欠片は宙で一度止まる → 焦げた笠が回りながら落ちて揺れる
 * → 本人は煙の上に隠れて、行き先を見定めている（最長1.5秒。しゃがむと早く出る）→ 照準の先に、もう立っている。あとから「残念」の札が一枚。
 * 縛りは、弾けた時にほどける。
 */
public final class Mijingakure extends Jutsu {
    /** 弾ける / 隠れていられる長さ / 早く出られるようになるまで */
    public static final int DON = 8, KAKURE = 30, HAYAKU = 6;
    public static final double WA = 4.6;
    private static final double SAKI = 15;

    private static final class Hisomu {
        boolean deta;
    }

    public Mijingakure(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Vec3 at = ctx.groundOr(me.position(), 0.6, 2.5);
        Mobility.root(me, DON);
        ctx.fx("tama", at).entity(me).dir(ctx.forward()).range(64).send();
        ctx.sound("ninpo.mijin.hi", 1, 1);
        ctx.later(DON, () -> hajikeru(ctx, at));
    }

    private static void hajikeru(JutsuContext ctx, Vec3 at) {
        LivingEntity me = ctx.caster;
        if (!me.isAlive() || me.level() != ctx.level) return;
        Vec3 moto = me.position();
        me.removeEffect(NkEffects.BOUND);
        me.removeEffect(NkEffects.STAGGER);
        me.stopRiding();
        ctx.fx("don", at).entity(me).dir(ctx.forward()).range(96).send();
        ctx.soundAt(at, "ninpo.mijin.don", 1.6F, 1);
        for (LivingEntity e : ctx.enemies(at.add(0, 0.9, 0), WA)) {
            if (!Hit.of(ctx).share(0.55F).from(at).knockback(1.25).launch(0.42).hitstop(3).apply(e).landed()) continue;
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, false), me);
            NkEffects.apply(e, NkEffects.CONFUSION, 40, me);
        }
        // 煙の上へ
        Mobility.iframes(me, KAKURE + 8);
        Mobility.noFall(me, KAKURE + 60);
        me.setInvisible(true);
        for (double h : new double[] {4.4, 3.4, 2.4, 1.2}) {
            Vec3 ue = moto.add(0, h, 0);
            if (Targets.clear(ctx.level, moto.add(0, 1, 0), ue.add(0, 1.7, 0), me) && Mobility.blink(me, ue, me.getYRot(), me.getXRot(), KAKURE + 2)) break;
        }
        Hisomu s = new Hisomu();
        ctx.detached(0, 1, KAKURE + 1, i -> {
            if (s.deta) return;
            if (!me.isAlive() || me.level() != ctx.level) {
                s.deta = true;
                me.setInvisible(me.hasEffect(MobEffects.INVISIBILITY));
                return;
            }
            me.setInvisible(true);
            if (i % 4 == 0) for (Mob m : ctx.level.getEntitiesOfClass(Mob.class, me.getBoundingBox().inflate(24), m -> m.getTarget() == me)) {
                m.setTarget(null);
                m.getNavigation().stop();
            }
            Vec3 iku = iku(ctx, moto);
            if (i % 2 == 0) ctx.fx("nerai", iku).entity(me).range(48).send();
            if (i < KAKURE && !(i >= HAYAKU && me.isShiftKeyDown())) return;
            s.deta = true;
            deru(ctx, iku);
        });
        ctx.detached(KAKURE + 6, 1, 1, i -> ctx.soundAt(at.add(0, 2, 0), "ninpo.mijin.huda", 1, 1));
    }

    /** 照準の先の、立てる所。無ければ手前へ戻っていき、最後は元の場所 */
    private static Vec3 iku(JutsuContext ctx, Vec3 moto) {
        LivingEntity me = ctx.caster;
        Vec3 eye = me.getEyePosition(), look = me.getLookAngle(), end = eye.add(look.scale(SAKI));
        Vec3 hit = ctx.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, me)).getLocation();
        double far = hit.distanceTo(eye);
        for (double q = Math.max(0, far - 0.4); q > 0.8; q -= 1.1) {
            Vec3 g = ctx.ground(eye.add(look.scale(q)).add(0, 0.3, 0), 1.0, 9);
            if (g != null && ctx.level.noCollision(me, me.getDimensions(me.getPose()).makeBoundingBox(g.add(0, 0.02, 0)))) return g;
        }
        return moto;
    }

    private static void deru(JutsuContext ctx, Vec3 at) {
        LivingEntity me = ctx.caster;
        LivingEntity foe = null;
        double best = 14 * 14;
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 14)) if (e.distanceToSqr(at) < best) {
            best = e.distanceToSqr(at);
            foe = e;
        }
        // 敵の方を向いて立つ。居なければ、見ていた方のまま
        Vec3 d = foe == null ? me.getLookAngle() : foe.position().subtract(at);
        float yaw = (float) (-Mth.atan2(d.x, d.z) * Mth.RAD_TO_DEG);
        me.setInvisible(me.hasEffect(MobEffects.INVISIBILITY));
        Mobility.blink(me, at, yaw, 0, 0);
        Mobility.iframes(me, 6);
        ctx.anim("land_soft");
        ctx.fx("deru", at).entity(me).dir(Vec3.directionFromRotation(0, yaw)).range(64).send();
        ctx.soundAt(at, "ninpo.mijin.deru", 1.1F, 1);
    }
}
