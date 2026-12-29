package dev.kiso.ninkai.jutsu.pack.taijutsu;

import dev.kiso.ninkai.mobility.CameraCue;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・鉄山: 溜めの間に、背に墨の鉄の山がそびえる。放つと一歩で踏み込み、肩と背で山ごとぶつかる。
 * 地面は前へ扇に割れて、墨の山並みの波が走る。当たった敵は砲弾になって飛び、後ろの敵をなぎ倒し、壁を何枚も突き破る（地形は戻る）。
 */
public final class Tetsuzan extends Jutsu {
    /** 溜めの長さ / 踏み鳴らす / 当たる。体（tai_tetsuzan）と同じ数 */
    public static final int TAME = 24, FUMU = 2, ATARU = 3;
    /** 山並みの波: 列の数 / 列と列の間（ブロック）/ 1列あたりの時間 */
    public static final int NAMI = 5;
    public static final float MA = 1.75F, OKURE = 1.15F;
    /** 扇の開き（片側の度） */
    public static final float OUGI = 27;

    public Tetsuzan(Properties p) {
        super(p);
    }

    /** 溜め具合 → 技の重さ 0.45..1 */
    public static float omosa(float charge) {
        return 0.45F + 0.55F * Mth.clamp(charge, 0, 1);
    }

    /** i 列目の波の、足もとからの遠さ */
    public static float tousa(int i, float omosa) {
        return (1.9F + i * MA) * (0.70F + 0.30F * omosa);
    }

    private static final class Yama {
        LivingEntity mato;
        Vec3 dir;
        final Set<LivingEntity> utareta = new HashSet<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        Yama y = ctx.data(Yama.class, Yama::new);
        float w = omosa(ctx.charge);
        y.mato = ctx.target(6.5, 34);
        y.dir = Karada.toward(ctx.caster, y.mato, ctx.forward());
        Karada.face(ctx.caster, y.dir);
        double gap = y.mato == null ? 1.6 + 1.6 * w : Karada.gap(ctx.caster, y.mato) - 0.35;
        Karada.slide(ctx, y.dir, Mth.clamp(gap, 0.2, 2.2 + 2.6 * w), 2.1);
        ctx.fxOn("fumikomu").dir(y.dir).params(w).range(80).send();
        ctx.sound("taijutsu.tetsuzan.fumu", 1.2F, 1.12F - 0.16F * w);
        ctx.later(ATARU, () -> ataru(ctx, y, w));
    }

    private void ataru(JutsuContext ctx, Yama y, float w) {
        LivingEntity me = ctx.caster;
        if (!me.isAlive()) return;
        Vec3 o = me.position(), d = y.dir;
        List<LivingEntity> near = Karada.front(me, d, 2.5 + 0.7 * w, 62, y.mato);
        boolean landed = false;
        for (LivingEntity e : near) {
            boolean omoi = Boss.is(e) || e.getBbWidth() > 2.2F, main = e == near.getFirst();
            y.utareta.add(e);
            Vec3 way = main ? d : Karada.flat(d.scale(1.4).add(Karada.toward(me, e, d)), d);
            Hit h = Hit.of(ctx).share((main ? 1.15F : 0.8F) * w).from(o).dir(way).heavy().hitstop(main ? 5 : 3).guardBreak(2.2F).flare(1.2);
            if (omoi) h.knockback(1.1).stagger(26);
            else h.knockback(0).push(way.scale(1.15 + 1.35 * w).add(0, 0.20 + 0.06 * w, 0)).hitstun(16);
            if (!h.apply(e).landed()) continue;
            landed = true;
            if (!omoi) houdan(ctx, y, e, way, w);
        }
        Vec3 at = near.isEmpty() ? o.add(0, 1.0, 0).add(d.scale(1.2)) : Targets.center(near.getFirst()).add(d.scale(-0.35));
        ctx.fx("butukaru", o).entity(me).target(at).dir(d).params(w, landed ? 1 : 0).range(112).send();
        ctx.soundAt(o, "taijutsu.tetsuzan.butukaru", 1.5F, 1.14F - 0.20F * w);
        if (landed) HitStop.apply(ctx.level, 4, me);
        if (ctx.player() != null) CameraCue.kick(ctx.player(), -3.4F * w, 1.8F, -2.4F);
        Vec3 g = ctx.ground(o.add(0, 0.6, 0), 1.2, 3);
        if (g != null) wareru(ctx, y, g, w);
    }

