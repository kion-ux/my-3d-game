package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.TempBlocks;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・地割れ: 掌から折れ線の亀裂が走り、大地が口を開ける。枝の亀裂は近くの敵を選んで伸びる。
 * 落ちた者は底に囚われ、2秒後に大地が閉じて押し潰し、上へ吐き出す。追撃で、いつでも閉じられる。
 * 開いている間は堀になり、地を行く敵の足を断つ。
 */
public final class Jiware extends Jutsu {
    /** 亀裂の長さ、開く幅の半分、深さ */
    public static final double LENGTH = 16, HALF = 1.5, DEPTH = 4;
    /** 枝の幅の半分と深さ */
    public static final double EDA_HALF = 0.65, EDA_DEPTH = 2.2;
    /** 亀裂が走る速さ（ブロック/tick）、開いてから閉じるまで、閉じ始めてから噛み合うまで */
    public static final double SPEED = 2;
    public static final int STAY = 46, SNAP = 2;
    /** 追撃で閉じられるようになるまで */
    private static final int EARLY = 14;

    public Jiware(Properties p) {
        super(p);
    }

    /** 亀裂1本。start は走り出す tick */
    private record Rift(List<Vec3> path, double half, int seed, int start) {
        /** 開いた所の中にいれば、道筋の上の近い点の番号。いなければ -1 */
        int holds(LivingEntity t, int now, double more) {
            int best = -1;
            double near = Double.MAX_VALUE;
            Vec3 p = t.position();
            for (int i = 0; i < path.size(); i++) {
                Vec3 q = path.get(i);
                double x = p.x - q.x, z = p.z - q.z, d = x * x + z * z;
                if (d < near && p.y < q.y + 1.1 && p.y > q.y - DEPTH - 2) {
                    near = d;
                    best = i;
                }
            }
            if (best < 0 || start + best / SPEED > now) return -1;
            double r = half * taper(best / (double) (path.size() - 1)) + more + t.getBbWidth() * 0.3;
            return near < r * r ? best : -1;
        }

        AABB box() {
            AABB b = new AABB(path.getFirst(), path.getFirst());
            for (Vec3 p : path) b = b.minmax(new AABB(p, p));
            return b.inflate(half + 1.5, DEPTH + 2, half + 1.5);
        }
    }

    private static final class Ware {
        final List<Rift> rifts = new ArrayList<>();
        final Set<Integer> fell = new HashSet<>();
        int now, shut = -1;
    }

    /** 両端の細り */
    public static double taper(double t) {
        return Math.min(1, Math.min(t, 1 - t) * 5 + 0.3);
    }

