package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・影時計。
 * 題: 術者は日時計の柱。自分の影が、時を刻んで人を斬る。
 * 流れ: まっすぐに立つと、地に十二の刻み（子は本当の北にある）→ 足もとの影が長さ9の針になる → カチ、カチ、カチ、と三つ刻んで → 一気にひと巡り → 鐘 → 針が跳ね起き、向いている方へ倒れる。
 */
public final class Kagedokei extends Jutsu {
    /** 針の長さ */
    public static final double NAGASA = 9;
    /** カチ、の三つ / 走り出す / 一周 / 鐘と跳ね起き / 倒れる / 終わり */
    public static final int[] KACHI = {8, 13, 17};
    public static final int HASHIRU = 18, HITOMAWARI = 28, OKIRU = 29, TAORERU = 35, OWARI = 50;

    public Kagedokei(Properties p) {
        super(p);
    }

    /** 発動から t tick 目の針の角度。はじめの向きから右回りに 0..360 度 */
    public static float kaku(float t) {
        if (t < HASHIRU) {
            float a = 0;
            for (int k : KACHI) a += 30 * Mth.clamp(t - k + 1, 0, 1);
            return a;
        }
        float u = Mth.clamp((t - HASHIRU) / (HITOMAWARI - HASHIRU), 0, 1);
        return 90 + 270 * (float) Math.pow(u, 1.7);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Vec3 at = ctx.groundOr(who.position(), 0.6, 4), f = ctx.forward();
        float yaw = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG);
        Mobility.root(who, TAORERU + 3);
        ctx.fxOn("hari").pos(at).dir(f).range(80).send();
        Set<LivingEntity> sunda = new HashSet<>();
        ctx.every(HITOMAWARI + 1, i -> {
            if (i < 5) return;
            float a0 = kaku(i - 1), a1 = kaku(i);
            for (LivingEntity e : ctx.enemies(at.add(0, 0.6, 0), NAGASA + 0.4)) {
                Vec3 v = e.position().subtract(at);
                double d = Math.hypot(v.x, v.z);
                if (sunda.contains(e) || Math.abs(v.y) > 2.6) continue;
                float haba = (float) Math.toDegrees(Math.atan2(e.getBbWidth() * 0.5 + 0.25, Math.max(0.3, d)));
                float a = Mth.positiveModulo((float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG) - yaw, 360);
                // はじめの向きに居る者は、針が起きた時と、一周して戻った時のどちらでも触れる
                boolean fureru = a >= a0 - haba && a <= a1 + haba || a - 360 >= a0 - haba && a - 360 <= a1 + haba;
                if (!fureru) continue;
                sunda.add(e);
                double r = Math.toRadians(yaw + a);
                Hit.of(ctx).share(0.72F).slash().from(at.add(0, 0.6, 0)).dir(new Vec3(-Math.cos(r), 0, -Math.sin(r))).knockback(i < HASHIRU ? 0.12 : 0.42).launch(0.08).apply(e);
            }
        });
        ctx.later(OKIRU, () -> {
            if (!who.isAlive()) return;
            Vec3 g = ctx.forward();
            ctx.fxOn("taoreru").pos(at).dir(g).range(80).send();
            ctx.later(TAORERU - OKIRU, () -> {
                for (LivingEntity e : ctx.enemies(at.add(g.scale(NAGASA / 2)).add(0, 0.6, 0), NAGASA / 2 + 1.5)) {
                    Vec3 v = e.position().subtract(at);
                    double z = v.x * g.x + v.z * g.z, x = Math.abs(v.x * g.z - v.z * g.x);
                    if (z < -0.4 || z > NAGASA + 0.5 || x > 0.95 + e.getBbWidth() * 0.5 || Math.abs(v.y) > 3.2) continue;
                    Hit.of(ctx).share(0.80F).heavy().from(e.position().subtract(g)).dir(g).knockback(0.35).launch(0.34).effect(NkEffects.STAGGER, 20).apply(e);
                }
            });
        });
    }
}