    /** 足もとが沈み、扇に三筋の地割れ。墨の山並みが列になって走り、触れた者を外へ押しのける */
    private void wareru(JutsuContext ctx, Yama y, Vec3 g, float w) {
        Vec3 d = y.dir, s = new Vec3(-d.z, 0, d.x);
        Terrain.by(ctx).noRim().debris((int) (14 * w), 0.5F).crater(g, 1.3 + 0.9 * w, 0.95);
        for (int i = -1; i <= 1; i++) {
            Vec3 k = d.scale(Mth.cos(i * 21 * Mth.DEG_TO_RAD)).add(s.scale(Mth.sin(i * 21 * Mth.DEG_TO_RAD)));
            Terrain.by(ctx).noRim().spreadSpeed(MA / OKURE).debris((int) (9 * w), 0.45F).trench(g.add(k.scale(1.6)), g.add(k.scale((i == 0 ? 9.5 : 7.0) * w)), i == 0 ? 1.7 : 1.2, 1);
        }
        ctx.soundAt(g, "taijutsu.tetsuzan.nami", 1.3F, 1.1F - 0.12F * w);
        ctx.detached(1, 1, 8, i -> {
            int n = Mth.floor(i / OKURE);
            if (n >= NAMI) return;
            double r = tousa(n, w);
            for (LivingEntity e : ctx.enemies(g.add(d.scale(r)).add(0, 0.8, 0), 0.9 + r * Mth.sin(OUGI * Mth.DEG_TO_RAD))) {
                Vec3 to = e.position().subtract(g).multiply(1, 0, 1);
                double l = to.length();
                if (l > r + 1.2 || Math.abs(e.getY() - g.y) > 2.4 || l > 0.1 && to.dot(d) / l < Mth.cos((OUGI + 8) * Mth.DEG_TO_RAD) || !y.utareta.add(e)) continue;
                Vec3 out = Karada.flat(d.add(s.scale(Math.signum(to.dot(s)) * 0.7)), d);
                Hit.of(ctx).share(0.45F * w).from(g).dir(out).knockback(0.9 * w).launch(0.42).hitstop(2).heavy().apply(e);
            }
        });
    }

    /** 砲弾。飛んでいる体が敵をなぎ倒し、壁を突き破る */
    private void houdan(JutsuContext ctx, Yama y, LivingEntity e, Vec3 way, float w) {
        double[] v = {1.15 + 1.35 * w};
        int[] kabe = {w > 0.95F ? 3 : w > 0.7F ? 2 : 1};
        boolean[] owari = {false};
        ctx.fx("tobu", e.position()).entity(e).dir(way).params(w).range(112).send();
        ctx.detached(1, 1, 24, i -> {
            if (owari[0] || !e.isAlive() || e.isRemoved() || e.level() != ctx.level || Karada.still(e)) return;
            v[0] *= 0.93;
            if (v[0] < 0.55 || i > 6 && e.onGround() || e.isInWater()) {
                owari[0] = true;
                return;
            }
            double half = e.getBbWidth() * 0.5;
            Vec3 c = Targets.center(e), saki = c.add(way.scale(half + v[0] + 0.35));
            BlockHitResult b = ctx.level.clip(new ClipContext(c, saki, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (b.getType() == HitResult.Type.BLOCK && !b.getDirection().getAxis().isVertical()) {
                Terrain t = Terrain.by(ctx);
                boolean yabureru = kabe[0]-- > 0 && t.canDestroy() && ctx.level.getBlockState(b.getBlockPos()).getBlock().getExplosionResistance() <= 9;
                Vec3 p = b.getLocation();
                ctx.fx("kabe", p).entity(e).dir(way).params(w, yabureru ? 1 : 0).range(112).send();
                ctx.soundAt(p, "taijutsu.tetsuzan.kabe", 1.4F, 1.1F - 0.15F * w);
                Hit.of(ctx).share(0.24F * w).from(p.subtract(way)).knockback(0).hitstop(yabureru ? 1 : 3).silent().unblockable().noCombo().apply(e);
                if (!yabureru) { // 止まる。あとは壁打ちの受け身へ
                    owari[0] = true;
                    return;
                }
                t.strength(9).noRim().spreadSpeed(6).lasting(260).debris((int) (22 * w), 0.8F).blast(p.add(way.scale(0.55)), 1.15 + 0.35 * w + half * 0.4);
                Terrain.by(ctx).strength(9).noRim().spreadSpeed(6).lasting(260).debris(6, 0.8F).blast(p.add(way.scale(1.5)), 1.0 + 0.2 * w + half * 0.4);
                v[0] *= 0.80;
            }
            HitStop.set(e, way.scale(v[0]).add(0, Math.max(e.getDeltaMovement().y, i < 5 ? 0.06 : -0.5), 0));
            e.fallDistance = 0;
            AABB box = e.getBoundingBox().inflate(0.45).expandTowards(way.scale(v[0]));
            for (LivingEntity o : ctx.enemies(c, 3.4)) {
                if (o == e || !o.getBoundingBox().intersects(box) || !y.utareta.add(o)) continue;
                Vec3 s = Karada.flat(way.add(Karada.toward(e, o, way).scale(0.6)), way);
                Hit.of(ctx).share(0.5F * w).from(e.position()).dir(s).knockback(1.3 * w).launch(0.40).hitstop(2).heavy().apply(o);
                ctx.soundAt(o.position(), "taijutsu.tetsuzan.kabe", 0.7F, 1.5F);
                v[0] *= 0.88;
            }
        });
    }
}
