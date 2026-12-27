package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・六花・天蓋: 指先にとまった雪ひとひらを空へ放す。溜めるほど大きく育ち、空を覆って、音もなく下りてくる。
 * 背の高い者・空を飛ぶ者から順に、触れた高さで時が止まる。地に着く寸前で止まり、術者の一息で、たったひとつの音とともに光の粉になる。
 * 溜めの時間は逃げる時間でもある。空を見て輪の外へ走れば助かる。時刻はすべて放ってからの tick で、見た目（RikkaFx）と同じ数。
 */
public final class Rikka extends Jutsu {
    /** 下り始める / 地に着く寸前で止まる / 息を吸う / 吹く / ひびが走る / 鳴る / 終わり */
    public static final int OROSU = 4, TOMARU = 56, SUU = 62, FUKU = 73, HIBI = 75, RIN = 87, OWARI = 156;
    /** 止まる高さ（術者の地面から） */
    public static final float TOME = 1.15F;
    /** 光の粉が敵を冷やし続ける tick */
    private static final int TADAYOU = 400;

    public Rikka(Properties p) {
        super(p);
    }

    /** 溜め率 → 半径 */
    public static float hankei(float charge) {
        return 12 + 18 * Mth.clamp(charge, 0, 1);
    }

    /** 溜め率 → 空に開く高さ */
    public static float sora(float charge) {
        return 14 + 12 * Mth.clamp(charge, 0, 1);
    }

    /** 放って t tick 目の、板の高さ（術者の地面から） */
    public static float takasa(float t, float top) {
        float k = Mth.clamp((t - OROSU) / (TOMARU - OROSU), 0, 1);
        // 雪の落ちる速さ: ためらってから動き出し、地に触れる前に息を止める
        k = Mth.clamp(k * k * (3 - 2 * k) * 0.82F + k * 0.18F, 0, 1);
        return Mth.lerp(k, top, TOME);
    }

    /** この詠唱の形。溜めの間の画面側と、放った後のサーバーが同じ数を出す */
    public static int tane(LivingEntity who) {
        return (CastState.of(who).serial * 37 + who.getId() * 101) & 0xFFFF;
    }

