package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kagekiri.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 影切り鋏の見た目。切った影は、その者の形をした一枚の紙として、めくれ、舞い、折られ、また広がる */
final class KagekiriFx {
    private static final FxRamp HAGANE = FxRamp.stops(0F, 0x181428, 0.4F, 0x6A5AA8, 0.75F, 0xD8CCFF, 1F, 0xFFFFFF);
    /** 紙の影: 表は墨、反った所に薄い藤色の照り */
    private static final FxRamp KOGUCHI = FxRamp.stops(0F, 0x8C7CC8, 0.5F, 0xB4A8E4, 1F, 0xE4DCFF);
    private static final FxRamp KAMI = FxRamp.stops(0F, 0x030306, 0.42F, 0x0B0914, 0.72F, 0x2A2148, 0.9F, 0x7A68B8, 1F, 0xC8BCF0);
    private static final float NOBI = 1.35F;
    /** しまってある影 */
    private static final Map<Integer, Kami> SHIMATTA = new HashMap<>();

    private KagekiriFx() {}

    static void register() {
        FxRegistry.register("eiton/kagekiri/hasami", KagekiriFx::hasami);
        FxRegistry.register("eiton/kagekiri/hagareru", KagekiriFx::hagareru);
        FxRegistry.register("eiton/kagekiri/kaesu", KagekiriFx::kaesu);
    }

    // ------------------------------------------------------------ 紙になった影

    /** 紙の上の点 (x=横, y=足から頭, z=わずかな厚み) → 置く場所（原点からの差、世界の軸） */
    private interface Ori {
        void at(float x, float y, float z, Vector3f o);
    }

    private static final class Kami {
        private final float[] q;
        private final FxCapture out = new FxCapture();
        final float h, w;

        /** 正面（獣なら真横）の輪郭を採り、細かく割って曲げられる紙にする */
        Kami(LivingEntity e) {
            FxCapture c = Kage.utsushi(e, 1);
            out.texture = c.texture;
            float[] f = c.faces();
            double yaw = Math.toRadians(e.yBodyRot), cs = Math.cos(yaw), sn = Math.sin(yaw);
            float x0 = 9, x1 = -9, z0 = 9, z1 = -9, hh = 0.1F;
            for (int i = 0; i < f.length; i += 8) {
                float x = (float) (f[i] * cs + f[i + 2] * sn), z = (float) (-f[i] * sn + f[i + 2] * cs), nx = (float) (f[i + 5] * cs + f[i + 7] * sn), nz = (float) (-f[i + 5] * sn + f[i + 7] * cs);
                f[i] = x;
                f[i + 2] = z;
                f[i + 5] = nx;
                f[i + 7] = nz;
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x);
                z0 = Math.min(z0, z);
                z1 = Math.max(z1, z);
                hh = Math.max(hh, f[i + 1]);
            }
            boolean yoko = z1 - z0 > (x1 - x0) * 1.35F && e.getBbHeight() < e.getBbWidth() * 1.8F; // 腕を突き出した人の形を、獣と取り違えない
            int mai = f.length / 32, n = mai < 130 ? 3 : mai < 420 ? 2 : 1, k = 0;
            float[] g = new float[f.length / 32 * n * n * 20];
            float hw = 0.1F;
            for (int i = 0; i + 32 <= f.length; i += 32) {
                float s = yoko ? f[i + 5] : f[i + 7];
                if (s < 0.3F) continue;
                for (int a = 0; a < n; a++) for (int b = 0; b < n; b++) for (int v = 0; v < 4; v++) {
                    float p = (a + (v == 1 || v == 2 ? 1 : 0)) / (float) n, r = (b + (v >= 2 ? 1 : 0)) / (float) n;
                    for (int m = 0; m < 5; m++) {
                        float t = (1 - r) * ((1 - p) * f[i + m] + p * f[i + 8 + m]) + r * ((1 - p) * f[i + 24 + m] + p * f[i + 16 + m]);
                        g[k + m] = t;
                    }
                    if (yoko) {
                        float t = g[k];
                        g[k] = -g[k + 2];
                        g[k + 2] = t;
                    }
                    hw = Math.max(hw, Math.abs(g[k]));
                    k += 5;
                }
            }
            q = java.util.Arrays.copyOf(g, k);
            h = hh;
            w = hw;
        }

