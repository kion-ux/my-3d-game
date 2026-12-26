package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・黒鉄の大太刀。
 * 題: 四秒の鍛冶場。砂鉄を呼び、姿の見えない鍛冶が三つ打って、十四ブロックの黒い刃にする。
 * 流れ: 地が裂けてたたらの火がのぞく → 光る砂鉄が柄の先へ集まる → カーン・カーン・カーン（打つたびに伸びて冷める）→ 焼き入れの湯気 → 刃文を光が走る → 横一文字 → 真っ向 → 錆びて砂に還る。
 * 見せ場: 三人称は、画面ごと二つにずれる一文字と、遅れて滑り落ちる木立や家。一人称は、目の前で火花の花が三つ咲き、黒い刃が視界を端から端まで渡る。
 *
 * 時刻は放ってからの tick。見た目（KuroganeFx）、動き（player/kurogane_ootachi）、模型（kurogane/tanren）も同じ数。
 */
public final class KuroganeOotachi extends Jutsu {
    /** 三つの槌 / 焼き入れ / 横一文字 / 真っ向 / 錆び始める / 砂に還りきる */
    public static final int[] TSUCHI = {15, 23, 31};
    public static final int MIZU = 39, NAGI = 55, KARATAKE = 69, SABI = 80, KAERU = 102;
    /** 切っ先の届く距離。刃の全長は 14 */
    public static final double TODOKU = 14;
    /** 横一文字の傾き。右が低く左が高い（度） */
    public static final double KATAMUKI = 13;
    /** 切り離すブロックの上限 */
    private static final int KAGIRI = 1500;