    /** 稲妻のように折れ曲がる道筋。種が同じなら、サーバーとクライアントで同じ形になる。崖や壁で途切れる */
    public static List<Vec3> path(Level level, Vec3 from, Vec3 to, int seed) {
        RandomSource r = RandomSource.create(seed * 341873128712L + 7);
        Vec3 flat = to.subtract(from).multiply(1, 0, 1);
        double len = flat.length(), y = from.y, big = Mth.clamp(len * 0.09, 0.35, 1.15);
        Vec3 f = flat.scale(1 / Math.max(len, 0.01)), s = new Vec3(-f.z, 0, f.x);
        List<Vec3> out = new ArrayList<>();
        double a = 0, b = 0, d0 = 0, d1 = 0;
        int side = r.nextBoolean() ? 1 : -1;
        int n = (int) Math.round(len);
        for (int i = 0; i <= n; i++) {
            double d = len * i / n;
            while (d >= d1 && d1 < len) {
                a = b;
                d0 = d1;
                d1 = Math.min(len, d1 + 1.6 + 1.6 * r.nextDouble());
                side = -side;
                b = d1 >= len ? 0 : side * big * (0.45 + 0.65 * r.nextDouble());
            }
            double off = Mth.lerp(Mth.clamp((d - d0) / Math.max(0.01, d1 - d0), 0, 1), a, b);
            Vec3 p = from.add(f.scale(d)).add(s.scale(off));
            double g = Targets.groundY(level, p.x, y + 0.2, p.z, 2, 4);
            if (Double.isNaN(g)) break;
            y = g;
            out.add(new Vec3(p.x, g, p.z));
        }
        return out;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(20, 12);
        Vec3 me = ctx.caster.position(), dir = prey != null ? prey.position().subtract(me).multiply(1, 0, 1) : ctx.forward();
        dir = dir.lengthSqr() < 0.5 ? ctx.forward() : dir.normalize();
        Vec3 from = ctx.groundOr(me.add(dir.scale(1.7)).add(0, 0.5, 0), 1.5, 3), to = from.add(dir.scale(LENGTH));
        int seed = ctx.random.nextInt(1 << 20);
        List<Vec3> path = path(ctx.level, from, to, seed);
        if (path.size() < 5) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.doton.jiware.noground"));
            return;
        }
        Ware w = ctx.data(Ware.class, Ware::new);
        Vec3 way = dir;
        ctx.later(2, () -> {
            ctx.sound("doton.jiware.sakeru", 1.6F, 1F);
            open(ctx, w, new Rift(path, HALF, seed, 0), from, to, DEPTH);
            branches(ctx, w, path, way);
            // 術者が倒れても、開いた大地は必ず閉じる
            ctx.detached(1, 1, STAY + SNAP + 14, i -> tick(ctx, w));
        });
        ctx.later(12, () -> { if (w.shut < 0) ctx.soundAt(path.get(path.size() / 2), "doton.jiware.unaru", 1.2F, 1F); });
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.doton.jiware.follow", EARLY, STAY - EARLY - 3, ctx -> {
            Ware w = ctx.data(Ware.class);
            if (w == null || w.shut >= 0) return;
            ctx.anim("cast_clap");
            ctx.later(3, () -> shut(ctx, w));
        });
    }

    private static void open(JutsuContext ctx, Ware w, Rift r, Vec3 from, Vec3 to, double depth) {
        w.rifts.add(r);
        ctx.fx("sakeru", from).target(to).params(r.seed, (float) r.half, (float) depth, STAY + 20 - r.start).range(96).send();
        Terrain.by(ctx).noRim().lasting(STAY + 40).debris(0, 0).spreadSpeed(SPEED).rift(r.path, r.half * 2, depth);
    }

    /** 枝: 本筋の両側へ。そばの敵がいれば、その足もとへ伸びる */
    private static void branches(JutsuContext ctx, Ware w, List<Vec3> path, Vec3 dir) {
        Set<Integer> chosen = new HashSet<>();
        Rift trunk = w.rifts.getFirst();
        for (int k = 0; k < 4; k++) {
            int i = 3 + k * 3;
            if (i >= path.size() - 1) break;
            Vec3 at = path.get(i), side = new Vec3(-dir.z, 0, dir.x).scale(k % 2 == 0 ? 1 : -1), to = null;
            for (LivingEntity e : ctx.enemies(at, 7)) {
                double off = e.position().subtract(at).dot(side), ahead = e.position().subtract(at).dot(dir);
                if (off < 1.6 || ahead < -1 || Math.abs(e.getY() - at.y) > 2.5 || trunk.holds(e, 99, 0) >= 0 || !chosen.add(e.getId())) continue;
                Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
                to = at.add(d.scale(1 + 1.4 / d.length()));
                break;
            }
            if (to == null) to = at.add(side.scale(2.6 + 2.2 * ctx.random.nextDouble())).add(dir.scale(1.6 + 1.8 * ctx.random.nextDouble()));
            Vec3 end = to;
            int seed = ctx.random.nextInt(1 << 20), start = (int) (i / SPEED) + 1;
            ctx.later(start, () -> {
                if (w.shut >= 0) return;
                List<Vec3> p = path(ctx.level, at.add(end.subtract(at).normalize().scale(0.6)).add(0, 0.3, 0), end, seed);
                if (p.size() >= 3) open(ctx, w, new Rift(p, EDA_HALF, seed, start), p.getFirst(), end, EDA_DEPTH);
            });
        }
    }

    private static void tick(JutsuContext ctx, Ware w) {
        int now = ++w.now;
        if (now == STAY) shut(ctx, w);
        if (w.shut >= 0) {
            if (now == w.shut + SNAP) bite(ctx, w);
            return;
        }
        if (!ctx.caster.isAlive()) return;
        for (Rift r : w.rifts) {
            for (LivingEntity t : Targets.box(ctx.caster, ctx.level, r.box())) {
                int i = r.holds(t, now, 0.1);
                if (i < 0 || t instanceof Player p && p.getAbilities().flying) continue;
                Vec3 q = r.path.get(i);
                if (w.fell.add(t.getId())) {
                    Hit.of(ctx).share(0.14F).from(q).knockback(0).hitstun(6).apply(t);
                    ctx.soundAt(t.position(), "doton.jiware.nomu", 1F, 1F);
                }
                // 底へ滑り落ち、縁へは戻れない
                Vec3 v = new Vec3((q.x - t.getX()) * 0.22, Math.min(t.getDeltaMovement().y, 0) - 0.10, (q.z - t.getZ()) * 0.22);
                if (!(t instanceof Player) || now % 4 == 0) {
                    t.setDeltaMovement(v);
                    t.hurtMarked = true;
                }
                t.resetFallDistance();
                if (now % 6 == 0) NkEffects.apply(t, NkEffects.BOUND, 12, ctx.caster);
            }
        }
    }

    private static void shut(JutsuContext ctx, Ware w) {
        if (w.shut >= 0) return;
        w.shut = w.now;
        ctx.closeFollowUp();
        for (Rift r : w.rifts) ctx.fx("tojiru", r.path.getFirst()).target(r.path.getLast()).params(r.seed).range(96).send();
        Vec3 mid = w.rifts.getFirst().path.get(w.rifts.getFirst().path.size() / 2);
        ctx.soundAt(mid, "doton.jiware.tojiru", 2.2F, 1F);
    }

    /** 噛み合う: 地面を戻し、中の者を押し潰して吐き出す */
    private static void bite(JutsuContext ctx, Ware w) {
        Set<Integer> done = new HashSet<>();
        for (Rift r : w.rifts) {
            for (LivingEntity t : ctx.caster.isAlive() ? Targets.box(ctx.caster, ctx.level, r.box()) : List.<LivingEntity>of()) {
                int i = r.holds(t, 999, 0.15);
                boolean in = i >= 0 && (w.fell.contains(t.getId()) || t.getY() < r.path.get(i).y - 0.4);
                if (!in) i = r.holds(t, 999, 1.3);
                if (i < 0 || !done.add(t.getId())) continue;
                Vec3 q = r.path.get(i);
                if (in && t.getY() < q.y) t.teleportTo(t.getX(), q.y + 0.1, t.getZ());
                t.removeEffect(NkEffects.BOUND);
                Hit h = Hit.of(ctx).from(q.subtract(0, 1.5, 0)).heavy();
                if (in) h.share(0.96F).knockback(0.25).launch(0.92).stagger(16).unblockable().apply(t);
                else h.share(0.32F).knockback(0.5).launch(0.36).hitstop(2).apply(t);
            }
            for (int i = 0; i < r.path.size(); i++) {
                Vec3 p = r.path.get(i);
                double h = r.half + 0.8;
                TempBlocks.restoreNow(ctx.level, new AABB(p.x - h, p.y - DEPTH - 2.5, p.z - h, p.x + h, p.y + 3, p.z + h));
            }
        }
    }
}
