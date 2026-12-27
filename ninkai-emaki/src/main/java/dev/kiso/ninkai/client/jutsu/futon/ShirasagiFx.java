package dev.kiso.ninkai.client.jutsu.futon;

import static dev.kiso.ninkai.jutsu.pack.futon.Shirasagi.*;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxQuality;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.futon.Shirasagi;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/**
 * 風遁・千羽白鷺の見た目。
 * 題: 朝霧の水田から立つ千羽。首をたたんだ小さな鷺の群れが、空で翼長18の一羽の鷺になる。
 * 流れ: 足もとに水が張る → 一羽、また一羽 → 術者を巻いて昇る → 大鳥の形に並ぶ → 打ち下ろし二つ → 後ろへ回って急降下 → 通り抜けて千羽に散る
 * 見せ場: 水面に映る群れから、そのまま空へ振り上げて、大鳥が翼を開ききるひと続きの画
 */
final class ShirasagiFx {
    /** 大鳥の大きさ。模型の翼は片方 0.95 */
    private static final float OO = TSUBASA / 0.95F, MIZU = 15;
    private static final SkyTone ASA = SkyTone.of(0x3A6179, 0x86A8B4, 0xE6CDA8).glow(0xFFE2B0, 0.20F).land(0xE6E4DA, 0.30F, 0.12F).dim(0.02F).haze(0.10F);
    private static final FxRamp KIRI = FxRamp.stops(0F, 0x8FA3AC, 0.35F, 0xC2CDCC, 0.7F, 0xE9E6DA, 1F, 0xFBF6E8);
    private static final FxRamp HANE = FxRamp.stops(0F, 0x6A8294, 0.35F, 0xB4C5CC, 0.7F, 0xF0F1EC, 1F, 0xFFFDF4);
    private static final FxRamp MIZUIRO = FxRamp.stops(0F, 0x4E6A78, 0.35F, 0x93AEB6, 0.7F, 0xD8E4E2, 1F, 0xFFFFFF);

    private ShirasagiFx() {}

