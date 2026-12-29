package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・雪月花: 居合の三太刀。雪は横一文字、月は天から円く、花は斬り上げて、鞘に納めた時に咲く。
 * 斬られた者は、花が咲くまでの間だけ動けない。踏み込みは相手との隔たりに合わせて伸び縮みする。
 */
public final class Setsugetsuka extends Jutsu {
    /** 踏み込む / 雪の太刀 / 跳ぶ / 月の太刀 / 花の太刀 / 納刀の音（満開） / 散り始め / 終わり。体・見た目も同じ数 */
    public static final int FUMU = 6, YUKI = 9, TOBU = 24, TSUKI = 32, HANA = 47, CHIN = 64, CHIRU = 80, OWARI = 108;
    private static final double REACH = 14, MA = 2.5;

    public Setsugetsuka(Properties p) {
        super(p);
    }

    private static final class Fuda {
        final Set<LivingEntity> cut = new LinkedHashSet<>();
        Vec3 f;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster, aim = ctx.target(REACH, 25);
        Vec3 from = me.position(), d = aim == null ? ctx.forward() : aim.position().subtract(from).multiply(1, 0, 1);
        d = d.lengthSqr() < 0.04 ? ctx.forward() : d.normalize();
        Fuda w = ctx.data(Fuda.class, Fuda::new);
        w.f = d;
        double far = aim == null ? 3.5 : Math.max(0, aim.position().subtract(from).horizontalDistance() - MA - aim.getBbWidth() * 0.5);
        Vec3 f = d, mato = aim == null ? ctx.groundOr(from.add(d.scale(far + MA)).add(0, 1, 0), 2, 6) : aim.position();
        CutGuard.offer(ctx, OWARI);
        ctx.fxOn("mai").dir(f).target(mato).params((float) far).range(96).send();
        Mobility.root(me, FUMU);
        if (aim != null) NkEffects.apply(aim, NkEffects.STAGGER, YUKI + 4, me);
        ctx.later(FUMU, () -> {
            if (far > 0.3) Mobility.rush(me, f.scale(far / 3), 3, 0);
            else Mobility.root(me, 3);
        });
        ctx.later(YUKI, () -> {
            CutGuard.moved(ctx);
            Mobility.root(me, TOBU - YUKI);
            Vec3 eye = me.position().add(0, 1.1, 0);
            for (LivingEntity t : ctx.enemiesInCone(eye.subtract(f.scale(0.6)), f, 5.6, 78)) kiru(ctx, w, t, 0, 0.24F, CHIN - YUKI + 6);
        });
        ctx.later(TOBU, () -> {
            Mobility.noFall(me, 40);
            Mobility.launch(me, new Vec3(f.x * 0.05, 0.66, f.z * 0.05), 30);
        });
        ctx.later(TSUKI, () -> {
            for (LivingEntity t : ctx.enemies(me.position().add(f.scale(2)).add(0, 0.6, 0), 4.2)) kiru(ctx, w, t, 1, 0.28F, CHIN - TSUKI + 6);
        });
        ctx.later(TSUKI + 1, () -> Mobility.launch(me, new Vec3(0, -0.95, 0), 30));
        ctx.later(HANA - 5, () -> Mobility.root(me, CHIN + 8 - HANA));
        ctx.later(HANA, () -> {
            for (LivingEntity t : ctx.enemiesInCone(me.position().add(0, 1.1, 0).subtract(f.scale(0.6)), f, 5.6, 60)) {
                kiru(ctx, w, t, 2, 0.06F, CHIN - HANA + 6);
            }
            for (LivingEntity t : w.cut) if (t.isAlive()) ctx.fxOn(t, "tsubomi").dir(f).params(CHIN - HANA, CHIRU - HANA, w.cut.size()).range(96).send();
        });
        ctx.later(CHIN, () -> {
            for (LivingEntity t : w.cut) {
                if (!t.isAlive() || t.level() != ctx.level || t.distanceToSqr(me) > 20 * 20) continue;
                t.removeEffect(NkEffects.FROZEN);
                Hit.of(ctx).share(0.46F).from(me.position()).dir(f).knockback(0.45).launch(0.16).plain().hitstop(4).unblockable().chill(2).effect(NkEffects.STAGGER, 24).apply(t);
            }
        });
    }

    private static void kiru(JutsuContext ctx, Fuda w, LivingEntity t, int tachi, float share, int hold) {
        w.cut.add(t);
        Hit.of(ctx).share(share).from(ctx.caster.position()).dir(w.f).knockback(0).hitstop(2).slash().plain().noCombo().effect(NkEffects.FROZEN, hold).apply(t);
        ctx.fxOn(t, "kizu").dir(w.f).params(tachi).range(96).send();
        ctx.soundAt(Targets.center(t), "hyoton.setsugetsuka.kiru", 1.1F, 0.95F + 0.1F * ctx.random.nextFloat());
    }
}
