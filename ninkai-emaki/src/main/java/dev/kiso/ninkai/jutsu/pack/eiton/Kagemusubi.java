package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・影結び。
 * 題: 二つの影の裾を、贈り物の紐のように蝶に結ぶ。
 * 流れ: 影の裾がそれぞれ紐になって伸びる → 間で掛かり、輪が二つ開く → きゅっ → 片方が走れば、もう片方が引き倒される → 4秒でほどけ、影がぱちんと戻って二人とも尻もち。
 * 相手が一人なら、近くの柱や木の根元に結ぶ。何も無ければ影の杭が立つ。
 */
public final class Kagemusubi extends Jutsu {
    /** 紐が出会う / 結び終わる / 結ばれている長さ / 戻る勢いの間 */
    public static final int DEAU = 8, MUSUBU = 13, NAGASA = 80, MODORU = 3;
    /** 結ぶ相手の種類 */
    public static final int HITO = 0, HASHIRA = 1, KUI = 2;

    public Kagemusubi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity a = ctx.target(20, 18F);
        if (a == null) {
            ctx.fxOn("sukaru").target(ctx.aimGround(9)).send();
            return;
        }
        LivingEntity b = null;
        double chika = 8;
        for (LivingEntity e : ctx.enemies(a.position().add(0, 0.6, 0), 8)) {
            double d = e.distanceTo(a);
            if (e != a && d < chika) {
                chika = d;
                b = e;
            }
        }
        Vec3 kui = null;
        int shurui = HITO;
        if (b == null) {
            kui = hashira(ctx, a);
            shurui = kui == null ? KUI : HASHIRA;
            if (kui == null) {
                Vec3 v = a.position().subtract(ctx.caster.position()).multiply(1, 0, 1), s = v.lengthSqr() < 0.01 ? ctx.forward() : v.normalize();
                kui = ctx.groundOr(a.position().add(-s.z * 2.6, 0.4, s.x * 2.6), 1, 4);
            }
        }
        LivingEntity t = b;
        Vec3 k = kui;
        int naga = Boss.is(a) || t != null && Boss.is(t) ? NAGASA / 2 : NAGASA;
        ctx.fxOn(a, "musubu").target(k == null ? t.position() : k).params(t == null ? -1 : t.getId(), shurui, naga, ctx.caster.getId()).range(80).send();
        boolean[] owari = {false};
        double[] himo = {3};
        ctx.later(MUSUBU, () -> {
            if (!iru(ctx, a, a) || t != null && !iru(ctx, t, a)) {
                hodoku(ctx, a, t, k, false);
                owari[0] = true;
                return;
            }
            Vec3 p = k == null ? t.position() : k;
            himo[0] = Mth.clamp(kyori(a.position(), p) * 0.8, 2.0, 5.0);
            Hit.of(ctx).share(0.32F).plain().pull(p, 0.15).hitstop(1).apply(a);
            if (t != null) Hit.of(ctx).share(0.32F).plain().pull(a.position(), 0.15).hitstop(1).apply(t);
        });
        ctx.every(MUSUBU + naga + 1, i -> {
            if (i <= MUSUBU || owari[0]) return;
            if (i == MUSUBU + naga || !iru(ctx, a, a) || t != null && !iru(ctx, t, a)) {
                owari[0] = true;
                hodoku(ctx, a, t, k, i == MUSUBU + naga);
                return;
            }
            Vec3 p = k == null ? t.position() : k, v = p.subtract(a.position()).multiply(1, 0, 1);
            double d = v.length(), amari = d - himo[0];
            if (amari <= 0 || d < 0.01) return;
            Vec3 n = v.scale(1 / d);
            // 走っている方が引き、遅い方が引き倒される
            double ha = -a.getDeltaMovement().dot(n), hb = t == null ? 0 : t.getDeltaMovement().dot(n);
            boolean aGaHiku = t != null && ha > hb;
            hippari(a, n, amari, aGaHiku ? 0.5 : 1);
            if (t != null) hippari(t, n.scale(-1), amari, aGaHiku ? 1 : 0.5);
            LivingEntity koronda = t == null || !aGaHiku ? a : t;
            if (amari > 0.45 && CombatState.rehit(koronda, "kagemusubi", 24)) {
                ctx.soundAt(koronda.position(), "eiton.kagemusubi.hiku", 1.1F, 1F);
                Hit.of(ctx).share(0.12F).plain().knockback(0).launch(0.12).hitstop(0).stagger(12).apply(koronda);
            }
        });
    }

    private static double kyori(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private static boolean iru(JutsuContext ctx, LivingEntity e, LivingEntity aite) {
        return e.isAlive() && e.level() == ctx.level && e.distanceTo(aite) < 18;
    }

    private static void hippari(LivingEntity e, Vec3 n, double amari, double k) {
        if (Boss.is(e)) return; // 強敵は引かれない。相手の方が引きずられる
        Vec3 v = e.getDeltaMovement();
        double soto = Math.min(0, v.dot(n));
        e.setDeltaMovement(v.subtract(n.scale(soto)).add(n.scale(Math.min(0.38, 0.10 + amari * 0.22) * k)));
        e.hurtMarked = true;
    }

    /** 影がぱちんと戻り、二人とも尻もちをつく */
    private static void hodoku(JutsuContext ctx, LivingEntity a, @Nullable LivingEntity t, @Nullable Vec3 k, boolean shirimochi) {
        ctx.fxOn(a, "hodokeru").range(80).send();
        if (!shirimochi) return;
        ctx.later(MODORU, () -> {
            Vec3 p = k == null ? t.position() : k, q = a.position();
            if (a.isAlive()) Hit.of(ctx).share(0.34F).plain().from(p).dir(q.subtract(p).multiply(1, 0, 1)).knockback(0.30).launch(0.16).stagger(20).apply(a);
            if (t != null && t.isAlive()) Hit.of(ctx).share(0.34F).plain().from(q).dir(p.subtract(q).multiply(1, 0, 1)).knockback(0.30).launch(0.16).stagger(20).apply(t);
        });
    }

    /** 近くの、背丈より高く立っている物の根元（木・柱・塀） */
    @Nullable
    private static Vec3 hashira(JutsuContext ctx, LivingEntity a) {
        BlockPos o = a.blockPosition();
        Vec3 yoi = null;
        double saitan = 6.2;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, -1, -6), o.offset(6, 1, 6))) {
            double d = kyori(Vec3.atBottomCenterOf(p), a.position());
            if (d >= saitan || d < 1.2) continue;
            boolean tatsu = true;
            for (int y = 0; y < 2 && tatsu; y++) tatsu = ctx.level.getBlockState(p.above(y)).isCollisionShapeFullBlock(ctx.level, p.above(y));
            if (!tatsu || !ctx.level.getBlockState(p.below()).isSolid()) continue;
            // 根元の横に立てる所があること（地面の段差を柱と見ない）
            Vec3 n = a.position().subtract(Vec3.atBottomCenterOf(p)).multiply(1, 0, 1).normalize();
            BlockPos soba = BlockPos.containing(Vec3.atBottomCenterOf(p).add(n.scale(1.0)));
            if (ctx.level.getBlockState(soba).isCollisionShapeFullBlock(ctx.level, soba) || !ctx.level.getBlockState(soba.below()).isSolid()) continue;
            saitan = d;
            yoi = Vec3.atBottomCenterOf(p);
        }
        return yoi;
    }
}
