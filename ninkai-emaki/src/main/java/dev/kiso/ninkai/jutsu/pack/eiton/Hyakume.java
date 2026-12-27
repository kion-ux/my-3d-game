package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・百目。
 * 題: 墨の闇に百の目が開く。見られている間、動いた者だけが刺される。
 * 流れ: 墨がにじむ → 目が一つ、二つ、いっせいに百 → すべての目が敵を追い、動けば一番近い目から黒い涙の針 → 動かなくても、目は少しずつ寄ってくる → 術者が目を閉じると百の目も閉じ、
 * 真っ暗な中、敵の真後ろにひとつだけ大きな目が開いて、瞬きで呑む。
 * 見せ場: いっせいに開く百の目と、背後の大目。
 */
public final class Hyakume extends Jutsu {
    /** 一つめ / 二つめ / いっせいに / 見張りの始まり / 術者が目を閉じる / 大目が開く / 瞬き / 終わり */
    public static final int HITOTSU = 10, FUTATSU = 18, HYAKU = 28, MIHARU = 38, TOJIRU = 128, OOME = 141, MATATAKI = 159, OWARI = 179;
    public static final int KAZU = 100;
    public static final double HANKEI = 12;
    /** 針は何tickおきに、ひとりに何本まで。動いたとみなす速さ（ブロック毎tick） */
    private static final int MA = 9, HARI = 8;
    private static final double UGOKI = 0.045;

    public Hyakume(Properties p) {
        super(p);
    }

    /** 目の寄り具合 1 → 0.55 */
    public static double yoru(double t) {
        double u = Mth.clamp((t - MIHARU) / (TOJIRU - MIHARU), 0, 1);
        return 1 - 0.45 * u * u;
    }

    /** i 番めの目の場所。中心からのずれ（地の目は高さ 0）。三つに一つは地に、残りは宙に浮く。te=術者のいる向き（そちら側の目は高く浮き、敵の姿を隠さない） */
    public static Vec3 me(int i, double t, Vec3 te) {
        double g = i * 2.39996 + 0.4, n = Mth.frac(i * 0.754877 + 0.13), m = Mth.frac(i * 0.569840 + 0.37), k = yoru(t);
        if (i % 3 == 0) {
            double r = (2.2 + (HANKEI - 2.6) * Math.sqrt(n)) * k;
            return new Vec3(Math.cos(g) * r, 0, Math.sin(g) * r);
        }
        double r = (5.2 + (HANKEI - 5.4) * n) * k, sway = 0.12 * Math.sin(t * 0.06 + i);
        double y = 1.0 + 6.4 * m * m + 1.2 * n, mae = Mth.clamp((Math.cos(g) * te.x + Math.sin(g) * te.z - 0.70) / 0.16, 0, 1);
        return new Vec3(Math.cos(g) * r, y + mae * Math.max(0, 4.4 + 1.6 * n - y) + sway, Math.sin(g) * r);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(24, 10F);
        Vec3 aim = foe == null ? ctx.aimGround(12) : foe.position(), at = ctx.groundOr(aim.add(0, 0.5, 0), 2, 12);
        Vec3 e0 = ctx.caster.position().subtract(at).multiply(1, 0, 1), te = e0.lengthSqr() < 1 ? ctx.forward().scale(-1) : e0.normalize();
        CutGuard.offer(ctx, MIHARU + 24);
        ctx.fxOn("yami").target(at).range(120).send();
        Map<Integer, Vec3> ato = new HashMap<>();
        Map<Integer, int[]> kazu = new HashMap<>();
        ctx.later(HYAKU, () -> {
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), HANKEI)) Hit.of(ctx).share(0.10F).silent().from(at).knockback(0).hitstop(0).effect(NkEffects.STAGGER, 22).apply(e);
        });
        // 見張る: 動いた者にだけ、いちばん近い目から針が飛ぶ
        ctx.later(MIHARU, () -> ctx.every(TOJIRU - MIHARU, i -> {
            int now = MIHARU + i;
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), HANKEI + 1)) {
                Vec3 was = ato.put(e.getId(), e.position());
                int[] k = kazu.computeIfAbsent(e.getId(), z -> new int[] {0, -99});
                if (was == null || was.distanceTo(e.position()) < UGOKI || now - k[1] < MA || k[0] >= HARI) continue;
                k[0]++;
                k[1] = now;
                Vec3 c = e.position().add(0, e.getBbHeight() * 0.6, 0);
                int near = chikai(at, now, te, c);
                ctx.fxOn(e, "hari").pos(at).dir(te).params(near, now).range(64).send();
                ctx.later(3, () -> {
                    if (e.isAlive()) Hit.of(ctx).share(0.06F).from(at.add(me(near, now, te))).knockback(0.05).hitstop(0).hitstun(4).apply(e);
                });
            }
        }));
        ctx.later(TOJIRU - 10, () -> {
            ctx.anim("hyakume_tojiru");
            CutGuard.offer(ctx, OWARI - TOJIRU + 10);
        });
        ctx.later(TOJIRU, () -> {
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), HANKEI)) Hit.of(ctx).damage(0).silent().knockback(0).hitstop(0).effect(NkEffects.BOUND, MATATAKI - TOJIRU + 4).apply(e);
        });
        ctx.later(OOME, () -> {
            List<LivingEntity> l = ctx.enemies(at.add(0, 1, 0), HANKEI);
            LivingEntity e = foe != null && foe.isAlive() && l.contains(foe) ? foe : l.isEmpty() ? null : l.get(0);
            Vec3 p = e == null ? at : ctx.groundOr(e.position().add(0, 0.2, 0), 1, 6), back = p.subtract(ctx.caster.position()).multiply(1, 0, 1);
            Vec3 d = back.lengthSqr() < 0.5 ? ctx.forward() : back.normalize();
            ctx.fxOn("oome").pos(p).dir(d).target(at).range(120).send();
            // 瞬き: 大きなまぶたが、前にいる者をまとめて呑む
            ctx.later(MATATAKI - OOME, () -> {
                Vec3 c = e != null && e.isAlive() ? e.position() : p;
                for (LivingEntity o : ctx.enemies(c.add(0, 1, 0), 6.5)) {
                    // 一度も動かなかった者は、最後まで見入られている
                    int[] k = kazu.get(o.getId());
                    float w = o == e ? 0.62F + 0.05F * (HARI - (k == null ? 0 : k[0])) * 0.5F : 0.42F;
                    Hit.of(ctx).share(w).heavy().from(c.add(d.scale(3)).add(0, 2, 0)).dir(d.scale(-1)).knockback(0.9).launch(0.35).effect(NkEffects.TERROR, 80).apply(o);
                }
            });
        });
    }

    /** c にいちばん近い、宙の目 */
    private static int chikai(Vec3 at, double t, Vec3 te, Vec3 c) {
        int b = 1;
        double best = 1e9;
        for (int i = 0; i < KAZU; i++) {
            double d = at.add(me(i, t, te)).distanceToSqr(c);
            // 近すぎる目からでは針が見えない
            if (i % 3 != 0 && d > 4 && d < best) {
                best = d;
                b = i;
            }
        }
        return b;
    }
}
