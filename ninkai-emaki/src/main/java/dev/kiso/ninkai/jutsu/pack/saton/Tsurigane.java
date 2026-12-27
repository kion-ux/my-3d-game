package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・釣鐘落とし。
 * 題: 閉じこめられた者にだけ怖い音。暗い鐘の中で、外の綱が軋むのを聞く。
 * 流れ: 砂鉄の渦が頭上で大鐘に固まる → 指で綱を斬る → かぶさる → 静けさ、中から叩く音 → 撞木の綱を引いて、一撞き、二撞き → 三撞き目で鐘ごと割れる。
 * 見せ場: 鐘の中のカット。縁から差すひと筋の光と、叩く手と、外で軋む綱の音。
 *
 * 時刻は放ってからの tick。見た目（TsuriganeFx）と動き（player/jutsu_tsurigane）も同じ数を読む。
 */
public final class Tsurigane extends Jutsu {
    /** 綱を斬る / 鐘が地に着く / 撞木が現れる / 終わり */
    public static final int KIRU = 14, OCHI = 19, SHUMOKU = 25, OWARI = 88;
    /** 三つの撞き */
    public static final int[] TSUKU = {38, 49, 63};
    /** 鐘の口の内がわの半径、外がわの半径 */
    public static final double UCHI = 2.2, SOTO = 2.65;

    private static final class Kane {
        Vec3 at = Vec3.ZERO;
        final Set<LivingEntity> naka = new LinkedHashSet<>();
    }

