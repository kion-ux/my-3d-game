package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・国引き: 地平に開いた霧の海へ太い綱を投げ、向こうの岬に掛けて手繰り寄せ、敵の列へ舳先のように乗り上げさせる。
 * 押している間、五度引く。引き終わりの拍（綱がぴんと張る所）で左クリックすると、間をおかずに次を引ける。早く離せば、そこから一息に引き寄せる（弱い）。
 * 使いどころ: 遠い群れを、背後から来る陸で押し潰す。敵の後ろから来るので、逃げ道は横だけ。
 */
public final class Kunibiki extends Jutsu {
    private static final double REACH = 44;
    /** 模型の1が何ブロックか */
    public static final float SIZE = 2.0F;
    /** 始まりからの tick: 綱が掛かる / 最初の一引き。一引きの間隔と回数 */
    public static final int HOOK = 26, FIRST = 30, BEAT = 14, PULLS = 5;
    /** 最後の一引きからの tick: 舳先が的に届く / 乗り上げて止まる / 大杭が立つ / 結び終わる / 霧に還り始める */
    public static final int HIT = 16, STOP = 32, KUI = 50, TIED = 77, LEAVE = 88;
    /** 綱を掛けた時と、一引きごとの、的から舳先までの隔たり */
    private static final double[] GAP = {124, 100, 78, 58, 42, 30};
    /** 模型の原点から舳先（水ぎわ）まで。模型の座標 */
    public static final double PROW = 8.4;

    public Kunibiki(Properties p) {
        super(p);
    }

    private static final class Hiki {
        Vec3 at = Vec3.ZERO, fwd = Vec3.ZERO;
        float size, share = 1;
        double gap = GAP[0], plow;
        int now, pulls, beat = -99, good;
        boolean rushing;
        @Nullable JutsuZone land;
        final Set<Integer> struck = new HashSet<>(), rolled = new HashSet<>();
    }

    /** n 回引いた時の、行き着く隔たり */
    public static double goal(int n) {
        return GAP[Mth.clamp(n, 0, PULLS)];
    }

    /** 乗り上げてから進む長さ。術者の手前で止まる */
    public static double plow(double dist, float size) {
        return Mth.clamp(dist - 9.5 * size / SIZE - 2, 0, 10);
    }