    private static final class Ten {
        final Set<LivingEntity> held = new LinkedHashSet<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Vec3 at = ctx.groundOr(who.position().add(0, 0.3, 0), 1, 6), f = ctx.forward();
        float r = hankei(ctx.charge), top = sora(ctx.charge);
        // 天井の下では、その高さから下りてくる
        HitResult up = ctx.level.clip(new ClipContext(at.add(0, 1.9, 0), at.add(0, top + 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
        if (up.getType() != HitResult.Type.MISS) top = Math.max(4, (float) (up.getLocation().y - at.y) - 0.6F);
        float taka = top;
        int tane = tane(who);
        LivingEntity foe = ctx.target(r, 60);
        Vec3 to = foe == null ? ctx.groundOr(at.add(f.scale(9)).add(0, 1, 0), 3, 8) : foe.position();
        float muki = (float) Math.toDegrees(Math.atan2(f.z, f.x));
        Ten w = ctx.data(Ten.class, Ten::new);
        CutGuard.offer(ctx, OWARI);
        ctx.fxOn("call").pos(at).dir(f).target(to).params(tane, r, taka, muki).range(220).send();
        Mobility.root(who, TOMARU);
        // 影の模様が落ちた所から、もう寒い
        ctx.later(3, () -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), r)) Hit.of(ctx).share(0.08F).from(at).knockback(0).hitstop(0).silent().noCombo().chill(1).apply(t);
        });
        ctx.every(RIN - 1, i -> {
            if (i < OROSU) return;
            double y = at.y + takasa(i, taka);
            if (i % 10 == 0) for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), r)) if (!w.held.contains(t)) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 14, 1, false, false, false), who);
            for (LivingEntity t : ctx.enemies(new Vec3(at.x, (at.y + y) * 0.5, at.z), r + taka * 0.5)) {
                if (w.held.contains(t) || t.getEyeY() + 0.12 < y && i < TOMARU || Targets.horizontalDistance(t.getBoundingBox(), at) > r * 0.96 || t.getY() < at.y - 9) continue;
                w.held.add(t);
                // 飛んでいた者は、凍ったまま落ちる
                Hit.of(ctx).share(0.14F).from(at).knockback(0).push(new Vec3(0, t.onGround() ? 0 : -0.7, 0)).hitstop(0).silent().effect(NkEffects.FROZEN, RIN - i + 8).apply(t);
                ctx.fxOn(t, "fureru").params(RIN - i, tane).range(96).send();
                ctx.soundAt(Targets.center(t), "hyoton.rikka.fureru", 1.4F, 0.92F + 0.2F * ctx.random.nextFloat());
            }
        });
        ctx.later(RIN + 1, () -> utsusu(ctx, at, r, muki, tane));
        ctx.later(RIN, () -> naru(ctx, w, at, r));
    }

    /** 真下の地面に、結晶の形がそのまま雪と氷で残る */
    private static void utsusu(JutsuContext ctx, Vec3 at, float r, float muki, int tane) {
        List<Terrain.Dab> dabs = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        double a0 = Math.toRadians(muki);
        int eda = 0;
        for (RikkaKata.Bou b : RikkaKata.ori(tane).bou()) {
            // ブロックで描けるのは、幹と、三本に一本の横枝まで
            boolean miki = b.ay() == 0 && b.by() == 0;
            if (!miki && b.ay() == 0) eda++;
            if (!miki && (b.h() < 0.0065F || eda % 3 != 1)) continue;
            int n = Math.max(1, (int) Math.ceil(Math.hypot(b.bx() - b.ax(), b.by() - b.ay()) * r * 1.6));
            for (int m = 0; m < 12; m++) {
                double an = a0 + (m % 6) * Math.PI / 3, c = Math.cos(an), s = Math.sin(an), fl = m < 6 ? 1 : -1;
                for (int i = 0; i <= n; i++) {
                    double x = Mth.lerp(i / (double) n, b.ax(), b.bx()) * r, y = Mth.lerp(i / (double) n, b.ay(), b.by()) * r * fl;
                    double wx = at.x + c * x - s * y, wz = at.z + s * x + c * y;
                    if (!seen.add(BlockPos.asLong(Mth.floor(wx), 0, Mth.floor(wz)))) continue;
                    Vec3 g = ctx.ground(new Vec3(wx, at.y + 1.2, wz), 3, 6);
                    if (g != null) dabs.add(new Terrain.Dab(BlockPos.containing(wx, g.y - 0.05, wz), Blocks.SNOW_BLOCK.defaultBlockState(), Math.hypot(x, y)));
                }
            }
        }
        if (!dabs.isEmpty()) Terrain.by(ctx).debris(0, 0).spreadSpeed(3).lasting(620).paint(at, dabs);
    }

    /** たったひとつの音で、すべてが光の粉になる */
    private static void naru(JutsuContext ctx, Ten w, Vec3 at, float r) {
        float share = ctx.byCharge(0.62F, 0.98F);
        for (LivingEntity t : w.held) {
            if (!t.isAlive() || t.level() != ctx.level || t.position().distanceTo(at) > r + 10) continue;
            t.removeEffect(NkEffects.FROZEN);
            ctx.fxOn(t, "chiru").range(96).send();
            Hit.of(ctx).share(share).from(at).knockback(0.35).launch(0.18).hitstop(5).plain().unblockable().effect(NkEffects.STAGGER, 34).effect(NkEffects.CHILL, 160).apply(t);
        }
        // 漂う粉の中は、いつまでも寒い
        ctx.detached(20, 20, TADAYOU / 20, i -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 1.5, 0), r * 0.8)) if ((i + t.getId()) % 3 == 0) NkEffects.chill(t, 1, 70, ctx.caster);
        });
    }
}
