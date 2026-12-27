package dev.kiso.ninkai.client.jutsu.katon;

import static dev.kiso.ninkai.jutsu.pack.katon.Hinawa.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 夜の河原の火振り。見えているのは火ではなく、火が通った跡の輪。
 * 流れ: 袖から節のある縄が二本、するりと落ちる(0-3) → 左右の光の輪 → 八の字 → 前で交わる二つの輪 → 放した縄が蛇のようにうねって飛び、相手に巻きついて締まり、撚り目から燃え上がる。
 */
final class HinawaFx {
    /** 縄火: 焦げ茶 → 煤けた朱 → 橙 → 金 → 生成り */
    private static final FxRamp HI = FxRamp.stops(0F, 0x35090C, 0.20F, 0x8E1A10, 0.42F, 0xE8501A, 0.62F, 0xFF9A30, 0.82F, 0xFFD880, 1F, 0xFFFCEC);
    private static final FxRamp NAWA = FxRamp.stops(0F, 0x120A08, 0.22F, 0x4A3018, 0.42F, 0xA87C44, 0.56F, 0xC8481A, 0.76F, 0xFF9430, 1F, 0xFFF2C0);
    private static final Map<Entity, Mawashi> LIVE = new WeakHashMap<>();

    private HinawaFx() {}

    static void register() {
        FxRegistry.register("katon/hinawa/mawasu", c -> {
            if (!(c.entity() instanceof LivingEntity who)) return;
            Mawashi m = new Mawashi(c, who);
            Mawashi old = LIVE.put(who, m);
            if (old != null && old.over < 0) old.owaru(0);
        });
        FxRegistry.register("katon/hinawa/hanasu", c -> {
            Mawashi m = LIVE.remove(c.entity());
            if (m != null) m.owaru(c.param(0, 0));
        });
        FxRegistry.register("katon/hinawa/haji", HinawaFx::haji);
        FxRegistry.registerEntity("katon/hinawa/nawa", (JutsuProjectile e) -> new Nawa(e));
        FxRegistry.register("katon/hinawa/maku", HinawaFx::maku);
    }

    private static FxStyle nawa() {
        return FxStyle.sprite("hinawa_nawa").ramp(NAWA).glow(0.35F).bloom(0.45F).lit(0.45F).soft(0);
    }

    // ------------------------------------------------------------ 回す

    private static final class Mawashi {
        private final LivingEntity who;
        private final FxAnchor[] hand;
        private final FxPose p = new FxPose();
        private final FxPath path = new FxPath();
        private final FxStyle rope = nawa(), wa = FxStyle.tile("flame", "noise").uvA(2.6F, 0.8F).scrollA(-0.03F, 0.02F).uvB(3.4F, 1.3F).scrollB(-0.05F, 0.03F).warp(0.45F).calm(0.45F).ramp(HI).glow(0.55F).bloom(0.8F).edge(0.02F, 0.34F).edgeSoft(0.25F).soft(0), shin = FxStyle.strip().ramp(HI).glow(1).bloom(0.9F).soft(0), dot = FxStyle.glow().ramp(HI).heat(1.4F).glow(1).bloom(1).soft(0), tongue = Homura.fire(HI, 1.1F, 0.7F, 0.11F).glow(0.35F).bloom(0.8F);
        private float age;
        /** 終わった時刻。負ならまだ回している。hanatsu=前へ打ち出した */
        float over = -1, hanatsu;
        private Vec3 f = Vec3.ZERO, r = Vec3.ZERO, foot = Vec3.ZERO;