    public Tsurigane(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(18, 10F);
        Vec3 mark = foe == null ? ctx.aimGround(18) : foe.position(), d = mark.subtract(ctx.caster.position()).multiply(1, 0, 1);
        // 自分の上には落とさない
        if (d.length() < 3.4) mark = ctx.caster.position().add((d.lengthSqr() < 0.04 ? ctx.forward() : d.normalize()).scale(3.4));
        Kane k = ctx.data(Kane.class, Kane::new);
        k.at = ctx.groundOr(mark.add(0, 0.4, 0), 2, 8);
        k.naka.clear();
        ctx.fxOn("kane").pos(k.at).dir(k.at.subtract(ctx.caster.position()).multiply(1, 0, 1).normalize()).range(128).send();
        // 頭上の砂鉄から垂れた黒い輪が、先に足を捕まえている
        ctx.later(5, () -> {
            for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, k.at.add(0, -2, 0), UCHI, 5)) NkEffects.apply(e, NkEffects.BOUND, OCHI - 2, ctx.caster);
        });
        ctx.later(OCHI, () -> kabusaru(ctx, k));
        ctx.detached(OCHI + 1, 1, TSUKU[2] - OCHI - 1, t -> tojikomeru(ctx, k));
        ctx.later(TSUKU[0], () -> tsuku(ctx, k, 0));
        ctx.later(TSUKU[1], () -> tsuku(ctx, k, 1));
        ctx.later(TSUKU[2], () -> tsuku(ctx, k, 2));
    }

    /** かぶさる。口の内にいる者は囚われ、外にいる者は縁の風で弾かれる */
    private static void kabusaru(JutsuContext ctx, Kane k) {
        for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, k.at.add(0, -2, 0), 5.5, 8)) {
            boolean in = e.position().subtract(k.at).horizontalDistance() < UCHI + 0.2 && e.getBbWidth() < 3.4F && e.getBbHeight() < 6;
            if (in) {
                k.naka.add(e);
                Hit.of(ctx).share(0.18F).from(k.at.add(0, 6, 0)).knockback(0).heavy().hitstop(3).effect(NkEffects.BOUND, TSUKU[2] - OCHI + 4).apply(e);
            } else {
                Hit.of(ctx).share(0.16F).from(k.at).knockback(1.1).launch(0.25).stagger(14).apply(e);
            }
        }
        // 鐘の重さで、縁の形に土がへこむ
        Terrain.by(ctx).lasting(360).noRim().debris(10, 0.35F).crater(k.at, 3.4, 0.9);
    }

    /** 中の者は壁を抜けられない。外の者は、中へ入れない */
    private static void tojikomeru(JutsuContext ctx, Kane k) {
        for (LivingEntity e : k.naka) {
            if (!e.isAlive() || e.level() != ctx.level) continue;
            Vec3 d = e.position().subtract(k.at);
            double q = d.horizontalDistance(), max = Math.max(0.3, UCHI - e.getBbWidth() * 0.5);
            if (q > 6) continue; // ほかの術で逃れた者は追わない
            if (q > max) {
                Vec3 to = k.at.add(d.x / q * max * 0.96, 0, d.z / q * max * 0.96);
                e.teleportTo(to.x, e.getY(), to.z);
            }
            Vec3 v = e.getDeltaMovement();
            e.setDeltaMovement(v.x * 0.3, Math.min(v.y, 0.1), v.z * 0.3);
            if (e instanceof Player) e.hurtMarked = true;
            e.fallDistance = 0;
        }
    }

    private static void tsuku(JutsuContext ctx, Kane k, int n) {
        float in = new float[] {0.15F, 0.19F, 0.58F}[n], out = new float[] {0.06F, 0.10F, 0.34F}[n];
        double wide = new double[] {4.5, 6.5, 7.5}[n];
        for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, k.at.add(0, -2, 0), wide, 9)) {
            if (k.naka.contains(e)) continue;
            // 外の者には音の輪。三つ目は鐘の欠片
            Hit h = Hit.of(ctx).share(out).from(k.at).knockback(0.4 + 0.4 * n).effect(NkEffects.STAGGER, 20 + 10 * n);
            (n == 2 ? h.slash().effect(NkEffects.BLEED, 80) : h).apply(e);
        }
        Vec3 way = k.at.subtract(ctx.caster.position()).multiply(1, 0, 1).normalize();
        for (LivingEntity e : k.naka) {
            if (!e.isAlive() || e.level() != ctx.level || e.position().distanceTo(k.at) > 7) continue;
            Hit h = Hit.of(ctx).share(in).from(k.at.subtract(way.scale(2))).heavy().unblockable();
            if (n < 2) h.knockback(0).hitstop(2).effect(NkEffects.CONFUSION, 30).apply(e);
            else h.dir(way).knockback(1.7).launch(0.65).hitstop(5).effect(NkEffects.STAGGER, 60).apply(e);
        }
        if (n == 1) Terrain.by(ctx).lasting(320).delay(1).spreadSpeed(1.2).noRim().debris(6, 0.25F).crater(k.at, 5, 0.8);
        if (n == 2) {
            k.naka.clear();
            Terrain.by(ctx).lasting(420).spreadSpeed(1.6).debris(26, 0.6F).crater(k.at, 5.2, 2.2);
        }
    }

    /** 撞木の先が撞座からどれだけ離れているか（ブロック）。引いて、放す。見た目と綱と手の動きが、みなこれを読む */
    public static float hikari(float t) {
        float rest = 1.5F;
        if (t < TSUKU[0] - 10) return rest;
        for (int i = 0; i < 3; i++) {
            float hit = TSUKU[i], far = new float[] {3.0F, 3.8F, 5.6F}[i], fall = i == 2 ? 4 : 3.4F, from = i == 0 ? hit - 10 : TSUKU[i - 1];
            if (t > hit) continue;
            if (t > hit - fall) {
                float u = (t - hit + fall) / fall;
                return far * (1 - u * u);
            }
            // 跳ね返りから、そのまま引き込む
            float u = Mth.clamp((t - from) / (hit - fall - from), 0, 1), s = u * u * (3 - 2 * u);
            return (i == 0 ? Mth.lerp(s, rest, far) : far * (float) Math.sin(s * Math.PI / 2));
        }
        // 割ったあとは、勢いのまま鐘のあった所を抜けて、揺れ戻る
        float a = t - TSUKU[2];
        return -3.4F * (float) (Math.sin(Math.min(a, 40) * 0.16F) * Math.exp(-a * 0.02F));
    }
}
