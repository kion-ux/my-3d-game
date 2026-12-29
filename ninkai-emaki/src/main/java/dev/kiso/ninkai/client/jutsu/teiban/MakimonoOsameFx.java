package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.MakimonoOsame.*;

/**
 * 題: 飛んで来た術を、絵にして巻き取る。
 * 紙は本物の一枚の布のように波打ち、絵が入ると、入った所がたわむ。絵は宙で平たくなり、墨の輪がにじんで紙にとまる。
 * 返す時は、紙の上の絵が一枚ずつ起き上がり、起き上がった所には薄い墨の跡だけが残る。
 */
public final class MakimonoOsameFx {
    private static final FxStyle KAMI = FxStyle.texture(NkId.of("textures/fx_mesh/makimono/kami.png")).lit(0.22F).glow(0.66F).bloom(0.01F).soft(0).solid(true), E = FxStyle.texture(NkId.of("textures/fx_mesh/makimono/e.png")).lit(0.80F).glow(0.14F).bloom(0.05F).soft(0);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x08070C, 0.5F, 0x1E1A24, 1F, 0x5A5460), KEMURI = FxRamp.stops(0F, 0x8A8272, 0.5F, 0xD8D0BC, 1F, 0xFFFDF4);
    /** 絵の色。火 岩 水 雷 / 風 氷 砂 木 / 熔岩 矢 手裏剣 渦 */
    private static final FxRamp[] IRO = {iro(0x6A1408, 0xE0521A, 0xFFC45A), iro(0x2A2622, 0x7A7064, 0xD0C4AE), iro(0x12306A, 0x3A86D0, 0xC4ECFA), iro(0x3A2A78, 0xB49CFA, 0xFFF4A8), iro(0x2A5A4A, 0x7CCBAA, 0xEAFFF4), iro(0x2E6AA8, 0x9AD6F0, 0xFFFFFF),
        iro(0x6A4820, 0xC89C54, 0xFFF0C0), iro(0x1E4418, 0x6AA444, 0xDCF0A0), iro(0x3A0C06, 0xE0541A, 0xFFE07A), iro(0x4A3018, 0xC09058, 0xFFF4DC), iro(0x20242E, 0x7A8494, 0xF0F6FA), iro(0x2E1446, 0x9A60C4, 0xF4DCFF)};
    private static final Map<Integer, Kami> IMA = new HashMap<>();

    private MakimonoOsameFx() {}

    private static FxRamp iro(int a, int b, int c) {
        return FxRamp.stops(0F, a, 0.5F, b, 0.85F, c, 1F, 0xFFFFFF);
    }

    public static void register() {
        FxRegistry.registerEntity("fuuin/makimonoosame/kami", (JutsuZone e) -> new Kami(e));
        FxRegistry.registerEntity("fuuin/makimonoosame/kosi", (JutsuZone e) -> new Kosi(e));
        FxRegistry.register("fuuin/makimonoosame/osameru", c -> {
            Kami k = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (k != null) k.osameru(c);
        });
        FxRegistry.register("fuuin/makimonoosame/hanatu", c -> FxEngine.add(new Hanatu(c)));
    }

    /** 紙の上の絵の場所 {x, y, 大きさ} */
    private static final float[][] BASYO = {{-0.74F, 0, 0.37F}, {-0.25F, 0, 0.37F}, {0.25F, 0, 0.37F}, {0.74F, 0, 0.37F}, {0, 0.52F, 0.21F}, {-0.5F, -0.50F, 0.21F}, {0.5F, 0.50F, 0.21F}, {0, -0.52F, 0.21F}};

    // ------------------------------------------------------------ 一本の巻物

    /** 紙に載った一枚 */
    private static final class Ichimai {
        final int e;
        final float x, y, ooki, muki;
        /** 紙にとまった時刻 */
        final float itu;

        Ichimai(int e, float x, float y, float ooki, float itu, float muki) {
            this.e = Mth.clamp(e, 0, 11);
            this.x = x;
            this.y = y;
            this.ooki = ooki;
            this.itu = itu;
            this.muki = muki;
        }
    }

    /** ひらいた巻物。真ん中から左右へひらく。波とたわみは、紙の上の場所と時刻だけで決まる */
    private static final class Makimono {
        static final int YOKO = 40, TATE = 4;
        final FxModel jiku = new FxModel("jutsu/maki_jiku");
        final FxStyle sj = jiku.plain();
        final List<Ichimai> e = new ArrayList<>();
        private final float[] v = new float[YOKO * TATE * 48];
        private final float[] w = new float[9 * 48];
        private int n;
        Vec3 c = Vec3.ZERO, f = new Vec3(0, 0, 1), s = new Vec3(-1, 0, 0), u = new Vec3(0, 1, 0);
        /** ひらき 0..1 */
        float hiraki;
        /** 弓なりの深さ（空では弧になる） */
        float yumi = 0.10F;

        void oku(Vec3 at, Vec3 mae) {
            c = at;
            f = mae;
            s = new Vec3(-f.z, 0, f.x).normalize();
            u = s.cross(f).normalize();
        }

        /** 紙の上の場所 (x,y は -1..1) */
        Vec3 ten(float x, float y, float t, float uki) {
            float z = 0.022F * Mth.sin(x * 5.2F - t * 0.42F) * hiraki + 0.007F * Mth.sin(x * 11 + y * 2 + t * 0.7F) - yumi * x * x * hiraki;
            for (Ichimai q : e) {
                float dt = t - q.itu;
                if (dt < 0 || dt > 26) continue;
                float r2 = (x - q.x) * (x - q.x) * 9 + (y - q.y) * (y - q.y) * 1.2F;
                z -= 0.34F * (float) Math.exp(-r2 * 2.4F - dt / 5F) * Mth.cos(dt * 0.85F);
            }
            return c.add(s.scale(x * HABA)).add(u.scale(y * TAKE)).add(f.scale(z + uki));
        }

        private void kado(float[] q, Vec3 p, float a, float b, float sh) {
            q[n] = (float) p.x;
            q[n + 1] = (float) p.y;
            q[n + 2] = (float) p.z;
            q[n + 3] = a;
            q[n + 4] = b;
            q[n + 5] = sh;
            n += 6;
        }

        private void men(float[] q, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, float sh, float ura) {
            kado(q, a, u0, v0, sh);
            kado(q, b, u1, v0, sh);
            kado(q, c, u1, v1, sh);
            kado(q, d, u0, v1, sh);
            kado(q, d, u0, v1, ura);
            kado(q, c, u1, v1, ura);
            kado(q, b, u1, v0, ura);
            kado(q, a, u0, v0, ura);
        }

        /** 波の陰。紙の傾きから、なめらかに */
        private float kage(float x, float t) {
            Vec3 k = ten(x + 0.03F, 0, t, 0).subtract(ten(x - 0.03F, 0, t, 0));
            return Mth.clamp(1.06F + 0.75F * (float) (k.dot(f) / Math.max(1e-4, k.length())), 0.6F, 1.35F);
        }

        void kaku(FxDraw d, float t) {
            if (hiraki <= 0.01F) return;
            n = 0;
            for (int i = 0; i < YOKO; i++) for (int j = 0; j < TATE; j++) {
                float x0 = (i / (float) YOKO * 2 - 1) * hiraki, x1 = ((i + 1) / (float) YOKO * 2 - 1) * hiraki, y0 = j / (float) TATE * 2 - 1, y1 = (j + 1) / (float) TATE * 2 - 1;
                Vec3 a = ten(x0, y1, t, 0), b = ten(x1, y1, t, 0), c2 = ten(x1, y0, t, 0), d2 = ten(x0, y0, t, 0);
                float s0 = kage(x0, t), s1 = kage(x1, t), u0 = x0 * 0.5F + 0.5F, u1 = x1 * 0.5F + 0.5F, v0 = (1 - y1) * 0.25F, v1 = (1 - y0) * 0.25F;
                kado(v, a, u0, v0, s0);
                kado(v, b, u1, v0, s1);
                kado(v, c2, u1, v1, s1);
                kado(v, d2, u0, v1, s0);
                kado(v, d2, u0, v1, s0 * 0.92F);
                kado(v, c2, u1, v1, s1 * 0.92F);
                kado(v, b, u1, v0, s1 * 0.92F);
                kado(v, a, u0, v0, s0 * 0.92F);
            }
            d.at(0, 0, 0).mesh(KAMI, v);
            float yaw = (float) (Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG), pitch = (float) (-Math.asin(Mth.clamp(f.y, -1, 1)) * Mth.RAD_TO_DEG);
            for (int k = -1; k <= 1; k += 2) {
                // 残っている紙が少ないほど、巻きは太い
                float huto = 1.25F - 0.45F * hiraki;
                d.at(ten(k * hiraki, 0, t, 0)).rotY(yaw).rotX(pitch).rotY(k * hiraki * 640).scale(huto, TAKE * 16 / 9F, huto);
                jiku.draw(d, 1, sj);
            }
        }

        /** 絵。紙の表にも裏にも透けて見える。size は半分の寸法、uki は紙からの浮き */
        void e(FxDraw d, Ichimai q, float t, float size, float erode, float alpha, float uki) {
            if (size <= 0.005F || alpha <= 0.01F || Math.abs(q.x) > hiraki + 0.02F) return;
            float u0 = (q.e % 4) / 4F + 0.001F, v0 = (q.e / 4) / 3F + 0.001F, du = 0.248F, dv = 0.331F;
            FxStyle st = E.alpha(alpha).erode(erode);
            for (int k = -1; k <= 1; k += 2) {
                n = 0;
                for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
                    float a0 = i / 3F * 2 - 1, a1 = (i + 1) / 3F * 2 - 1, b0 = j / 3F * 2 - 1, b1 = (j + 1) / 3F * 2 - 1;
                    float g = k * (0.012F + uki);
                    men(w, tb(q, a0, b1, size, t, g), tb(q, a1, b1, size, t, g), tb(q, a1, b0, size, t, g), tb(q, a0, b0, size, t, g), u0 + du * i / 3F, v0 + dv * (2 - j) / 3F, u0 + du * (i + 1) / 3F, v0 + dv * (3 - j) / 3F, 1, 1);
                }
                d.at(0, 0, 0).mesh(st, w);
            }
        }

        private Vec3 tb(Ichimai q, float a, float b, float size, float t, float uki) {
            float o = Mth.cos(q.muki), i = Mth.sin(q.muki);
            return ten(Mth.clamp(q.x + (a * o - b * i) * size / HABA, -hiraki, hiraki), q.y + (a * i + b * o) * size / TAKE, t, uki);
        }
    }

    /** 四角い絵を、宙のどこかに向きを決めて置く */
    private static void tyuu(FxDraw d, int e, Vec3 p, Vec3 x, Vec3 y, FxStyle st) {
        float u0 = (e % 4) / 4F + 0.001F, v0 = (e / 4) / 3F + 0.001F, u1 = u0 + 0.248F, v1 = v0 + 0.331F;
        Vec3[] q = {p.subtract(x).add(y), p.add(x).add(y), p.add(x).subtract(y), p.subtract(x).subtract(y)};
        float[] v = new float[48];
        for (int z = 0; z < 8; z++) {
            int w = z < 4 ? z : 7 - z;
            v[z * 6] = (float) q[w].x;
            v[z * 6 + 1] = (float) q[w].y;
            v[z * 6 + 2] = (float) q[w].z;
            v[z * 6 + 3] = w == 1 || w == 2 ? u1 : u0;
            v[z * 6 + 4] = w > 1 ? v1 : v0;
            v[z * 6 + 5] = 1.05F;
        }
        d.at(0, 0, 0).mesh(st, v);
    }

    // ------------------------------------------------------------ 納める

    private static final class Kami extends BodyFx<JutsuZone> {
        final Makimono m = new Makimono();
        final FxModel toji = new FxModel("jutsu/maki_tojita");
        final FxStyle st = toji.plain();
        int maku = -1;
        float yaw, pitch, yawO, pitchO;

        Kami(JutsuZone e) {
            super(e);
            IMA.put(e.getId(), this);
            Entity h = e.host();
            if (h != null) {
                yaw = yawO = h.getYRot();
                pitch = pitchO = h.getXRot();
            }
        }

        @Override
        protected void update() {
            yawO = yaw;
            pitchO = pitch;
            Entity h = e.host();
            if (h != null) {
                yaw += Mth.wrapDegrees(h.getYRot() - yaw) * 0.6F;
                pitch += (h.getXRot() - pitch) * 0.6F;
            }
            if (maku < 0 && e.fxParam() > 0.5F) maku = age;
            if (age == 1) {
                oku(1);
                c.emit("smoke_poof_small").ramp(KEMURI).matte().at(m.c).sphere(0.25F).outward().speed(0.03F, 0.09F).drag(0.86F).life(8, 15).size(0.18F, 0.34F).alpha(0.6F, Curve.HOLD_FADE).burst(7);
            }
        }

        private void oku(float p) {
            Entity h = e.host();
            if (h == null) return;
            Vec3 l = Vec3.directionFromRotation(Mth.lerp(p, pitchO, pitch), Mth.rotLerp(p, yawO, yaw)), f = new Vec3(l.x, l.y * 0.45, l.z).normalize();
            m.oku(kami(h.getEyePosition(p), f), f);
        }

        void osameru(FxContext x) {
            int k = Mth.clamp((int) x.param(0, 11), 0, 11);
            // 大きな場所が四つ、埋まったらその間の小さな場所へ。いちばん近い空きに入る
            float px = 0, py = 0, best = 99;
            boolean ko = m.e.size() >= 4;
            for (float[] o : BASYO) {
                if (o[2] > 0.3F == ko) continue;
                boolean aki = true;
                for (Ichimai q : m.e) if (q.x == o[0] && q.y == o[1]) aki = false;
                float z = Math.abs(o[0] - x.param(1, 0)) + 0.2F * Math.abs(o[1] - x.param(2, 0));
                if (aki && z < best) {
                    best = z;
                    px = o[0];
                    py = o[1];
                }
            }
            Ichimai q = new Ichimai(k, px, py, ko ? 0.21F : 0.37F, age + 3, x.rand(-0.16F, 0.16F));
            m.e.add(q);
            Vec3 kara = x.pos;
            FxRamp r = IRO[k];
            FxStyle s = E.alpha(1).glow(0.35F), suji = FxStyle.tile("flow", "noise").uvA(1.2F, 1).scrollA(-0.12F, 0).uvB(2, 1).ramp(r).heat(1.3F).glow(0.5F).bloom(0.2F).lit(0).edgeSoft(0.3F).soft(0);
            float ooki = 0.55F * Mth.clamp(x.scale, 0.8F, 1.8F);
            FxPath p = new FxPath();
            // 宙で平たい絵になり、回りながら紙へ吸われる
            c.draw(4, (d, t, a) -> {
                Vec3 to = m.ten(q.x, q.y, age, 0.05F), at = kara.lerp(to, t * t);
                float g = q.muki + 4.5F * (1 - t), z = Mth.lerp(t, ooki, q.ooki * 0.85F);
                tyuu(d, k, at, m.s.scale(z * Mth.cos(g)).add(m.u.scale(z * Mth.sin(g))), m.u.scale(z * Mth.cos(g)).subtract(m.s.scale(z * Mth.sin(g))), s);
                p.clear();
                for (int i = 0; i <= 14; i++) {
                    float o = i / 14F, an = o * 7 + a;
                    p.add(at.add(m.f.scale(1.5 * o * (1 - t * 0.6))).add(m.s.scale(0.24 * o * Mth.cos(an))).add(m.u.scale(0.24 * o * Mth.sin(an))), 0.16F * (1 - o));
                }
                d.at(0, 0, 0).ribbon(suji, p);
            });
            c.after(3, () -> {
                Vec3 to = m.ten(q.x, q.y, age, 0.05F);
                c.emit("ink_splash_" + (1 + c.random.nextInt(5))).ramp(SUMI).matte().at(to).sphere(0.02F).speed(0, 0).life(7, 9).size(0.36F, 0.46F).alpha(0.75F, Curve.FADE).burst(1);
                c.emit("ink_drip").ramp(SUMI).matte().at(to).sphere(0.10F).dir(m.f, 60).speed(0.05F, 0.13F).gravity(0.012F).drag(0.94F).life(9, 18).size(0.04F, 0.09F).burst(9);
                c.emit("light_sparkle").ramp(r).glow(0.6F).bloom(0.3F).at(to).sphere(0.12F).outward().speed(0.03F, 0.12F).drag(0.88F).life(6, 13).size(0.07F, 0.16F).burst(8);
                FxScreen.shake(0.07F, 3, to, 6);
            });
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, t = maku < 0 ? 0 : (a - maku);
            oku(partial);
            float hi = CoreCurve.back(CoreCurve.clamp(a / HIRAKU));
            m.hiraki = maku < 0 ? Math.min(1.03F, hi) : 1 - CoreCurve.smooth(t / 8F);
            m.kaku(d, a);
            for (Ichimai q : m.e) {
                float k = a - q.itu;
                if (k < 0) continue;
                m.e(d, q, a, q.ooki * (1 + 0.35F * (float) Math.exp(-k / 2.5F)), 0.75F * (1 - CoreCurve.clamp(k / 6F)), 1, 0);
            }
            if (t > 7 && !m.e.isEmpty()) {
                // 巻き終わって紐が結ばれ、腰へ
                Entity h = e.host();
                float k = CoreCurve.smooth((t - 9.5F) / (MAKU - 8F)), po = CoreCurve.back(CoreCurve.clamp((t - 7) / 2.5F));
                Vec3 to = h == null ? m.c : h.getPosition(partial).add(0, 0.92, 0).subtract(m.f.multiply(1, 0, 1).normalize().scale(0.2)), at = m.c.add(0, 0.16, 0).lerp(to, k).add(0, 0.24 * Mth.sin(k * Mth.PI), 0);
                d.at(at).rotY((float) (Mth.atan2(m.f.x, m.f.z) * Mth.RAD_TO_DEG)).rotZ(90 * (1 - CoreCurve.smooth((t - 7) / 3F)) + 200 * k).rotX(-20);
                toji.draw(d, 0.95F * po * (1 - 0.25F * k), st);
            } else if (t > 7) {
                d.at(m.c).rotY((float) (Mth.atan2(m.f.x, m.f.z) * Mth.RAD_TO_DEG)).rotZ(90);
                toji.draw(d, 0.95F * (1 - CoreCurve.clamp((t - 7) / 4F)), st);
            }
        }

        @Override
        public void end() {
            IMA.remove(e.getId());
        }
    }

    // ------------------------------------------------------------ 腰にさげた巻物

    private static final class Kosi extends BodyFx<JutsuZone> {
        final FxModel toji = new FxModel("jutsu/maki_tojita");
        final FxStyle st = toji.plain();
        int kazu, kawatta;

        Kosi(JutsuZone e) {
            super(e);
        }

        @Override
        protected void update() {
            int k = (int) e.fxParam();
            if (k != kazu) kawatta = age;
            kazu = k;
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity h = e.host();
            if (!(h instanceof LivingEntity w) || w.isInvisible() || w == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
            float yaw = Mth.rotLerp(partial, w.yBodyRotO, w.yBodyRot) * Mth.DEG_TO_RAD, a = age + partial, po = CoreCurve.back(CoreCurve.clamp((a - kawatta) / 4F));
            Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), at = w.getPosition(partial).add(0, 0.66 - (w.isCrouching() ? 0.16 : 0), 0).subtract(f.scale(0.33));
            float yure = 5 * Mth.sin(a * 0.35F) * Math.min(1, 6 * (float) w.getDeltaMovement().horizontalDistance());
            for (int i = 0; i < Math.min(HON, kazu); i++) {
                float z = i == kazu - 1 ? po : 1;
                d.at(at.add(0, 0.17 * i - 0.05, 0).subtract(f.scale(i == 1 ? 0.03 : 0))).rotY(-yaw * Mth.RAD_TO_DEG).rotZ((i % 2 == 0 ? 7 : -5) + yure).rotX(20);
                toji.draw(d, 0.78F * z, st);
            }
        }
    }

    // ------------------------------------------------------------ 返す

    private static final class Hanatu extends FxNode {
        final FxContext c;
        final Vec3 to, f;
        final int n, sai;
        final Makimono m = new Makimono();
        final FxModel toji = new FxModel("jutsu/maki_tojita");
        final FxStyle st = toji.plain();

        Hanatu(FxContext c) {
            super(-1);
            this.c = c;
            to = c.target;
            f = c.dir;
            n = Mth.clamp((int) c.param(0, 0), 0, MAISUU);
            for (int i = 0; i < n; i++) m.e.add(new Ichimai((int) c.param(1 + i, 11), okiba(i, n), n > 4 ? (i % 2 == 0 ? 0.40F : -0.40F) : 0, n > 4 ? 0.28F : 0.37F, 1e6F, (i % 2 == 0 ? 0.08F : -0.08F)));
            sai = OKIRU + Math.max(0, n - 1) * AIDA;
            m.yumi = 0.34F;
            // 紙は、少し下の敵の方を向く
            m.oku(to, new Vec3(f.x, -0.22, f.z).normalize());
        }

        @Override
        protected void tick() {
            if (age == NAGE) {
                c.emit("smoke_poof_small").ramp(KEMURI).matte().at(to).sphere(0.3F).outward().speed(0.04F, 0.12F).drag(0.86F).life(10, 18).size(0.22F, 0.42F).alpha(0.7F, Curve.HOLD_FADE).burst(10);
                FxScreen.shake(0.08F, 4, to, 10);
            }
            for (int i = 0; i < n; i++) if (age == OKIRU + i * AIDA) {
                Ichimai q = m.e.get(i);
                Vec3 p = m.ten(q.x, q.y, age, 0.45F);
                FxRamp r = IRO[q.e];
                c.emit("light_sparkle").ramp(r).glow(0.7F).bloom(0.4F).at(p).sphere(0.2F).dir(m.f, 50).speed(0.06F, 0.24F).drag(0.88F).life(7, 15).size(0.08F, 0.20F).burst(12);
                c.emit("ink_drip").ramp(SUMI).matte().at(p).sphere(0.15F).dir(m.f, 70).speed(0.06F, 0.18F).gravity(0.014F).drag(0.94F).life(10, 22).size(0.04F, 0.10F).burst(10);
                FxStyle wa = FxStyle.brushRing(0.82F, 0.12F).ramp(r).glow(0.55F).bloom(0.25F).lit(0);
                c.draw(9, (d, t, a) -> d.at(p).face(m.f).quad(wa.alpha(1 - t).erode(t * 0.7F), 0.25F + 0.75F * CoreCurve.out(t), 0.25F + 0.75F * CoreCurve.out(t)));
                FxScreen.shake(0.10F, 3, p, 12);
            }
            if (age == sai + 22) {
                c.emit("smoke_poof_small").ramp(KEMURI).matte().at(to).sphere(0.2F).outward().speed(0.03F, 0.09F).drag(0.86F).life(10, 18).size(0.2F, 0.4F).alpha(0.65F, Curve.HOLD_FADE).burst(9);
                kill();
            }
        }

        @Override
        protected void render(FxDraw d, float a) {
            Entity me = c.entity();
            float yaw = (float) (Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG);
            if (a < NAGE + 0.5F) {
                // 腰から抜いて、空へ放る
                Vec3 kara = (me == null ? c.pos : me.getPosition(d.partial())).add(f.scale(0.35)).add(-f.z * 0.30, 1.15, f.x * 0.30);
                float t = CoreCurve.clamp((a - 3) / (NAGE - 3F));
                if (a > 1.5F) toji.draw(d.at(kara.lerp(to, t).add(0, 0.55 * Mth.sin(t * Mth.PI), 0)).rotY(yaw).rotZ(90 + 540 * t).rotX(60 * t), 1, st);
                return;
            }
            float toji2 = (a - sai - 10) / 9F;
            m.hiraki = toji2 > 0 ? 1 - CoreCurve.smooth(toji2) : Math.min(1.04F, CoreCurve.back(CoreCurve.clamp((a - NAGE) / 5F)));
            m.oku(to.add(0, 0.05 * Mth.sin(a * 0.2F), 0), m.f);
            m.kaku(d, a);
            for (int i = 0; i < n; i++) {
                Ichimai q = m.e.get(i);
                float t = a - (OKIRU + i * AIDA);
                if (t < -4) {
                    m.e(d, q, a, q.ooki, 0, 1, 0);
                    continue;
                }
                // 薄い墨の跡
                m.e(d, q, a, q.ooki, 0.45F, 0.16F, 0);
                if (t > 1.5F) continue;
                // 起き上がる: 下の辺を軸に手前へ倒れ、色を増して飛び出す
                float k = CoreCurve.smooth((t + 4) / 5F), oki = CoreCurve.back(k), z = q.ooki + 0.34F * k;
                Vec3 p = m.ten(q.x, q.y, a, 0.02F + 0.42F * oki), y = m.u.scale(Mth.cos(0.9F * Mth.sin(k * Mth.PI))).add(m.f.scale(Mth.sin(0.9F * Mth.sin(k * Mth.PI))));
                tyuu(d, q.e, p, m.s.scale(z), y.scale(z), E.glow(0.14F + 0.7F * k).bloom(0.05F + 0.4F * k).alpha(1 - CoreCurve.clamp(t / 1.5F)));
            }
        }
    }
}