        /** 表も裏も黒い紙と、その間からわずかにずれて覗く紙の小口 */
        void draw(FxDraw d, float kake, Ori o) {
            nuru(d, KOGUCHI, kake, 0.028F, 0, o);
            nuru(d, KAMI, kake, 0, 0.012F, o);
            nuru(d, KAMI, kake, 0, -0.012F, o); // 裏も黒
        }

        private void nuru(FxDraw d, FxRamp iro, float kake, float zure, float oku, Ori o) {
            Vector3f[] p = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
            Vector3f a = new Vector3f(), b = new Vector3f();
            out.model((ps, bf) -> {
                for (int i = 0; i < q.length; i += 20) {
                    for (int v = 0; v < 4; v++) o.at(q[i + v * 5] + zure, q[i + v * 5 + 1] - zure, q[i + v * 5 + 2] * 0.015F + oku, p[v]);
                    a.set(p[2]).sub(p[0]).cross(b.set(p[3]).sub(p[1]));
                    if (a.lengthSquared() < 1e-9F) a.set(0, 1, 0);
                    a.normalize();
                    for (int v = 0; v < 4; v++) out.addVertex(p[v].x, p[v].y, p[v].z).setUv(q[i + v * 5 + 3], q[i + v * 5 + 4]).setNormal(a.x, a.y, a.z);
                }
            });
            d.captured(FxStyle.ghost(out.texture).ramp(iro).glow(0).bloom(0).lit(0).soft(0).solid(true).erode(kake), out);
        }
    }

    /** 折り目 1..3。三度折って八つ折りにする */
    private static void oru(Vector3f p, float h, float w, float k1, float k2, float k3) {
        // 一: 足の側を頭の側へ
        if (p.y < 0 && k1 > 0) tatamu(p, k1, true, 0.012F);
        float c1 = h * 0.25F * k1;
        p.y -= c1;
        // 二: 左を右へ
        if (p.x < 0 && k2 > 0) tatamu(p, k2, false, 0.024F);
        p.x -= w * 0.5F * k2;
        // 三: もう一度、下から上へ
        if (p.y < 0 && k3 > 0) tatamu(p, k3, true, 0.05F);
        p.y -= h * 0.125F * k3;
    }

    private static void tatamu(Vector3f p, float k, boolean tate, float atsumi) {
        double a = Math.PI * k, r = tate ? -p.y : -p.x;
        double c = -Math.cos(a) * r, s = Math.sin(a) * r;
        float z = p.z;
        if (tate) p.y = (float) c;
        else p.x = (float) c;
        p.z = (float) (z * Math.cos(a) + s + atsumi * k);
    }

    /** 影の落ちる向き: 術者から見て横、すこし奥。相手の体に隠れない所 */
    private static Vec3 muki(Vec3 f) {
        return f.yRot(1.05F);
    }

    /** 影を扱う手元。自分の目からは画面の下寄り */
    private static Vec3 te(Entity e, float partial, float mae) {
        Vec3 f = e.getViewVector(partial);
        if (FxAnchor.firstPerson(e)) return e.getEyePosition(partial).add(f.scale(1.15 + mae)).add(0, -0.46, 0);
        Vec3 r = BoneSources.pos(e, "hand_r", partial), l = BoneSources.pos(e, "hand_l", partial), b = Vec3.directionFromRotation(0, e instanceof LivingEntity x ? Mth.rotLerp(partial, x.yBodyRotO, x.yBodyRot) : e.getYRot());
        return r.add(l).scale(0.5).add(b.scale(0.16 + mae));
    }

    // ------------------------------------------------------------ 鋏

    private static void hasami(FxContext c) {
        if (!(c.entity() instanceof LivingEntity me)) return;
        Vec3 at = c.target, f = c.dir.multiply(1, 0, 1).normalize(), from = me.position();
        LivingEntity foe = c.targetEntity() instanceof LivingEntity l ? l : null;
        float se = foe == null ? 1 : (float) Math.pow(Mth.clamp(foe.getBbWidth() / 0.6F, 1, 4), 0.7);
        double dist = at.subtract(from).multiply(1, 0, 1).length(), naga = 3.1 * se;
        // 近い相手には横から回り込む
        Vec3 g = f.yRot((float) -(0.30 + 1.0 * CoreCurve.clamp((float) ((4.4 * se - dist) / 3.4))));
        FxModel m = new FxModel("jutsu/kagekiri_hasami").wind(0);
        FxStyle s = m.plain().lit(0.85F).glow(0.04F).solid(true).fresnel(0.25F, 0.35F);
        FxStyle ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0);
        // 口の開き（度）。骨の角度は毎フレーム作り直されるので、差し込み口から決める
        float[] kuchi = {0};
        m.body.animator.add((b, motion, time, dt) -> {
            b.setRotation(b.bone("ha_r"), 0, 0, -kuchi[0], 1);
            b.setRotation(b.bone("ha_l"), 0, 0, kuchi[0], 1);
        });
        Vec3 deru = at.subtract(g.scale(naga * 0.72 + Math.min(4.5, Math.max(1.2, dist * 0.55)))), tomaru = at.subtract(g.scale(naga * 0.80));
        NkSounds.play(c.level, deru, "eiton.kagekiri.hiraku", 1.5F, 1F);
        c.after(KIRU - 1, () -> NkSounds.play(c.level, at.add(0, 0.3, 0), "eiton.kagekiri.shakin", 2.2F, 1F));
        // 切られる影。はじめから足もとに伸びて、鋏を待つ
        if (foe != null) c.draw(KIRU, (d, t, age) -> {
            if (foe.isAlive()) Kage.kage(d, Kage.utsushi(foe, d.partial()), foe.getPosition(d.partial()), muki(f), NOBI * CoreCurve.out((age + 0.5F) / 5F), 0, 0);
        });
        c.draw(24, (d, t, age) -> {
            float in = CoreCurve.back(age / 3.2F), go = CoreCurve.in(CoreCurve.clamp((age - 2.2F) / 4.8F)), out = CoreCurve.smooth((age - KIRU - 6) / 7F);
            if (out >= 1) return;
            // 口: 開き → 溜めてさらに開き → 一息に閉じて、行き過ぎて戻る
            float hiraki = age < KIRU - 1.2F ? 15 * CoreCurve.out((age - 0.8F) / 3) + 5 * CoreCurve.smooth((age - 5) / 2.6F) : Mth.lerp(CoreCurve.clamp((age - KIRU + 1.2F) / 1.2F), 20, -3.5F) * (age > KIRU ? (float) Math.exp(-(age - KIRU) * 0.9) : 1);
            Vec3 p = deru.lerp(tomaru, go);
            double y = Kage.takasa(c.level, p, at.y), agaru = Math.max(0, age - KIRU - 4);
            Vec3 o = new Vec3(p.x, y - 0.5 * (1 - in) + 0.62 * se + 0.035 * agaru * agaru, p.z);
            if (age < 7) d.decal(ike, new Vec3(p.x, y, p.z), 0.95F * se * in * (1 - go), 0, 0.9F);
            float furue = age > KIRU ? 2.4F * Mth.sin(age * 4.4F) * (float) Math.exp(-(age - KIRU) * 0.6) : 0;
            d.at(o).face(g).rotX((float) (90 + 9.5 / Math.sqrt(se) + 26 * (1 - in) - 5.5 * agaru)).rotY(furue);
            kuchi[0] = hiraki;
            m.draw(d, (float) (naga / 66 * 16), s.erode(Math.max(out, 1 - CoreCurve.clamp(age / 2.2F))));
        });
        // 走った跡に、地の埃が二筋
        for (int i = 3; i < KIRU - 1; i++) {
            float u = CoreCurve.in(CoreCurve.clamp((i - 2.2F) / 4.8F));
            c.after(i, () -> {
                Vec3 q = deru.lerp(tomaru, u).add(g.scale(naga * 0.75)), p = new Vec3(q.x, Kage.takasa(c.level, q, q.y), q.z), r = new Vec3(-g.z, 0, g.x).scale(0.55 * se);
                for (int k = -1; k <= 1; k += 2) c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p.add(r.scale(k))).ring(0.12F, 0.5F).dir(new Vec3(0, 1, 0), 40).speed(0.02F, 0.07F).drag(0.86F).life(7, 12).size(0.16F, 0.34F).alpha(Curve.HOLD_FADE).playSpeed().burst(2);
            });
        }
        c.after(KIRU, () -> {
            Vec3 r = new Vec3(-g.z, 0, g.x);
            FxScreen.shake(0.26F, 5, at, 22);
            FxStyle sen = FxStyle.strip().ramp(HAGANE).heat(1.6F).glow(0.9F).bloom(0.9F).soft(0);
            // 切り口: 踵の下を、白い線が真一文字に抜ける
            c.draw(7, (d, t, age) -> {
                float u = CoreCurve.out(age / 1.6F), v = CoreCurve.smooth((age - 1.8F) / 4.6F);
                Vec3 a = at.add(0, 0.10, 0).subtract(r.scale(1.9 * se)), b = at.add(0, 0.10, 0).add(r.scale(1.9 * se));
                d.beam(sen, a.lerp(b, v), a.lerp(b, u), 0.055F * se * (1 - 0.6F * v));
            });
            c.emit("fire_spark").ramp(HAGANE).glow(1).bloom(0.8F).at(at.add(0, 0.25, 0)).dir(g.add(0, 0.7, 0), 46).speed(0.14F, 0.42F).gravity(0.03F).drag(0.93F).life(6, 13).size(0.03F, 0.07F).streak(2.4F).burst(16);
            c.emit(FxStyle.flare()).ramp(HAGANE).glow(1).bloom(1).at(at.add(0, 0.25, 0)).speed(0, 0).life(4, 5).size(0.9F * se, 1.0F * se).alpha(Curve.BELL).burst(1);
        });
    }

    // ------------------------------------------------------------ めくれて、舞って、折られる

    private static void hagareru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity foe)) return;
        Entity me = c.targetEntity();
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), m = muki(f), r = new Vec3(-m.z, 0, m.x), at = foe.position();
        int naga = (int) c.param(0, NAGASA), hajime = KIRU;
        Kami kami = new Kami(foe);
        SHIMATTA.put(foe.getId(), kami);
        Usukage.hajime(foe, naga);
        float h = kami.h;
        double yuka = Kage.takasa(c.level, at, at.y) + 0.05;
        NkSounds.play(c.level, at, "eiton.kagekiri.hagasu", 1.5F, 1F);
        Vec3[] saigo = {at.add(0, 1.4, 0)};
        c.draw(SHIMAU - KIRU + 1, (d, t, age) -> {
            float p = d.partial(), u = CoreCurve.clamp((age - 12) / (TODOKU - KIRU - 12)), mau = CoreCurve.smooth((age - 4) / 4F);
            if (me != null && !me.isRemoved()) saigo[0] = te(me, p, 0);
            Vec3 te = saigo[0], ima = new Vec3(at.x, yuka, at.z);
            // 舞う紙の向き
            Vec3 kuru = te.subtract(at).multiply(1, 0, 1), k = kuru.lengthSqr() < 0.01 ? f.scale(-1) : kuru.normalize(), yoko = new Vec3(-k.z, 0, k.x);
            double nemuri = Math.pow(1 - u, 0.8), hera = (0.34 * Math.sin(age * 0.62 + 0.6) + 2.2 * u * (1 - u)) * nemuri, neji = (0.52 + 0.30 * Math.sin(age * 0.47)) * nemuri;
            Vec3 X = yoko.scale(Math.cos(neji)).add(k.scale(Math.sin(neji))), Z0 = k.scale(Math.cos(neji)).subtract(yoko.scale(Math.sin(neji))), Y = new Vec3(0, Math.cos(hera), 0).add(Z0.scale(Math.sin(hera))), Z = Z0.scale(Math.cos(hera)).subtract(0, Math.sin(hera), 0);
            Vec3 naka = at.add(m.scale(NOBI * h * 0.45)).add(0, h * 0.5 + 0.30 + 0.10 * Math.sin(age * 0.5), 0).lerp(te, CoreCurve.smooth(u)).add(0, 0.9 * Math.sin(Math.PI * u) * (1 - u), 0).add(yoko.scale(0.6 * Math.sin(u * 6.3) * (1 - u)));
            float sc = Mth.lerp(CoreCurve.smooth(u), 1, 0.92F / Math.max(h, kami.w * 1.6F));
            float k1 = CoreCurve.smooth((age - 18.5F) / 3F), k2 = CoreCurve.smooth((age - 22.5F) / 2.8F), k3 = CoreCurve.smooth((age - 26F) / 2.4F), shimau = CoreCurve.smooth((age - 28.5F) / 2.5F);
            // めくれ: 切り口から先へ、紙が丸まって起きる
            double sen = NOBI * h * CoreCurve.smooth(age / 6.5F) * 1.02, R = 0.24 * h, ma = 2.0;
            d.at(ima);
            kami.draw(d, 0.92F * shimau, (x, y, z, o) -> {
                double s = NOBI * y, q = sen - s, a = s, b = z;
                if (q > 0) {
                    double th = Math.min(q / R, ma), nokori = Math.max(0, q - R * ma);
                    a = sen - R * Math.sin(th) - nokori * Math.cos(ma);
                    b = R * (1 - Math.cos(th)) + nokori * Math.sin(ma) + z;
                }
                double px = m.x * a + r.x * x, py = b, pz = m.z * a + r.z * x;
                if (mau > 0) {
                    float nami = (float) (nemuri * h * (0.11 * Math.sin(y / h * 4.6 + age * 0.85) + 0.05 * Math.sin(x * 3.1 + age * 1.1)));
                    o.set(x, y - h * 0.5F, nami + z);
                    oru(o, h, kami.w, k1, k2, k3);
                    float e = sc * (1 - 0.55F * shimau);
                    double ux = naka.x + (X.x * o.x + Y.x * o.y + Z.x * o.z) * e - ima.x, uy = naka.y + (Y.y * o.y + Z.y * o.z) * e - ima.y, uz = naka.z + (X.z * o.x + Y.z * o.y + Z.z * o.z) * e - ima.z;
                    px = Mth.lerp(mau, px, ux);
                    py = Mth.lerp(mau, py, uy);
                    pz = Mth.lerp(mau, pz, uz);
                }
                o.set((float) px, (float) py, (float) pz);
            });
        });
        // 剥がれる縁から、墨の粉
        c.emit("ink_blot").ramp(Kage.SUMI).glow(0).lit(0).at(at.add(m.scale(0.6)).add(0, 0.1, 0)).ring(0.7F, 0.7F).upward(24).speed(0.05F, 0.14F).gravity(0.012F).life(8, 16).size(0.02F, 0.06F).playSpeed().rate(2.2F, 7);
        int[] ori = {19, 23, 26};
        for (int i = 0; i < 3; i++) {
            int k = i;
            c.after(ori[i] + 1, () -> {
                NkSounds.play(c.level, saigo[0], "eiton.kagekiri.oru", 0.9F, 0.94F + 0.08F * k);
                c.emit("ink_blot").ramp(Kage.SUMI).glow(0).at(saigo[0]).sphere(0.18F, 1).outward().speed(0.02F, 0.06F).gravity(0.01F).life(6, 11).size(0.02F, 0.05F).burst(4);
            });
        }
        c.after(SHIMAU - hajime - 1, () -> NkSounds.play(c.level, saigo[0], "eiton.kagekiri.shimau", 1.0F, 1F));
        // 期限が来ると、影はひとりでに足もとへ帰る
        c.after(naga - 8, () -> {
            if (SHIMATTA.get(foe.getId()) != kami || !foe.isAlive()) return;
            SHIMATTA.remove(foe.getId());
            NkSounds.play(c.level, foe.position(), "eiton.kagekiri.modoru", 0.9F, 1F);
            c.draw(16, (d, t, age) -> {
                if (foe.isRemoved()) return;
                float in = CoreCurve.out(age / 7), out = CoreCurve.smooth((age - 8) / 8);
                Kage.kage(d, Kage.utsushi(foe, d.partial()), foe.getPosition(d.partial()), m, NOBI * in * (1 - 0.7F * out), 0, Math.max(1 - in, out));
            });
        });
    }

    // ------------------------------------------------------------ 投げ返す

    private static void kaesu(FxContext c) {
        if (!(c.entity() instanceof LivingEntity me) || !(c.targetEntity() instanceof LivingEntity foe)) return;
        Kami had = SHIMATTA.remove(foe.getId()), kami = had != null ? had : new Kami(foe);
        float h = kami.h, haba = kami.w, ude = Mth.clamp(foe.getBbWidth() / 0.6F, 0.7F, 3.2F);
        boolean hito = foe.getBbWidth() < 0.95F && h > 1.4F && h < 2.4F;
        FxStyle hada = FxStyle.tile("noise").uvA(1, 2).calm(0.7F).ramp(Kage.SUMI).glow(0).bloom(0).lit(0).soft(0).solid(true).fresnel(0.30F, 0.3F), ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0);
        NkSounds.play(c.level, me.position().add(0, 1.2, 0), "eiton.kagekiri.hirogeru", 1.3F, 1F);
        c.after(TSUKU, () -> NkSounds.play(c.level, foe.position().add(0, 0.8, 0), "eiton.kagekiri.tatsu", 1.3F, 1F));
        Vec3[] saigo = {foe.position()};
        Vec3[] yuka = {foe.position()};
        c.draw(KAERU + 9, (d, t, age) -> {
            float p = d.partial();
            if (!foe.isRemoved() && age < NAGURU) {
                saigo[0] = foe.getPosition(p);
                yuka[0] = new Vec3(saigo[0].x, Kage.takasa(c.level, saigo[0], saigo[0].y), saigo[0].z);
            }
            Vec3 te = te(me, p, 0.25F), v = saigo[0].subtract(me.getPosition(p)).multiply(1, 0, 1), g = v.lengthSqr() < 0.01 ? c.dir : v.normalize(), r = new Vec3(-g.z, 0, g.x);
            double aida = 0.95 + foe.getBbWidth() * 0.5 + 0.25 * ude;
            Vec3 tachi = yuka[0].subtract(g.scale(aida));
            if (age < TATSU) {
                // 懐から出し、振って広げ、投げる。回りながら大きくなって、敵の前へ滑り込む
                float hira = CoreCurve.back((age - 1.5F) / 3.2F), u = CoreCurve.clamp((age - 6) / (TSUKU - 6F)), dai = Mth.lerp(CoreCurve.smooth(u), 0.92F / Math.max(h, haba * 1.6F), 1), tate = CoreCurve.back((age - TSUKU) / (TATSU - TSUKU));
                double mawari = u * Math.PI * 4 + (u >= 1 ? 0 : 0.35 * Math.sin(age * 1.3)), fuse = 0.5 * Math.PI * CoreCurve.smooth(u * 1.4F) * (1 - tate);
                Vec3 naka = te.lerp(tachi.add(0, 0.12, 0), u).add(0, 0.55 * Math.sin(Math.PI * u), 0).add(r.scale(0.5 * Math.sin(Math.PI * u)));
                if (u >= 1) naka = tachi;
                Vec3 o = naka;
                double cs = Math.cos(mawari), sn = Math.sin(mawari), cf = Math.cos(fuse), sf = Math.sin(fuse);
                float moto = u < 1 ? 0.5F : 0.5F * (1 - CoreCurve.smooth((age - TSUKU) / 2F));
                d.at(o);
                kami.draw(d, 0, (x, y, z, q) -> {
                    q.set(x, y - h * 0.5F, (float) (h * 0.06 * Math.sin(y / h * 5 + age * 1.6) * (1 - tate)) + z);
                    oru(q, h, haba, 1 - CoreCurve.clamp(hira * 1.05F), 1 - CoreCurve.clamp(hira * 1.3F), 1 - CoreCurve.clamp(hira * 1.8F));
                    // 板の軸: x=横, y=寝ている時は水平, z=面
                    double qx = q.x, qy = q.y + h * (0.5F - moto), qz = q.z, yy = qy * cf - qz * sf, zz = qy * sf + qz * cf, xx = qx * cs + zz * sn, z2 = -qx * sn + zz * cs;
                    q.set((float) ((r.x * xx + g.x * z2) * dai), (float) (yy * dai + 0.04), (float) ((r.z * xx + g.z * z2) * dai));
                });
                if (age > TSUKU - 1) d.decal(ike, tachi, 1.1F * ude * CoreCurve.back((age - TSUKU + 1) / 4), 1, 0.9F);
                return;
            }
            // 影法師: 持ち主と向き合い、溜めて、殴る
            float tame = CoreCurve.smooth((age - TATSU) / 3.2F), utsu = CoreCurve.out((age - NAGURU + 1.2F) / 1.6F), hiku = CoreCurve.smooth((age - NAGURU - 4) / 5F), kaeru = CoreCurve.smooth((age - KAERU + 3) / 9F);
            if (kaeru >= 1) return;
            Vec3 ashi = tachi.add(g.scale(-0.22 * tame * (1 - utsu) + 0.50 * utsu * (1 - hiku))), nushi = foe.isRemoved() ? yuka[0] : foe.getPosition(p);
            if (kaeru > 0) ashi = ashi.lerp(new Vec3(nushi.x, Kage.takasa(c.level, nushi, nushi.y), nushi.z), CoreCurve.in(kaeru));
            float kuzure = CoreCurve.smooth(kaeru * 2.2F), nobi = age < TATSU + 2 ? 1 + 0.10F * Mth.sin((age - TATSU) * 1.6F) : 1;
            double nori = Math.toRadians(-20 * tame * (1 - utsu) + 27 * utsu * (1 - hiku));
            float hine = -0.55F * tame * (1 - utsu) + 0.75F * utsu * (1 - hiku);
            d.decal(ike, ashi, (1.15F - 0.5F * kaeru) * ude * (1 - CoreCurve.in(kaeru)), 1, 0.9F);
            d.at(ashi).push().face(g).rotX((float) Math.toDegrees(nori)).rotY((float) Math.toDegrees(hine)).scale(1 + 0.5F * kuzure, Math.max(0.03F, nobi * (1 - kuzure)), 1 + 0.5F * kuzure);
            // 向き合わせる: 写した姿の正面を +Z へ
            FxCapture nin = foe.isRemoved() ? null : Kage.utsushi(foe, p);
            if (nin != null && !nin.isEmpty()) {
                float yb = Mth.rotLerp(p, foe.yBodyRotO, foe.yBodyRot);
                double cy = Math.cos(Math.toRadians(yb)), sy = Math.sin(Math.toRadians(yb));
                d.push().rotY(yb);
                // 人の形なら、殴る方の腕は写さず、こちらで描く
                d.captured(Kage.hada(nin).erode(0.8F * kaeru), nin, !hito ? null : (x, y, z) -> {
                    double lx = x * cy + z * sy;
                    return lx < -0.25 && y > 0.62 * h / 1.9 && y < 1.6 * h / 1.9 ? 1 : 0;
                });
                d.pop();
            }
            // 腕: 引き絞って、三倍に伸びる
            if (kuzure < 0.5F) {
                double naga = (0.62 + 0.10 * tame + (aida + 0.15) * 0.95 * utsu * (1 - hiku)) * Math.max(1, ude * 0.8), kata = h * 0.72, w = 0.125 * ude;
                Vec3 mae = new Vec3(0.12 * utsu, -0.75 * (1 - tame) - 0.10 * tame * (1 - utsu) + 0.06 * utsu, 0.25 - 1.0 * tame * (1 - utsu) + 1.0 * utsu).normalize();
                Vec3 ue = new Vec3(0, 1, 0).subtract(mae.scale(mae.y)).normalize(), yk = ue.cross(mae);
                d.cloth(hada, 4, 9, (s, l, n) -> {
                    double ko = l > 0.74 ? 1.42 : 1 - 0.18 * Math.sin(l / 0.74 * Math.PI) * utsu * (1 - hiku), fu = l >= 1 ? 0 : l > 0.97 ? 0.9 : 1, a = (s * 4 + 0.5) * Math.PI / 2, x = Math.cos(a) * 1.414 * w * ko * fu, y = Math.sin(a) * 1.414 * w * ko * fu, z = naga * Math.min(l, 0.985);
                    n.set((float) (-0.25 * ude - w + yk.x * x + ue.x * y + mae.x * z), (float) (kata + yk.y * x + ue.y * y + mae.y * z), (float) (yk.z * x + ue.z * y + mae.z * z));
                });
            }
            d.pop();
        });
        c.after(NAGURU, () -> {
            Usukage.owari(foe);
            Vec3 g = foe.position().subtract(me.position()).multiply(1, 0, 1).normalize(), a = saigo[0].add(0, h * 0.72, 0).subtract(g.scale(foe.getBbWidth() * 0.45));
            NkSounds.play(c.level, a, "eiton.kagekiri.naguru", 2.2F, 1F);
            FxScreen.shake(0.44F, 8, a, 26);
            FxStyle hoshi = FxStyle.sprite("ink_splash_4").ramp(Kage.HA).heat(0.7F).glow(0.05F).lit(0), wa = FxStyle.ring(0.82F, 0.12F).ramp(Kage.HA).heat(1.2F).glow(0.4F).bloom(0.5F).soft(0);
            c.draw(8, (d, t, age) -> {
                d.at(a).face(g);
                d.quad(hoshi.frameAt(Math.min(0.7F, t)), 1.25F * ude, 1.25F * ude);
                d.at(a).face(g).quad(wa.alpha(1 - t).erode(t * 0.6F), (0.4F + 2.0F * CoreCurve.out(t)) * ude, (0.4F + 2.0F * CoreCurve.out(t)) * ude);
                if (age < 4) d.warpHeat(a, 1.4F, 0.3F * (1 - age / 4));
            });
            Kage.shizuku(c, a, g.add(0, 0.35, 0), 40, 0.5F, 18);
            c.emit("dust_kick").ramp(c.dustRamp(yuka[0])).matte().at(yuka[0].subtract(g.scale(0.6))).ring(0.5F, 0.4F).outward().lift(0.05F).speed(0.08F, 0.22F).drag(0.88F).life(10, 18).size(0.4F, 1.0F).alpha(Curve.HOLD_FADE).playSpeed().burst(10);
        });
    }
}
