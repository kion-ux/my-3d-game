package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・将棋倒し: 術者の足もとから敵を巻く渦の列に、だんだん大きくなる石の駒が立ち、最初の一枚を押すと端から順に倒れていく。
 * 立っている駒は壁になる。倒れた駒は、その長さの分だけ下敷きにする。最後の「王」だけは一度ぐらついて止まり、間をおいて真ん中へ倒れる。
 * 使いどころ: 群れを囲い込んでから潰す。渦の隙間を縫えば逃げられる。
 */
public final class Shougidaoshi extends Jutsu {
    private static final double REACH = 32;
    /** 駒が立ち終わる / 術者が押す / 王がぐらつく間 / 王が倒れるのにかかる / 倒れた駒が残る tick */
    public static final int PUSH = 24, TEETER = 14, TOPPLE = 8, REST = 70, FADE = 26;

    public Shougidaoshi(Properties p) {
        super(p);
    }

    /** 駒ひとつ。to=倒れる向き kind=0歩 1香 2桂 3銀 4金 5角 6飛 7王、rise=立つ tick、fall=倒れ始める tick、time=倒れきるまで */
    public record Koma(Vec3 at, Vec3 to, float tall, int kind, int rise, float fall, float time) {}

    /** 駒の並び。サーバーと見た目で同じ物を組み立てる */
    public static final class Narabi {
        public final List<Koma> all = new ArrayList<>();
        /** 王が倒れ始める / 地を打つ / 消え始める */
        public final int king, end, leave;

        private Narabi(Level level, Vec3 at, float yaw, float dist, float size) {
            Vec3 me = Vec3.directionFromRotation(0, yaw), side = new Vec3(-me.z, 0, me.x);
            // 道: 術者の前から渦の外の縁へ真っすぐ、そこから巻いて中へ
            List<Vec3> way = new ArrayList<>();
            double d0 = Math.max(4.5, dist - 2.2), rim = Math.min(10.5 * size, d0), a0 = Math.acos(Mth.clamp(rim / d0, 0, 1));
            Vec3 start = me.scale(-d0);
            Vec3 enter = me.scale(-Math.cos(a0) * rim).add(side.scale(Math.sin(a0) * rim));
            double line = enter.distanceTo(start);
            for (double s = 0; s < line; s += 0.25) way.add(start.lerp(enter, s / line));
            double in = 4.4 * size, turn = Math.PI * 2 * (rim > 8 * size ? 1.45 : 1.15);
            for (double t = 0; t <= 1; ) {
                double r = Mth.lerp(Math.pow(t, 0.85), rim, in), a = a0 + turn * t;
                way.add(me.scale(-Math.cos(a) * r).add(side.scale(Math.sin(a) * r)));
                t += 0.25 / (turn * r);
            }
            // 置く: 大きくなるほど間を空ける
            double total = way.size() * 0.25, s = 0;
            List<double[]> put = new ArrayList<>();
            while (s < total - 1.2 * size && put.size() < 38) {
                float tall = tall(s / total) * size;
                put.add(new double[] {s, tall});
                s += tall * 0.60;
            }
            int n = put.size();
            float fall = PUSH + 1;
            for (int i = 0; i < n; i++) {
                double[] q = put.get(i);
                int k = Math.min(way.size() - 1, (int) (q[0] * 4)), k2 = Math.min(way.size() - 1, k + 6);
                Vec3 w = way.get(k), to = k2 == k ? way.get(k).subtract(way.get(k - 2)) : way.get(k2).subtract(w);
                float u = i / (float) Math.max(1, n - 1), tall = (float) q[1];
                int kind = Math.min(6, (int) (u * 7));
                Koma m = koma(level, at, w, to.normalize(), tall, kind, 3 + Math.round(17F * i / n), fall, 4 + tall * 0.5F);
                if (m != null) all.add(m);
                // 「カタ、カタ、カタカタカタ…」と詰まっていく
                fall += Mth.lerp((float) Math.pow(u, 0.6), 3.6F, 0.8F);
            }
            // 王。渦の終わりから真ん中へ倒れる
            Vec3 last = way.get(way.size() - 1), out = last.normalize().scale(4.6 * size), k = new Vec3(out.x, 0, out.z);
            float t0 = (float) Math.ceil(fall + 2);
            Koma oh = koma(level, at, k, k.scale(-1).normalize(), 9.2F * size, 7, 22, t0 + TEETER, TOPPLE);
            if (oh != null) all.add(oh);
            king = (int) t0 + TEETER;
            end = king + TOPPLE;
            leave = end + REST;
        }

