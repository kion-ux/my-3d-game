package dev.kiso.ninkai.jutsu.pack.yoton;

import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 熔遁・熔岩弾: 腹で煮た熔岩を、ぺっ・ぺっ・どろりと三度吐く。高い弧で落ちるので、塀や盾の向こうへも届く。
 * 落ちた所は六秒のあいだ熔岩だまりになり、足を取って焼く。同じ所へ重ねると、だまりが育って跳ね上がる。
 */
public final class Yougandan extends Jutsu {
    /** 三度の吐く時（動き jutsu_yougandan と同じ）と、玉の大きさ・分け前 */
    private static final int[] AT = {4, 11, 20};
    private static final float[] BIG = {0.40F, 0.46F, 0.74F}, SHARE = {0.22F, 0.24F, 0.42F};
    private static final float G = 0.052F;
    private static final double FAR = 24;

    public Yougandan(Properties p) {
        super(p);
    }

    private static final class Ato {
        final List<JutsuZone> damari = new ArrayList<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        ctx.sound("yoton.yougandan.niru", 1F, 1F);
        ctx.fxOn("kuchi").range(64).send();
        for (int i = 0; i < AT.length; i++) {
            int n = i;
            ctx.later(AT[i], () -> haku(ctx, n));
        }
    }

    private static void haku(JutsuContext ctx, int n) {
        Vec3 mouth = ctx.mouth();
        LivingEntity prey = ctx.target(FAR, 9);
        Vec3 to = prey == null ? ctx.aim(FAR) : prey.position().add(0, prey.getBbHeight() * 0.35, 0);
        double far = to.subtract(mouth).horizontalDistance();
        int fly = (int) Math.round(Mth.clamp(6 + far * 0.78, 7, 25));
        if (prey != null) to = to.add(prey.getDeltaMovement().multiply(fly * 0.8, 0, fly * 0.8));
        Vec3 side = ctx.right().scale(n == 0 ? -0.35 : n == 1 ? 0.4 : 0), d = to.add(side).subtract(mouth);
        // fly tick 後にちょうどそこへ落ちる投げ方
        Vec3 v = new Vec3(d.x / fly, d.y / fly + G * (fly - 1) / 2.0, d.z / fly);
        float big = BIG[n];
        ctx.sound("yoton.yougandan.haku", n == 2 ? 1.5F : 1.1F, n == 2 ? 0.80F : 1.08F - 0.06F * n);
        ctx.fxOn("haku").pos(mouth).dir(v.normalize()).scale(big).params(n).range(96).send();
        JutsuProjectile.make(ctx, "yoton/yougandan/tama").from(mouth).direction(v).speed((float) v.length()).gravity(G).radius(big * 0.8F).life(70).scale(big).param(n).hitsWater()
            .onHitEntity((p, t) -> p.hit().share(SHARE[n]).knockback(n == 2 ? 0.55 : 0.25).fire(60).heavy().hitstop(n == 2 ? 3 : 2).apply(t))
            .onImpact(p -> otiru(ctx, p, n)).burstOnExpire().shoot();
    }

    private static void otiru(JutsuContext ctx, JutsuProjectile p, int n) {
        Vec3 at = p.position(), g = ctx.ground(at.add(0, 0.6, 0), 1.2, 5);
        float big = p.fxScale();
        Vec3 way = p.velocity().lengthSqr() < 1.0E-4 ? ctx.forward() : p.velocity().normalize();
        ctx.fx("chakudan", at).dir(way).scale(big).params(g == null || at.y - g.y > 1.3 ? 0 : 1).range(96).send();
        ctx.soundAt(at, "yoton.yougandan.chakudan", n == 2 ? 1.8F : 1.3F, n == 2 ? 0.84F : 1.06F);
        for (LivingEntity e : ctx.enemies(at, 0.9 + big * 1.6)) {
            if (Targets.lineOfSight(ctx.level, at.add(0, 0.4, 0), e)) p.hit().share(SHARE[n] * 0.45F).from(at).knockback(0.45).launch(n == 2 ? 0.34 : 0.18).fire(50).silent().apply(e);
        }
        if (g == null || ctx.level.getFluidState(net.minecraft.core.BlockPos.containing(g.x, g.y - 0.2, g.z)).is(net.minecraft.tags.FluidTags.WATER)) return;
        Ato ato = ctx.data(Ato.class, Ato::new);
        for (JutsuZone z : ato.damari) {
            if (!z.isRemoved() && !z.ending() && z.position().distanceTo(g) < z.radius() + big * 0.9) {
                haneru(ctx, z, big);
                return;
            }
        }
        ato.damari.add(damari(ctx, g, 0.75F + big * 1.15F));
    }

    private static JutsuZone damari(JutsuContext ctx, Vec3 g, float r) {
        Terrain.by(ctx).lasting(150).clearPlants(g, r + 0.3);
        return JutsuZone.make(ctx, "yoton/yougandan/damari").cylinder(r, 0.9F).grow(0.4F, 5).life(120).fade(26).every(10).onHit((z, e) -> {
            if (e.getY() > z.getY() + 0.7) return;
            z.hit().share(0.05F).from(z.position()).knockback(0).fire(50).effect(MobEffects.MOVEMENT_SLOWDOWN, 16, 2).silent().noCombo().apply(e);
        }).place(g);
    }

    /** 熔岩だまりへもう一度落ちた: 飛沫が高く跳ね、だまりが育つ */
    private static void haneru(JutsuContext ctx, JutsuZone z, float big) {
        float r = Math.min(2.7F, z.radius() + 0.45F + big * 0.35F);
        z.setRadius(r);
        z.setLife(z.age() + 120);
        Vec3 at = z.position();
        ctx.fx("haneru", at).scale(r).range(96).send();
        ctx.soundAt(at, "yoton.yougandan.haneru", 1.8F, 1.05F - 0.08F * r);
        for (LivingEntity e : ctx.enemies(at.add(0, 0.8, 0), r + 0.7)) z.hit().share(0.14F).from(at).knockback(0.2).launch(0.5).fire(70).heavy().hitstop(2).apply(e);
    }
}