    /** 最後の一引きから r tick 目の、的から舳先までの隔たり（負=的を越えて乗り上げた）。サーバーと見た目で同じ式を使う */
    public static double rush(double from, double r, double plow) {
        if (r <= HIT) return from * (1 - Math.pow(Mth.clamp(r / HIT, 0, 1), 2.3));
        double k = Mth.clamp((r - HIT) / (STOP - HIT), 0, 1);
        return -plow * (1 - Math.pow(1 - k, 2.6));
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.doton.kunibiki.follow", 0, 1, ctx -> {
            Hiki h = ctx.data(Hiki.class);
            if (h == null || h.rushing || h.pulls == 0 || h.now - h.beat < 4) return;
            h.good++;
            ctx.soundAt(ctx.eye(), "doton.kunibiki.hyoushi", 1.2F, 1F + 0.03F * h.pulls);
            if (h.pulls < PULLS) pull(ctx, h);
            else ctx.endChannel();
        });
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Hiki h = ctx.data(Hiki.class, Hiki::new);
        LivingEntity prey = ctx.target(REACH, 14);
        Vec3 want = prey != null ? ctx.groundOr(prey.position(), 1, 12) : ctx.aimGround(REACH), me = ctx.caster.position();
        Vec3 flat = want.subtract(me).multiply(1, 0, 1);
        h.fwd = flat.lengthSqr() < 1 ? ctx.forward() : flat.normalize();
        // 自分の足もとへは引かない。近い相手は舳先の裾で轢く
        h.at = flat.length() >= 12 ? want : ctx.groundOr(me.add(h.fwd.scale(12)).add(0, 1, 0), 3, 12);
        double gap = h.at.subtract(me).horizontalDistance(), room = Suzaku.headroom(ctx.level, h.at.add(0, 1, 0), 46) + 1;
        h.size = (float) (SIZE * Mth.clamp(room / 34, 0.30, 1));
        h.plow = plow(gap, h.size);
        CutGuard.offer(ctx, 150);
        ctx.anim("jutsu_kunibiki_nage");
        ctx.sound("doton.kunibiki.nageru", 2.0F, 1F);
        h.land = JutsuZone.make(ctx, "doton/kunibiki/misaki").cylinder(4, 5).scale(h.size).param(0).life(900).fade(56).onTick(z -> {
            if (!z.ending() && (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level())) z.finish();
        }).place(h.at);
        ctx.later(HOOK, () -> ctx.soundAt(ctx.eye().add(h.fwd.scale(14)), "doton.kunibiki.kakaru", 3F, 1F));
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Hiki h = ctx.data(Hiki.class);
        if (h == null || h.rushing) return;
        h.now = ctx.tick;
        if (h.now >= HOOK) h.gap += (goal(h.pulls) - h.gap) * 0.24;
        if (h.now < FIRST) return;
        if (h.pulls == 0) pull(ctx, h);
        else if (h.now - h.beat >= BEAT) {
            if (h.pulls < PULLS) pull(ctx, h);
            else ctx.endChannel();
        }
    }

    /** 一引き */
    private static void pull(JutsuContext ctx, Hiki h) {
        h.pulls++;
        h.beat = h.now;
        if (h.land != null) h.land.setParam(h.pulls);
        ctx.anim("jutsu_kunibiki_hiku");
        ctx.sound("doton.kunibiki.hiku", 1.8F, 0.94F + 0.025F * h.pulls);
        ctx.later(4, () -> {
            ctx.soundAt(ctx.eye().add(h.fwd.scale(16)), "doton.kunibiki.ugoku", 2.4F, 0.92F + 0.03F * h.pulls);
            // 地が沈み、足もとへ霧の波が寄せる
            for (LivingEntity e : ctx.enemies(h.at, 15)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 18, h.pulls > 3 ? 2 : 1, true, false, false), ctx.caster);
        });
        ctx.openFollowUp(5, 9);
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Hiki h = ctx.data(Hiki.class);
        if (h == null || h.rushing) return;
        h.rushing = true;
        if (ctx.aborted() || !ctx.caster.isAlive()) {
            if (h.land != null) h.land.finish();
            return;
        }
        h.share = 0.55F + 0.09F * h.pulls + 0.015F * h.good;
        if (h.now >= HOOK + 2) heave(ctx, h);
        else ctx.later(HOOK + 2 - h.now, () -> heave(ctx, h));
    }

    /** 最後の一引き。背負って引き落とす */
    private static void heave(JutsuContext ctx, Hiki h) {
        if (h.land == null || h.land.isRemoved()) return;
        double from = h.gap;
        CutGuard.offer(ctx, LEAVE + 40);
        h.land.setParam(100);
        ctx.anim("jutsu_kunibiki_seou");
        ctx.soundAt(ctx.eye().add(h.fwd.scale(8)), "doton.kunibiki.semaru", 3F, 1F);
        ctx.every(LEAVE + 1, r -> {
            if (h.land.isRemoved()) return;
            if (r == HIT) crash(ctx, h);
            if (r >= 6 && r <= STOP) sweep(ctx, h, rush(from, r + 1, h.plow));
            if (r > HIT && r <= HIT + 8) roll(ctx, h, r - HIT);
            if (r > HIT + 6 && r < KUI && r % 5 == 0) rocks(ctx, h);
            if (r == HIT + 12) ctx.soundAt(h.at.add(0, 6, 0), "doton.kunibiki.kuzure", 3F, 1F);
            if (r == KUI) {
                pose(ctx, "jutsu_kunibiki_musubu");
                ctx.sound("doton.kunibiki.kui", 2.2F, 1F);
            }
            if (r == KUI + 10 || r == KUI + 23) ctx.sound("doton.kunibiki.shimeru", 1.6F, r == KUI + 10 ? 1 : 0.9F);
            if (r == TIED) ctx.sound("doton.kunibiki.shizumaru", 2.0F, 1F);
            if (r == LEAVE) h.land.finish();
        });
    }

    private static void pose(JutsuContext ctx, String clip) {
        if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim(clip);
    }

    /** 岬の通る所。front=的から舳先までの隔たり */
    private static void sweep(JutsuContext ctx, Hiki h, double front) {
        double s = h.size / SIZE;
        Vec3 tip = h.at.add(h.fwd.scale(front)), side = new Vec3(-h.fwd.z, 0, h.fwd.x);
        for (LivingEntity e : ctx.enemies(tip.add(h.fwd.scale(12 * s)).add(0, 3, 0), 30 * s)) {
            Vec3 d = e.position().subtract(tip);
            double along = d.dot(h.fwd), off = d.dot(side), half = Math.min(14, 3.2 + Math.max(0, along + 2) * 1.0) * s;
            if (along < -2.6 || along > 34 * s || Math.abs(off) > half + 0.5 || d.y > 11 * s || d.y < -5) continue;
            Vec3 out = side.scale(Math.signum(off + 0.001) * 0.9).subtract(h.fwd.scale(0.75)).normalize();
            if (h.struck.add(e.getId())) {
                h.rolled.add(e.getId());
                Hit.of(ctx).share(0.80F * h.share).from(tip).dir(out).knockback(2.3).launch(0.85).heavy().hitstop(5).unblockable().apply(e);
            } else {
                // 舳先に乗せられて運ばれ、脇へ分けられる
                e.setDeltaMovement(e.getDeltaMovement().multiply(0.7, 1, 0.7).add(out.scale(0.34)).add(0, 0.05, 0));
                e.hurtMarked = true;
            }
        }
    }

    /** 舳先が陸に乗り上げる。地が割れ、両脇へ盛り上がる */
    private static void crash(JutsuContext ctx, Hiki h) {
        float s = h.size / SIZE;
        ctx.soundAt(h.at.add(0, 2, 0), "doton.kunibiki.shoutotsu", 5F, 1F);
        Terrain.by(ctx).clearPlants(h.at, 13 * s);
        Vec3 side = new Vec3(-h.fwd.z, 0, h.fwd.x), end = h.at.subtract(h.fwd.scale(h.plow + 1.5));
        if (end.distanceTo(ctx.caster.position()) < 4) return;
        // 舳先の掘った溝と、両脇の土手
        Terrain.by(ctx).noRim().lasting(300).debris(30, 0.8F).spreadSpeed(1.6).trench(h.at.add(h.fwd.scale(5)), end, 5.5 * s, 2.6);
        List<Terrain.Post> posts = new ArrayList<>();
        Set<BlockPos> used = new HashSet<>();
        for (double a = -h.plow - 1; a < 7; a += 0.9) for (int q = -1; q <= 1; q += 2) for (int w = 0; w < 3; w++) {
            double off = (3.7 + Math.max(0, a + h.plow) * 0.34) * s + w * 1.05 + ctx.random.nextDouble() * 0.7;
            Vec3 p = h.at.add(h.fwd.scale(a)).add(side.scale(q * off)), g = ctx.ground(p.add(0, 1.5, 0), 2, 4);
            int tall = w == 1 ? 2 + ctx.random.nextInt(2) : 1 + ctx.random.nextInt(2);
            if (g == null || Math.abs(g.y - h.at.y) > 4) continue;
            BlockPos b = BlockPos.containing(g.x, g.y - 0.5, g.z);
            if (used.add(b) && ctx.random.nextInt(5) > 0) posts.add(new Terrain.Post(b, tall, (int) ((7 - a) * 0.5)));
        }
        if (!posts.isEmpty()) Terrain.by(ctx).lasting(280).debris(0, 0).rise(2, 0).raise(posts, Terrain::ground);
    }

    /** めくれた大地が波になって、舳先の前と脇へ広がる */
    private static void roll(JutsuContext ctx, Hiki h, int i) {
        float s = h.size / SIZE;
        Vec3 tip = h.at.subtract(h.fwd.scale(h.plow * 0.5));
        double r = (6 + 1.3 * i) * s;
        for (LivingEntity e : ctx.enemies(tip.add(0, 1, 0), r)) {
            Vec3 d = e.position().subtract(tip).multiply(1, 0, 1);
            if (Math.abs(e.getY() - tip.y) > 4 || !Targets.lineOfSight(ctx.level, tip.add(0, 5 * s, 0), e) || !h.rolled.add(e.getId())) continue;
            Hit.of(ctx).share(0.42F * h.share).from(tip).dir(d.lengthSqr() < 0.1 ? h.fwd.scale(-1) : d.normalize()).knockback(1.3).launch(0.6).heavy().hitstop(3).apply(e);
        }
    }

    /** 崖が崩れて、岩が近くの敵へ落ちる */
    private static void rocks(JutsuContext ctx, Hiki h) {
        float s = h.size / SIZE;
        Vec3 tip = h.at.subtract(h.fwd.scale(h.plow));
        List<LivingEntity> near = ctx.enemies(tip.add(0, 1, 0), 10 * s);
        Vec3 at;
        if (near.isEmpty()) {
            double a = ctx.random.nextDouble() * Mth.TWO_PI;
            at = ctx.groundOr(tip.add(Math.cos(a) * 6 * s, 1, Math.sin(a) * 6 * s), 2, 6);
        } else at = near.get(ctx.random.nextInt(near.size())).position();
        Vec3 spot = at;
        ctx.fx("ochiru", spot).dir(h.fwd).scale(s).range(120).send();
        ctx.later(7, () -> {
            ctx.soundAt(spot, "doton.kunibiki.iwa", 1.4F, 0.9F + 0.2F * ctx.random.nextFloat());
            for (LivingEntity e : ctx.enemies(spot.add(0, 0.5, 0), 1.8)) Hit.of(ctx).share(0.09F * h.share).from(spot.add(0, 3, 0)).knockback(0.3).launch(0.2).hitstop(2).apply(e);
        });
    }
}
