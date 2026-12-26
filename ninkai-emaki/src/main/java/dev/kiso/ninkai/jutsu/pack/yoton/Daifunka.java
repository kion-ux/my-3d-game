package dev.kiso.ninkai.jutsu.pack.yoton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.TempBlocks;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 熔遁・大噴火: 地の底へ呼びかけ、三度のうねりで火山をひとつ産ませる。
 * 頂が開けば十五秒、火の柱・火山弾・谷を下る熔岩の川・黒い噴煙の中の雷が続き、やがて冷えて自らの内へ崩れ、灰の雪が積もる。
 * 熔遁でただ一つ、戦場そのものを作り替える術。山は踏み越えられない壁になり、川は地形に沿って敵の逃げ道を塞ぐ。
 */
public final class Daifunka extends Jutsu {
    /** 三度のうねり / 静けさ / 頂が開く / 噴火が細る / 崩れ始める / 灰だけが残る（tick）。見た目もこの値を使う */
    public static final int[] HEAVE = {4, 20, 38};
    public static final int QUIET = 57, ERUPT = 72, COOL = 372, FALL = 396, GONE = 462;
    /** うねりごとの高さの割合 */
    public static final float[] LEVEL = {0, 0.27F, 0.56F, 1};
    /** 山の裾の半径・高さ・火口の半径（tools/fx/yoton.py の kazan と同じ） */
    public static final float R = 22, H = 15, RIM = 3;
    /** 熔岩の下る谷の向き（術者の側から右回りの度）と、流れ出す時・麓に届く時（ERUPT から） */
    private static final int[] GULLY = {38, -42, 100, -112, 172};
    public static final int KAWA = 24, FOOT = 40;
    /** 目の前を掠める火山弾: 飛び出す時（ERUPT から）と飛ぶ長さ */
    public static final int SHOW = 30, FLY = 34;
    private static final double REACH = 40;

    public Daifunka(Properties p) {
        super(p);
    }

    /** 山の素の輪郭 */
    public static double cone(double r) {
        return H * Math.pow(Mth.clamp((R - r) / (R - RIM), 0, 1), 1.9);
    }

    /** 山の育ち具合 0..1。うねりごとに行き過ぎて、重く戻る */
    public static double grow(double t) {
        double y = 0;
        for (int i = 0; i < 3; i++) {
            double k = Mth.clamp((t - HEAVE[i]) / 9.0, 0, 1) - 1;
            y += (LEVEL[i + 1] - LEVEL[i]) * (1 + 2.3 * k * k * k + 1.3 * k * k);
        }
        return y;
    }

    public static int gullies() {
        return GULLY.length;
    }

    /** 谷筋 i の、中心から r の所の向き（術者の側 = 0、ラジアン） */
    public static double gully(int i, double r) {
        return Math.toRadians(GULLY[i]) + 0.10 * Math.sin(r * 0.35 + GULLY[i]);
    }

    /** 谷筋の点。back = 山から術者への水平な向き */
    public static Vec3 gullyAt(Vec3 at, Vec3 back, int i, double r, float s) {
        double a = gully(i, r) + Math.atan2(back.x, back.z);
        return at.add(Math.sin(a) * r * s, 0, Math.cos(a) * r * s);
    }

    /** 川の生まれる時 */
    public static int kawa(int i) {
        return ERUPT + KAWA + 9 * i;
    }

    /** 山の麓を流れる熔岩。術者の足元だけは避けて通る */
    public static Nagare field(net.minecraft.world.level.Level level, Vec3 at, Vec3 me, float s) {
        Nagare.Ground land = Nagare.on(level);
        Nagare f = new Nagare(at.x, at.z, Mth.ceil(R * s) + 14, (x, z, near) -> {
            double dx = x + 0.5 - at.x, dz = z + 0.5 - at.z, mx = x + 0.5 - me.x, mz = z + 0.5 - me.z;
            return dx * dx + dz * dz < Mth.square((R - 3.5) * s) || mx * mx + mz * mz < 12 ? Double.POSITIVE_INFINITY : land.at(x, z, near);
        });
        f.cooling = 0.8F;
        return f;
    }

