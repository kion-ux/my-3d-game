package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・夜の巨人 星呑み。
 * 題: 影が人の形の夜空になって昼の空に立つ。中には本物の星空がある。
 * 流れ: 影が背後の地平まで伸びる → 剥がれて立つ → 星を吸う → 膝をつき、両手で一帯をすくう → 胸の星の海へ → 流星にして落とす → 術者へ掌をかざすと夜が明け、影はもとの大きさに戻る。
 * 見せ場: 胸の星の海に漂う敵と、そこから降る流星。
 * 時刻は放ってからの tick。巨人の動き（yoru_kyojin/hoshinomi）と見た目（HoshinomiFx）も同じ数字で動く。
 */
public final class Hoshinomi extends Jutsu {
    /** 影が剥がれる / 立つ / 膝をつき始める / 手が地に着く / すくう / 胸の前 / 胸へ入る / 放つ / 最初の流星が落ちる / 掌をかざす / 終わり */
    public static final int OKIRU = 12, TATSU = 40, HIZA = 62, UTSU = 84, SUKUU = 92, MUNE = 112, IRERU = 120, HANATSU = 150, OCHIRU = 158, KAZASU = 172, OWARI = 212;
    /** 足元からすくう所までと、背丈（ブロック、等倍の時） */
    public static final double TODOKU = 24, SE = 64;
    /** 誰も入っていない流星の数 */
    public static final int NAGARE = 11;
    /** すくった者の通り道: 時刻, 足元から前へ, 上へ（ブロック）。両の掌の間を通る */
    private static final double[][] MICHI = {{SUKUU, 24, 0.6}, {96, 24, 5.4}, {103, 22.5, 23.5}, {MUNE, 14, 33.5}, {IRERU, 9, 35}, {132, 7.5, 35.5}, {HANATSU, 8.5, 34.5}};

    public Hoshinomi(Properties p) {
        super(p);
    }

