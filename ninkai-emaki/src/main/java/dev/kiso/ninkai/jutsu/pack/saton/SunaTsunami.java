package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・枯山水 砂津波。
 * 題: 石庭の砂紋。描かれた波が、本物の波になる。
 * 流れ: 柏手（音が消える）→ 見えない熊手が砂紋を引く → 島が座り、鹿威しがひとつ鳴る → 一歩 → 砂が引いて、背に大波が立つ → 頭上を越えて的へ覆いかぶさる → 熊手が庭を引き直す。
 * 見せ場: 三人称は、砂紋と渦を刻んだ大波の下に立つ小さな術者。一人称は、頭の上を越えていく波頭の渦の爪。
 *
 * 時刻はすべて放ってからの tick。見た目（SunaTsunamiFx）と動き（player/karesansui）も同じ数を読む。
 */
public final class SunaTsunami extends Jutsu {
    /** 熊手が走り始める・庭の端に着く / 鹿威し / 足を踏み出す / 波が走り出す / 覆いかぶさる */
    public static final int KUMADE = 5, NIWA = 41, SHISHI = 56, FUMU = 74, HASHIRU = 104, UCHI = 134;
    /** 熊手が奥から戻って、元の地面に返し始める tick */
    public static final int MODORU = 330;
    /** 庭の広さ（術者から 左右・後ろ・前） */
    public static final double HALF = 18, BACK = 12, AHEAD = 42;
    /** 波が立ち上がる所。術者の何ブロック後ろに波頭の根が来るか */
    public static final double SEDO = 8;
    /** 島（右, 前, 半径）。絵（tools/fx/saton.py の ISLANDS）と同じ */
    private static final double[][][] ISLANDS = {{{-9.5, 9.5, 1.5}, {-7.4, 10.6, 1.0}, {-10.6, 11.6, 0.8}}, {{9.0, 19.0, 1.8}, {11.4, 18.0, 1.1}, {7.2, 20.6, 0.9}, {10.2, 21.2, 0.8}}, {{-6.0, 30.0, 1.6}, {-3.8, 31.2, 0.9}}};
    /** 追撃: 砂時計が返る / 波が戻り始める / 術者の足もとで崩れる */
    public static final int KAERU = 15, HIKIKAERU = 24, SHIZUMU = 54;

    /** この詠唱の庭 */
    private static final class Niwa {
        Vec3 at = Vec3.ZERO, f = new Vec3(0, 0, 1), r = new Vec3(-1, 0, 0);
        double reach;
        float size;
        final Set<Integer> combed = new HashSet<>(), swept = new HashSet<>(), again = new HashSet<>();

        Vec3 on(double side, double ahead) {
            return at.add(r.scale(side)).add(f.scale(ahead));
        }
    }

    public SunaTsunami(Properties p) {
        super(p);
    }

    /** 熊手の歯が今いる所（術者から前へ）。ゆっくり入って、奥で止まる */
    public static double rake(double t) {
        double k = Mth.clamp((t - KUMADE) / (NIWA - KUMADE), 0, 1);
        return -BACK + (AHEAD + BACK) * (0.35 * k + 0.65 * k * k * (3 - 2 * k));
    }

    /** 波頭の根が今いる所（術者から前へ）。reach=的までの距離 */
    public static double wave(double t, double reach) {
        double k = Mth.clamp((t - HASHIRU) / (UCHI - HASHIRU), 0, 1.35);
        return -SEDO + (reach - 6 + SEDO) * (k < 1 ? k * k * (1.55 - 0.55 * k) : 1 + (k - 1) * 0.9);
    }

    /** 追撃で戻る波の根。奥から術者へ */
    public static double back(double t, double reach) {
        double k = Mth.clamp((t - HIKIKAERU) / (SHIZUMU - HIKIKAERU), 0, 1);
        return Mth.lerp(k * (0.6 + 0.4 * k), reach + 4, -4);
    }

