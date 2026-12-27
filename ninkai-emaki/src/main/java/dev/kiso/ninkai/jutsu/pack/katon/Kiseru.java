package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・煙管・紫煙の輪: 大煙管で一服し、煙の輪を三つ吐く。輪は相手の足・胴・首に掛かって締まり、掛かった数だけ重く縛る。
 * 雁首を「カン」と打つと火種が落ち、地をはう煙を伝って走り、輪が内から順に燃える。輪が一つでも外れていれば、そのぶん軽い。
 */
public final class Kiseru extends Jutsu {
    /** 三つの輪を吐く / 雁首を打つ / 火種が足元へ着く / 輪が一つずつ燃える間隔。体（jutsu_kiseru）と見た目も同じ数 */
    public static final int[] WA = {14, 18, 22};
    public static final int KAN = 34, TSUKU = 42, OKI = 2, FLY = 16;
    private static final double REACH = 20;

    public Kiseru(Properties p) {
        super(p);
    }

    private static final class En {
        /** 縛った相手と、掛かった輪の数 */
        final Map<LivingEntity, Integer> prey = new LinkedHashMap<>();
        /** 輪を掛け始めた時刻からの経過 */
        int now;
    }

    @Override
    public void execute(JutsuContext ctx) {
        En s = ctx.data(En.class, En::new);
        LivingEntity aim = ctx.target(REACH, 16);
        ctx.fxOn("fukasu").dir(ctx.forward()).range(64).send();
        ctx.sound("katon.kiseru.mawasu", 1F, 1F);
        ctx.later(9, () -> ctx.sound("katon.kiseru.suu", 1F, 1F));
        ctx.every(KAN + 1, t -> {
            s.now = t;
            // 三つ掛かれば、その場から動けない
            s.prey.forEach((e, n) -> {
                if (n >= 3 && e.isAlive() && !Boss.is(e)) {
                    e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
                    e.hurtMarked = true;
                }
            });
        });
        for (int i = 0; i < WA.length; i++) {
            int k = i;
            ctx.later(WA[i], () -> {
                ctx.soundAt(ctx.mouth(), "katon.kiseru.wa", 1.3F, 1F + 0.06F * k);
                JutsuProjectile.make(ctx, "katon/kiseru/wa").from(ctx.mouth().add(ctx.forward().scale(0.35))).speed(1.55F).radius(1.0F).life(FLY).target(aim).homing(14, REACH).param(k)
                    .onHitEntity((p, e) -> shibaru(ctx, s, e)).onImpact(p -> ctx.fx("chiru", p.position()).dir(p.velocity()).params(k, s.prey.isEmpty() ? 1 : 0).send()).burstOnExpire().shoot();
            });
        }
        ctx.later(KAN, () -> {
            ctx.sound("katon.kiseru.kan", 1.8F, 1F);
            if (!s.prey.isEmpty()) ctx.sound("katon.kiseru.hashiru", 1.6F, 1F);
            for (LivingEntity e : s.prey.keySet()) if (e.isAlive()) ctx.fx("hashiru", ctx.caster.position()).entity(ctx.caster).target(e).dir(ctx.forward()).send();
        });
        ctx.later(TSUKU, () -> {
            for (LivingEntity e : s.prey.keySet()) if (e.isAlive()) ctx.soundAt(e.position(), "katon.kiseru.moeru", 2F, 1F);
        });
        for (int i = 0; i < 3; i++) {
            int k = i;
            ctx.later(TSUKU + OKI * i, () -> s.prey.forEach((e, n) -> moeru(ctx, e, n, k)));
        }
    }

    /** 輪が掛かる。寄り集まっている相手には、広がって一緒に掛かる */
    private static void shibaru(JutsuContext ctx, En s, LivingEntity hit) {
        for (LivingEntity e : ctx.enemies(hit.position().add(0, 1, 0), 2.6)) if (s.prey.size() < 5 || s.prey.containsKey(e)) kakeru(ctx, s, e);
        if (!s.prey.containsKey(hit)) kakeru(ctx, s, hit);
    }

    private static void kakeru(JutsuContext ctx, En s, LivingEntity e) {
        int n = s.prey.getOrDefault(e, 0);
        if (n >= 3 || !Hit.of(ctx).share(0.07F).knockback(0).hitstop(0).hitstun(4).plain().noCombo().apply(e).landed()) return;
        s.prey.put(e, n + 1);
        int left = Math.max(2, TSUKU + OKI * n - s.now);
        e.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, left + 6, 1 + 2 * n, false, false));
        ctx.fxOn(e, "shimaru").dir(ctx.forward()).params(n, left).send();
        ctx.soundAt(e.position().add(0, 1, 0), "katon.kiseru.shimaru", 1.3F, 1F);
    }

    private static void moeru(JutsuContext ctx, LivingEntity e, int n, int k) {
        if (k >= n || !e.isAlive()) return;
        boolean last = k == n - 1;
        Hit h = Hit.of(ctx).share(0.27F).from(e.position().subtract(ctx.forward())).fire(80).plain();
        (last ? h.knockback(0.7).launch(0.42).heavy() : h.knockback(0).hitstop(1).hitstun(5)).apply(e);
        if (last) Terrain.by(ctx).surface(ctx.groundOr(e.position().add(0, 1, 0), 1, 3), 1.3, Terrain.SCORCHED);
    }
}