        Mawashi(FxContext c, LivingEntity who) {
            this.who = who;
            hand = new FxAnchor[]{c.bone("hand_r"), c.bone("hand_l")};
            LoopSound.follow(who, "katon.hinawa.mawasu", 0.9F, () -> over < 0 && who.isAlive() && age < 70).fade(4, 4);
            c.draw(78, (d, t, a) -> {
                age = a;
                if (over < 0 && (!who.isAlive() || a > 66)) owaru(0);
                if (over < 0 || a < over + 7) render(d, a);
            });
            c.every(1, i -> {
                if (over >= 0 || i < OTO + 1 || i > 66 || !who.isAlive()) return;
                for (int k = 0; k < 2; k++) {
                    float s = k == 0 ? 1 : -1;
                    Vec3 q = world(tip(s, i, false)), v = q.subtract(world(tip(s, i - 0.4F, false))).scale(0.5);
                    c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(q).dir(v.lengthSqr() < 1e-5 ? new Vec3(0, 1, 0) : v.normalize(), 24).speed(0.05F, 0.22F).gravity(0.018F).drag(0.92F).bounce(0.3F).life(6, 16).size(0.015F, 0.04F).streak(1.4F).burst(2);
                    if ((i + k) % 3 == 0) c.emit("fire_ember").ramp(HI).glow(0.7F).bloom(0.6F).at(q).sphere(0.10F).speed(0.01F, 0.04F).lift(0.008F).drag(0.95F).life(10, 20).size(0.04F, 0.09F).burst(1);
                }
            });
        }

        void owaru(float shot) {
            over = age;
            hanatsu = shot;
        }

        private Vec3 world(Vec3 v) {
            return new Vec3(foot.x + r.x * v.x + f.x * v.z, foot.y + v.y, foot.z + r.z * v.x + f.z * v.z);
        }

        /** 回り出しは重く、すぐ速くなる */
        private static float phase(float a) {
            float u = Math.max(0, a - OTO);
            return u < 6 ? 0.34F * u + 0.040F * u * u : 0.34F * 6 + 1.44F + 0.82F * (u - 6);
        }

        /** 火のついた先の通り道。体の座標（右・上・前、足元から）。view=自分の目から見る時は、輪を視界の縁へ広げる */
        private static Vec3 tip(float s, float a, boolean view) {
            float q = phase(a) + (s > 0 ? 0 : Mth.PI), k8 = CoreCurve.smooth((a - HACHI) / 4), kx = CoreCurve.smooth((a - KOUSA) / 4), sin = Mth.sin(q), cos = Mth.cos(q);
            Vec3 v = view ? new Vec3(s * 1.05, 1.42 + 0.98 * sin, 0.62 + 0.95 * cos) : new Vec3(s * (0.86 + 0.08 * sin), 1.34 + 1.10 * sin, 0.22 + 1.10 * cos);
            if (k8 > 0) {
                float half = Mth.sin(q * 0.5F), mid = 1 - half * half;
                Vec3 e = view ? new Vec3(1.55 * half, 1.34 - 0.42 * mid + 0.95 * sin, 1.05 + 0.70 * cos) : new Vec3(1.22 * half, 1.34 + 1.08 * sin, 0.42 + 0.95 * cos);
                v = v.lerp(e, k8);
            }
            if (kx > 0) {
                float w = phase(a) + 0.4F, x = Mth.cos(w), y = Mth.sin(w);
                Vec3 e = view ? new Vec3(s * 1.95 * x, 1.60 + 1.12 * y, 1.30 + 0.35 * x) : new Vec3(s * 1.42 * x, 1.36 + 1.14 * y, 0.98 + 0.50 * x);
                v = v.lerp(e, kx);
            }
            return v;
        }

