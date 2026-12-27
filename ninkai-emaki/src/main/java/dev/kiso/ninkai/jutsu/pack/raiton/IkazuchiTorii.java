package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 雷鳥居・千里矢: 術者と的の間に、稲妻の鳥居が七つ、奥へ行くほど大きく立つ。投げた苦無は一つくぐるごとに速く細くなり、
 * 七つ目で見えなくなる。的に小さな光が灯り、音のない間のあと、鳥居が来た順に爆ぜて、最後に音が的へ追いつく。
 */
public final class IkazuchiTorii extends Jutsu {
    public static final int KAZU = 7;
    /** 苦無が手を離れる / 的を貫く / 一つ目の鳥居が爆ぜる / 音が的へ追いつく */
    public static final int NAGE = 27, ATARU = 37, HAJIKE = 44, OITSUKU = 53;

    public IkazuchiTorii(Properties p) {
        super(p);
    }

    /** i 番目の鳥居が地に刺さる tick */
    public static int tatsu(int i) {
        return Math.round(6 + i * 2.1F);
    }

    /** i 番目の鳥居を苦無がくぐる tick。奥ほど間が詰まる */
    public static float kuguru(int i) {
        return NAGE + 9.4F * (float) Math.pow((i + 1) / 7.0, 0.62);
    }

    public static float hajikeru(int i) {
        return HAJIKE + i * 1.25F;
    }

    /** 手もとから i 番目の鳥居までの道のり。len=的までの道のり。七つ目は的の立つ所 */
    public static double michi(int i, double len) {
        return 2.8 + (len - 2.8) * Math.pow(i / 6.0, 1.2);
    }

    /** i 番目の鳥居の高さ（ブロック） */
    public static double takasa(int i, double len) {
        return Mth.lerp(i / 6.0, 3.5, Mth.clamp(len * 0.55, 7.5, 14.0));
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(48);
        Vec3 from = ctx.eye().add(0, -0.25, 0), aim = foe != null ? foe.getBoundingBox().getCenter() : ctx.aim(48), dir = aim.subtract(from);
        double len = Mth.clamp(dir.length(), 9, 48);
        Vec3 way = dir.lengthSqr() < 0.01 ? ctx.look() : dir.normalize(), at = foe != null ? aim : from.add(way.scale(len));
        double L = at.distanceTo(from);
        CutGuard.offer(ctx, OITSUKU + 26);
        ctx.fxOn("michi").pos(from).dir(way).target(at).range(160).send();
        // 指した的に、細い雷がつながる。鳥居が立つまで足が動かない
        if (foe != null) Hit.of(ctx).damage(0).from(from).silent().effect(NkEffects.PARALYSIS, 22).hitstun(4).apply(foe);
        for (int i = 0; i < KAZU; i++) {
            int n = i;
            ctx.later(tatsu(i), () -> {
                Vec3 p = from.add(way.scale(michi(n, L)));
                ctx.soundAt(p, "raiton.ikazuchi_torii.tatsu", 1.6F, 1.25F - 0.07F * n);
                for (LivingEntity t : ctx.enemies(p, 1 + takasa(n, L) * 0.32)) Hit.of(ctx).share(0.06F).from(p).silent().every("tatsu", 20).effect(NkEffects.PARALYSIS, 20).apply(t);
            });
        }
        ctx.later(NAGE - 3, () -> ctx.sound("raiton.ikazuchi_torii.nageru", 1.4F, 1F));
        // 手を離れた矢は、術者が倒れても止まらない
        ctx.later(NAGE, () -> {
            for (int i = 0; i < KAZU; i++) {
                int n = i;
                ctx.detached(Math.max(1, Math.round(kuguru(i)) - NAGE), 1, 1, q -> ctx.soundAt(from.add(way.scale(michi(n, L))), "raiton.ikazuchi_torii.kuguru", 1.8F, 0.82F + 0.13F * n));
                ctx.detached(Math.round(hajikeru(i)) - NAGE, 1, 1, q -> hajike(ctx, from.add(way.scale(michi(n, L))), n, L));
            }
            ctx.detached(ATARU - NAGE, 1, 1, q -> tsuranuku(ctx, from, way, L));
            ctx.detached(OITSUKU - NAGE, 1, 1, q -> oitsuku(ctx, from, way, at, L));
        });
    }

    /** 苦無が通った。音も衝撃もまだ来ない。貫かれた者は、胸に光を灯したまま止まる */
    private static void tsuranuku(JutsuContext ctx, Vec3 from, Vec3 way, double len) {
        Vec3 to = from.add(way.scale(len));
        ctx.soundAt(to, "raiton.ikazuchi_torii.ataru", 1.6F, 1F);
        Set<LivingEntity> done = new HashSet<>();
        for (LivingEntity t : ctx.enemies(from.lerp(to, 0.5), len * 0.5 + 3)) {
            AABB box = t.getBoundingBox().inflate(0.45);
            if ((box.contains(to) || box.clip(from, to.add(way.scale(2))).isPresent()) && done.add(t)) Hit.of(ctx).share(0.18F).from(from).plain().knockback(0).effect(NkEffects.PARALYSIS, OITSUKU - ATARU + 6).hitstun(8).apply(t);
        }
    }

    /** 鳥居が爆ぜる。くぐり口のまわりの者が弾かれる */
    private static void hajike(JutsuContext ctx, Vec3 p, int n, double len) {
        double h = takasa(n, len);
        ctx.soundAt(p, "raiton.ikazuchi_torii.hajike", 2.4F, 0.92F + 0.06F * n);
        for (LivingEntity t : ctx.enemies(p, 1.4 + h * 0.38)) Hit.of(ctx).share(0.10F).from(p).every("hajike", 6).effect(NkEffects.PARALYSIS, 16).apply(t);
        Vec3 g = ctx.ground(p, 1, 2 + h * 0.5);
        if (g != null && n < KAZU - 1) Terrain.by(ctx).strength(3F).debris(6, 0.4F).lining(Terrain.SCORCHED).noRim().crater(g, 0.9 + h * 0.08, 0.7);
    }

    /** 音が追いつく。矢の通った筋に沿って地が裂け、的のところで弾ける */
    private static void oitsuku(JutsuContext ctx, Vec3 from, Vec3 way, Vec3 at, double len) {
        ctx.soundAt(at, "raiton.ikazuchi_torii.oitsuku", 4.5F, 1F);
        for (LivingEntity t : ctx.enemies(at, 4.6)) Hit.of(ctx).share(0.70F).from(at.subtract(way.scale(2))).dir(way).knockback(1.7).launch(0.5).heavy().effect(NkEffects.PARALYSIS, 30).apply(t);
        for (LivingEntity t : Flood.conduct(ctx, at, 2, 12)) Hit.of(ctx).share(0.14F).silent().effect(NkEffects.PARALYSIS, 30).apply(t);
        Vec3 g = ctx.ground(at, 1, 5), a = ctx.ground(from.add(way.scale(5)), 2, 4);
        if (g == null) return;
        Terrain.by(ctx).strength(6F).debris(18, 0.8F).lining(Terrain.SCORCHED).crater(g, 3.2, 1.5);
        if (a != null) Terrain.by(ctx).strength(3F).debris(10, 0.5F).spreadSpeed(4).lining(Terrain.SCORCHED).noRim().trench(a, g, 0.7, 0.8);
    }
}