    /** i 個めの流星の落ちる所（高さは的のまま。地面は呼ぶ側で探す）と、落ちる時刻 */
    public static Vec3 nagare(Vec3 at, float k, int i) {
        double r = (3.2 + 9.6 * Math.sqrt((i + 0.4) / NAGARE)) * Math.max(0.5, k), a = i * 2.39996 + 0.7;
        return at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    public static int nagareToki(int i) {
        return OCHIRU + 1 + (int) (i * 1.4);
    }

    /** 胸の星の海で漂う場所のずれ（右, 上, 前） */
    public static Vec3 tadayou(int id, double t) {
        double n = Mth.frac(id * 0.618034), m = Mth.frac(id * 0.381966 + 0.27);
        return new Vec3((n - 0.5) * 15 + Math.sin(t * 0.045 + n * 9), (m - 0.5) * 10 + 0.9 * Math.sin(t * 0.06 + m * 11), 1.5 * Math.sin(t * 0.05 + n * 5));
    }

    /** すくった者の通り道。足元 ne、前 f、大きさ k */
    public static Vec3 michi(Vec3 ne, Vec3 f, float k, double t) {
        int i = 0;
        while (i < MICHI.length - 2 && t > MICHI[i + 1][0]) i++;
        double[] a = MICHI[i], b = MICHI[i + 1];
        double s = Mth.clamp((t - a[0]) / (b[0] - a[0]), 0, 1);
        s = s * s * (3 - 2 * s);
        return ne.add(f.scale(Mth.lerp(s, a[1], b[1]) * k)).add(0, Mth.lerp(s, a[2], b[2]) * k, 0);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(40, 10F);
        Vec3 from = ctx.caster.position(), aim = foe == null ? ctx.aimGround(24) : ctx.groundOr(foe.position().add(0, 0.2, 0), 1, 24);
        Vec3 flat = aim.subtract(from).multiply(1, 0, 1);
        Vec3 f = flat.length() < 3 ? ctx.forward().multiply(1, 0, 1).normalize() : flat.normalize();
        // すくう手に術者を巻き込まない所まで離す
        double far = Mth.clamp(flat.length(), 10, 38);
        Vec3 at = ctx.groundOr(from.add(f.scale(far)).add(0, aim.y - from.y + 1, 0), 3, 24);
        // 屋根の下では、天井に収まる大きさで立つ
        HitResult roof = ctx.level.clip(new ClipContext(at.add(0, 1.5, 0), at.add(0, SE + 4, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, ctx.caster));
        float k = roof.getType() == HitResult.Type.MISS ? 1 : (float) Mth.clamp((roof.getLocation().y - at.y) / (SE * 0.72), 0.14, 1);
        Vec3 ne = at.subtract(f.scale(TODOKU * k));
        CutGuard.offer(ctx, OWARI - 4);
        ctx.fxOn("kyojin").pos(from).dir(f).target(at).params(k).range(300).send();
        // 見上げて、足がすくむ
        ctx.later(TATSU, () -> {
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 14 * Math.max(0.5, k))) Hit.of(ctx).damage(0).silent().knockback(0).hitstop(0).effect(NkEffects.BOUND, SUKUU - TATSU + 6).apply(e);
        });
        // 左右から手が寄るにつれ、地の物は掌の間へ集まる
        ctx.later(UTSU - 8, () -> ctx.every(SUKUU - UTSU + 8, i -> {
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 13 * Math.max(0.5, k))) {
                Vec3 in = at.subtract(e.position()).multiply(1, 0, 1);
                if (in.length() < 1.5) continue;
                e.setDeltaMovement(e.getDeltaMovement().multiply(0.7, 1, 0.7).add(in.normalize().scale(Boss.is(e) ? 0.03 : 0.13)));
                e.hurtMarked = true;
            }
        }));
        ctx.later(SUKUU, () -> sukuu(ctx, ne, at, f, k));
    }

    /** 土ごとすくい上げる。ここから先は、術者が倒れても落ちてくる所まで続く */
    private static void sukuu(JutsuContext ctx, Vec3 ne, Vec3 at, Vec3 f, float k) {
        List<LivingEntity> got = new ArrayList<>(), stay = new ArrayList<>();
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 10.5 * Math.max(0.5, k))) {
            if (!Hit.of(ctx).share(0.20F).heavy().from(at).knockback(0).launch(Boss.is(e) ? 0 : 0.6).hitstop(0).apply(e).landed()) continue;
            (Boss.is(e) ? stay : got).add(e);
            if (!Boss.is(e)) NkAnim.play(e, "kirimomi", 0.5F);
        }
        // 掌の跡と、左右から寄せた指の溝
        Terrain.by(ctx).strength(6F).debris(30, 0.9F).crater(at, 5.2 * k + 0.8, 1.9 * k + 0.4);
        Vec3 r = new Vec3(-f.z, 0, f.x);
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 4; i++) {
            List<Vec3> path = new ArrayList<>();
            for (int n = 0; n < 9; n++) {
                double u = n / 8.0, out = Mth.lerp(u, 12.5, 4.2) * k, fw = (Mth.lerp(u, 0.4, 1) * (i * 2.1 - 1.6)) * k;
                Vec3 g = ctx.ground(at.add(r.scale(s * out)).add(f.scale(fw)), 5, 7);
                if (g == null) break;
                path.add(g);
            }
            if (path.size() > 3 && k > 0.35F) Terrain.by(ctx).strength(3F).debris(5, 0.7F).spreadSpeed(2.4).noRim().rift(path, 1.0, 0.9);
        }
        int end = HANATSU - SUKUU;
        ctx.detached(1, 1, end, i -> {
            double t = SUKUU + 1 + i;
            Vec3 c = michi(ne, f, k, t);
            double wide = Mth.clamp((t - MUNE) / 14, 0.12, 1) * Math.max(0.4, k);
            for (LivingEntity e : got) {
                if (!e.isAlive()) continue;
                Vec3 o = tadayou(e.getId(), t).scale(wide), want = c.add(r.scale(o.x)).add(0, o.y - e.getBbHeight() * 0.5, 0).add(f.scale(o.z));
                Vec3 v = want.subtract(e.position()).scale(0.55);
                e.setDeltaMovement(v.length() > 3.2 ? v.normalize().scale(3.2) : v);
                e.hurtMarked = true;
                e.resetFallDistance();
                if (t >= IRERU && ((int) t - IRERU) % 10 == 4) Hit.of(ctx).share(0.05F).silent().noCombo().from(c).knockback(0).hitstop(0).hitstun(12).apply(e);
            }
        });
        // 流星になって落ちる。落ちる所と時刻を先に決め、毎tick そこへ向ける
        for (int n = 0; n < got.size(); n++) {
            LivingEntity e = got.get(n);
            double a = n * 2.39996, d = (n == 0 ? 0 : 1.6 + 1.1 * Math.sqrt(n)) * Math.max(0.5, k);
            Vec3 to = ctx.groundOr(at.add(Math.cos(a) * d, 2, Math.sin(a) * d), 4, 12);
            int fall = OCHIRU + Math.min(12, n * 2) - HANATSU;
            boolean[] done = {false};
            ctx.detached(end + 1, 1, fall + 6, i -> {
                if (done[0] || !e.isAlive()) return;
                Vec3 v = to.subtract(e.position());
                if (i < fall && v.length() > 1.2) {
                    // はじめ緩く、終わりに速く
                    double s = (i + 1.0) / fall, was = i / (double) fall;
                    e.setDeltaMovement(v.scale(Mth.clamp((s * s - was * was) / Math.max(1e-3, 1 - was * was), 0, 1)));
                    e.hurtMarked = true;
                    e.resetFallDistance();
                    return;
                }
                done[0] = true;
                NkAnim.stop(e, "kirimomi");
                e.setDeltaMovement(Vec3.ZERO);
                e.fallDistance = -9;
                Hit.of(ctx).share(0.78F).heavy().from(e.position().add(0, 1, 0)).launch(0.5).knockback(0.3).hitstop(3).effect(NkEffects.STAGGER, 50).apply(e);
                Terrain.by(ctx).strength(6F).debris(14, 0.9F).crater(to, 2.8 * Math.max(0.6, k), 1.4);
                // そばにいた者も巻き込む
                for (LivingEntity o : ctx.enemies(to.add(0, 1, 0), 3.4)) if (o != e && !got.contains(o)) hoshi(ctx, to, o, 0.45F);
            });
        }
        // 持ち上がらない大物には、星がまとめて降る
        ctx.detached(OCHIRU - SUKUU, 5, 3, i -> {
            for (LivingEntity e : stay) if (e.isAlive()) Hit.of(ctx).share(0.27F).heavy().from(e.position().add(0, 6, 0)).knockback(0.1).hitstop(1).apply(e);
        });
        for (int i = 0; i < NAGARE; i++) {
            Vec3 p = ctx.groundOr(nagare(at, k, i).add(0, 3, 0), 5, 14);
            ctx.detached(nagareToki(i) - SUKUU, 1, 1, z -> {
                for (LivingEntity o : ctx.enemies(p.add(0, 1, 0), 3.2)) if (!got.contains(o)) hoshi(ctx, p, o, 0.40F);
                Terrain.by(ctx).strength(3F).debris(8, 0.8F).crater(p, 1.9, 1.1);
            });
        }
    }

    private static void hoshi(JutsuContext ctx, Vec3 p, LivingEntity o, float share) {
        Hit.of(ctx).share(share).from(p).launch(0.4).knockback(0.6).hitstop(1).every("hoshinomi", 30).apply(o);
    }
}