        private void render(FxDraw d, float a) {
            float yaw = Mth.rotLerp(d.partial(), who.yBodyRotO, who.yBodyRot) * Mth.DEG_TO_RAD, end = over < 0 ? 0 : a - over, live = 1 - CoreCurve.smooth(end / 4.5F);
            f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
            r = new Vec3(-f.z, 0, f.x);
            foot = who.getPosition(d.partial());
            float in = CoreCurve.clamp((a - OTO) / 3), t = over < 0 ? a : over + Math.min(end, 1);
            for (int k = 0; k < 2; k++) {
                if (!hand[k].resolve(d.partial(), p)) continue;
                float s = k == 0 ? 1 : -1;
                boolean v = p.view;
                FxDraw h = d.anchor(p);
                Vec3 grip = p.pos(), head = out(tip(s, t, v), v);
                // 袖から落ちる縄: 手の真下へ、行き過ぎて揺れながら
                float drop = CoreCurve.back(a / 3.2F), hang = (1 - in) + (over >= 0 && hanatsu < 0.5F ? CoreCurve.smooth(end / 3) : 0);
                float L = v ? 0.8F : 1.0F;
                Vec3 low = grip.add((v ? 0.04 : 0.05) * Mth.sin(a * 1.4F + k), -L * drop, v ? -0.1 : 0.05 * Mth.cos(a * 1.2F));
                // 縄: 先ほど遅れてついてくる
                path.clear();
                int n = 12;
                float gone = over >= 0 && hanatsu > 0.5F ? CoreCurve.clamp(end / 1.6F) : over >= 0 ? CoreCurve.smooth(end / 6) : 0, lag = 0.95F * in;
                for (int j = 0; j <= n; j++) {
                    float u = j / (float) n;
                    Vec3 w = grip.lerp(out(tip(s, t + (1 - u) * lag, v), v), u), g = grip.lerp(low, u).add(0.05 * Mth.sin(u * 7 - a * 1.6F) * u, 0, 0);
                    w = w.lerp(g, CoreCurve.clamp(hang));
                    path.add(w, (v ? 0.045F : 0.085F) * (0.85F + 0.15F * u));
                }
                h.ribbon(rope.frameAt(Mth.frac(a / 9)).heat(1).erode(gone), path);
                Vec3 q = path.point(n);
                // 光の輪: 先の火の通った跡。太い炎の帯と、白い芯
                float wide = (v ? 0.14F : 0.27F) * in * live;
                if (wide > 0.01F) {
                    int m = 34;
                    float len = Math.min(6.9F, Math.max(0, t - OTO));
                    path.clear();
                    for (int j = 0; j <= m; j++) {
                        float u = j / (float) m;
                        Vec3 g = at(s, t - len * (1 - u), v);
                        float yoru = chikai(g, v) * (v ? kado(at(s, t - len * (1 - u) - 0.35F, v), g, at(s, t - len * (1 - u) + 0.35F, v)) : 1);
                        path.add(g, wide * (0.12F + 0.88F * u) * (1 + 0.10F * Mth.sin(u * 21 + a)) * (0.25F + 0.75F * yoru));
                        path.weight(j, path.w(j), Math.min(1, u * 1.7F) * yoru);
                    }
                    h.ribbon(wa.heat(1.15F).erode(0.04F + 0.5F * (1 - live)), path);
                    path.clear();
                    for (int j = 0; j <= m; j++) {
                        float u = j / (float) m;
                        Vec3 g = at(s, t - len * 0.62F * (1 - u), v);
                        path.add(g, wide * 0.36F * u * chikai(g, v) * (v ? kado(at(s, t - len * 0.62F * (1 - u) - 0.35F, v), g, at(s, t - len * 0.62F * (1 - u) + 0.35F, v)) : 1));
                    }
                    h.ribbon(shin.heat(1.35F).alpha(0.95F * live), path);
                    // 節の残り火が描く、内側の細い輪
                    path.clear();
                    for (int j = 0; j <= m; j++) {
                        float u = j / (float) m;
                        path.add(grip.lerp(at(s, t - len * 0.8F * (1 - u) + 0.38F * lag, v), 0.60), wide * 0.13F * u);
                    }
                    h.ribbon(shin.heat(0.85F).alpha(0.55F * live), path);
                }
                float big = (v ? 0.6F : 1) * live * CoreCurve.back(a / 3);
                if (big > 0.02F) {
                    Vec3 back = in > 0.5F ? at(s, t - 0.7F, v).subtract(head) : new Vec3(0, 1, 0);
                    h.at(q).face(back.lengthSqr() < 1e-5 ? new Vec3(0, 1, 0) : back).petal(tongue.heat(1.5F), 0.62F * big, 0.30F * big, 8, 6, 0.3F, 0.6F, 0.05F);
                    h.billboard(dot, q, 0.30F * big, 0);
                }
                Vec3 lamp = v ? world(tip(s, t, false)) : q;
                d.light(lamp, 7.5F, 0xFF8A3C, 1.25F * live * CoreCurve.clamp(a / 3));
            }
        }

        private Vec3 at(float s, float a, boolean v) {
            return out(tip(s, Math.max(OTO, a), v), v);
        }

        /** 一人称で、輪が目のすぐ横を抜ける所は細く薄くする（画面の端で帯が切り落とされて見えないように） */
        private static float chikai(Vec3 g, boolean v) {
            return v ? CoreCurve.smooth((float) (-g.z - 0.30) / 0.42F) : 1;
        }