    static void register() {
        FxRegistry.register("futon/shirasagi/mai", ShirasagiFx::mai);
        FxRegistry.register("futon/shirasagi/hane", ShirasagiFx::hane);
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    private static float key(float t, float... k) {
        if (t <= k[0]) return k[1];
        for (int i = 2; i < k.length; i += 2) if (t < k[i]) return Mth.lerp(CoreCurve.smooth((t - k[i - 2]) / (k[i] - k[i - 2])), k[i - 1], k[i + 1]);
        return k[k.length - 1];
    }

    /** 大鳥の翼: 付け根の角度・先の角度・たたみ・しなり */
    private static float[] tsubasa(float t) {
        // 上げは肘から、打ち下ろしは先が遅れて鞭のように
        float a = key(t, 30, .10F, 38, .22F, 43.4F, .92F, 46.6F, -.52F, 49, -.40F, 55.2F, .98F, 58.6F, -.58F, 61, -.30F, 65, .34F, 70, .20F, 74, .46F, 78, .10F);
        float b = key(t, 30, -.05F, 38, -.16F, 42, -.70F, 45, .42F, 47.8F, -.36F, 50, -.30F, 53.6F, -.85F, 57, .50F, 59.8F, -.42F, 64, -.10F, 70, -.30F, 74, .22F, 78, 0);
        float fold = key(t, 62, 0, 67.5F, .82F, 72, .70F, 75, .12F), s = key(t, 40, .06F, 44.8F, -.10F, 46.4F, .46F, 49, .10F, 55, -.14F, 58.2F, .52F, 62, .06F, 70, .10F, 75, .30F);
        return new float[]{a, b, fold, s};
    }

    // ------------------------------------------------------------ 舞台

    private static void mai(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Mure m = new Mure(c, e);
        if (KazeGl.usable()) KazeGl.add(m);
        Vec3 from = c.pos, at = c.target, f = c.dir, right = new Vec3(-f.z, 0, f.x);
        float high = c.param(0, SORA);
        Stage.sky(from.add(f.scale(6)), 120, ASA, 14, NUKE, 34).glowAt(from.add(f.scale(80)).add(right.scale(-34)).add(0, 26, 0));
        kiri(c, from.add(f.scale(3)), m.ground);
        // 一羽目の羽音から、だんだん数えきれなくなる
        c.after(1, () -> NkSounds.play(c.level, from, "futon.shirasagi.mizu", 1.6F, 1F));
        c.after(TOBITATSU, () -> hamon(c, m, 0));
        c.after(HITO, () -> uchi(c, m, at, high, false));
        c.after(FUTA, () -> uchi(c, m, at, high, true));
        c.after(OCHIRU + 2, () -> kudari(c, from, at, f, high));
        c.after(NUKE, () -> nuke(c, at, f, right));
        cuts(c, e, from, at, f, right, high, m.t0);
    }

    /** 朝霧。水の縁に低くたなびく */
    private static void kiri(FxContext c, Vec3 mid, FxGround g) {
        c.every(HITO, i -> {
            if (i % 3 != 0) return;
            float a = c.rand(0, Mth.TWO_PI), r = c.rand(6, MIZU);
            Vec3 p = mid.add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
            c.emit("smoke_poof").ramp(KIRI).lit(0.7F).glow(0.05F).soft(1.2F).at(new Vec3(p.x, g.height(p.x, p.z) + 0.35, p.z)).dir(c.dir, 40).speed(0.01F, 0.05F).drag(0.98F).life(34, 60).size(1.4F, 2.6F).alpha(0.42F, Curve.BELL).erode(Curve.of(0, 0.4F, 0.4F, 0.15F, 1, 1)).rotation(-16, 16).burst(1);
        });
    }

    private static void hamon(FxContext c, Mure m, int i) {
        Vec3 p = m.from.add(m.x[i], 0.1, m.z[i]);
        shibuki(c, p, 5, 0.10F, 0.24F);
    }

    private static void shibuki(FxContext c, Vec3 p, int n, float lo, float hi) {
        c.emit("water_droplet").ramp(MIZUIRO).glow(0.05F).lit(0.6F).at(p).sphere(0.2F).upward(40).speed(lo, hi).gravity(0.022F).drag(0.97F).streak(1.2F).life(9, 18).size(0.035F, 0.08F).alpha(Curve.HOLD_FADE).burst(n);
    }

    /** 羽ばたき。見えない掌のような空気の板が落ちる（二つ目は、下から巻き上がる） */
    private static void uchi(FxContext c, Mure m, Vec3 at, float high, boolean up) {
        FxGround g = m.ground;
        FxRamp dust = c.dustRamp(at);
        FxScreen.shake(up ? 0.30F : 0.38F, 12, at, 44);
        FxStyle ita = FxStyle.tile("fude", "noise").uvA(2, 5).scrollA(up ? 0.10F : -0.16F, 0).uvB(3, 4).scrollB(up ? 0.13F : -0.2F, 0).calm(0.3F).ramp(Kaze.AIR).glow(0.04F).lit(0.3F).edge(0.22F, 0.30F).edgeSoft(0.12F).soft(0.4F);
        // 左右の翼から、二筋の分厚い風の幕が地へ届く
        c.draw(11, (d, t, age) -> {
            for (int s = -1; s <= 1; s += 2) {
                float sg = s, side = s * 4.6F, go = up ? 1 - CoreCurve.out(t * 1.2F) : CoreCurve.out(t * 1.4F);
                Vec3 r = new Vec3(-c.dir.z, 0, c.dir.x), top = at.add(r.scale(side * 1.25)).add(0, high - 0.6, 0);
                d.cloth(ita.erode(0.18F + 0.82F * CoreCurve.smooth((t - 0.3F) / 0.7F)).alpha(0.85F), 14, 18, (u, v, o) -> {
                    float w = (u - 0.5F) * 2, y = v * (up ? 1 : go), bow = 1 - w * w;
                    double h = (high - 0.6) * (1 - y) + 0.15, wide = 2.6 + 2.6 * y;
                    Vec3 q = r.scale(w * wide - sg * 1.3 * y).add(c.dir.scale(1.4 * bow * (0.4 + y) + 0.5 * Mth.sin(w * 7 + v * 5 + age * 0.5F)));
                    o.set((float) (top.x + q.x), (float) (at.y + h), (float) (top.z + q.z));
                    o.heat = 0.45F + 0.5F * y;
                    o.erode = 0.5F * w * w + 0.4F * (1 - v) + (up ? 0.5F * (go > 1 - v ? 0 : 1) : 0);
                });
            }
        });
        FxStyle wa = Kaze.ring(Kaze.AIR, 5, -0.1F);
        if (!up) {
            // 伏せる: 草が円く寝て、輪が外へ走る
            Kaze.parted(c, at, WA, 60);
            c.draw(13, (d, t, age) -> d.groundRing(wa.erode(0.15F + 0.85F * t).alpha(0.9F), at, WA * (0.15F + 0.95F * CoreCurve.out(t)) * 0.8F, WA * (0.15F + 0.95F * CoreCurve.out(t)), 1.3F * (1 - t) + 0.1F, g));
            Kaze.dust(c, dust, 1.8F).at(at.add(0, 0.3, 0)).ring(3.2F, 0.6F).outward().speed(0.30F, 0.52F).burst(22);
        } else {
            // 起こす: 四本の風の帯が、巻きながら昇る
            FxStyle obi = Kaze.brush(Kaze.AIR, 1.6F, 1, -0.14F);
            c.draw(20, (d, t, age) -> {
                for (int i = 0; i < 5; i++) {
                    float a0 = i * Mth.TWO_PI / 5 + 0.4F * i, head = CoreCurve.out(t * 1.25F);
                    FxPath path = new FxPath();
                    for (int k = 0; k <= 22; k++) {
                        float u = k / 22F, h = head * u, a = a0 + 4.2F * h + age * 0.03F, r = 6.4F - 4.0F * h;
                        path.add(at.add(Mth.cos(a) * r, 0.3 + high * 0.92 * h, Mth.sin(a) * r), 0.36F * Mth.sin(Mth.PI * Math.min(1, u * 1.1F)) * (0.5F + 0.5F * hash(i)));
                    }
                    d.ribbon(obi.erode(0.12F + 0.88F * CoreCurve.smooth((t - 0.45F) / 0.55F)), path);
                }
            });
            Kaze.dust(c, dust, 1.5F).at(at.add(0, 0.2, 0)).ring(5F, 1F).dir(Kaze.UP, 14).speed(0.30F, 0.62F).burst(16);
        }
        chirasu(c, at.add(0, high - 1, 0), 5.5F, up ? 10 : 16);
    }

    /** 抜けた羽毛が舞う */
    private static void chirasu(FxContext c, Vec3 p, float wide, int n) {
        c.emit("sagi_hane").ramp(HANE).glow(0.06F).lit(0.8F).at(p).sphere(wide).speed(0.02F, 0.10F).gravity(0.0035F).drag(0.95F).turbulence(0.02F, 0.35F).life(46, 90).size(0.12F, 0.26F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(n);
    }

    /** 急降下。両の翼の先が、二筋の白い線を引く */
    private static void kudari(FxContext c, Vec3 from, Vec3 at, Vec3 f, float high) {
        FxStyle suji = Kaze.brush(HANE, 1.2F, 1, -0.10F);
        int start = OCHIRU + 2;
        c.draw(30, (d, t, age) -> {
            float now = start + age, out = CoreCurve.smooth((now - NUKE - 4) / 14);
            for (int s = -1; s <= 1; s += 2) {
                FxPath path = new FxPath();
                for (int k = 0; k <= 20; k++) {
                    float u = k / 20F, q = Math.max(start, now - 9 * (1 - u));
                    Vec3 p = michi(from, at, f, high, q), n = michi(from, at, f, high, q + 0.5), w = n.subtract(p);
                    w = w.lengthSqr() < 1e-6 ? f : w.normalize();
                    float[] a = tsubasa(q);
                    Vec3 r = new Vec3(-w.z, 0, w.x).normalize(), tip = p.add(r.scale(s * OO * 0.92 * (1 - 0.5 * a[2]))).add(0, OO * 0.5 * Mth.sin(a[0]), 0).subtract(w.scale(OO * 0.5 * a[2]));
                    path.add(tip, 0.34F * Mth.sin(Mth.PI * Math.min(1, u * 0.96F + 0.02F)));
                }
                d.ribbon(suji.erode(0.10F + 0.9F * out), path);
            }
        });
        if (c.mine()) FxScreen.speedLines(0.30F, 9, 0xF4F1E6);
    }

    /** 通り抜けた。水と風が左右へ割れる */
    private static void nuke(FxContext c, Vec3 at, Vec3 f, Vec3 right) {
        FxScreen.shake(0.5F, 14, at, 44);
        if (c.mine()) FxScreen.radialBlur(0.28F, 7);
        FxStyle kabe = FxStyle.tile("fude", "noise").uvA(3, 1).scrollA(-0.12F, 0.05F).uvB(4, 1).scrollB(-0.16F, 0.07F).calm(0.3F).ramp(Kaze.AIR).glow(0.05F).lit(0.35F).edge(0.15F, 0.25F).edgeSoft(0.1F).soft(0.3F);
        c.draw(16, (d, t, age) -> {
            for (int s = -1; s <= 1; s += 2) {
                float open = 0.8F + 4.4F * CoreCurve.out(t), tall = 3.4F * CoreCurve.out(age / 4) * (1 - 0.5F * t), sg = s;
                d.cloth(kabe.erode(0.15F + 0.85F * CoreCurve.smooth((t - 0.2F) / 0.8F)), 24, 7, (u, v, o) -> {
                    float z = (u - 0.35F) * 22 * CoreCurve.out(age / 5), x = open * (0.35F + 0.65F * CoreCurve.out(1 - u)) + 1.3F * v * v;
                    Vec3 p = at.add(f.scale(z)).add(right.scale(sg * x));
                    o.set((float) p.x, (float) (p.y + 0.05 + tall * v * (0.55F + 0.45F * Mth.sin(u * 17 + sg + age * 0.3F))), (float) p.z);
                    o.heat = 0.45F + 0.6F * v;
                    o.erode = 0.45F * v * v + 0.4F * u * u;
                });
            }
        });
        FxRamp dust = c.dustRamp(at);
        Kaze.dust(c, dust, 1.7F).at(at.add(0, 0.3, 0)).line(at.add(f.scale(9)).add(0, 0.3, 0), 1.2F).dir(f, 50).speed(0.25F, 0.6F).burst(18);
        chirasu(c, at.add(0, 2, 0), 2.6F, 26);
        c.emit("sagi_hane").ramp(HANE).glow(0.06F).lit(0.8F).at(at.add(0, 1.6, 0)).sphere(1.6F).dir(f, 40).speed(0.3F, 0.9F).drag(0.92F).gravity(0.004F).turbulence(0.03F, 0.4F).life(34, 70).size(0.12F, 0.28F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(26);
    }

    /** 斬られた者に残る、翼の一文字 */
    private static void hane(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        float yaw = (float) Math.toDegrees(Math.atan2(c.dir.x, c.dir.z)), w = 0.9F + e.getBbWidth();
        FxStyle ha = Kaze.brush(HANE, 1, 0.6F, -0.1F).glow(0.1F);
        c.draw(10, (d, t, age) -> {
            Vec3 o = e.getPosition(d.partial()).add(0, e.getBbHeight() * 0.55, 0);
            for (int s = -1; s <= 1; s += 2) Kaze.crescent(d.at(o).rotY(yaw).rotZ(s * 26), ha.erode(0.1F + 0.9F * CoreCurve.smooth(t * 1.1F)), w * (1.5F + 0.8F * CoreCurve.out(t)), 0.24F, -96, 96);
        });
        c.emit("sagi_hane").ramp(HANE).glow(0.06F).lit(0.8F).at(e.position().add(0, e.getBbHeight() * 0.55, 0)).sphere(0.4F).outward().speed(0.12F, 0.4F).drag(0.9F).gravity(0.003F).life(26, 54).size(0.10F, 0.2F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(12);
    }

    // ------------------------------------------------------------ 群れと水

    private static final class Mure implements KazeGl.Scene {
        final FxContext c;
        final LivingEntity who;
        final Vec3 from, at, f;
        final float high;
        final FxGround ground;
        final long t0 = FxEngine.ticks();
        final int n, light;
        /** 立つ所・立つ時・並ぶ時・散る時 */
        final float[] x, z, y, born, join, part;
        /** 大鳥の体の中での持ち場（模型の座標） */
        final float[] px, py, pz, ps, pv;
        final float[] data;
        final KazeGl.Mesh tori = new KazeGl.Mesh(true), oo = new KazeGl.Mesh(true), nae = new KazeGl.Mesh(true), mizu = new KazeGl.Mesh(false);
        private final float[] one = new float[KazeGl.Mesh.I], mon = new float[96], tmp = new float[3];
        private int nNae;
        private boolean sent;
        private final Quaternionf rot = new Quaternionf();
        private final Vector3f vec = new Vector3f();
        final Vec3 mid;
        final double face;

        Mure(FxContext c, LivingEntity who) {
            this.c = c;
            this.who = who;
            from = c.pos;
            at = c.target;
            f = c.dir;
            high = c.param(0, SORA);
            ground = c.ground(MIZU + 4);
            mid = from.add(f.scale(3));
            face = from.y + 0.07;
            n = FxQuality.current().ordinal() == 0 ? 420 : 1000;
            x = new float[n];
            y = new float[n];
            z = new float[n];
            born = new float[n];
            join = new float[n];
            part = new float[n];
            px = new float[n];
            py = new float[n];
            pz = new float[n];
            ps = new float[n];
            pv = new float[n];
            data = new float[n * KazeGl.Mesh.I];
            int l = LevelRenderer.getLightColor(c.level, BlockPos.containing(from.add(0, 1.5, 0)));
            light = (l >> 4 & 15) + (l >> 20 & 15) * 16;
            RandomSource r = RandomSource.create(1009);
            Vec3 right = new Vec3(-f.z, 0, f.x);
            // 最初の三羽は、カメラと術者の目の前から立つ
            float[][] first = {{1.7F, 3.6F}, {-2.2F, 5.4F}, {3.4F, 6.6F}, {-3.8F, 3.2F}, {0.6F, 8.2F}};
            for (int i = 0; i < n; i++) {
                double a = r.nextDouble() * Math.PI * 2, q = 2.4 + 11 * Math.sqrt(r.nextDouble());
                Vec3 p = i < first.length ? right.scale(first[i][0]).add(f.scale(first[i][1])) : f.scale(3).add(Math.cos(a) * q, 0, Math.sin(a) * q);
                x[i] = (float) p.x;
                z[i] = (float) p.z;
                y[i] = (float) Math.max(0, ground.height(from.x + p.x, from.z + p.z) - from.y);
                born[i] = TOBITATSU + 24 * (float) Math.pow(i / (n - 1F), 0.40) + (i > 5 ? 1.5F * r.nextFloat() : 0);
                join[i] = Math.max(born[i] + 7, YORU + 9 * r.nextFloat());
                if (r.nextFloat() < 0.80F) {
                    float s = 0.04F + 0.96F * r.nextFloat(), v = r.nextFloat();
                    ps[i] = s * (r.nextBoolean() ? 1 : -1);
                    pv[i] = v;
                    px[i] = 0.06F + 0.89F * s;
                    pz[i] = Mth.lerp(v, mae(s), ato(s));
                    py[i] = 0.055F + 0.018F * r.nextFloat();
                } else {
                    float v = r.nextFloat();
                    ps[i] = 0;
                    double b = r.nextDouble() * Math.PI * 2;
                    float w = v < 0.12F ? 0.03F : 0.085F;
                    px[i] = (float) Math.cos(b) * w;
                    py[i] = (float) Math.sin(b) * w;
                    pz[i] = -0.38F + 0.80F * v;
                }
                part[i] = NUKE + 0.5F + 5.5F * r.nextFloat();
            }
            sagi(tori, 1);
            sagi(oo, 3);
            tori.upload(true);
            oo.upload(true);
            nawashiro(r, right);
        }

        /** 翼の前の縁と後ろの縁（付け根からの割合 s → 前後） */
        static float mae(float s) {
            return 0.13F + 0.12F * Mth.sin(s * 2.7F) - 0.30F * s * s;
        }

        static float ato(float s) {
            return mae(s) - (0.36F + 0.10F * Mth.sin(s * 3.4F)) * (float) Math.pow(Math.max(0, 1 - Math.pow(s, 5)), 0.6) - 0.02F;
        }

        /** 鷺の模型。fine=細かさ */
        private static void sagi(KazeGl.Mesh m, int fine) {
            // 体の輪切り: 前後・半径・高さ・素材。首は S にたたんで胸の前に収まる
            float[][] b = {{-.44F, .012F, .0F, 0}, {-.36F, .055F, .0F, 0}, {-.22F, .088F, -.005F, 0}, {-.05F, .112F, -.015F, 0}, {.10F, .115F, -.022F, 0}, {.20F, .100F, -.025F, 0}, {.27F, .088F, -.022F, 0}, {.325F, .082F, -.020F, 0}, {.37F, .060F, .012F, 0},
                {.41F, .046F, .052F, 0}, {.455F, .047F, .074F, 0}, {.50F, .036F, .074F, 0}, {.525F, .022F, .069F, 2}, {.62F, .012F, .062F, 2}, {.72F, .002F, .055F, 2}};
            int side = fine > 1 ? 14 : 6;
            for (int i = 0; i + 1 < b.length; i++) for (int k = 0; k < side; k++) {
                float a0 = k * Mth.TWO_PI / side, a1 = (k + 1) * Mth.TWO_PI / side, mat = b[i][3] > 0 ? 2 : 0;
                for (int q = 0; q < 4; q++) {
                    float[] r = q == 1 || q == 2 ? b[i + 1] : b[i];
                    float a = q >= 2 ? a1 : a0, sx = Mth.cos(a), sy = Mth.sin(a);
                    m.vertex(sx * r[1], sy * r[1] * 1.1F + r[2], r[0], sx, sy, 0, i / 14F, k / (float) side, mat, sy * 0.5F);
                }
            }
            // 目
            for (int s = -1; s <= 1; s += 2) for (int q = 0; q < 4; q++) m.vertex(s * 0.0425F, 0.082F + (q >= 2 ? .010F : -.010F), 0.478F + (q == 1 || q == 2 ? .010F : -.010F), s, 0, 0, 0, 0, 4, 0);
            // 脚: まっすぐ後ろへ流す
            for (int s = -1; s <= 1; s += 2) for (int w = 0; w < 2; w++) for (int q = 0; q < 4; q++) {
                float g = q == 1 || q == 2 ? 1 : 0, d = (q >= 2 ? 1 : -1) * (fine > 1 ? .008F : .009F);
                m.vertex(s * (.028F - .010F * g) + (w == 0 ? d : 0), -.012F - .022F * g + (w == 1 ? d : 0), -.34F - (fine > 1 ? .50F : .30F) * g, 0, 1, 0, g, 0, 3, 0);
            }
            // 冠の飾り羽（後ろへ二筋）
            for (int s = -1; s <= 1; s += 2) for (int q = 0; q < 4; q++) {
                float g = q == 1 || q == 2 ? 1 : 0;
                m.vertex(s * (.012F + .016F * g), .118F - .010F * g + (q >= 2 ? .007F : 0) * (1 - g), .44F - .17F * g, 0, 1, 0, 0, 0, 0, .3F);
            }
            int span = fine > 1 ? 22 : 5, chord = fine > 1 ? 8 : 2;
            for (int s = -1; s <= 1; s += 2) for (int i = 0; i < span; i++) for (int k = 0; k < chord; k++) for (int q = 0; q < 4; q++) {
                float u = (i + (q == 1 || q == 2 ? 1 : 0)) / (float) span, v = (k + (q >= 2 ? 1 : 0)) / (float) chord;
                m.vertex(s * (0.045F + 0.905F * u), 0.045F + 0.030F * Mth.sin(v * Mth.PI) * (1 - 0.6F * u), Mth.lerp(v, mae(u), ato(u)), 0, 1, 0, u, v, 1, 0.4F - 0.5F * v);
            }
        }

        /** 水の円盤と、植えたばかりの早苗の列 */
        private void nawashiro(RandomSource r, Vec3 right) {
            int rings = 20, seg = 56;
            for (int i = 0; i < rings; i++) for (int k = 0; k < seg; k++) for (int q = 0; q < 4; q++) {
                float u = (i + (q == 1 || q == 2 ? 1 : 0)) / (float) rings, a = (k + (q >= 2 ? 1 : 0)) * Mth.TWO_PI / seg, rad = u * MIZU, px = Mth.cos(a) * rad, pz = Mth.sin(a) * rad;
                float under = (float) Math.max(0, face - ground.height(mid.x + px, mid.z + pz) - 0.15);
                mizu.vertex(px, 0, pz, 0, 1, 0, u, k / (float) seg, under, 0);
            }
            for (int b = 0; b < 5; b++) {
                float a = b * 1.31F, dx = Mth.cos(a), dz = Mth.sin(a), tall = 0.7F + 0.3F * hash(b + 4);
                for (int q = 0; q < 4; q++) {
                    float g = q >= 2 ? 1 : 0, w = (q == 1 || q == 2 ? 1 : -1) * 0.028F * (1 - 0.8F * g);
                    nae.vertex(dx * (.02F + .20F * g * tall) - dz * w, g * tall, dz * (.02F + .20F * g * tall) + dx * w, dx * .5F, .7F, dz * .5F, 1, g, 5, 0);
                }
            }
            nae.upload(true);
            float[] v = new float[700 * KazeGl.Mesh.I];
            int m = 0;
            for (float i = -13; i <= 13 && m < 700; i += 1.25F) for (float k = -13; k <= 13 && m < 700; k += 0.8F) {
                if (i * i + k * k > 164 || Math.abs(i) < 0.9F && k + 3 > -1.6F && k + 3 < 1.6F) continue;
                Vec3 p = mid.add(right.scale(i + 0.10 * (r.nextFloat() - 0.5))).add(f.scale(k + 0.14 * (r.nextFloat() - 0.5)));
                if (Math.abs(ground.height(p.x, p.z) - from.y) > 0.35) continue;
                float[] a = {(float) (p.x - from.x), (float) (face - from.y - 0.02), (float) (p.z - from.z), 0.30F + 0.12F * r.nextFloat(), r.nextFloat() * 6.28F, 0, 0, r.nextFloat() * 6, light, r.nextFloat(), 0, 0};
                System.arraycopy(a, 0, v, m++ * KazeGl.Mesh.I, KazeGl.Mesh.I);
            }
            nNae = m;
            naeData = v;
        }

        private float[] naeData;

        /** 大鳥の向き。進む方へ嘴を向け、羽ばたく時は胸を起こす */
        private float[] muki(float t) {
            if (t < OCHIRU) {
                float rear = key(t, 36, .10F, 43, .34F, 47, .02F, 55, .40F, 59, .06F, 66, .30F);
                return new float[]{(float) Math.atan2(f.x, f.z), rear, 0};
            }
            Vec3 w = michi(from, at, f, high, t + 0.6).subtract(michi(from, at, f, high, t - 0.6));
            float k = CoreCurve.smooth((t - OCHIRU) / 5), pit = (float) Math.atan2(w.y, w.horizontalDistance());
            double back = w.dot(f);
            // 後ろへ回り込む間は、体を返さずに背から落ちる
            return new float[]{(float) Math.atan2(f.x, f.z), Mth.lerp(k, .30F, back < 0 ? -0.9F : pit), 0.5F * Mth.sin(Mth.clamp((t - OCHIRU) / (NUKE - OCHIRU), 0, 1) * Mth.PI)};
        }

        /** 持ち場の点を、羽ばたきごと世界へ写す */
        private void slot(int i, Vec3 o, float[] m, float[] w, float size, float[] out) {
            float lx = px[i], ly = py[i], lz = pz[i];
            if (ps[i] != 0) {
                float s = Math.abs(ps[i]), sg = Math.signum(ps[i]), xe = 0.42F, in = Math.min(lx, xe), far = Math.max(lx - xe, 0), a2 = w[0] + w[1] + w[3] * s * s;
                float qx = in * Mth.cos(w[0]) + far * Mth.cos(a2), qy = in * Mth.sin(w[0]) + far * Mth.sin(a2);
                qx *= 1 - 0.50F * w[2];
                ly += qy - (pv[i] - 0.3F) * 0.16F * s * w[0];
                lz -= w[2] * (0.10F + 0.62F * s) * CoreCurve.smooth(s / 0.4F);
                lx = sg * qx;
            }
            rot.identity().rotateY(m[0]).rotateX(-m[1]).rotateZ(m[2]);
            vec.set(lx, ly, lz).mul(size).rotate(rot);
            out[0] = (float) (o.x - from.x) + vec.x;
            out[1] = (float) (o.y - from.y) + vec.y;
            out[2] = (float) (o.z - from.z) + vec.z;
        }

        /** 1羽の居場所 */
        private void where(int i, float t, float[] out) {
            float a = t - born[i], h1 = hash(i * 3 + 1), h2 = hash(i * 7 + 2), h3 = hash(i * 11 + 5);
            // 立つ: 二、三歩駆けて、低く滑ってから巻き昇る
            float r0 = Mth.sqrt(x[i] * x[i] + z[i] * z[i]), a0 = (float) Math.atan2(z[i], x[i]), climb = CoreCurve.smooth(a / 26F), r = Mth.lerp(CoreCurve.smooth(a / 15F), r0, 3.4F + 4.2F * h1), an = a0 + (0.055F + 0.045F * h2) * a * Math.min(1, a / 6F) * 1.7F;
            float ox = Mth.cos(an) * r, oz = Mth.sin(an) * r, oy = y[i] + 0.25F + 1.2F * CoreCurve.out(a / 9F) + (high * 0.92F + 3 * h3) * climb;
            float k = CoreCurve.smooth((t - join[i]) / 11F);
            if (k > 0) {
                float tt = Math.min(t, part[i]);
                slot(i, michi(from, at, f, high, tt), muki(tt), tsubasa(tt), OO, tmp);
                ox = Mth.lerp(k, ox, tmp[0]);
                oy = Mth.lerp(k, oy, tmp[1]) + 1.6F * Mth.sin(k * Mth.PI) * (h1 - 0.3F);
                oz = Mth.lerp(k, oz, tmp[2]);
            }
            float b = t - part[i];
            if (b > 0) {
                // 散る: 進んでいた勢いのまま、扇に開いて空へ
                float s = 26 * (1 - (float) Math.exp(-b * 0.045F)), side = (h1 - 0.5F) * 2, up = 0.10F + 0.75F * h2;
                Vec3 rt = new Vec3(-f.z, 0, f.x);
                float w = 0.8F * Mth.sin(b * 0.12F + h3 * 6);
                ox += (float) (f.x * s * (0.55F + 0.45F * h3) + rt.x * (side * s * 0.75F + w));
                oz += (float) (f.z * s * (0.55F + 0.45F * h3) + rt.z * (side * s * 0.75F + w));
                oy += up * s + 0.010F * b * b * (0.3F + h1);
            }
            out[0] = ox;
            out[1] = oy;
            out[2] = oz;
        }

        private final float[] p0 = new float[3], p1 = new float[3];

        @Override
        public boolean draw(KazeGl.Frame fr) {
            float t = fr.tick - t0 + fr.partial;
            if (t > OWARI + 30 || !who.isAlive() && t < SORO || who.isRemoved()) return false;
            Vec3 right = new Vec3(-f.z, 0, f.x), sun = f.scale(0.80).add(right.scale(-0.36)).add(0, 0.46, 0).normalize();
            float gone = CoreCurve.smooth((t - NUKE - 6) / 26), wet = CoreCurve.out(t / 13);
            double off = face - fr.cam.y;
            // ---- 水面。いまの絵を写してから張る
            FxShader g = KazeGl.shader("futon_sagi_mizu", "futon_sagi_mizu");
            boolean water = g != null && gone < 1;
            if (water) {
                int scene = KazeGl.scene();
                fr.use(g, new Vec3(mid.x, face, mid.z));
                GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
                GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, scene);
                for (int k = 0; k < 24; k++) {
                    int i = k < 5 ? k : 5 + (k - 5) * 9 % 170;
                    mon[k * 4] = (float) (x[i] + from.x - mid.x);
                    mon[k * 4 + 1] = (float) (z[i] + from.z - mid.z);
                    mon[k * 4 + 2] = t - born[i];
                    mon[k * 4 + 3] = k < 5 ? 1 : 0.55F;
                }
                float blow = t >= HITO && t < HITO + 14 ? 1.5F + MIZU * CoreCurve.out((t - HITO) / 14) : 0;
                g.set("Scene", 0).set("Layers", (float) FxShared.tileLayer("noise"), (float) FxShared.tileLayer("smoke"), 0F, 0F).setArray4("Mon", mon).set("Hirogari", wet, gone, MIZU, blow).set("Ten", 0.30F, 0.45F, 0.55F).set("Chi", 0.88F, 0.82F, 0.70F)
                    .set("SunDir", (float) sun.x, (float) sun.y, (float) sun.z).set("LightOne", (float) (light % 16), (float) (light / 16));
                if (!sent) mizu.upload(true);
                mizu.draw();
            }
            if (!sent) nae.instances(naeData, nNae, true);
            sent = true;
            // ---- 群れ
            int m = 0;
            float dt = 0.4F, big = CoreCurve.smooth((t - SORO + 4) / 7) * (1 - CoreCurve.smooth((t - NUKE - 0.5F) / 5));
            for (int i = 0; i < n; i++) {
                float a = t - born[i];
                if (a < 0) continue;
                float away = CoreCurve.smooth((t - part[i] - 18) / 26);
                if (away >= 1) continue;
                where(i, t, p0);
                where(i, t + dt, p1);
                float dx = p1[0] - p0[0], dy = p1[1] - p0[1], dz = p1[2] - p0[2], h = Mth.sqrt(dx * dx + dz * dz), k = CoreCurve.smooth((t - join[i]) / 11F), rate = 0.62F + 0.24F * hash(i + 9);
                boolean held = k > 0.92F && t < part[i];
                // 並び終えたら、半分は大鳥の羽の下へ隠れる
                if (held && big > 0.98F && i % 5 > 1) continue;
                float yaw = (float) Math.atan2(dx, dz), pit = Mth.clamp((float) Math.atan2(dy, h + 0.02F), -1.1F, 0.8F), roll = 0;
                if (k > 0 && t < part[i]) {
                    // 並んだ鷺は、大鳥の羽になって同じ方を向く
                    float[] mk = muki(t);
                    yaw = Mth.rotLerp(k, yaw * Mth.RAD_TO_DEG, mk[0] * Mth.RAD_TO_DEG + ps[i] * -14) * Mth.DEG_TO_RAD;
                    pit = Mth.lerp(k, pit, mk[1] * 0.9F);
                    roll = k * ps[i] * tsubasa(t)[0] * 0.9F;
                } else roll = -0.45F * Mth.sin(a * 0.05F + i);
                float size = (0.62F + 0.26F * hash(i + 21)) * Math.min(1, 0.35F + a / 5) * (1 - (i % 5 > 1 ? 1F : 0.62F) * (held ? big : 0)) * (1 - away) * (1 + 0.5F * CoreCurve.smooth((t - part[i]) / 8));
                int o = m++ * KazeGl.Mesh.I;
                data[o] = p0[0];
                data[o + 1] = p0[1];
                data[o + 2] = p0[2];
                data[o + 3] = size;
                data[o + 4] = yaw;
                data[o + 5] = pit;
                data[o + 6] = roll;
                data[o + 7] = a * rate * (a < 8 ? 1.4F : 1) + hash(i + 33) * 6;
                data[o + 8] = light;
                data[o + 9] = hash(i + 51);
                data[o + 10] = held ? 0.55F * big : 0;
                data[o + 11] = 0;
            }
            if (m > 0) tori.instances(data, m, false);
            if (big > 0.01F) {
                Vec3 o = michi(from, at, f, high, t);
                float[] mk = muki(t);
                one[0] = (float) (o.x - from.x);
                one[1] = (float) (o.y - from.y);
                one[2] = (float) (o.z - from.z);
                one[3] = OO;
                one[4] = mk[0];
                one[5] = mk[1];
                one[6] = mk[2];
                one[8] = light;
                one[9] = 0.3F;
                one[11] = 1 - big;
                oo.instances(one, 1, false);
            }
            float[] w = tsubasa(t);
            for (int pass = 0; pass < 2; pass++) {
                boolean mirror = pass == 1;
                if (mirror && (!water || off > -0.05 || wet < 0.6F)) break;
                for (int kind = 0; kind < 3; kind++) {
                    if (kind == 1 && big <= 0.01F || kind == 0 && m == 0 || kind == 2 && gone > 0.6F) continue;
                    FxShader s = kind == 1 ? mirror ? KazeGl.shader("futon_sagi", "futon_sagi", "OO", "MIZU") : KazeGl.shader("futon_sagi", "futon_sagi", "OO") : mirror ? KazeGl.shader("futon_sagi", "futon_sagi", "MIZU") : KazeGl.shader("futon_sagi", "futon_sagi");
                    if (s == null) continue;
                    fr.use(s, from);
                    s.set("Tsubasa", w[0], w[1], w[2], w[3]).set("Kagami", (float) off, (float) (mid.x - fr.cam.x), (float) (mid.z - fr.cam.z), MIZU * Math.min(1, wet)).set("NoiseLayer", (float) FxShared.tileLayer("noise"))
                        .set("SunDir", (float) sun.x, (float) sun.y, (float) sun.z).set("Kasumi", 0.66F, 0.74F, 0.76F).set("Kieru", gone);
                    if (kind == 0) tori.draw(m);
                    else if (kind == 1) oo.draw(1);
                    else if (wet > 0.9F) nae.draw(nNae);
                }
            }
            return true;
        }

        @Override
        public void close() {
            for (KazeGl.Mesh q : new KazeGl.Mesh[]{tori, oo, nae, mizu}) q.delete();
        }
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(FxContext c, LivingEntity e, Vec3 from, Vec3 at, Vec3 f, Vec3 right, float high, long t0) {
        Supplier<Vec3> tori = () -> michi(from, at, f, high, Mth.clamp(FxEngine.ticks() - t0 + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), 0, NUKE + 12));
        CutList l = CutList.of(e, JutsuRank.A);
        // 一: 水面すれすれ。立つ鷺とその影から、そのまま空へ振り上げる
        Vec3 water = from.add(f.scale(4.5)).add(0, 0.2, 0), top = at.subtract(f.scale(2.5)).add(0, high + 0.5, 0);
        l.cut(HITO - 3).from(l.me(2.6, 0.62, -3.4)).to(l.me(3.0, 0.95, -4.6)).look(CutList.at(water)).lookTo(CutList.at(top.lerp(water, 0.24))).fov(-0.04F, 0.10F).ease(t -> t < 0.42 ? 0.16 * CutList.inOut(t / 0.42) : 0.16 + 0.84 * CutList.inOut((t - 0.42) / 0.58));
        // 二: 的の足もとから見上げる、ふた羽ばたき
        int s = l.side(at, 8, 1.2, -3, at.add(0, 5, 0));
        l.cut(OCHIRU + 1 - HITO + 3).from(l.aim(at, s * 7.4, 1.1, -5.0)).to(l.aim(at, s * 6.6, 0.8, -6.2)).look(CutList.at(at.add(0, high * 0.46, 0).subtract(f.scale(1)))).fov(0.10F, 0.16F).free().wipe(Sakuga.Wipe.HARAI, 6, 0xF7F2E4);
        // 三: 的の向こうで待ち受ける。大鳥が水を割って、カメラの脇を抜けていく
        l.cut(NUKE + 11 - OCHIRU - 1).from(l.aim(at, -s * 2.7, 1.5, -8.5)).to(l.aim(at, -s * 3.1, 1.35, -7.6)).look(() -> at.add(0, 1.6, 0).lerp(tori.get(), 0.72)).roll(0, -s * 5).fov(0.04F, 0.14F).free();
        l.out(12);
        l.gaze(1, 6, () -> from.add(f.scale(5)).add(0, 0.3, 0), 0.75F).gaze(TOBITATSU + 6, 12, () -> from.add(f.scale(6)).add(0, 4.2, 0), 0.6F, 2, 0).gaze(YORU + 4, 12, () -> top, 0.80F, -2, 0).gaze(HITO + 1, 4, () -> at.add(0, high * 0.45, 0), 0.75F, 0, -0.2F)
            .gaze(FUTA + 2, 5, () -> at.add(0, high * 0.7, 0), 0.75F).gaze(OCHIRU + 2, 5, tori, 0.8F, 3, 0).gaze(NUKE + 6, 14, () -> at.add(f.scale(20)).add(0, 9, 0), 0.6F).gaze(OWARI - 10, 12, null, 0);
        l.play();
    }
}