    public KuroganeOotachi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        float s = ctx.byCharge(0.86F, 1F);
        CutGuard.offer(ctx, 112);
        ctx.anim("kurogane_ootachi");
        ctx.fxOn("tanren").dir(ctx.forward()).scale(s).range(128).send();
        for (int i = 0; i < TSUCHI.length; i++) {
            int n = i;
            ctx.later(TSUCHI[i], () -> {
                // 火花を浴びる所にいる敵は、打たれるたびに押し返される
                Vec3 at = ctx.caster.position().add(ctx.forward().scale(2.5 + n)).add(0, 1, 0);
                for (LivingEntity e : ctx.enemies(at, 3.2 + n * 0.5)) Hit.of(ctx).share(0.05F).silent().from(ctx.caster.position()).knockback(0.5).hitstop(1).apply(e);
            });
        }
        ctx.later(NAGI, () -> nagi(ctx, s));
        ctx.later(KARATAKE, () -> karatake(ctx, s));
    }

    /** 横一文字。体の右後ろから左後ろまでを薙ぐ */
    private static void nagi(JutsuContext ctx, float s) {
        Vec3 at = ctx.caster.position(), f = ctx.forward().multiply(1, 0, 1).normalize();
        double r = TODOKU * s;
        boolean cut = Terrain.by(ctx).canDestroy();
        List<List<BlockPos>> parts = cut ? kiru(ctx.level, at, f, r) : List.of();
        // 見る側は、この合図を受けた時の自分の世界から同じ計算で切り離す部分を写し取る。だから消すのは 1 tick 後
        ctx.fxOn("nagi").pos(at).dir(f).scale(s).params(cut ? 1 : 0).range(128).send();
        List<Terrain.Dab> gone = new ArrayList<>();
        for (List<BlockPos> p : parts) for (BlockPos b : p) gone.add(new Terrain.Dab(b, null, 0));
        if (!gone.isEmpty()) Terrain.by(ctx).delay(1).lasting(220).spreadSpeed(64).debris(0, 0).paint(at, gone);
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), r + 1)) {
            Vec3 d = e.position().subtract(at);
            double flat = d.horizontalDistance() - e.getBbWidth() / 2, y = plane(at, f, e.getX(), e.getZ());
            if (flat > r || flat > 1.5 && Targets.angleTo(at, f, e.getBoundingBox()) > 112) continue;
            // 刃の高さに体が無ければ、空を切る（しゃがんだ者・小さな者・跳んだ者）
            if (e.getY() > y + 1.1 || e.getBoundingBox().maxY < y - 1.1 || !Targets.lineOfSight(ctx.level, ctx.caster.getEyePosition(), e)) continue;
            Hit.of(ctx).share(0.52F).from(at).dir(new Vec3(f.z, 0, -f.x)).knockback(0.9).launch(0.25).heavy().hitstop(4).effect(NkEffects.STAGGER, 30).apply(e);
        }
    }

    /** 真っ向から、前の一筋へ */
    private static void karatake(JutsuContext ctx, float s) {
        Vec3 at = ctx.caster.position(), f = ctx.forward().multiply(1, 0, 1).normalize();
        double r = TODOKU * s;
        ctx.fxOn("karatake").pos(at).dir(f).scale(s).range(128).send();
        Terrain.by(ctx).lasting(220).debris(26, 0.6F).spreadSpeed(9).trench(at.add(f.scale(2.4)), at.add(f.scale(r)), 1.6, 1.4);
        for (LivingEntity e : ctx.enemies(at.add(f.scale(r / 2)), r / 2 + 3)) {
            Vec3 d = e.position().subtract(at);
            double z = d.dot(f), x = Math.abs(d.dot(new Vec3(-f.z, 0, f.x))) - e.getBbWidth() / 2;
            if (z < 0 || z > r + 0.5 || x > 1.6 || e.getY() > at.y + 7 || e.getBoundingBox().maxY < at.y - 3) continue;
            Hit.of(ctx).share(0.42F).from(at).dir(f).knockback(0.6).launch(0.5).heavy().hitstop(5).effect(NkEffects.STAGGER, 40).apply(e);
        }
    }

    // ------------------------------------------------------------ 切り口（両サイド共通）

    /** 切り口の面の高さ */
    public static double plane(Vec3 at, Vec3 f, double x, double z) {
        double right = (x - at.x) * -f.z + (z - at.z) * f.x;
        return at.y + 1.25 - right * Math.tan(KATAMUKI * Mth.DEG_TO_RAD);
    }

    /** 元の地形は切らない。木・建物・柵・岩組みなど、立っている物だけ */
    private static boolean standing(Level l, BlockPos p, BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && !s.hasBlockEntity() && s.getDestroySpeed(l, p) >= 0 && s.getBlock().getExplosionResistance() <= 30
            && !s.is(BlockTags.DIRT) && !s.is(BlockTags.SAND) && !s.is(BlockTags.BASE_STONE_OVERWORLD) && !s.is(BlockTags.TERRACOTTA) && !s.is(BlockTags.ICE) && !s.is(BlockTags.SNOW);
    }

    /**
     * 薙いだ面より上で、面のところから繋がっている物を、塊ごとに返す。サーバーと見る側が同じ世界を見ていれば同じ答えになる。
     * 面に触れない物（浮いた屋根の端など）は残る。
     */
    public static List<List<BlockPos>> kiru(Level l, Vec3 at, Vec3 f, double reach) {
        int r = Mth.ceil(reach);
        BlockPos c = BlockPos.containing(at);
        List<BlockPos> seeds = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double x = c.getX() + dx + 0.5, z = c.getZ() + dz + 0.5, ox = x - at.x, oz = z - at.z, d = Math.hypot(ox, oz);
                if (d < 1.4 || d > reach || (ox * f.x + oz * f.z) / d < Math.cos(112 * Mth.DEG_TO_RAD)) continue;
                // 面が通るマスの一つ上から切り離す
                BlockPos p = BlockPos.containing(x, plane(at, f, x, z) + 0.5, z);
                if (standing(l, p, l.getBlockState(p)) && standing(l, p.below(), l.getBlockState(p.below()))) seeds.add(p);
            }
        }
        seeds.sort(Comparator.comparingLong(BlockPos::asLong));
        LongSet seen = new LongOpenHashSet();
        List<List<BlockPos>> out = new ArrayList<>();
        int total = 0;
        for (BlockPos s : seeds) {
            if (!seen.add(s.asLong())) continue;
            List<BlockPos> part = new ArrayList<>();
            ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(s));
            while (!open.isEmpty() && total < KAGIRI) {
                BlockPos p = open.poll();
                part.add(p);
                total++;
                for (int k = 0; k < 27; k++) {
                    BlockPos q = p.offset(k % 3 - 1, k / 3 % 3 - 1, k / 9 - 1);
                    double x = q.getX() + 0.5, z = q.getZ() + 0.5;
                    if (q.getY() + 0.5 < plane(at, f, x, z) || q.getY() > at.y + 18 || Math.hypot(x - at.x, z - at.z) > reach + 4 || seen.contains(q.asLong()) || !standing(l, q, l.getBlockState(q))) continue;
                    seen.add(q.asLong());
                    open.add(q);
                }
            }
            if (!part.isEmpty()) out.add(part);
        }
        return out;
    }

    /** 塊を囲む箱 */
    public static AABB box(List<BlockPos> part) {
        AABB b = new AABB(part.getFirst());
        for (BlockPos p : part) b = b.minmax(new AABB(p));
        return b;
    }
}