        /** 八の字から交差へ移る所で通り道が鋭く折り返す。折り返しの先は細く尖らせる（帯の角が四角く見えないように） */
        private static float kado(Vec3 a, Vec3 g, Vec3 b) {
            Vec3 p = g.subtract(a), q = b.subtract(g);
            double l = p.length() * q.length();
            return l < 1e-7 ? 1 : 0.08F + 0.92F * CoreCurve.smooth((float) (p.dot(q) / l + 0.35) / 1.1F);
        }

        /** 体の座標を、描く層の座標へ */
        private Vec3 out(Vec3 q, boolean v) {
            return v ? new Vec3(q.x, q.y - 1.62, -q.z) : world(q);
        }
    }

    // ------------------------------------------------------------ 払う

    private static void haji(FxContext c) {
        Vec3 n = c.dir;
        FxStyle star = FxStyle.flare().ramp(HI).heat(1.5F).glow(1).bloom(1).soft(0), ring = FxStyle.brushRing(0.86F, 0.08F).ramp(HI).glow(0.8F).bloom(0.8F).soft(0);
        c.draw(6, (d, t, a) -> {
            d.billboard(star.alpha(1 - t), c.pos, 0.85F * (1 - 0.6F * t), a * 24);
            d.at(c.pos).face(n).quad(ring.heat(1.3F - 0.6F * t).erode(t * t), 0.2F + 0.7F * CoreCurve.out(t), 0.2F + 0.7F * CoreCurve.out(t));
            d.light(c.pos, 5, 0xFFA850, 2.2F * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(c.pos).dir(n, 58).speed(0.12F, 0.40F).gravity(0.022F).drag(0.92F).bounce(0.35F).life(8, 20).size(0.02F, 0.05F).streak(1.5F).burst(12);
    }

    // ------------------------------------------------------------ 打ち出す

    /** 飛ぶ縄。先の火が引き、体は蛇のようにうねる */
    private static final class Nawa extends BodyFx<JutsuProjectile> {
        private final FxStyle rope = nawa(), trail = FxStyle.tile("flame", "noise").uvA(2.4F, 0.8F).scrollA(0.10F, 0.02F).uvB(3, 1.3F).scrollB(0.14F, 0.03F).warp(0.45F).calm(0.45F).ramp(HI).glow(0.5F).bloom(0.7F).edge(0.02F, 0.34F).edgeSoft(0.25F).soft(0), dot = FxStyle.glow().ramp(HI).heat(1.45F).glow(1).bloom(1).soft(0), tongue = Homura.fire(HI, 1.1F, 0.7F, 0.12F).glow(0.35F).bloom(0.8F);
        private final FxPath path = new FxPath();
        private final float side = e.fxParam();

        Nawa(JutsuProjectile e) {
            super(e);
        }

        @Override
        protected void update() {
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(e.position()).sphere(0.15F).speed(0.04F, 0.16F).gravity(0.018F).drag(0.92F).life(8, 18).size(0.02F, 0.045F).streak(1.3F).burst(4);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), burn = e.ending() ? CoreCurve.smooth(1 - e.fade(partial)) : 0, len = Math.min(2.6F, 0.3F + t * 1.25F);
            Vec3 at = e.at(partial), f = e.velocity().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : e.velocity().normalize(), r = Math.abs(f.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(-f.z, 0, f.x).normalize(), u = r.cross(f);
            for (int pass = 0; pass < 2; pass++) {
                path.clear();
                int n = 18;
                for (int j = 0; j <= n; j++) {
                    float v = 1 - j / (float) n, amp = 0.34F * v * (1 - 0.25F * v), q = v * 8.5F + t * 1.7F;
                    path.add(at.subtract(f.scale(len * v)).add(r.scale(side * amp * Mth.sin(q))).add(u.scale(amp * 0.7 * Mth.cos(q))), pass == 0 ? 0.24F * (1 - v) + 0.03F : 0.075F);
                }
                d.ribbon(pass == 0 ? trail.heat(1.2F).erode(0.05F + 0.95F * burn) : rope.frameAt(Mth.frac(t / 9)).erode(burn), path);
            }
            d.at(at).face(f.scale(-1)).petals(tongue.heat(1.5F), 4, 0.04F, 0.75F * (1 - burn), 0.30F, 14, 10, 0.3F, 0.6F, 0.05F + burn);
            d.billboard(dot, at, 0.34F * (1 - burn), 0);
            d.light(at, 7, 0xFF8A3C, 1.6F * (1 - burn));
        }
    }

    // ------------------------------------------------------------ 巻く

    /** 縄が相手に巻きつき、二回りして締まり、撚り目から燃え上がる */
    private static void maku(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        float s = c.param(0, 1), seed = c.rand(0, 6), H = e.getBbHeight(), R = Math.max(0.42F, e.getBbWidth() * 0.72F + 0.14F);
        FxStyle rope = nawa(), hi = Homura.fire(HI, 1.1F, 0.7F, 0.10F).glow(0.3F).bloom(0.8F), glow = FxStyle.strip().ramp(HI).glow(1).bloom(0.9F).soft(0);
        FxPath path = new FxPath();
        c.draw(17, (d, t, a) -> {
            if (!e.isAlive() && a > 10) return;
            Vec3 o = e.getPosition(d.partial());
            float go = CoreCurve.out(a / 5), tight = 1 + 0.7F * (1 - CoreCurve.back((a - 1) / 4.5F)), gone = CoreCurve.smooth((a - 8) / 8F);
            path.clear();
            int n = 34;
            for (int j = 0; j <= n; j++) {
                float u = j / (float) n * go, q = seed + s * u * Mth.TWO_PI * 2.2F;
                float y = H * (0.30F + (s > 0 ? 0.34F * u : 0.40F - 0.34F * u)) + 0.05F * Mth.sin(q * 1.5F);
                path.add(o.x + Mth.cos(q) * R * tight, o.y + y, o.z + Mth.sin(q) * R * tight, 0.075F, 1);
            }
            d.ribbon(rope.frameAt(Mth.frac(a / 9)).heat(1 + 0.8F * CoreCurve.clamp((a - 4) / 3)).erode(gone), path);
            float lit = CoreCurve.clamp((a - 3) / 2) * (1 - gone);
            for (int j = 0; j <= n; j++) path.weight(j, 0.035F, lit);
            d.ribbon(glow.heat(1.3F), path);
            // 撚り目から噴く火
            if (a > 3.5F) for (int i = 0; i < 9; i++) {
                float u = (i + 0.5F) / 9, k = CoreCurve.back((a - 3.5F - i * 0.25F) / 3);
                if (k <= 0) continue;
                Vec3 q = path.at(u);
                float yaw = (float) Math.atan2(q.x - o.x, q.z - o.z) * Mth.RAD_TO_DEG;
                d.at(q).rotY(yaw).petal(hi.heat(1.4F - 0.5F * gone), (0.75F + 0.35F * Hanabi.hash(i)) * k, 0.42F * k, 62, 34, 0.35F, 0.5F, gone);
            }
            d.light(o.add(0, H * 0.55, 0), 8, 0xFF8238, 2.1F * lit + 0.6F * (1 - t));
        });
        c.after(4, () -> {
            Vec3 o = e.position().add(0, H * 0.5, 0);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(o).sphere(R).outward().speed(0.10F, 0.34F).gravity(0.02F).drag(0.93F).bounce(0.35F).life(9, 24).size(0.02F, 0.05F).streak(1.4F).burst(16);
            c.emit("fire_ember").ramp(HI).glow(0.7F).bloom(0.6F).at(o).sphere(R).upward(30).speed(0.03F, 0.10F).lift(0.012F).drag(0.96F).turbulence(0.010F, 0.6F).life(16, 34).size(0.05F, 0.11F).burst(7);
            c.emit("smoke_loop").ramp(FxRamp.stops(0F, 0x120A0A, 0.5F, 0x40302C, 1F, 0x8E7468)).lit(0.6F).glow(0).bloom(0).at(o.add(0, 0.4, 0)).sphere(0.4F).upward(24).speed(0.02F, 0.05F).lift(0.02F).drag(0.94F).life(20, 34).size(0.16F, 0.36F).sizeCurve(Curve.POP).alpha(0.36F, Curve.HOLD_FADE).rotation(0, 360).randomStart().after(4).burst(3);
        });
    }
}
