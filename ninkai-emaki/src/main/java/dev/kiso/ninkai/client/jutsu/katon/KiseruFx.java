package dev.kiso.ninkai.client.jutsu.katon;

import static dev.kiso.ninkai.jutsu.pack.katon.Kiseru.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 伊達者の一服。紫の煙が縄になり、煙草の火が導火線になる。
 * 流れ: 銀の大煙管をくるくる回す(0-9) → 一服、火皿が赤く灯る(9-13) → 煙の輪が三つ、足・胴・首へ掛かって締まる(14-32) → 振りかぶって「カン」(34) → 火種が地の煙を走り(42) → 輪の内側を赤い火が一周して、下から順に爆ぜる → 煙管を肩へ回して煙に溶ける。
 */
final class KiseruFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 紫煙: 影は藍鼠、腹は藤、縁は白藤 */
    static final FxRamp SHIEN = FxRamp.stops(0F, 0x140C24, 0.26F, 0x3A2A62, 0.50F, 0x7258AC, 0.74F, 0xAE96DE, 0.90F, 0xDCCDF8, 1F, 0xFAF6FF);
    /** 煙に回る火: 紫が残る赤 → 橙 → 金 */
    private static final FxRamp HI = FxRamp.stops(0F, 0x2A0A2C, 0.22F, 0x8E1430, 0.42F, 0xE8401A, 0.62F, 0xFF8E28, 0.82F, 0xFFD368, 1F, 0xFFF9E0);
    private static final int END = 62;

    private KiseruFx() {}

    static void register() {
        FxRegistry.register("katon/kiseru/fukasu", KiseruFx::fukasu);
        FxRegistry.registerEntity("katon/kiseru/wa", (JutsuProjectile e) -> new Wa(e));
        FxRegistry.register("katon/kiseru/shimaru", KiseruFx::shimaru);
        FxRegistry.register("katon/kiseru/chiru", KiseruFx::chiru);
        FxRegistry.register("katon/kiseru/hashiru", KiseruFx::hashiru);
    }

    // ------------------------------------------------------------ 煙の輪

    /** 煙の輪ひとつ。芯で巻き返る管を二重に描き、火が回った所だけ炎に替わる */
    private static final class Kemuri {
        private static final int N = 30;
        final FxStyle in = smoke(5, 1, 0.055F).alpha(0.95F), out = smoke(7, 1.4F, 0.085F).alpha(0.55F).edge(0.16F, 0.30F), wisp = FxStyle.strip().ramp(SHIEN).heat(0.85F).glow(0.15F).bloom(0.1F).lit(0.4F).soft(0.2F);
        final FxStyle fire = Homura.fire(HI, 6, 1.0F, 0.10F).glow(0.3F).bloom(0.8F), tongue = Homura.fire(HI, 1.1F, 0.6F, 0.09F).glow(0.2F).bloom(0.7F), dot = FxStyle.glow().ramp(HI).heat(1.35F).glow(1).bloom(1).soft(0);
        final FxPath path = new FxPath();
        final float seed;

        Kemuri(float seed) {
            this.seed = seed;
        }

        static FxStyle smoke(float u, float v, float roll) {
            return FxStyle.tile("smoke", "noise").uvA(u, v).scrollA(0.004F, roll).uvB(u + 2, v * 2).scrollB(-0.006F, roll * 1.6F).warp(0.35F).calm(0.45F).ramp(SHIEN).glow(0.10F).bloom(0.15F).lit(0.55F).soft(0.25F).edgeSoft(0.35F).fresnel(-0.6F, 1.1F);
        }

        /** 輪の上の点。lump=太さの むら（戻り値の代わりに path へ） */
        private void arc(Vec3 c, Vec3 n, float R, float r, float a, float from, float to, float alpha) {
            Vec3 e1 = Math.abs(n.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(-n.z, 0, n.x).normalize(), e2 = n.cross(e1).normalize();
            e1 = e2.cross(n).normalize();
            path.clear();
            int m = Math.max(2, Math.round(N * (to - from)));
            for (int i = 0; i <= m; i++) {
                float u = Mth.lerp(i / (float) m, from, to), q = u * Mth.TWO_PI, lump = 1 + 0.20F * Mth.sin(q * 3 + a * 0.22F + seed) + 0.13F * Mth.sin(q * 5 - a * 0.31F + seed * 2);
                float rr = R * (1 + 0.045F * Mth.sin(q * 2 + a * 0.18F + seed));
                Vec3 p = c.add(e1.scale(Mth.cos(q) * rr)).add(e2.scale(Mth.sin(q) * rr)).add(n.scale(0.10 * R * Mth.sin(q * 3 - a * 0.25F + seed)));
                path.add(p.x, p.y, p.z, r * lump, alpha);
            }
        }

        /** burn 0..1: 火が両側から回った割合。gone: ほどけ具合 */
        void draw(FxDraw d, Vec3 c, Vec3 n, float R, float r, float a, float heat, float gone, float burn) {
            if (gone >= 1) return;
            if (burn < 1) {
                float h = burn * 0.5F;
                arc(c, n, R, r, a, h, 1 - h, 1);
                d.tube(in.heat(heat).erode(0.04F + 0.96F * gone), path, 9);
                arc(c, n, R * 1.02F, r * 1.55F, a * 1.1F + 5, h, 1 - h, 1);
                d.tube(out.heat(heat + 0.12F).erode(0.26F + 0.74F * gone), path, 9);
                // ほつれて後ろへ流れる筋
                for (int k = 0; k < 4 && burn <= 0; k++) {
                    float q = k * 1.57F + seed + a * 0.05F;
                    arc(c.subtract(n.scale(0.10 + 0.10 * k)), n, R * (1.05F + 0.09F * k), r * 0.16F, a * 0.8F + k * 7, Mth.frac(q), Mth.frac(q) + 0.30F, 0.7F * (1 - gone));
                    d.ribbon(wisp, path);
                }
            }
            if (burn > 0) {
                float h = Math.min(0.5F, burn * 0.5F);
                arc(c, n, R, r * 1.05F, a, -h, h, 1);
                d.tube(fire.heat(1.35F - 0.5F * gone).erode(0.02F + 0.98F * gone), path, 9);
                for (int s = -1; s <= 1; s += 2) if (burn < 1) {
                    arc(c, n, R, r, a, s * h, s * h + 0.01F, 1);
                    d.billboard(dot, path.point(0), r * 2.6F, a * 20);
                    d.light(path.point(0), 3, 0xFF9038, 1.1F);
                }
                int m = 11;
                for (int i = 0; i < m; i++) {
                    float u = (i + 0.5F) / m - 0.5F;
                    if (Math.abs(u) > h) continue;
                    arc(c, n, R, r, a, u, u + 0.01F, 1);
                    Vec3 p = path.point(0), o = p.subtract(c).multiply(1, 0, 1);
                    float k = CoreCurve.clamp((burn * 0.5F - Math.abs(u)) * 6) * (0.8F + 0.35F * Mth.sin(a * 0.9F + i * 2.4F));
                    d.at(p).face(o.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : o.normalize()).petal(tongue.heat(1.35F - 0.5F * gone), r * 5.2F * k, r * 2.4F * k, 72, 16, 0.3F, 0.5F, gone);
                }
            }
        }
    }

    /** 飛んでいる輪。口元で小さく、離れるほど大きく */
    private static final class Wa extends BodyFx<JutsuProjectile> {
        private final Kemuri ring;
        private Vec3 dir, dirO;

        Wa(JutsuProjectile e) {
            super(e);
            ring = new Kemuri(e.fxParam() * 2.1F);
            dir = dirO = e.velocity().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : e.velocity().normalize();
        }

        @Override
        protected void update() {
            dirO = dir;
            if (e.velocity().lengthSqr() > 1e-6) dir = dir.lerp(e.velocity().normalize(), 0.6).normalize();
            if (age > 0) c.emit("smoke_poof_small").ramp(SHIEN).lit(0.5F).glow(0.05F).bloom(0.05F).at(e.position()).sphere(size(age) * 0.9F).speed(0.01F, 0.04F).inherit(dir.scale(0.10)).drag(0.9F).lift(0.004F).life(10, 18).size(0.08F, 0.20F).alpha(0.55F, Curve.HOLD_FADE).rotation(0, 360).burst(2);
        }

        /** 三つとも大きさが違い、飛びながら息をする */
        private float size(float t) {
            return (0.16F + 0.70F * CoreCurve.out(t / 8)) * (1.12F - 0.13F * e.fxParam()) * (1 + 0.10F * Mth.sin(t * 0.9F + e.fxParam() * 2));
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), s = size(t);
            ring.draw(d, e.at(partial), dirO.lerp(dir, partial).normalize(), s, 0.05F + 0.13F * CoreCurve.out(t / 7), t, 0.86F, 0, 0);
        }
    }

    // ------------------------------------------------------------ 締まる輪

    private static float slot(int k) {
        return k == 0 ? 0.13F : k == 1 ? 0.50F : 0.84F;
    }

    private static void shimaru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        int k = (int) c.param(0, 0);
        float left = c.param(1, 12), w = e.getBbWidth() * 0.5F, h = e.getBbHeight(), tight = w * (k == 2 ? 0.98F : k == 1 ? 1.30F : 1.18F) + 0.10F, r = 0.10F + 0.035F * w;
        Kemuri ring = new Kemuri(k * 2.1F);
        Vec3 f = c.dir, tilt = new Vec3(f.z * (k - 1) * 0.16, 1, -f.x * (k - 1) * 0.16).normalize();
        c.draw((int) left + 14, (d, t, a) -> {
            float drop = CoreCurve.smooth(a / 4), grip = CoreCurve.back(CoreCurve.clamp((a - 2.5F) / 3.5F)), burn = CoreCurve.clamp((a - left + 7) / 7F), after = a - left;
            boolean live = e.isAlive() && !e.isRemoved();
            Vec3 o = e.getPosition(d.partial()).add(0, h * slot(k) * drop + (h * 0.6) * (1 - drop), 0).subtract(f.scale(0.9 * (1 - drop)));
            Vec3 n = f.scale(1 - drop).add(tilt.scale(0.02 + drop)).normalize();
            float R = Mth.lerp(grip, 0.92F + w * 0.4F, tight) * (1 + 0.035F * Mth.sin(a * 1.7F) * grip) + 0.9F * CoreCurve.out(after / 9), gone = Math.max(CoreCurve.smooth(after / 11F), live || after > 0 ? 0 : 1);
            ring.draw(d, o, n, R, r * (1 + 0.5F * CoreCurve.clamp(after / 3)), a, 0.82F + 0.10F * k, gone, burn);
            if (burn > 0) d.light(o, 5, 0xFF8030, 1.6F * burn * (1 - gone));
        });
        // 締まった瞬間に、押し出された煙が輪の形に散る
        c.after(5, () -> {
            Vec3 o = e.position().add(0, h * slot(k), 0);
            c.emit("smoke_poof_small").ramp(SHIEN).lit(0.5F).glow(0.05F).bloom(0.05F).at(o).ring(tight * 1.1F, 0.05F).outward().speed(0.05F, 0.13F).drag(0.84F).lift(0.003F).life(10, 18).size(0.10F, 0.22F).alpha(0.65F, Curve.HOLD_FADE).rotation(0, 360).burst(10);
        });
        // 内から爆ぜる
        c.after((int) left, () -> {
            if (e.isRemoved()) return;
            hajikeru(c, e.position().add(0, h * slot(k), 0), k, w, h);
        });
    }

    private static void hajikeru(FxContext c, Vec3 at, int k, float w, float h) {
        FxStyle ring = FxStyle.brushRing(0.90F, 0.05F).ramp(HI).glow(0.7F).bloom(0.8F).soft(0), fire = Homura.fire(HI, 1.2F, 0.8F, 0.10F).glow(0.25F).bloom(0.8F), core = FxStyle.glow().ramp(HI).heat(1.5F).glow(1).bloom(1.1F).soft(0);
        float turn = c.rand(0, 360), big = 1 + 0.16F * k;
        c.draw(15, (d, t, a) -> {
            float o = CoreCurve.out(a / 8), burn = CoreCurve.smooth((a - 2) / 11F);
            d.at(at).rotX(6 * (k - 1)).rotY(turn);
            d.ring(ring.brush(1, 0.2F * k).heat(1.25F - 0.6F * t).erode(0.06F + 0.94F * CoreCurve.in(a / 10)), (w + 0.6F + 1.5F * big * o) * 0.72F, w + 0.6F + 1.5F * big * o);
            // 輪なりに外へ反る炎の襟
            d.petals(fire.heat(1.4F - 0.6F * t), 12, w * 0.9F, 1.35F * big * CoreCurve.out(a / 5), 0.85F, 24, 46, 0.5F, 0.45F, burn);
            if (a < 4) d.billboard(core.alpha(1 - a / 4), at, 1.2F * big, 0);
            d.light(at, 9, 0xFF8A34, 2.2F * (1 - t) * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(at).ring(w + 0.2F, 0.1F).outward().speed(0.14F, 0.42F).lift(0.05F).gravity(0.02F).drag(0.92F).bounce(0.3F).life(10, 24).size(0.02F, 0.05F).streak(1.4F).burst(18);
        // 焼けた後には、また紫の煙
        c.emit("smoke_loop").ramp(SHIEN).lit(0.5F).glow(0.05F).bloom(0.05F).at(at).ring(w + 0.5F, 0.3F).outward().speed(0.02F, 0.07F).lift(0.030F).drag(0.93F).life(22, 40).size(0.22F, 0.46F).sizeCurve(Curve.POP).alpha(0.60F, Curve.HOLD_FADE).rotation(0, 360).randomStart().after(5).burst(5);
        FxScreen.shake(0.16F + 0.08F * k, 5, at, 24);
        if (k == 0) c.decal(FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.5F).frame(8), at.subtract(0, h * slot(0), 0), 1.4F, turn, 180);
    }

    /** 掛からずに消える輪。ふくらんで、ほどける */
    private static void chiru(FxContext c) {
        if (c.param(1, 0) < 0.5F) return;
        Kemuri ring = new Kemuri(c.param(0, 0) * 2.1F);
        Vec3 n = c.dir.lengthSqr() < 1e-6 ? UP : c.dir.normalize();
        c.draw(16, (d, t, a) -> ring.draw(d, c.pos.add(n.scale(0.5 * CoreCurve.out(t))).add(0, 0.3 * t, 0), n, 0.85F + 0.9F * CoreCurve.out(t), 0.18F * (1 - 0.5F * t), a + 16, 0.86F, CoreCurve.smooth(t), 0));
    }

    // ------------------------------------------------------------ 火種が走る

    private static void hashiru(FxContext c) {
        Entity prey = c.targetEntity();
        if (prey == null || !(c.entity() instanceof LivingEntity who)) return;
        int run = TSUKU - KAN;
        Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x), a0 = c.pos.add(f.scale(1.25)).add(r.scale(-0.25)), b0 = prey.position();
        FxGround g = FxGround.around(c.level, a0.lerp(b0, 0.5), (float) Math.min(14, a0.distanceTo(b0) * 0.5 + 2));
        int n = 34;
        float sway = Math.min(0.9F, (float) a0.distanceTo(b0) * 0.09F);
        Vec3[] way = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n;
            Vec3 p = a0.lerp(b0, u).add(r.scale(sway * Mth.sin(u * 9.4F) * Mth.sin(u * Mth.PI)));
            way[i] = new Vec3(p.x, g.height(p.x, p.z) + 0.07, p.z);
        }
        FxStyle smoke = Kemuri.smoke(9, 0.8F, 0.05F).alpha(0.8F), hot = FxStyle.strip().ramp(HI).glow(0.8F).bloom(0.8F).soft(0), dot = FxStyle.glow().ramp(HI).heat(1.45F).glow(1).bloom(1.1F).soft(0), star = FxStyle.flare().ramp(HI).heat(1.5F).glow(1).bloom(1).soft(0), tongue = Homura.fire(HI, 1.1F, 0.6F, 0.09F).glow(0.25F).bloom(0.7F);
        FxPath path = new FxPath();
        FxAnchor hand = c.bone("hand_r");
        FxPose pose = new FxPose();
        Vec3[] from = {null};
        c.draw(run + 16, (d, t, a) -> {
            float fall = CoreCurve.clamp(a / 2.6F), go = CoreCurve.clamp((a - 2.4F) / (run - 2.4F)), gone = CoreCurve.smooth((a - run) / 14F);
            go = go * go * (1.6F - 0.6F * go);
            // 地をはう煙
            path.clear();
            for (int i = (int) (go * n); i <= n; i++) path.add(way[i].x, way[i].y, way[i].z, 0.10F * CoreCurve.smooth(a / 2) * (1 + 0.3F * Mth.sin(i * 1.3F + a * 0.3F)), 1);
            if (path.size() > 1 && go < 1) d.tube(smoke.heat(0.85F).erode(0.18F), path, 7);
            if (a < 2.6F) {
                if (from[0] == null) {
                    from[0] = hand.resolve(d.partial(), pose) && !pose.view ? pose.pos().add(f.scale(0.7)) : c.pos.add(f.scale(1.1)).add(0, 1.15, 0);
                }
                Vec3 p = from[0].lerp(way[0], fall).add(0, 0.35 * Math.sin(Math.PI * fall), 0);
                d.billboard(dot, p, 0.26F, 0);
                d.billboard(star, p, 0.40F, a * 40);
                d.light(p, 4, 0xFF8A30, 1.4F);
                return;
            }
            float at = go * n;
            int i0 = Math.min(n - 1, (int) at);
            Vec3 head = way[i0].lerp(way[i0 + 1], at - i0);
            path.clear();
            for (int i = 0; i <= i0; i++) path.add(way[i].x, way[i].y - 0.03, way[i].z, 0.07F * (0.35F + 0.65F * i / n), 1);
            path.add(head, 0.10F);
            if (path.size() > 1) d.ribbon(hot.heat(1.05F - 0.5F * gone).erode(gone), path);
            // 走った跡に、低い火が立つ
            for (int i = 1; i < i0; i += 2) {
                float k = CoreCurve.clamp((at - i) / 5F) * (0.8F + 0.3F * Mth.sin(a * 0.8F + i * 2.1F));
                d.at(way[i]).rotY(i * 77).petal(tongue.heat(1.2F - 0.5F * gone), 0.55F * k, 0.30F * k, 84, 14, 0.3F, 0.5F, gone);
            }
            if (go < 1) {
                d.billboard(dot, head, 0.42F, 0);
                d.billboard(star, head.add(0, 0.05, 0), 0.62F + 0.2F * Mth.sin(a * 3), a * 50);
                d.light(head, 6, 0xFF8A30, 2.0F);
            }
        });
        c.every(run, i -> {
            if (i < 3) return;
            float q = CoreCurve.clamp((i - 2.4F) / (run - 2.4F));
            Vec3 p = way[(int) (q * q * (1.6F - 0.6F * q) * n)];
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(p).upward(55).speed(0.08F, 0.26F).gravity(0.025F).drag(0.94F).bounce(0.3F).life(8, 18).size(0.02F, 0.045F).streak(1.3F).burst(5);
        });
    }

    // ------------------------------------------------------------ 煙管

    /** 煙管の向きの振付。局所 (右, 上, 前) の、雁首の向きと火皿の上 */
    private record Furi(float t, Vec3 dir, Vec3 top) {}

    private static final Furi[] FURI = {
        new Furi(13.0F, new Vec3(0.05, 0.10, 1), UP),
        new Furi(15.0F, new Vec3(0.80, 0.62, 0.30), new Vec3(-0.3, 1, 0)),
        new Furi(26.0F, new Vec3(0.86, 0.52, 0.34), new Vec3(-0.3, 1, 0)),
        new Furi(30.5F, new Vec3(0.30, 0.95, -0.42), new Vec3(0, 0.2, -1)),
        new Furi(32.6F, new Vec3(0.24, 1, -0.30), new Vec3(0, 0.2, -1)),
        new Furi(34.0F, new Vec3(-0.70, 0.02, 0.74), new Vec3(-0.1, -1, 0.1)),
        new Furi(35.4F, new Vec3(-0.62, 0.20, 0.80), new Vec3(-0.1, -1, 0.1)),
        new Furi(42.0F, new Vec3(-0.66, 0.08, 0.78), new Vec3(-0.1, -1, 0.1)),
        new Furi(46.5F, new Vec3(0.55, 0.55, 0.66), new Vec3(-0.6, 0.6, 0.2)),
        new Furi(51.0F, new Vec3(0.10, 0.62, -0.80), new Vec3(0, 1, 0.5)),
        new Furi(70.0F, new Vec3(0.12, 0.56, -0.84), new Vec3(0, 1, 0.5)),
    };

    private static void fukasu(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        FxModel kan = new FxModel("jutsu/kiseru");
        FxStyle skin = kan.plain().lit(0.75F);
        FxAnchor hand = c.bone("hand_r"), mouth = c.bone("mouth");
        FxPose p = new FxPose(), m = new FxPose();
        FxStyle dot = FxStyle.glow().ramp(HI).glow(1).bloom(1).soft(0).front(), star = FxStyle.flare().ramp(HI).heat(1.5F).glow(1).bloom(1).soft(0).front(), arc = FxStyle.strip().ramp(FxRamp.stops(0F, 0x3A3A6A, 0.5F, 0xA8B4E0, 1F, 0xFFFFFF)).glow(0.5F).bloom(0.5F).soft(0),
            wisp = FxStyle.strip().ramp(SHIEN).heat(0.9F).glow(0.15F).bloom(0.1F).lit(0.4F).soft(0), ring = FxStyle.brushRing(0.9F, 0.05F).ramp(HI).glow(0.7F).bloom(0.8F).soft(0).front();
        FxPath path = new FxPath();
        c.draw(END, (d, t, a) -> {
            if (!who.isAlive() || !hand.resolve(d.partial(), p)) return;
            boolean fp = p.view;
            FxDraw o = d.anchor(p);
            Vec3 f = fp ? new Vec3(0, 0, -1) : Vec3.directionFromRotation(0, who.getPreciseBodyRotation(d.partial())), r = fp ? new Vec3(1, 0, 0) : new Vec3(-f.z, 0, f.x), h = p.pos();
            float sz = fp ? 0.40F : 0.92F;
            Vec3 dir, top;
            if (a < 13) {
                Vec3 lip = h.subtract(fp ? new Vec3(0.02, -0.34, 0.10) : mouth.resolve(d.partial(), m) && !m.view ? m.pos() : h.subtract(f)).normalize();
                // 正面でくるくる回して、吸い口が唇へ来て止まる
                float k = CoreCurve.smooth((a - 6.5F) / 3), an = (float) (Mth.TWO_PI * 2.75 * (1 - Math.pow(1 - CoreCurve.clamp(a / 9.5F), 1.5)) + 0.6);
                Vec3 spin = r.scale(Mth.cos(an)).add(UP.scale(Mth.sin(an))).add(f.scale(0.22));
                dir = spin.lerp(lip, k).normalize();
                top = f.lerp(UP, k);
                float w = CoreCurve.smooth((a - 13 + 1.2F) / 1.2F);
                if (w > 0) dir = dir.lerp(world(FURI[0].dir, r, f), w).normalize();
            } else {
                int i = 0;
                while (i < FURI.length - 2 && a > FURI[i + 1].t) i++;
                float k = (a - FURI[i].t) / (FURI[i + 1].t - FURI[i].t);
                k = i == 4 ? CoreCurve.in(k) : CoreCurve.smooth(k);
                dir = world(FURI[i].dir.normalize().lerp(FURI[i + 1].dir.normalize(), k), r, f).normalize();
                top = world(FURI[i].top.lerp(FURI[i + 1].top, k), r, f);
            }
            float gone = Math.max(1 - CoreCurve.clamp(a / 2), CoreCurve.smooth((a - 53) / 8)), hit = a - KAN;
            if (hit > 0 && hit < 5) dir = dir.add(UP.scale(0.06 * Mth.sin(hit * 5) * (1 - hit / 5))).normalize();
            Vec3 z = dir;                                   // 模型の -Z（火皿）が face の向きへ出る
            float yaw = (float) Math.atan2(z.x, z.z);
            Vec3 x0 = new Vec3(Mth.cos(yaw), 0, -Mth.sin(yaw)), y0 = z.cross(x0);
            float roll = (float) Math.atan2(-top.dot(x0), top.dot(y0)) * Mth.RAD_TO_DEG;
            Vec3 y1 = y0.scale(Mth.cos(roll * Mth.DEG_TO_RAD)).subtract(x0.scale(Mth.sin(roll * Mth.DEG_TO_RAD)));
            o.at(h).face(z).rotZ(roll);
            kan.draw(o, sz, skin.erode(gone));
            Vec3 bowl = h.add(dir.scale(26.5 / 16 * sz)).add(y1.scale(6.4 / 16 * sz));
            // 回す弧の光
            if (a < 10.5F) {
                path.clear();
                float an = (float) (Mth.TWO_PI * 2.75 * (1 - Math.pow(1 - CoreCurve.clamp(a / 9.5F), 1.5)) + 0.6), len = 2.2F * CoreCurve.clamp(a / 2) * (1 - CoreCurve.smooth((a - 6.5F) / 3));
                for (int i = 0; i <= 16; i++) {
                    float q = an - len * (1 - i / 16F);
                    path.add(h.add(r.scale(Mth.cos(q)).add(UP.scale(Mth.sin(q))).add(f.scale(0.22)).normalize().scale(27 / 16F * sz)), (fp ? 0.03F : 0.09F) * i / 16F);
                }
                if (len > 0.1F) o.ribbon(arc.heat(0.9F).alpha(0.8F), path);
            }
            // 火皿: 吸うと灯り、カンと打って落ちる
            float suck = CoreCurve.smooth((a - 9) / 2.5F) * (1 - CoreCurve.smooth((a - 13) / 2)), glow = hit > 0 ? 0 : (0.45F + 0.08F * Mth.sin(a * 0.7F) + 0.75F * suck) * (1 - gone);
            if (glow > 0) {
                o.billboard(dot.heat(0.7F + 0.6F * suck).alpha(Math.min(1, glow)), bowl, (0.26F + 0.30F * suck) * sz, 0);
                if (suck > 0.4F) o.billboard(star.alpha(suck), bowl, 0.7F * sz * suck, a * 9);
                if (!fp) d.light(bowl, 4.5F, 0xFF8030, 0.6F + 1.3F * suck);
            }
            // 立ちのぼる細い紫煙
            if (a > 2) {
                path.clear();
                float len = (fp ? 0.45F : 1.3F) * CoreCurve.clamp((a - 2) / 8) * (hit > 0 ? 1 - CoreCurve.clamp(hit / 10) : 1);
                for (int i = 0; i <= 14; i++) {
                    float v = i / 14F;
                    path.add(bowl.x + len * 0.14 * v * Mth.sin(v * 8 - a * 0.28F), bowl.y + len * v, bowl.z + len * 0.14 * v * Mth.cos(v * 7 - a * 0.23F), (0.012F + 0.055F * v) * (fp ? 0.45F : 1), (1 - v) * (1 - gone) * 0.8F);
                }
                if (len > 0.05F) o.ribbon(wisp, path);
            }
            // カン
            if (hit >= 0 && hit < 8) {
                if (hit < 3) o.billboard(star.alpha(1 - hit / 3), bowl, 1.5F * sz * (1 - hit / 5), 20);
                o.billboard(ring.brush(1, 0.3F).heat(1.2F - 0.08F * hit).erode(0.06F + 0.94F * hit / 8), bowl, sz * (0.25F + 1.3F * CoreCurve.out(hit / 8)), 40);
                if (!fp) d.light(bowl, 7, 0xFFA048, 2.4F * (1 - hit / 8));
            }
        });
        // 唇から離れる煙。輪の根元のひと吹き
        FxStyle puff = Kemuri.smoke(2, 1, 0.09F);
        for (int i = 0; i < WA.length; i++) c.draw(WA[i] - 1, 9, (d, t, a) -> {
            if (!mouth.resolve(d.partial(), m)) return;
            boolean fp = m.view;
            FxDraw o = d.anchor(m);
            Vec3 f = fp ? new Vec3(0, 0, -1) : m.forward(), at = fp ? new Vec3(0, -0.20, -0.32) : m.pos().add(f.scale(0.10));
            float sz = fp ? 0.32F : 1;
            o.at(at).face(f).cone(puff.heat(0.95F).alpha(0.8F * (1 - t)).erode(0.10F + 0.9F * CoreCurve.smooth(t)), 0.04F * sz, (0.10F + 0.26F * CoreCurve.out(t)) * sz, (0.25F + 0.75F * CoreCurve.out(t)) * sz);
        });
        c.after(KAN, () -> {
            Vec3 at = hand.resolve(1, p) && !p.view ? p.pos().add(c.dir.scale(0.9)) : c.pos.add(c.dir.scale(1.1)).add(0, 1.25, 0);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(at).sphere(0.08F).dir(c.dir.add(0, 0.5, 0), 65).speed(0.10F, 0.38F).gravity(0.03F).drag(0.93F).bounce(0.4F).life(8, 22).size(0.02F, 0.05F).streak(1.5F).burst(22);
            FxScreen.shake(0.20F, 4, at, 16);
        });
        // 煙管は紫煙に戻る
        c.emit("smoke_loop").ramp(SHIEN).lit(0.5F).glow(0.05F).bloom(0.05F).at(hand).sphere(0.45F).upward(24).speed(0.01F, 0.05F).lift(0.012F).drag(0.93F).life(16, 28).size(0.08F, 0.19F).sizeCurve(Curve.POP).alpha(0.42F, Curve.HOLD_FADE).rotation(0, 360).randomStart().after(53).rate(0.7F, 7);
    }

    private static Vec3 world(Vec3 v, Vec3 r, Vec3 f) {
        return r.scale(v.x).add(0, v.y, 0).add(f.scale(v.z));
    }
}
