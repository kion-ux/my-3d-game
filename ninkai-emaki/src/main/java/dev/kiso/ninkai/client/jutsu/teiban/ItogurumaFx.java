package dev.kiso.ninkai.client.jutsu.teiban;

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
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Itoguruma.*;

/**
 * 題: 自分のまわりに、糸車を一台張り上げる。
 * 上下の輪のあいだを斜めに渡る糸だけで形を作る。糸はまっすぐなのに、集まると真ん中のくびれた筒に見える。
 * 骨組みは張り上がる時と染まる時にだけ、うっすら透ける。放すと糸が一度きゅっと絞られてから、鞭の輪になってほどける。
 */
public final class ItogurumaFx {
    /** 生成り・浅葱・縹・紺。三回転ごとに一段深く染まる */
    private static final FxRamp[] SOME = {FxRamp.stops(0F, 0x8A9AA0, 0.4F, 0xD8E6E4, 1F, 0xFFFFFF), FxRamp.stops(0F, 0x2A7A8A, 0.4F, 0x6CCAD0, 0.8F, 0xD0F8F4, 1F, 0xFFFFFF), FxRamp.stops(0F, 0x163C86, 0.4F, 0x3A82DC, 0.8F, 0xA8DCFF, 1F, 0xFFFFFF),
        FxRamp.stops(0F, 0x14104A, 0.4F, 0x3A3AC4, 0.75F, 0x9A9CFF, 0.92F, 0xFFE9A8, 1F, 0xFFFFFF)};
    /** 深く染まった糸ほど、白く飛ばさない */
    private static final float[] NETU = {1.35F, 1.15F, 1.0F, 0.86F};
    private static final FxRamp KI = FxRamp.stops(0F, 0x4A2E14, 0.4F, 0xC08A44, 0.75F, 0xFFE2A4, 1F, 0xFFFFFF), SUMI = FxRamp.stops(0F, 0x0A0A12, 0.6F, 0x2A2C3E, 1F, 0x6A7290), HOKORI = FxRamp.stops(0F, 0x6A6254, 0.5F, 0xB8AE98, 1F, 0xF0EADA);

    private ItogurumaFx() {}

    public static void register() {
        FxRegistry.registerEntity("taijutsu/itoguruma/wa", (JutsuZone e) -> new Wa(e));
        FxRegistry.register("taijutsu/itoguruma/hajiku", ItogurumaFx::hajiku);
    }

    /** 糸に触れた所。火花ではなく、糸がはじける短い弧と、流された向きへの筋 */
    private static void hajiku(FxContext c) {
        float k = c.scale;
        c.emit("light_sparkle").ramp(SOME[1]).glow(0.7F).bloom(0.35F).sphere(0.08F).dir(c.dir, 38).speed(0.12F, 0.34F).drag(0.84F).life(5, 11).size(0.07F * k, 0.17F * k).burst(9);
        FxStyle wa = FxStyle.brushRing(0.80F, 0.14F).ramp(SOME[0]).glow(0.55F).bloom(0.25F).lit(0), suji = FxStyle.tile("slash", "noise").ramp(SOME[1]).glow(0.6F).bloom(0.3F).lit(0).edgeSoft(0.4F).soft(0);
        float yaw = c.rand(0, 360);
        c.draw(6, (d, t, a) -> d.at(c.pos).face(c.dir).rotZ(yaw).quad(wa.alpha(1 - t).erode(t * 0.7F), k * (0.16F + 0.36F * CoreCurve.out(t)), k * (0.16F + 0.36F * CoreCurve.out(t))));
        FxPath p = new FxPath();
        Vec3 uti = new Vec3(-c.dir.z, 0, c.dir.x);
        c.draw(7, (d, t, a) -> {
            p.clear();
            for (int i = 0; i <= 10; i++) {
                float o = i / 10F, s = Math.max(0, CoreCurve.out(t) - (1 - o) * 0.55F);
                p.add(c.pos.add(c.dir.scale(1.5 * k * s)).add(uti.scale(0.45 * k * s * s)).add(0, 0.12 * s, 0), 0.10F * k * Mth.sin(o * Mth.PI) * (1 - t));
            }
            d.at(0, 0, 0).ribbon(suji, p);
        });
    }

    // ------------------------------------------------------------ 糸車