    /** 川を1tick進める。サーバーとクライアントで同じ回数だけ呼ぶ */
    public static void flow(Nagare f, Vec3 at, Vec3 back, float s, int t) {
        if (t < ERUPT + KAWA) return;
        for (int i = 0; i < GULLY.length; i++) {
            int age = t - kawa(i) - FOOT;
            if (age < 0 || t > COOL - 40) continue;
            // 脈を打って押し寄せる
            float pulse = 0.22F + 0.16F * Mth.sin(age * 0.09F + i * 2);
            Vec3 a = gullyAt(at, back, i, R - 2.6, s), out = a.subtract(at).multiply(1, 0, 1).normalize();
            f.pour(a.x, at.y + 1, a.z, pulse, out.x * 0.35, out.z * 0.35);
        }
        f.step();
    }

    /** 目の前を掠める弾の落ちる所 */
    public static Vec3 show(Vec3 at, Vec3 back, float s) {
        Vec3 side = new Vec3(-back.z, 0, back.x);
        return at.add(back.scale(16 * s)).add(side.scale(24 * s));
    }

    /** 弾の弧の高さ */
    public static float high(Vec3 from, Vec3 to) {
        return (float) (7 + 0.34 * from.subtract(to).horizontalDistance());
    }

    /** 弾の通り道。k = 0..1 */
    public static Vec3 arc(Vec3 from, Vec3 to, double k) {
        return Dan.arc(from, to, high(from, to), k);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(REACH, 14);
        Vec3 me = ctx.caster.position(), want = prey != null ? ctx.groundOr(prey.position(), 1, 12) : ctx.aimGround(REACH);
        Vec3 flat = want.subtract(me).multiply(1, 0, 1), fwd = flat.lengthSqr() < 1 ? ctx.forward() : flat.normalize();
        // 天井が低ければ、その分だけ小さな山になる。屋根のすぐ上が空なら突き破る
        double room = Suzaku.headroom(ctx.level, want.add(0, 1, 0), 60) + 1;
        boolean roof = room < 60, thin = roof && ctx.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(want.x), Mth.floor(want.z)) - (want.y + room) < 8;
        float s = roof && !thin ? (float) Mth.clamp(room / 30, 0.36, 1) : 1;
        // 自分の足の下では産まない。近い相手は斜面の上に載る
        double gap = Math.max(flat.length(), (R + 1.5) * s);
        Vec3 at = ctx.groundOr(me.add(fwd.scale(gap)).add(0, want.y - me.y + 1, 0), 4, 14), back = fwd.scale(-1);
        CutGuard.offer(ctx, ERUPT + 150);
        ctx.soundAt(at.add(0, 2, 0), "yoton.daifunka.yobu", 3F, 1F);
        for (int i = 0; i < 3; i++) {
            int n = i;
            ctx.later(HEAVE[i], () -> heave(ctx, at, back, s, n));
        }
        ctx.later(2, () -> pose(ctx, "funka_osu"));
        ctx.later(ERUPT - 13, () -> pose(ctx, "funka_tatsu"));
        ctx.later(ERUPT - 1, () -> ctx.soundAt(at.add(0, H * s, 0), "yoton.daifunka.funka", 6F, 1F));
        if (thin) ctx.later(ERUPT - 1, () -> Terrain.by(ctx).strength(30).debris(20, 0.7F).blast(at.add(0, room, 0), 5));
        Nagare field = field(ctx.level, at, me, s);
        JutsuZone.make(ctx, "yoton/daifunka/yama").cylinder(4, 5).scale(s).param((float) room).life(GONE).fade(8).onTick(z -> {
            int t = z.age();
            if (t < COOL && (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level())) {
                // 術者を失えば、山はその場で崩れる
                TempBlocks.restoreNow(ctx.level, new AABB(at, at).inflate(14 * s, 20, 14 * s));
                z.finish();
                return;
            }
            if (z.ending()) return;
            if (t == ERUPT) erupt(ctx, at, back, s);
            if (t > ERUPT + 6 && t < COOL - 10) {
                int q = t - ERUPT;
                if (q == SHOW) bomb(ctx, at, back, s, show(at, back, s), FLY, 1.5F);
                else if (q % 13 == 0) bomb(ctx, at, back, s, aim(ctx, at, me, prey, s, q / 13), 26 + ctx.random.nextInt(9), 0.8F + 0.7F * ctx.random.nextFloat());
                if (q % 60 == 10) ctx.soundAt(at.add(0, (H + 12) * s, 0), "yoton.daifunka.kaminari", 4F, 0.9F + 0.2F * ctx.random.nextFloat());
            }
            if (t > HEAVE[0] + 9 && t < COOL) slide(ctx, at, s, t);
            flow(field, at, back, s, t);
            if (t > ERUPT + KAWA + 10 && t < COOL && t % 5 == 0) burn(ctx, at, back, s, field, t);
            if (t == COOL - 6) ctx.soundAt(at.add(0, H * s, 0), "yoton.daifunka.hieru", 4F, 1F);
            if (t == FALL) {
                ctx.soundAt(at.add(0, 4, 0), "yoton.daifunka.kuzureru", 5F, 1F);
                Terrain.by(ctx).lasting(260).spreadSpeed(1).cover(at, 25 * s, Terrain.ASH);
            }
        }).place(at);
    }

    private static void pose(JutsuContext ctx, String clip) {
        if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim(clip);
    }

    /** 大地がせり上がる。載っている者は斜面を転げ落ちる */
    private static void heave(JutsuContext ctx, Vec3 at, Vec3 back, float s, int n) {
        ctx.soundAt(at.add(0, 3, 0), "yoton.daifunka.uneri", 4F, 1.06F - 0.09F * n);
        if (n == 0) {
            Terrain.by(ctx).lasting(GONE + 40).clearPlants(at, R * s);
            Terrain.by(ctx).lasting(GONE + 40).spreadSpeed(2).surface(at, 18 * s, Terrain.SCORCHED);
        }
        double wide = R * s * (0.62 + 0.13 * n);
        for (LivingEntity e : ctx.enemies(at.add(0, 2, 0), wide)) {
            Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
            Vec3 out = d.lengthSqr() < 0.3 ? back : d.normalize();
            // 術者の膝元までは転がさない
            boolean near = e.distanceToSqr(ctx.caster) < 100;
            Hit.of(ctx).share(n == 2 ? 0.20F : 0.14F).from(at).dir(out).knockback(near ? 0.15 : 0.5 + 0.25 * n).launch(0.62 + 0.14 * n).fire(30).heavy().hitstop(3).apply(e);
        }
        // 山の芯。見た目の殻の内に隠れた黒い岩で、踏み越えられず、弾も遮る
        List<Terrain.Post> posts = new ArrayList<>();
        double r = 13.5 * s;
        BlockPos c = BlockPos.containing(at);
        for (int x = -Mth.ceil(r); x <= r; x++) {
            for (int z = -Mth.ceil(r); z <= r; z++) {
                double q = Math.sqrt(x * x + z * z);
                if (q > r) continue;
                Vec3 g = ctx.ground(Vec3.atBottomCenterOf(c.offset(x, 0, z)).add(0, n == 0 ? 2 : cone(q / s) * s * LEVEL[n] + 1, 0), 0, 7 + cone(q / s) * s * LEVEL[n]);
                if (g == null) continue;
                int h = (int) Math.floor(at.y + (cone(Math.max(q / s, 3.2)) * LEVEL[n + 1] - 1.2) * s - g.y);
                if (h > 0) posts.add(new Terrain.Post(BlockPos.containing(g.x, g.y - 0.5, g.z), h, 0));
            }
        }
        if (!posts.isEmpty()) Terrain.by(ctx).lasting(FALL + 12 - HEAVE[n]).debris(0, 0).rise(8, 0).raise(posts, (l, base, i, h) -> (i + base.getX() * 3 + base.getZ() * 5) % 4 == 0 ? Blocks.SMOOTH_BASALT.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState());
    }

    /** 灼けた斜面には留まれない。載った者は裾へ滑り落ちる */
    private static void slide(JutsuContext ctx, Vec3 at, float s, int t) {
        double k = grow(t);
        for (LivingEntity e : ctx.enemies(at.add(0, 2, 0), 15 * s)) {
            Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
            double r = d.length();
            if (r < 0.3 || r > 14.5 * s || !e.onGround() || e.getY() > at.y + (cone(r / s) * k + 2.5) * s) continue;
            e.setDeltaMovement(e.getDeltaMovement().multiply(0.8, 1, 0.8).add(d.scale(0.16 / r)));
            e.hurtMarked = true;
        }
    }

    /** 頂が開く。衝撃が斜面を駆け下りる */
    private static void erupt(JutsuContext ctx, Vec3 at, Vec3 back, float s) {
        Vec3 top = at.add(0, H * s, 0);
        List<Integer> done = new ArrayList<>();
        ctx.every(8, 1, i -> {
            double r = (8 + 3.4 * i) * s;
            for (LivingEntity e : ctx.enemies(at.add(0, 2, 0), r)) {
                if (done.contains(e.getId())) continue;
                done.add(e.getId());
                Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
                Hit.of(ctx).share(0.48F - 0.03F * i).from(top).dir(d.lengthSqr() < 0.3 ? back : d.normalize()).knockback(1.5 - 0.1 * i).launch(0.8 - 0.05 * i).fire(120).heavy().hitstop(5).unblockable().apply(e);
            }
        });
        Terrain.by(ctx).clearPlants(at, 26 * s);
    }

    /** 弾の落とし所。二つに一つは敵を追い、残りは裾野へ散る */
    private static Vec3 aim(JutsuContext ctx, Vec3 at, Vec3 me, LivingEntity prey, float s, int n) {
        List<LivingEntity> foes = ctx.enemies(at.add(0, 2, 0), 36 * s);
        if (n % 2 == 0 && !foes.isEmpty()) {
            LivingEntity e = prey != null && prey.isAlive() && n % 4 == 0 && foes.contains(prey) ? prey : foes.get(ctx.random.nextInt(foes.size()));
            return e.position().add(e.getDeltaMovement().multiply(10, 0, 10));
        }
        double a = n * 2.4 + ctx.random.nextDouble() * 0.7, r = (17 + 15 * ctx.random.nextDouble()) * s;
        Vec3 p = at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        return p.distanceTo(ctx.caster.position()) < 6 ? p.add(p.subtract(ctx.caster.position()).multiply(1, 0, 1).normalize().scale(7)) : p;
    }

    private static void bomb(JutsuContext ctx, Vec3 at, Vec3 back, float s, Vec3 to, int fly, float big) {
        Vec3 g = ctx.ground(to.add(0, 3, 0), 12, 22);
        if (g == null) return;
        Vec3 top = at.add(0, (H + 0.5) * s, 0);
        ctx.soundAt(top, "yoton.daifunka.dan", 2.2F, 0.9F + 0.2F * ctx.random.nextFloat());
        Dan.hurl(ctx, top, g, high(top, g), fly, big, () -> {
            ctx.soundAt(g, "yoton.daifunka.chakudan", 2.6F, 1.1F - 0.16F * big + 0.1F * ctx.random.nextFloat());
            for (LivingEntity e : ctx.enemies(g.add(0, 0.8, 0), 2.3 + 0.9 * big)) {
                if (!Targets.lineOfSight(ctx.level, g.add(0, 1.4, 0), e)) continue;
                Hit.of(ctx).share(0.17F).from(g).knockback(0.7).launch(0.45).fire(80).heavy().hitstop(3).apply(e);
            }
            Terrain t = Terrain.by(ctx).lasting(700);
            t.clearPlants(g, 3);
            if (g.distanceTo(ctx.caster.position()) > 4) Terrain.by(ctx).lasting(700).lining(Terrain.MOLTEN).debris(10, 0.5F).crater(g, 1.5 + 0.8 * big, 1.0 + 0.3 * big);
        });
    }

    /** 川に足を取られた者を焼く */
    private static void burn(JutsuContext ctx, Vec3 at, Vec3 back, float s, Nagare f, int t) {
        for (LivingEntity e : ctx.enemies(at.add(0, 2, 0), (R + 14) * s)) {
            double y = f.surface(e.getX(), e.getZ());
            boolean in = !Double.isNaN(y) && e.getY() < y + 0.35 && f.heat[f.cell(e.getX(), e.getZ())] > 0.2F;
            if (!in) {
                Vec3 d = e.position().subtract(at);
                double r = d.horizontalDistance() / s;
                if (r > 2 && r < R && e.getY() < at.y + cone(r) * s + 1.2) {
                    for (int i = 0; i < GULLY.length && !in; i++) in = t > kawa(i) + FOOT * r / R && gullyAt(at, back, i, r, s).subtract(e.position()).horizontalDistance() < 1.6 * s;
                }
            }
            if (!in) continue;
            Hit.of(ctx).share(0.045F).every("daifunka_kawa", 10).from(at).knockback(0).fire(60).silent().noCombo().apply(e);
            e.setDeltaMovement(e.getDeltaMovement().multiply(0.45, 1, 0.45));
            e.hurtMarked = true;
        }
    }
}