        private static float tall(double u) {
            return (float) (2.7 + 4.3 * Math.pow(Mth.clamp(u, 0, 1), 1.2));
        }

        private static Koma koma(Level level, Vec3 at, Vec3 off, Vec3 to, float tall, int kind, int rise, float fall, float time) {
            Vec3 p = at.add(off);
            double g = Targets.groundY(level, p.x, at.y + 1.5, p.z, 3, 6);
            return Double.isNaN(g) ? null : new Koma(new Vec3(p.x, g, p.z), to, tall, kind, rise, fall, time);
        }

        /** 倒れ具合 0=立つ 1=寝る。始めはゆっくり、終わりに速い。次の駒に乗り掛かるので真横までは倒れない */
        public static float lean(Koma k, float t) {
            float q = Mth.clamp((t - k.fall) / k.time, 0, 1);
            return q * q * (0.35F + 0.65F * q);
        }

        /** 王のぐらつき（度）。押されて傾ぎ、戻り、また傾ぎ……まっすぐ止まる */
        public static float teeter(float t) {
            if (t <= 0 || t >= TEETER) return 0;
            float k = 1 - t / (TEETER - 4F);
            return k <= 0 ? 0 : 11F * Mth.sin(t * 0.86F) * k;
        }

        /** 実体の param から */
        public static Narabi of(Level level, Vec3 at, float param, float size) {
            int v = Math.round(param);
            return new Narabi(level, at, v / 1000 / 10F, v % 1000 / 10F, size);
        }

        static float pack(double yaw, double dist) {
            return Math.round(Mth.positiveModulo(yaw, 360) * 10) % 3600 * 1000 + (int) Math.round(Math.min(99, dist) * 10);
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(REACH, 14);
        Vec3 at = prey != null ? ctx.groundOr(prey.position(), 1, 12) : ctx.aimGround(REACH), me = ctx.caster.position(), d = at.subtract(me).multiply(1, 0, 1);
        double dist = d.length();
        Vec3 f = dist < 0.5 ? ctx.forward() : d.scale(1 / dist);
        if (dist < 7) {
            at = ctx.groundOr(me.add(f.scale(7)).add(0, 1, 0), 3, 8);
            dist = 7;
        }
        Vec3 c = at;
        // 天井の低い所では、ひとまわり小さい駒にする
        double room = dev.kiso.ninkai.jutsu.pack.katon.Suzaku.headroom(ctx.level, c.add(0, 1, 0), 14) + 1;
        float size = (float) Mth.clamp(room / 9.6, 0.45, 1), yaw = (float) Math.toDegrees(Math.atan2(-f.x, f.z)), param = Narabi.pack(yaw, dist);
        Narabi row = Narabi.of(ctx.level, c, param, size);
        if (row.all.isEmpty()) return;
        CutGuard.offer(ctx, row.end + 26);
        ctx.anim("jutsu_shougidaoshi");
        Map<Integer, Integer> hits = new HashMap<>();
        JutsuZone zone = JutsuZone.make(ctx, "doton/shougidaoshi/ban").cylinder(1, 1).scale(size).param(param).life(row.leave).fade(FADE).place(c);
        for (int i = 0; i < row.all.size(); i++) {
            Koma k = row.all.get(i);
            float q = i / (float) row.all.size();
            ctx.later(k.rise, () -> ctx.soundAt(k.at, k.kind == 7 ? "doton.shougidaoshi.ou" : "doton.shougidaoshi.pachi", 1.5F + q, 1.25F - 0.45F * q));
        }
        ctx.later(PUSH, () -> ctx.sound("doton.shougidaoshi.osu", 1.2F, 1F));
        ctx.every(row.end + 14, t -> {
            if (zone.isRemoved() || zone.ending()) return;
            for (int i = 0; i < row.all.size(); i++) {
                Koma k = row.all.get(i);
                if (k.kind != 7) {
                    if (t == Math.round(k.fall)) ctx.soundAt(k.at.add(0, k.tall, 0), "doton.shougidaoshi.kata", 1.6F + 0.12F * k.tall, 1.35F - 0.075F * k.tall);
                    if (t == Math.round(k.fall + k.time)) press(ctx, k, 0.17F, hits, size);
                }
                if (t >= k.rise && t < k.fall && t % 2 == 0) block(ctx, k);
            }
            if (t == row.king - TEETER + 1) ctx.soundAt(c.add(0, 4, 0), "doton.shougidaoshi.gura", 2.6F, 1F);
            if (t == row.end) {
                Koma oh = row.all.get(row.all.size() - 1);
                if (oh.kind != 7) return;
                ctx.soundAt(c.add(0, 1, 0), "doton.shougidaoshi.taoreru", 4F, 1F);
                press(ctx, oh, 0.62F, new HashMap<>(), size);
                // 地を伝わる揺れ
                for (LivingEntity e : ctx.enemies(c.add(0, 1, 0), 8.5 * size)) if (e.onGround()) Hit.of(ctx).share(0.16F).from(c).knockback(0.6).launch(0.55).hitstop(2).apply(e);
                Terrain.by(ctx).lasting(260).debris(26, 0.7F).crater(c.add(oh.to.scale(1.2)), 3.2 * size, 1.4);
            }
        });
    }