    private static final class Wa extends BodyFx<JutsuZone> {
        /** 斜めに渡る糸の数（左よりと右よりで一組）・指から引く糸・ほどけた鞭 */
        static final int ITO = 44, YUBI = 10, MUTI = 12, KIRE = 54;
        static final float HAYASA = 15 * Mth.DEG_TO_RAD;
        final FxModel wa = new FxModel("jutsu/ito_wa");
        final FxAnchor[] te = {c.bone("hand_r"), c.bone("hand_l")};
        final FxPose pose = new FxPose();
        final FxPath uzu = new FxPath(), maki = new FxPath();
        final FxGround jimen;
        final Vec3 moto;
        final float[] v = new float[(ITO * 2 * 2 + YUBI * 3 + 260) * 48];
        int n;
        int dan, somaru = -99, hanasi = -1;
        private Vec3 me = Vec3.ZERO;

        Wa(JutsuZone e) {
            super(e);
            moto = soko(1);
            jimen = FxGround.around(c.level, moto, 7);
        }

        private Vec3 soko(float p) {
            Entity h = e.host();
            return h == null ? e.position() : h.getPosition(p);
        }

        @Override
        protected void update() {
            int k = (int) e.fxParam();
            if (hanasi < 0 && k >= HANASI) {
                hanasi = age;
                dan = Mth.clamp(k - HANASI, 0, DAN - 1);
                hodoku();
            } else if (hanasi < 0 && k != dan) {
                dan = Mth.clamp(k, 0, DAN - 1);
                somaru = age;
                Vec3 o = soko(1);
                for (float y : new float[] {SITA, UE}) c.emit("light_sparkle").ramp(SOME[dan]).glow(0.7F).bloom(0.4F).at(o.add(0, y, 0)).ring(R, 0.1F).outward().speed(0.02F, 0.10F).drag(0.88F).life(8, 16).size(0.08F, 0.18F).burst(16);
            }
            if (hanasi >= 0 || age < 2) return;
            Vec3 o = soko(1);
            if (age % 2 == 0) {
                float a = age * HAYASA * 3;
                Vec3 q = o.add(R * Mth.cos(a), 0.08, R * Mth.sin(a));
                c.emit("smoke_poof_small").ramp(HOKORI).matte().at(q).sphere(0.15F).dir(nagare(q.subtract(o)), 25).speed(0.06F, 0.14F).drag(0.88F).life(10, 20).size(0.16F, 0.34F).alpha(0.42F, Curve.HOLD_FADE).burst(2);
                c.emit("chakra_mote").ramp(SOME[dan]).glow(0.7F).bloom(0.3F).at(o.add(0, 1.1, 0)).ring(R * 0.9F, 0.3F).outward().lift(0.2F).speed(0.02F, 0.06F).drag(0.92F).life(10, 18).size(0.04F, 0.09F).burst(2);
            }
        }

        private void hodoku() {
            Vec3 o = soko(1);
            float haba = (float) haba(dan);
            c.after(3, () -> {
                FxScreen.shake(0.20F + 0.08F * dan, 7, o, 16);
                FxStyle wa = FxStyle.brushRing(0.84F, 0.12F).ramp(SOME[dan]).glow(0.55F).bloom(0.25F).lit(0);
                c.draw(12, (d, t, a) -> d.groundRing(wa.alpha(1 - t).erode(t * 0.7F), o, Math.max(0, haba * CoreCurve.out(t) - 0.8F), haba * CoreCurve.out(t) + 0.2F, 0.05F, jimen));
                c.emit("smoke_poof_small").ramp(HOKORI).matte().at(o.add(0, 0.12, 0)).ring(1.2F, 0.2F).outward().lift(0.1F).speed(0.18F, 0.36F).drag(0.85F).life(14, 26).size(0.3F, 0.6F).alpha(0.55F, Curve.HOLD_FADE).burst(22);
                c.emit("light_sparkle").ramp(SOME[dan]).glow(0.8F).bloom(0.4F).at(o.add(0, 1.0, 0)).ring(1.0F, 0.2F).outward().speed(0.22F, 0.46F).drag(0.86F).life(8, 16).size(0.08F, 0.20F).burst(18 + 6 * dan);
            });
        }

        // ---- 糸を一本ずつ網にためる

        private void kado(double x, double y, double z, float a, float b, float s) {
            v[n] = (float) x;
            v[n + 1] = (float) y;
            v[n + 2] = (float) z;
            v[n + 3] = a;
            v[n + 4] = b;
            v[n + 5] = s;
            n += 6;
        }

