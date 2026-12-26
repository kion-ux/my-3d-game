package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・山崩し: 背後の大地から、松も鳥居も載せたままの山をひとつ引き抜き、頭上を越えて敵の上へ叩き落とす。
 * 大地は波打ち、山はひと呼吸だけそこに聳え、割れて、山肌ごと崩れて押し寄せる。
 */
public final class Yamakuzushi extends Jutsu {
    private static final double REACH = 40;
    /** 山の大きさ。模型の1が何ブロックか */
    public static final float SIZE = 0.86F;
    /** 発動からの tick: 頂が地を破る / 抜け切る / 的の上に着く / 落ち始める / 着地 / 割れて崩れ始める / 崩れ終わる / 沈み切る */
    public static final int BREAK = 4, FREE = 30, OVER = 50, DROP = 60, HIT = 68, SLIDE = 88, REST = 128, GONE = 236;
    /** 的の上で待つ高さ（根の付け根から地面まで） */
    public static final double HIGH = 22;
    /** 術者の背から、山が生える所まで */
    public static final double BEHIND = 13;

    public Yamakuzushi(Properties p) {
        super(p);
    }

    /** 山の通り道。サーバーと見た目で同じ式を使う */
    public record Michi(Vec3 at, Vec3 fwd, Vec3 me, Vec3 src, float size, double high) {
        /** param に向きと隔たりを詰める: 度×1000 ＋ 隔たり×10 */
        static float pack(Vec3 fwd, double gap) {
            int deg = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(fwd.z, fwd.x))), 360);
            return deg * 1000 + (int) Math.min(999, Math.round(gap * 10));
        }

        /** meY / srcY は術者と、山の生える所の地面の高さ */
        public static Michi of(Vec3 at, float param, float size, double meY, double srcY) {
            int v = (int) param;
            double a = Math.toRadians(v / 1000), gap = (v % 1000) / 10.0;
            Vec3 f = new Vec3(Math.cos(a), 0, Math.sin(a)), m = at.subtract(f.scale(gap)), s = m.subtract(f.scale(BEHIND));
            return new Michi(at, f, new Vec3(m.x, meY, m.z), new Vec3(s.x, srcY, s.z), size, HIGH * Math.min(1, size / SIZE * 1.1));
        }

        /** 山の根元（草の縁の高さ）の中心 */
        public Vec3 where(double t) {
            double deep = -19.5 * size;
            if (t < FREE) {
                // 三度に分けて引き抜く。最後がいちばん大きい
                double k = Mth.clamp(t / FREE, 0, 1), y = 0.20 * step(k, 0, 0.26) + 0.30 * step(k, 0.24, 0.55) + 0.50 * step(k, 0.52, 1);
                return src.add(0, Mth.lerp(y, deep + 5 * size, 10.5 * size), 0);
            }
            Vec3 a = src.add(0, 10.5 * size, 0), top = at.add(0, high, 0);
            if (t < OVER) {
                double k = (t - FREE) / (OVER - FREE);
                k = k * k * (3 - 2 * k);
                Vec3 mid = me.add(0, Math.max(high, 10.5 * size) + 4 * size, 0);
                return a.lerp(mid, k).lerp(mid.lerp(top, k), k);
            }
            if (t < DROP) return top.add(0, 0.25 * Math.sin((t - OVER) * 0.5) + 2.2 * size * Math.pow(Math.max(0, (t - DROP + 5) / 5), 2), 0);
            if (t < HIT) return top.add(0, 2.2 * size, 0).lerp(at.subtract(0, 0.5 * size, 0), Math.pow((t - DROP) / (HIT - DROP), 2.1));
            double s = t - HIT;
            return at.add(0, (-0.5 - 0.55 * Math.exp(-s * 0.35) * Math.cos(s * 1.1)) * size, 0);
        }

        private static double step(double k, double from, double to) {
            double x = Mth.clamp((k - from) / (to - from), 0, 1);
            return 1 - Math.pow(1 - x, 3);
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(REACH, 14);
        Vec3 want = prey != null ? ctx.groundOr(prey.position(), 1, 12) : ctx.aimGround(REACH), me = ctx.caster.position();
        Vec3 flat = want.subtract(me).multiply(1, 0, 1), fwd = flat.lengthSqr() < 1 ? ctx.forward() : flat.normalize();
        // 自分の足もとには落とさない。近い相手も山の裾に入る
        Vec3 at = flat.length() >= 13 ? want : ctx.groundOr(me.add(fwd.scale(13)).add(0, 1, 0), 3, 12);
        if (!Targets.clear(ctx.level, me.add(0, 1.6, 0), at.add(0, 1.6, 0), ctx.caster)) at = want;
        double room = Suzaku.headroom(ctx.level, at.add(0, 1, 0), 46) + 1;
        float size = (float) (SIZE * Mth.clamp(room / 40, 0.34, 1)), s = size / SIZE;
        double gap = at.subtract(me).horizontalDistance();
        float param = Michi.pack(fwd, gap);
        Vec3 back = me.subtract(fwd.scale(BEHIND));
        double srcY = Targets.groundY(ctx.level, back.x, me.y + 0.5, back.z, 3, 8);
        boolean solid = !Double.isNaN(srcY);
        Michi way = Michi.of(at, param, size, me.y, solid ? srcY : me.y);
        Vec3 goal = at;
        CutGuard.offer(ctx, HIT + 66);
        ctx.soundAt(way.src().add(0, 3, 0), "doton.yamakuzushi.nuku", 4F, 1F);
        ctx.later(3, () -> pose(ctx, "yama_ageru"));
        ctx.later(BREAK, () -> {
            for (LivingEntity e : ctx.enemies(way.src(), 8 * s)) Hit.of(ctx).share(0.25F).from(way.src()).knockback(1.4).launch(0.7).heavy().apply(e);
            if (solid) Terrain.by(ctx).noRim().debris(34, 0.75F).spreadSpeed(1.4).lasting(GONE + 40).crater(way.src(), 7.4 * s, 5 * s);
        });
        ctx.later(OVER + 2, () -> ctx.soundAt(ctx.eye().lerp(goal.add(0, 8, 0), 0.4), "doton.yamakuzushi.suzu", 3F, 1F));
        ctx.later(DROP - 5, () -> pose(ctx, "yama_otoshi"));
        ctx.later(DROP - 1, () -> ctx.soundAt(goal.add(0, 9, 0), "doton.yamakuzushi.ochiru", 4F, 1F));
        Set<Integer> hit = new HashSet<>(), swept = new HashSet<>();
        JutsuZone.make(ctx, "doton/yamakuzushi/yama").cylinder(4, 5).scale(size).param(param).life(GONE).fade(24).onTick(z -> {
            int t = z.age();
            if (t < DROP && (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level())) {
                z.finish();
                return;
            }
            if (z.ending()) return;
            if (t >= OVER - 6 && t < HIT && t % 4 == 0) shade(ctx, goal, s);
            if (t == HIT) strike(ctx, goal, way.fwd(), s, hit);
            if (t > HIT && t <= HIT + 7) ripple(ctx, goal, way.fwd(), s, t - HIT, hit);
            if (t == SLIDE - 4) ctx.soundAt(goal.add(0, 5, 0), "doton.yamakuzushi.kuzureru", 4F, 1F);
            if (t >= SLIDE && t < SLIDE + 26) slide(ctx, goal, way, s, t - SLIDE, swept);
        }).place(at);
    }

    /** 山から離れる向き。真下の者は前へ */
    private static Vec3 away(Vec3 at, LivingEntity e, Vec3 fwd) {
        Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
        return d.lengthSqr() < 0.25 ? fwd : d.normalize();
    }

    private static void pose(JutsuContext ctx, String clip) {
        if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim(clip);
    }

    /** 山の影に入った者は、空気の重みで足が鈍る */
    private static void shade(JutsuContext ctx, Vec3 at, float s) {
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 9 * s)) {
            if (!Targets.lineOfSight(ctx.level, at.add(0, 2, 0), e)) continue;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 2, true, false, false), ctx.caster);
        }
    }

    /** 山が大地を打つ */
    private static void strike(JutsuContext ctx, Vec3 at, Vec3 fwd, float s, Set<Integer> done) {
        ctx.soundAt(at.add(0, 2, 0), "doton.yamakuzushi.shoutotsu", 5F, 1F);
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 8.6 * s)) {
            done.add(e.getId());
            // 裾の外へ押し出す。山の中には残さない
            Hit.of(ctx).share(0.78F).from(at).dir(away(at, e, fwd)).knockback(2.1).launch(0.62).heavy().hitstop(6).unblockable().apply(e);
        }
        Terrain.by(ctx).clearPlants(at, 14 * s);
        // 着いた所から放射に走る地割れ
        if (s > 0.6F) {
            double turn = ctx.random.nextDouble() * Math.PI;
            for (int i = 0; i < 6; i++) {
                double a = turn + i * Math.PI / 3 + (ctx.random.nextDouble() - 0.5) * 0.5;
                Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
                List<Vec3> p = Jiware.path(ctx.level, at.add(d.scale(6.4)).add(0, 0.5, 0), at.add(d.scale(11.5 + 5 * ctx.random.nextDouble())), ctx.random.nextInt(1 << 20));
                if (p.size() > 3 && p.getFirst().distanceTo(ctx.caster.position()) > 3 && p.getLast().distanceTo(ctx.caster.position()) > 4) Terrain.by(ctx).noRim().lasting(GONE - HIT + 60).debris(0, 0).spreadSpeed(2.4).rift(p, 1.5, 1.7);
            }
        }
        // 山の芯。見た目の山の内に隠れた土の塊で、上に立てる
        List<Terrain.Post> posts = new ArrayList<>();
        int r = Mth.ceil(5.4 * s);
        BlockPos c = BlockPos.containing(at);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double q = Math.sqrt(x * x + z * z) / (5.4 * s);
            if (q > 1) continue;
            Vec3 g = ctx.ground(Vec3.atBottomCenterOf(c.offset(x, 1, z)), 2, 3);
            if (g == null) continue;
            int h = (int) Math.round(4.2 * s * (1 - q * q));
            if (h > 0) posts.add(new Terrain.Post(BlockPos.containing(g.x, g.y - 0.5, g.z), h, 0));
        }
        if (!posts.isEmpty()) Terrain.by(ctx).lasting(GONE - HIT - 22).debris(0, 0).rise(2, 0).raise(posts, Terrain::ground);
    }

    /** 大地を走る波。離れるほど弱い */
    private static void ripple(JutsuContext ctx, Vec3 at, Vec3 fwd, float s, int i, Set<Integer> done) {
        double r = (8.6 + 1.5 * i) * s;
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), r)) {
            if (done.contains(e.getId()) || e.getY() > at.y + 3 || !Targets.lineOfSight(ctx.level, at.add(0, 6 * s, 0), e)) continue;
            done.add(e.getId());
            Hit.of(ctx).share(0.42F - 0.03F * i).from(at).dir(away(at, e, fwd)).knockback(0.9).launch(0.55).heavy().hitstop(2).apply(e);
        }
    }

    /** 山肌が崩れて押し寄せる。術者の側へは流れない */
    private static void slide(JutsuContext ctx, Vec3 at, Michi way, float s, int i, Set<Integer> done) {
        double front = (7 + 14 * (1 - Math.pow(1 - i / 26.0, 1.7))) * s;
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), front + 0.8)) {
            Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
            double far = d.length();
            if (far < front - 5.5 || Math.abs(e.getY() - at.y) > 4 || d.scale(1 / Math.max(0.1, far)).dot(way.fwd()) < -0.72) continue;
            if (!Targets.lineOfSight(ctx.level, at.add(0, 6 * s, 0), e)) continue;
            Vec3 out = away(at, e, way.fwd());
            if (done.add(e.getId())) Hit.of(ctx).share(0.40F).from(at).dir(out).knockback(1.5).launch(0.45).heavy().hitstop(3).apply(e);
            else if (i % 2 == 0) {
                // 流れに呑まれて運ばれる
                e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(out.scale(0.30)).add(0, 0.05, 0));
                e.hurtMarked = true;
            }
        }
    }
}