    /** 立っている駒は通れない */
    private static void block(JutsuContext ctx, Koma k) {
        double w = k.tall * 0.42, h = k.tall * 0.16;
        Vec3 side = new Vec3(-k.to.z, 0, k.to.x);
        for (LivingEntity e : ctx.enemies(k.at.add(0, k.tall * 0.5, 0), k.tall * 0.75)) {
            Vec3 d = e.position().subtract(k.at);
            double a = d.dot(k.to), s = d.dot(side), r = e.getBbWidth() * 0.5;
            if (Math.abs(a) > h + r || Math.abs(s) > w + r || d.y > k.tall || d.y < -1.5) continue;
            // 近い面へ押し出す
            Vec3 out = h + r - Math.abs(a) < w + r - Math.abs(s) ? k.to.scale(Math.signum(a + 1e-4) * 0.24) : side.scale(Math.signum(s + 1e-4) * 0.24);
            e.setDeltaMovement(out.x, Math.max(e.getDeltaMovement().y, 0.02), out.z);
            e.hurtMarked = true;
        }
    }

    /** 倒れた駒の下敷き */
    private static void press(JutsuContext ctx, Koma k, float share, Map<Integer, Integer> hits, float size) {
        Vec3 mid = k.at.add(k.to.scale(k.tall * 0.55)), side = new Vec3(-k.to.z, 0, k.to.x);
        for (LivingEntity e : ctx.enemies(mid.add(0, 1, 0), k.tall * 0.8 + 1)) {
            Vec3 d = e.position().subtract(k.at);
            double a = d.dot(k.to), s = d.dot(side), r = e.getBbWidth() * 0.5;
            if (a < -0.3 || a > k.tall * 1.02 + r || Math.abs(s) > k.tall * 0.41 + r || d.y > 2.4 + k.tall * 0.2 || d.y < -2.5) continue;
            int n = hits.merge(e.getId(), 1, Integer::sum);
            if (n > 4) continue;
            Hit h = Hit.of(ctx).share(share * (n == 1 ? 1 : 0.7F)).from(k.at.add(0, k.tall, 0)).dir(k.to).knockback(k.kind == 7 ? 0.5 : 0.25).hitstop(k.kind == 7 ? 5 : 2);
            (k.kind == 7 ? h.heavy().unblockable() : h).apply(e);
            if (n == 1) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40, 3, true, false, false), ctx.caster);
        }
    }
}