        /** a から b への糸。いつもこちらへ幅を見せる */
        private void ito(Vec3 a, Vec3 b, float w0, float w1, float u0, float u1, float s) {
            if (n + 48 > v.length) return;
            Vec3 k = b.subtract(a), m = me.subtract(a.lerp(b, 0.5)), h = k.cross(m);
            double l = h.length();
            if (l < 1.0E-6) return;
            h = h.scale(1 / l);
            Vec3 p = h.scale(w0), q = h.scale(w1);
            kado(a.x + p.x, a.y + p.y, a.z + p.z, u0, 0, s);
            kado(b.x + q.x, b.y + q.y, b.z + q.z, u1, 0, s);
            kado(b.x - q.x, b.y - q.y, b.z - q.z, u1, 1, s);
            kado(a.x - p.x, a.y - p.y, a.z - p.z, u0, 1, s);
            kado(a.x - p.x, a.y - p.y, a.z - p.z, u0, 1, s);
            kado(b.x - q.x, b.y - q.y, b.z - q.z, u1, 1, s);
            kado(b.x + q.x, b.y + q.y, b.z + q.z, u1, 0, s);
            kado(a.x + p.x, a.y + p.y, a.z + p.z, u0, 0, s);
        }

        private void dasu(FxDraw d, FxStyle s) {
            if (n == 0) return;
            d.at(0, 0, 0).mesh(s, java.util.Arrays.copyOf(v, n));
            n = 0;
        }

        private static float hash(int n) {
            float q = Mth.sin(n * 12.9898F + 6.1F) * 43758.547F;
            return q - Mth.floor(q);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, t = hanasi < 0 ? -1 : a - hanasi, nokoru = 1 - CoreCurve.smooth(e.fade(partial));
            Vec3 o = soko(partial);
            me = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            uzumaki(d, a, t, nokoru);
            if (t < 4) kuruma(d, o, a, t, nokoru);
            if (t >= 2.5F) muti(d, o, t);
        }

        /** 地面の一筆書きの渦。回っているあいだに外へ伸び、終わると乾いて消える */
        private void uzumaki(FxDraw d, float a, float t, float nokoru) {
            float nobi = CoreCurve.clamp(a / 26F), usure = t < 0 ? nokoru : 1 - CoreCurve.smooth((t - 6) / 16F);
            if (usure <= 0) return;
            n = 0;
            int m = 84;
            Vec3 mae = null;
            float w0 = 0;
            for (int i = 0; i <= m * nobi; i++) {
                float s = i / (float) m, th = s * Mth.TWO_PI * 2.6F + 0.6F, r = 0.34F + 2.0F * s;
                double x = moto.x + r * Math.cos(th), z = moto.z + r * Math.sin(th);
                Vec3 p = new Vec3(x, jimen.height(x, z) + 0.035, z);
                float w = (0.035F + 0.11F * Mth.sin(Math.min(1, s * 3) * Mth.HALF_PI) * (0.75F + 0.35F * Mth.sin(s * 23))) * Math.min(1, (m * nobi - i) / 10F + (nobi >= 1 ? 1 - s * s : 0));
                if (mae != null && n + 48 <= v.length) {
                    Vec3 r0 = new Vec3(mae.x - moto.x, 0, mae.z - moto.z).normalize(), r1 = new Vec3(x - moto.x, 0, z - moto.z).normalize();
                    float u0 = (i - 1) * 0.09F, u1 = i * 0.09F;
                    for (int k = 0; k < 2; k++) {
                        Vec3 p0 = k == 0 ? mae.add(r0.scale(w0)) : mae.subtract(r0.scale(w0)), p1 = k == 0 ? p.add(r1.scale(w)) : p.subtract(r1.scale(w)), q1 = k == 0 ? p.subtract(r1.scale(w)) : p.add(r1.scale(w)), q0 = k == 0 ? mae.subtract(r0.scale(w0)) : mae.add(r0.scale(w0));
                        kado(p0.x, p0.y, p0.z, u0, k, 1);
                        kado(p1.x, p1.y, p1.z, u1, k, 1);
                        kado(q1.x, q1.y, q1.z, u1, 1 - k, 1);
                        kado(q0.x, q0.y, q0.z, u0, 1 - k, 1);
                    }
                }
                mae = p;
                w0 = w;
            }
            dasu(d, FxStyle.tile("fude", "noise").uvA(1, 1).ramp(SUMI).matte().lit(0.8F).glow(0).bloom(0).edgeSoft(0.15F).soft(0).alpha(0.82F * usure).erode(1 - usure));
        }

