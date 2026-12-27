package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・砂礫弾。
 * 題: 手で引く五本の砂紋。筋の先で、磨かれた黒白の礫が跳ねる。
 * 流れ: 熊手のように低く薙ぐ(3) → 五本の筋が前へ走る → 筋の先から礫が一つずつ跳ね上がり(5〜) → その場から照準へ、間を置かずに連なって飛ぶ → 砂が五つに裂けて目をつぶす。
 * 見せ場: 三人称は、揃って波打つ砂紋の先で石が順に跳ねる所。一人称は、足もとから的へ伸びる五本の線。
 */
public final class Sarekidan extends Jutsu {
    /** 筋の並び（真ん中から外へ。正=右） */
    private static final float[] OUGI = {0, -1, 1, -2, 2};
    /** 礫が出る筋の順 */
    private static final int[] JUN = {1, 2, 0, 3, 4, 0, 2, 1, 0};
    /** 筋が走り始める / 一つ目が跳ねる / 跳ねてから飛ぶまで */
    public static final int HIKU = 3, HANERU = 5, TAME = 3;

    public Sarekidan(Properties p) {
        super(p);
    }

    public static int suji(int i) {
        return JUN[i % JUN.length];
    }

    /** i 発目が跳ねる tick。最後の一つだけ間を置く */
    public static int at(int i, int n) {
        return HANERU + 2 * i + (i == n - 1 ? 2 : 0);
    }

    /** 筋 k の、q(0..1) の所。len=筋の長さ。y は 0 */
    public static Vec3 suji(Vec3 f, int k, double q, double len) {
        Vec3 r = new Vec3(-f.z, 0, f.x);
        // 熊手の歯の幅で並び、ゆるく揃って波打ちながら、先でわずかに開く
        double z = 0.75 + (len - 0.75) * q * (1.06 - 0.03 * OUGI[k] * OUGI[k]), x = OUGI[k] * (0.40 + 0.16 * q) + 0.16 * Math.sin(z * 1.7) * Math.min(1, q * 3);
        return f.scale(z).add(r.scale(x));
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward().multiply(1, 0, 1).normalize(), base = ctx.caster.position(), aim = ctx.aim(20);
        // 近い的には、手前で跳ねさせる
        double len = Mth.clamp(aim.subtract(base).horizontalDistance() - 1.3, 1.6, 4.2);
        boolean suna = ctx.level.getBlockState(ctx.caster.getBlockPosBelowThatAffectsMyMovement()).is(BlockTags.SAND);
        int n = suna ? 9 : 7;
        ctx.anim("sarekidan");
        ctx.fxOn("suji").pos(base).dir(f).params((float) len, n).send();
        for (int i = 0; i < n; i++) {
            int k = i;
            ctx.later(at(i, n) + TAME, () -> utsu(ctx, base, f, len, k, k == n - 1, 7F / n));
        }
    }

    private static void utsu(JutsuContext ctx, Vec3 base, Vec3 f, double len, int i, boolean last, float share) {
        Vec3 from = ctx.groundOr(base.add(suji(f, suji(i), 1, len)).add(0, 1, 0), 1.5, 3.5).add(0, 1.05, 0);
        JutsuProjectile.make(ctx, "saton/sarekidan/tsubute").from(from).range(24).speed(last ? 1.9F : 1.7F).gravity(0.010F).radius(0.32F).life(26).scale(last ? 0.36F : 0.24F).param(i)
            .onHitEntity((p, t) -> {
                p.hit().share((last ? 0.22F : 0.135F) * share).knockback(last ? 0.5 : 0.08).hitstop(1).stagger(last ? 10 : 4).apply(t);
                t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, last ? 24 : 14, 0, false, false), ctx.caster);
            })
            .onImpact(p -> ctx.fx("ataru", p.position()).dir(p.velocity()).scale(p.fxScale()).params(i).send()).burstOnExpire().shoot();
        ctx.fx("hajiku", from).entity(ctx.caster).dir(ctx.aimFrom(from, 24)).scale(last ? 1.4F : 1).send();
    }
}