    @Nullable
    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.saton.sunatsunami.follow", UCHI + 12, 72, SunaTsunami::kaesu);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(40, 7F);
        Vec3 mark = foe == null ? ctx.aimGround(40) : foe.position();
        Niwa n = ctx.data(Niwa.class, Niwa::new);
        n.at = ctx.groundOr(ctx.caster.position().add(0, 0.2, 0), 1, 6);
        Vec3 way = mark.subtract(n.at).multiply(1, 0, 1);
        n.f = way.lengthSqr() < 4 ? ctx.forward() : way.normalize();
        n.r = new Vec3(-n.f.z, 0, n.f.x);
        n.reach = Mth.clamp(foe == null ? ctx.byCharge(18F, 30F) : way.length(), 11, 34);
        n.size = ctx.byCharge(0.86F, 1F);
        n.combed.clear();
        n.swept.clear();
        CutGuard.offer(ctx, 198);
        ctx.fxOn("niwa").pos(n.at).dir(n.f).target(n.on(0, n.reach)).scale(n.size).params((float) n.reach).range(192).send();
        // 追撃の札は、波が崩れるまで出さない
        ctx.later(1, ctx::closeFollowUp);
        ctx.later(UCHI + 12, () -> ctx.openFollowUp(0, 72));
        ctx.later(18, () -> ctx.anim("karesansui"));