        private void kuruma(FxDraw d, Vec3 o, float a, float t, float nokoru) {
            float haru = CoreCurve.back(CoreCurve.clamp((a - 0.5F) / HARU)), siboru = t < 0 ? 0 : CoreCurve.in(t / 3.5F), r = R * haru * (1 - 0.42F * siboru), mawari = a * HAYASA, hineri = (0.35F + 1.55F * CoreCurve.smooth(a / 9F)) + 1.0F * siboru;
            float sita = Mth.lerp(siboru, SITA, 0.75F), ue = Mth.lerp(haru, SITA + 0.1F, Mth.lerp(siboru, UE, 1.45F)), hikari = Math.max(0, 1 - Math.abs(a - somaru) / 7F);
            FxRamp iro = SOME[dan];
            // 斜めに渡る糸。二組が逆に傾いて、菱の網になる
            n = 0;
            for (int k = -1; k <= 1; k += 2) for (int i = 0; i < ITO; i++) {
                float th = Mth.TWO_PI * (i + (k > 0 ? 0.5F : 0)) / ITO + mawari, f = 0.011F + 0.006F * (i % 4 == 0 ? 1 : 0) + 0.002F * dan;
                Vec3 p = o.add(r * Mth.cos(th - k * hineri * 0.5F), sita, r * Mth.sin(th - k * hineri * 0.5F)), q = o.add(r * Mth.cos(th + k * hineri * 0.5F), ue, r * Mth.sin(th + k * hineri * 0.5F));
                Vec3 naka = p.lerp(q, 0.5);
                float s = 0.72F + 0.28F * Mth.sin(i * 2.1F + a * 1.7F);
                ito(p, naka, f, f * 1.25F, i * 0.37F, i * 0.37F + 0.8F, s);
                ito(naka, q, f * 1.25F, f, i * 0.37F + 0.8F, i * 0.37F + 1.6F, s);
            }
            dasu(d, FxStyle.tile("flow", "noise").uvA(1, 1).scrollA(-0.16F, 0).uvB(2, 1).ramp(iro).heat(NETU[dan] + 0.5F * hikari).glow(0.62F + 0.3F * hikari).bloom(0.22F + 0.3F * hikari).lit(0.15F).edgeSoft(0.25F).soft(0).alpha(nokoru));
            // 指から輪へ引かれていく糸
            float hiku = nokoru * (1 - siboru);
            if (hiku > 0) {
                for (int i = 0; i < YUBI; i++) {
                    if (!te[i % 2].resolve(d.partial(), pose) || pose.view) continue;
                    Vec3 h = pose.pos().add(0, 0.02 * (i / 2 - 2), 0);
                    double th = Math.atan2(h.z - o.z, h.x - o.x) - 0.5 - 0.16 * (i / 2);
                    Vec3 q = o.add(r * Math.cos(th), i % 4 < 2 ? ue : sita, r * Math.sin(th)), m = h.lerp(q, 0.5).add(0, 0.10 * Mth.sin(a * 0.8F + i), 0);
                    ito(h, m, 0.012F, 0.011F, 0, 0.6F, 1);
                    ito(m, q, 0.011F, 0.012F, 0.6F, 1.2F, 1);
                }
                dasu(d, FxStyle.tile("flow", "noise").uvA(1, 1).scrollA(-0.25F, 0).uvB(2, 1).ramp(iro).heat(1.6F).glow(0.8F).bloom(0.3F).lit(0).edgeSoft(0.25F).soft(0).alpha(hiku));
            }
            // 輪に巻き取られた糸の束。染まるほど太る
            FxStyle taba = FxStyle.tile("tsuna").uvA(30, 1).scrollA(-0.10F, 0).ramp(iro).heat(NETU[dan] - 0.2F + 0.5F * hikari).glow(0.34F + 0.3F * hikari).bloom(0.10F + 0.2F * hikari).lit(0.7F).soft(0).alpha(nokoru);
            float huto = (0.035F + 0.018F * dan + 0.03F * CoreCurve.clamp(a / 60F)) * haru;
            for (float y : new float[] {sita, ue}) {
                maki.clear();
                for (int i = 0; i <= 48; i++) maki.add(o.x + r * Mth.cos(i * Mth.TWO_PI / 48 + mawari), o.y + y, o.z + r * Mth.sin(i * Mth.TWO_PI / 48 + mawari), huto, 1);
                d.at(0, 0, 0).tube(taba, maki, 7);
            }
            // 骨組み: 張る時と、染まる時にだけ透ける
            float hone = Math.max(CoreCurve.clamp(a / 2F) * (1 - CoreCurve.smooth((a - 6) / 7F)), 0.75F * hikari) * nokoru * (1 - siboru);
            if (hone > 0.02F) wa.draw(d.at(o).rotY(-mawari * Mth.RAD_TO_DEG).scale(haru, 1, haru), 1, wa.skin(KI).solid(false).alpha(0.62F * hone).glow(0.45F).bloom(0.16F).heat(0.9F));
            // 風の幕。回る速さだけを見せる
            FxStyle maku = FxStyle.tile("wind", "noise").uvA(3, 1).scrollA(-0.12F, 0.01F).uvB(4, 2).ramp(iro).heat(0.9F).glow(0.35F).bloom(0.06F).lit(0).soft(0.4F).alpha(0.20F * nokoru * haru);
            float kubi = Mth.cos(hineri * 0.5F), h = ue - sita;
            d.at(o.add(0, sita, 0)).rotY(-mawari * 3 * Mth.RAD_TO_DEG).lathe(maku, 36, 7, (u, k, p) -> {
                float z = k * 2 - 1;
                p.set(r * Mth.sqrt(kubi * kubi + (1 - kubi * kubi) * z * z) * 1.01F, h * k, 1, 1);
            });
        }