        ctx.every(NIWA + 1, 1, t -> hiku(ctx, n, t));
        ctx.later(FUMU + 2, () -> {
            // 踏み出した波は、もう術者が倒れても止まらない
            ctx.detached(0, 1, HASHIRU - FUMU, t -> shio(ctx, n, t));
            ctx.detached(HASHIRU - FUMU - 2, 1, UCHI - HASHIRU + 12, t -> hashiru(ctx, n, t + HASHIRU));
            ctx.detached(UCHI - FUMU - 2, 1, 1, t -> kudakeru(ctx, n));
        });
    }

    // ------------------------------------------------------------ 庭

    /** 熊手: 通った列を白い砂に変え、撫でられた敵は砂に足を取られる */
    private static void hiku(JutsuContext ctx, Niwa n, int t) {
        double from = rake(t), to = rake(t + 1);
        if (to <= from) return;
        List<Terrain.Dab> dabs = new ArrayList<>();
        List<BlockPos> grass = new ArrayList<>();
        BlockState suna = BuiltInRegistries.BLOCK.get(NkId.of("shirasuna")).defaultBlockState();
        Set<Long> seen = new HashSet<>();
        for (double z = from; z < to; z += 0.45) {
            for (double x = -HALF; x <= HALF; x += 0.45) {
                // 庭の縁は、角を落としてまだらに
                double out = Math.min(HALF - Math.abs(x), Math.min(z + BACK, AHEAD - z));
                Vec3 p = n.on(x, z);
                BlockPos col = BlockPos.containing(p);
                if (!seen.add(BlockPos.asLong(col.getX(), 0, col.getZ())) || ctx.random.nextDouble() > 0.35 + out * 0.45) continue;
                double y = Targets.groundY(ctx.level, p.x, n.at.y + 0.6, p.z, 3, 6);
                if (Double.isNaN(y)) continue;
                BlockPos top = BlockPos.containing(p.x, y - 0.01, p.z);
                BlockState now = ctx.level.getBlockState(top);
                for (int h = 1; h < 3; h++) grass.add(top.above(h));
                // 道や畑は背が低い。上に誰かがいる所を砂に変えると足が埋まるので、そこだけ残す（砂紋の絵は上に乗る）
                boolean low = now.is(Blocks.DIRT_PATH) || now.is(Blocks.FARMLAND);
                if (low && !ctx.level.getEntitiesOfClass(LivingEntity.class, new AABB(top).inflate(0.1, 0.6, 0.1)).isEmpty()) continue;
                if (low || now.getFluidState().isEmpty() && now.isCollisionShapeFullBlock(ctx.level, top)) dabs.add(new Terrain.Dab(top, suna, 0));
            }
        }
        if (Terrain.by(ctx).canDestroy()) Terrain.sweepLight(ctx.level, ctx.caster, grass, n.f.scale(0.25).add(0, 0.2, 0));
        Terrain.by(ctx).lasting((int) (MODORU + (AHEAD - from) * 0.75) - t).paint(n.on(0, from), dabs);
        for (double[][] isle : ISLANDS) if (isle[0][1] >= from && isle[0][1] < to) suwaru(ctx, n, isle, t);

        for (LivingEntity e : in(ctx, n, from - 1.2, to + 0.4, HALF, 3)) {
            if (n.combed.add(e.getId())) Hit.of(ctx).share(0.10F).from(e.position().subtract(n.f)).knockback(0).silent().effect(NkEffects.BOUND, 60).apply(e);
        }
    }

    /** 島: 苔の上に岩が座る。誰かがいる所には出さない */
    private static void suwaru(JutsuContext ctx, Niwa n, double[][] isle, int t) {
        List<Terrain.Post> posts = new ArrayList<>();
        List<Terrain.Dab> koke = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < isle.length; i++) {
            Vec3 c = n.on(isle[i][0], isle[i][1]);
            if (!ctx.level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(isle[i][2] + 1, 3, isle[i][2] + 1)).isEmpty()) return;
            double r = isle[i][2];
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos at = BlockPos.containing(c.x + dx, c.y, c.z + dz);
                    double d = Math.hypot(at.getX() + 0.5 - c.x, at.getZ() + 0.5 - c.z);
                    if (d > r + 0.9) continue;
                    double y = Targets.groundY(ctx.level, at.getX() + 0.5, n.at.y + 0.6, at.getZ() + 0.5, 3, 6);
                    if (Double.isNaN(y)) continue;
                    BlockPos top = BlockPos.containing(at.getX() + 0.5, y - 0.01, at.getZ() + 0.5);
                    koke.add(new Terrain.Dab(top, Blocks.MOSS_BLOCK.defaultBlockState(), d));
                    if (d > r || !seen.add(BlockPos.asLong(at.getX(), 0, at.getZ()))) continue;
                    int h = (int) Math.round((i == 0 ? 3.9 : 2.1) * (1 - 0.55 * d / Math.max(1, r)) + ctx.random.nextDouble() * 0.7);
                    if (h > 0) posts.add(new Terrain.Post(top, h, (int) d));
                }
            }
        }
        int keep = (int) (MODORU + (AHEAD - isle[0][1]) * 0.75) - t - 6;
        Terrain.by(ctx).lasting(keep).paint(n.on(isle[0][0], isle[0][1]), koke);
        Terrain.by(ctx).lasting(keep).rise(7, 1).raise(posts, (l, b, i, h) -> {
            int k = Math.floorMod(b.getX() * 31 + b.getZ() * 17 + i * 13, 7);
            return (i == h - 1 && k < 3 ? Blocks.MOSSY_COBBLESTONE : k < 4 ? Blocks.ANDESITE : k < 6 ? Blocks.STONE : Blocks.TUFF).defaultBlockState();
        });
        ctx.soundAt(n.on(isle[0][0], isle[0][1]), "saton.sunatsunami.iwa", 1.2F, 0.85F + ctx.random.nextFloat() * 0.2F);
    }

    // ------------------------------------------------------------ 波

    /** 引き潮: 前にいる敵が、砂ごと術者の方へ引かれる */
    private static void shio(JutsuContext ctx, Niwa n, int t) {
        if (t % 5 != 0) return;
        for (LivingEntity e : in(ctx, n, 2.5, n.reach + 9, HALF, 5)) {
            double ahead = e.position().subtract(n.at).dot(n.f), want = Mth.clamp((n.reach - 1 - ahead) * 0.05, -0.34, 0.05);
            Hit.of(ctx).damage(0).push(n.f.scale(want)).knockback(0).silent().plain().hitstop(0).effect(NkEffects.BOUND, 24).apply(e);
        }
    }

    /** 走る波: 触れた敵を担いで運ぶ */
    private static void hashiru(JutsuContext ctx, Niwa n, int t) {
        double z = wave(t, n.reach), go = wave(t + 1, n.reach) - z;
        List<BlockPos> grass = new ArrayList<>();
        for (double x = -20; x <= 20; x += 0.9) for (int h = 0; h < 8; h++) grass.add(BlockPos.containing(n.on(x, z + 4).add(0, h + 0.2, 0)));
        if (Terrain.by(ctx).canDestroy()) Terrain.sweepLight(ctx.level, ctx.caster, grass, n.f.scale(0.7).add(0, 0.4, 0));
        for (LivingEntity e : in(ctx, n, z - 3, z + 5.5, 20 * n.size, 9)) {
            if (n.swept.add(e.getId())) Hit.of(ctx).share(0.32F).from(e.position().subtract(n.f)).knockback(0).launch(0.42).effect(NkEffects.BOUND, 30).apply(e);
            if (t < UCHI) Hit.of(ctx).damage(0).push(n.f.scale(Math.min(0.5, go * 0.45))).knockback(0).silent().plain().hitstop(0).apply(e);
        }
    }

    /** 波頭が覆いかぶさる */
    private static void kudakeru(JutsuContext ctx, Niwa n) {
        Vec3 at = ctx.groundOr(n.on(0, n.reach), 4, 10);
        ctx.fx("kudakeru", at).dir(n.f).scale(n.size).range(192).send();
        for (LivingEntity e : in(ctx, n, n.reach - 9, n.reach + 9, 20 * n.size, 10)) {
            Hit.of(ctx).share(0.62F).from(at.subtract(n.f.scale(4))).dir(n.f).knockback(1.5).launch(0.55).heavy().hitstop(5).effect(NkEffects.STAGGER, 40).apply(e);
        }
        // 砕けた先へ、低い波がもう少し這う
        ctx.detached(4, 4, 3, i -> {
            for (LivingEntity e : in(ctx, n, n.reach + 5 + i * 3, n.reach + 10 + i * 3, 16, 4)) Hit.of(ctx).share(0.12F).silent().dir(n.f).knockback(0.5).apply(e);
        });
    }

    // ------------------------------------------------------------ 追撃

    /** 砂時計が返り、波が向こうから戻ってくる */
    private static void kaesu(JutsuContext ctx) {
        Niwa n = ctx.data(Niwa.class, Niwa::new);
        n.again.clear();
        CutGuard.offer(ctx, 96);
        ctx.fxOn("kaesu").pos(n.at).dir(n.f).target(n.on(0, n.reach)).scale(n.size).params((float) n.reach).range(192).send();
        ctx.anim("karesansui_kaesu");
        ctx.detached(HIKIKAERU, 1, SHIZUMU - HIKIKAERU, i -> {
            double z = back(HIKIKAERU + i, n.reach);
            for (LivingEntity e : in(ctx, n, z - 4, z + 7, 20 * n.size, 9)) {
                if (n.again.add(e.getId())) Hit.of(ctx).share(0.45F).from(e.position().add(n.f)).knockback(0).launch(0.5).heavy().effect(NkEffects.BOUND, 26).apply(e);
                double ahead = e.position().subtract(n.at).dot(n.f);
                if (ahead > 4) Hit.of(ctx).damage(0).push(n.f.scale(-0.34)).knockback(0).silent().plain().hitstop(0).apply(e);
            }
        });
    }

    /** 庭の中の帯（前へ from..to、左右 half、高さ high）にいる敵 */
    private static List<LivingEntity> in(JutsuContext ctx, Niwa n, double from, double to, double half, double high) {
        Vec3 c = n.on(0, (from + to) / 2);
        double r = Math.hypot(half, (to - from) / 2) + 1;
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : Targets.box(ctx.caster, ctx.level, new AABB(c.x - r, n.at.y - 5, c.z - r, c.x + r, n.at.y + high + 3, c.z + r))) {
            Vec3 d = e.position().subtract(n.at);
            double z = d.dot(n.f), x = d.dot(n.r), w = e.getBbWidth() / 2;
            if (z >= from - w && z <= to + w && Math.abs(x) <= half + w) out.add(e);
        }
        return out;
    }
}