        /** 鞭の輪。根もとが先に走り、先が遅れてしなる。伸びきると切れて、糸くずになって降る */
        private void muti(FxDraw d, Vec3 o, float t) {
            float haba = (float) haba(dan), k = CoreCurve.out((t - 2.5F) / 6F), usure = 1 - CoreCurve.smooth((t - 7) / 4F);
            FxRamp iro = SOME[dan];
            if (usure > 0) {
                for (int s = 0; s < 2; s++) {
                    n = 0;
                    for (int i = 0; i < MUTI; i++) {
                        float a0 = Mth.TWO_PI * (i + s * 0.33F) / MUTI + 1.6F * k + t * 0.10F, taka = 0.75F + 0.5F * hash(i + s * 20);
                        Vec3 mae = null;
                        float w0 = 0;
                        for (int j = 0; j <= 21; j++) {
                            float q = j / 21F, r = (0.35F + (haba - 0.35F) * q) * Math.min(1, k + 0.02F), th = a0 - (2.3F - 1.1F * k) * q * q - 0.25F * Mth.sin(q * 7 - t * 1.1F) * q;
                            Vec3 p = o.add(r * Mth.cos(th), taka + 0.16 * Mth.sin(q * 6 + i + t * 0.9F) * q - 0.35 * q * q * (1 - k * 0.5F), r * Mth.sin(th));
                            float w = (s == 0 ? 0.055F : 0.018F) * (1 - 0.75F * q) * (1 + 0.15F * dan);
                            if (mae != null) ito(mae, p, w0, w, (j - 1) * 0.11F + i, j * 0.11F + i, 1);
                            mae = p;
                            w0 = w;
                        }
                    }
                    dasu(d, FxStyle.tile("flow", "noise").uvA(1, 1).scrollA(-0.3F, 0).uvB(2, 1).ramp(iro).heat(NETU[dan] + 0.3F).glow(0.75F).bloom(0.35F).lit(0).edgeSoft(0.3F).soft(0).alpha(usure));
                }
            }
            // 糸くず
            float u = t - 6;
            if (u < 0) return;
            n = 0;
            float kie = 1 - CoreCurve.smooth((u - 8) / 9F);
            if (kie <= 0) return;
            for (int i = 0; i < KIRE; i++) {
                float h0 = hash(i * 3), h1 = hash(i * 3 + 1), h2 = hash(i * 3 + 2), r = haba * (0.25F + 0.8F * h0) + 0.35F * (1 - (float) Math.exp(-u / 5)), th = Mth.TWO_PI * h1 + 0.05F * u, L = 0.16F + 0.24F * h2;
                double x = o.x + r * Mth.cos(th), z = o.z + r * Mth.sin(th);
                double y = Math.max(jimen.height(x, z) + 0.03, o.y + 0.7 + 0.7 * h2 - 0.052 * u * (0.7 + 0.6 * h0) + 0.05 * Mth.sin(u * 0.5F + i));
                float m = 6.28F * h2 + 0.12F * u;
                Vec3 p = new Vec3(x - L * Mth.cos(m), y + 0.05, z - L * Mth.sin(m)), q = new Vec3(x, y - 0.03, z), w = new Vec3(x + L * Mth.cos(m + 0.9F), y + 0.05, z + L * Mth.sin(m + 0.9F));
                ito(p, q, 0.012F, 0.017F, 0, 0.5F, 1);
                ito(q, w, 0.017F, 0.010F, 0.5F, 1, 1);
            }
            dasu(d, FxStyle.tile("flow", "noise").uvA(1, 1).uvB(2, 1).ramp(iro).heat(1.3F).glow(0.45F).bloom(0.12F).lit(0.3F).edgeSoft(0.25F).soft(0).alpha(kie));
        }
    }
}
