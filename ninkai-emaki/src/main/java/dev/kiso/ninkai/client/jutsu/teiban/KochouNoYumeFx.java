package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.util.NkId;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

import static dev.kiso.ninkai.jutsu.pack.teiban.KochouNoYume.*;

/**
 * 題: 眠っているのは、私か、蝶か。
 * 一匹ずつが本物の蝶（二枚の翅と細い体。羽ばたきと傾きを持つ）で、体の場所 → 川 → 体の場所 を、時刻だけの式で飛ぶ。
 * 川は一本の束ではなく、すれ違う三つの渦。先頭は明るい月の色、しんがりは藤色で、通ったあとに鱗粉が漂う。
 */
public final class KochouNoYumeFx {
    private static final Set<Entity> KAKURE = Collections.newSetFromMap(new WeakHashMap<>());
    /** 藤の宵。蝶の色がいちばん映える、青から藤へ落ちる空 */
    private static final SkyTone YOI = SkyTone.of(0x141236, 0x4A3A86, 0xC49AD8).cloud(0.30F, 0x2A2356, 0xD8B4EC).stars(0.75F).glow(0xE6C8FF, 0.35F).land(0x9A8AE0, 0.40F, 0.16F).dim(0.42F).haze(0.24F);
    private static final FxRamp RIN = FxRamp.stops(0F, 0x4A3AA0, 0.35F, 0x9A86F0, 0.65F, 0xCFE8FF, 1F, 0xFFFFFF), TUKI = FxRamp.stops(0F, 0x7A5A2A, 0.4F, 0xE8C070, 0.75F, 0xFFF0C4, 1F, 0xFFFFFF);
    private static final FxStyle OBI = FxStyle.tile("flow", "nami").uvA(1.4F, 1).scrollA(-0.05F, 0).uvB(1, 1).ramp(RIN).heat(1.2F).glow(0.55F).bloom(0.25F).lit(0).edgeSoft(0.3F).soft(0.2F), OBI_TUKI = OBI.copy().ramp(TUKI);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private KochouNoYumeFx() {}

    @SuppressWarnings("rawtypes")
    private static void kakusu(RenderLivingEvent.Pre e) {
        if (!KAKURE.isEmpty() && KAKURE.contains(e.getEntity())) e.setCanceled(true);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, KochouNoYumeFx::kakusu);
        FxRegistry.register("doujutsu/kochou_no_yume/mau", c -> {
            if (c.entity() != null) FxEngine.add(new Kawa(c));
        });
        FxRegistry.register("doujutsu/kochou_no_yume/nemuru", KochouNoYumeFx::nemuru);
    }

    private static float hash(int n) {
        float x = Mth.sin((n % 100003) * 12.9898F + 0.7F) * 43758.547F;
        return x - Mth.floor(x);
    }

    // ------------------------------------------------------------ 一匹

    /** 蝶たちの翅をひとつの網にためて、まとめて描く */
    static final class Hane {
        private static final FxStyle E = FxStyle.texture(NkId.of("textures/fx_mesh/kochou/hane.png")).lit(0.30F).glow(0.58F).bloom(0.26F).soft(0);
        private float[] v = new float[0];
        private int n;

        void hajime(int kazu) {
            if (v.length != kazu * 120) v = new float[kazu * 120];
            java.util.Arrays.fill(v, 0);
            n = 0;
        }

        private void kado(Vec3 p, float u, float w, float s) {
            int o = n;
            v[o] = (float) p.x;
            v[o + 1] = (float) p.y;
            v[o + 2] = (float) p.z;
            v[o + 3] = u;
            v[o + 4] = w;
            v[o + 5] = s;
            n += 6;
        }

        /** @param p 体の真ん中 @param f 進む向き @param utu 羽ばたき（ラジアン。0=水平、π/2=閉じる） @param iro 0 浅葱 1 藤 2 月 3 桜 */
        void oku(Vec3 p, Vec3 f, float roll, float utu, float size, int iro, float aka) {
            if (n + 120 > v.length || size <= 0.002F) return;
            Vec3 r = new Vec3(-f.z, 0, f.x);
            r = r.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : r.normalize();
            Vec3 u = r.cross(f).normalize(), r2 = r.scale(Mth.cos(roll)).add(u.scale(Mth.sin(roll)));
            u = u.scale(Mth.cos(roll)).subtract(r.scale(Mth.sin(roll)));
            float c0 = iro * 0.25F;
            Vec3 mae = p.add(f.scale(size * 0.50)), ato = p.subtract(f.scale(size * 0.50));
            for (int k = -1; k <= 1; k += 2) {
                Vec3 w = r2.scale(k * Mth.cos(utu)).add(u.scale(Mth.sin(utu))).scale(size), a = mae.add(w), b = ato.add(w);
                float s = aka * (0.86F + 0.20F * k * 0.5F + 0.16F * Mth.sin(utu));
                for (int h = 0; h < 2; h++) {
                    if (h == 0) {
                        kado(mae, c0, 0, s);
                        kado(a, c0 + 0.25F, 0, s);
                        kado(b, c0 + 0.25F, 1, s);
                        kado(ato, c0, 1, s);
                    } else {
                        kado(ato, c0, 1, s);
                        kado(b, c0 + 0.25F, 1, s);
                        kado(a, c0 + 0.25F, 0, s);
                        kado(mae, c0, 0, s);
                    }
                }
            }
            // 体。縁の暗い所の色で塗る
            Vec3 t = r2.scale(size * 0.045), hana = p.add(f.scale(size * 0.36)).add(u.scale(size * 0.03)), sippo = p.subtract(f.scale(size * 0.30)).subtract(u.scale(size * 0.05));
            float uu = c0 + 0.25F * 0.88F, vv = 0.062F;
            kado(hana.add(t), uu, vv, aka);
            kado(hana.subtract(t), uu, vv, aka);
            kado(sippo.subtract(t), uu, vv, aka);
            kado(sippo.add(t), uu, vv, aka);
        }

        void kaku(FxDraw d, float alpha) {
            if (n > 0 && alpha > 0.01F) d.at(0, 0, 0).mesh(E.alpha(alpha), v);
        }
    }

    // ------------------------------------------------------------ 川

    private static final class Kawa extends FxNode {
        static final int N = 460;
        final FxContext c;
        final Entity me;
        final Vec3 from;
        final Vec3[] p;
        final int nagasa, tuku;
        final float yaw0;
        float yaw1;
        final Hane hane = new Hane();
        final FxPath nagare = new FxPath();
        final boolean mine;

        Kawa(FxContext c) {
            super(-1);
            this.c = c;
            me = c.entity();
            from = c.pos;
            nagasa = (int) c.param(0, 20);
            tuku = NAGARE + nagasa;
            int n = Math.max(2, (int) c.param(1, 2));
            p = new Vec3[n];
            for (int i = 0; i < n; i++) p[i] = from.add(c.param(2 + i * 3, 0), c.param(3 + i * 3, 0), c.param(4 + i * 3, 0));
            yaw0 = (float) Mth.atan2(c.dir.x, c.dir.z);
            yaw1 = yaw0;
            mine = me == Minecraft.getInstance().player;
            Stage.sky(from, 80, YOI, 12, tuku + 4, 44);
            FxScreen.shake(0.05F, 4, from, 6);
            if (mine) {
                FxScreen.vignette(0x2A1C5A, 0.45F, tuku, 24);
                c.after(HODOKE, () -> FxScreen.wave(0.30F, tuku - HODOKE, 14));
            }
        }

        /** 体のどこにいたか。人の形の箱から、大きさに応じて選ぶ。戻り=足もとからのずれ */
        static Vec3 karada(int i, float yaw) {
            float q = hash(i * 5 + 1), a = hash(i * 5 + 2) * 2 - 1, b = hash(i * 5 + 3) * 2 - 1, k = hash(i * 5 + 4) * 2 - 1;
            double x, y, z;
            if (q < 0.20F) {                 // 頭
                x = a * 0.24;
                y = 1.62 + b * 0.24;
                z = k * 0.24;
            } else if (q < 0.52F) {          // 胴
                x = a * 0.25;
                y = 1.05 + b * 0.36;
                z = k * 0.15;
            } else if (q < 0.76F) {          // 腕
                x = (a > 0 ? 0.36 : -0.36) + k * 0.06;
                y = 1.05 + b * 0.36;
                z = 0.05 + 0.10 * (1 - b) * 0.5 + k * 0.06;
            } else {                         // 脚
                x = (a > 0 ? 0.12 : -0.12) + k * 0.07;
                y = 0.36 + b * 0.34;
                z = k * 0.09;
            }
            float s = Mth.sin(yaw), o = Mth.cos(yaw);
            return new Vec3(x * o + z * s, y, z * o - x * s);
        }

        /** i 番の、時刻 t の場所 */
        Vec3 doko(int i, float t) {
            float okure = 9.0F * hash(i * 3 + 11) * hash(i * 3 + 12), h0 = hash(i + 401), h1 = hash(i + 907);
            Vec3 b0 = from.add(karada(i, yaw0));
            // 手先と足先からほどける
            float t0 = HODOKE - 4 + 9 * (float) (1 - Math.min(1, Math.abs(b0.y - from.y - 1.15) / 0.9)) * 0.8F + 4 * h0;
            float an = Mth.TWO_PI * h1 + t * (0.16F + 0.10F * h0) * (i % 3 == 0 ? -1 : 1), r = (0.28F + 1.25F * Mth.sqrt(h0)) * (1 + 0.25F * Mth.sin(t * 0.21F + i));
            double u = susumi((t - okure - NAGARE) / nagasa);
            Vec3 a = miti(p, u), ax = miti(p, Math.min(1, u + 0.02)).subtract(miti(p, Math.max(0, u - 0.02)));
            ax = ax.lengthSqr() < 1e-6 ? c.dir : ax.normalize();
            Vec3 yoko = new Vec3(-ax.z, 0, ax.x), ue = yoko.lengthSqr() < 1e-4 ? UP : yoko.normalize().cross(ax);
            yoko = yoko.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : yoko.normalize();
            // 敵のいる節では、体に沿って絞られる
            float n = p.length - 1, seki = Mth.cos((float) (u * n) * Mth.TWO_PI) * 0.5F + 0.5F, w = r * (1.12F - 0.42F * seki);
            Vec3 kawa = a.add(0, 1.05, 0).add(yoko.scale(w * Mth.cos(an))).add(ue.scale(w * 0.78 * Mth.sin(an))).add(0, 0.10 * Mth.sin(t * 0.9F + i * 1.7F), 0);
            float s0 = CoreCurve.smooth((t - t0) / 9F);
            Vec3 hirogari = b0.add(new Vec3(b0.x - from.x, 0.25 + 0.4 * h1, b0.z - from.z).scale(1.4 * CoreCurve.out((t - t0) / 10F)));
            Vec3 q = t < t0 ? b0 : hirogari.lerp(kawa, s0);
            // 川の先で、体の場所へ帰る
            float t1 = tuku + okure * 0.7F - 3, s1 = CoreCurve.smooth((t - t1) / (7.5F + 3 * h1));
            if (s1 > 0) {
                Vec3 b1 = p[p.length - 1].add(karada(i * 7 + 3, yaw1));
                float m = 1 - s1, sw = an + 3 * s1;
                q = q.lerp(b1, s1).add(0.7 * m * s1 * Mth.cos(sw) * 2, 0.5 * m * s1, 0.7 * m * s1 * Mth.sin(sw) * 2);
            }
            return q;
        }

        @Override
        protected void tick() {
            if (age == KIERU) {
                KAKURE.add(me);
                c.ghost(me, FxContext.ghostStyle(RIN, 0.6F).bloom(0.2F), 9);
            }
            if (age >= tuku - 2 && age <= tuku + 2 && me.isAlive()) yaw1 = -me.getYRot() * Mth.DEG_TO_RAD;
            if (age == tuku + MODORU - 2) {
                KAKURE.remove(me);
                c.ghost(me, FxContext.ghostStyle(RIN, 0.8F).bloom(0.3F), 14);
            }
            if (age > tuku + ATUMARU + 36 || !me.isAlive() && age > tuku + 4) {
                KAKURE.remove(me);
                kill();
                return;
            }
            if (age == 0) {
                for (int k = 0; k < 6; k++) c.emit("chakra_mote").ramp(TUKI).glow(0.5F).bloom(0.2F).at(yubi(1)).sphere(0.12F).dir(UP, 60).speed(0.01F, 0.03F).drag(0.95F).life(12, 24).size(0.04F, 0.08F).after(k).burst(1);
            }
            if (age == HODOKE + 4) LoopSound.follow(me, "doujutsu.kochou.mau", 1.0F, () -> alive() && age < tuku + 4).fade(6, 12);
            // 鱗粉
            if (age >= HODOKE - 2 && age < tuku + 8) for (int k = 0; k < 7; k++) {
                int i = c.random.nextInt(N);
                Vec3 q = doko(i, age), w = q.subtract(doko(i, age - 1));
                c.emit("chakra_mote").ramp(i % 4 == 2 ? TUKI : RIN).glow(0.6F).bloom(0.25F).at(q).sphere(0.05F).dir(w.lengthSqr() < 1e-5 ? UP : w.normalize(), 30).speed(0.01F, 0.05F).gravity(0.0016F).drag(0.93F).turbulence(0.004F, 0.4F).life(16, 34).size(0.035F, 0.085F).alpha(1, Curve.HOLD_FADE).burst(1);
            }
            if (age == tuku + MODORU - 3) {
                c.emit("light_sparkle").ramp(RIN).glow(0.7F).bloom(0.35F).at(me.position().add(0, 1.1, 0)).sphere(0.7F).outward().speed(0.02F, 0.10F).drag(0.88F).life(8, 16).size(0.10F, 0.22F).burst(12);
            }
        }

        /** はじめの一匹がとまる指先 */
        Vec3 yubi(float part) {
            float s = Mth.sin(yaw0), o = Mth.cos(yaw0);
            double x = -0.16, y = 1.42, z = 0.62;
            return from.add(x * o + z * s, y, z * o - x * s);
        }

        @Override
        protected void render(FxDraw d, float a) {
            hane.hajime(N + 2);
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            boolean fp = mine && Minecraft.getInstance().options.getCameraType().isFirstPerson();
            float usure = 1 - CoreCurve.smooth((a - tuku - ATUMARU + 2) / 6F);
            for (int i = 0; i < N && usure > 0; i++) {
                float h0 = hash(i + 401), h2 = hash(i + 53);
                Vec3 q = doko(i, a);
                float umare = CoreCurve.out((a - (HODOKE - 5) - 6 * h2) / 6F), okure = 9.0F * hash(i * 3 + 11) * hash(i * 3 + 12), kaeri = CoreCurve.smooth((a - tuku - okure * 0.7F - 3) / 9F);
                float size = (0.15F + 0.15F * h2 * h2) * umare * (1 - 0.55F * kaeri) * (i % 37 == 0 ? 1.7F : 1);
                if (size <= 0) continue;
                if (fp && q.distanceToSqr(eye) < 0.55) size *= 0.35F;
                Vec3 f = doko(i, a + 0.6F).subtract(doko(i, a - 0.6F));
                float haya = (float) f.length();
                f = haya < 0.02F ? Vec3.directionFromRotation(-20, i * 77) : f.normalize();
                // 速い時は小刻みに、ゆるむと大きく羽ばたき、体に着くと翅を閉じる
                float ph = a * (0.95F + 0.5F * h0) + i * 2.4F, utu = Mth.lerp(kaeri, 0.45F + 0.85F * Mth.sin(ph), 1.35F);
                int iro = okure < 1.2F ? 2 : i % 5 < 2 ? 1 : i % 11 == 0 ? 3 : 0;
                hane.oku(q, f, 0.35F * Mth.sin(a * 0.33F + i), utu, size, iro, 1);
            }
            hajime(a);
            owari(a);
            obi(d, a);
            hane.kaku(d, Math.max(usure, a > tuku ? 1 - CoreCurve.smooth((a - tuku - ATUMARU - 26) / 8F) : 1));
        }

        /** 蝶のあいだを縫う、三筋の光の流れ */
        private void obi(FxDraw d, float a) {
            float k = CoreCurve.smooth((a - NAGARE + 2) / 6F) * (1 - CoreCurve.smooth((a - tuku - 2) / 10F));
            if (k <= 0) return;
            for (int w = 0; w < 3; w++) {
                nagare.clear();
                for (int i = 0; i <= 26; i++) {
                    float o = i / 26F * 10, t = a - 10 + o;
                    double u = susumi((t - NAGARE) / nagasa);
                    Vec3 q = miti(p, u), ax = miti(p, Math.min(1, u + 0.02)).subtract(miti(p, Math.max(0, u - 0.02)));
                    Vec3 yoko = new Vec3(-ax.z, 0, ax.x);
                    yoko = yoko.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : yoko.normalize();
                    float an = w * 2.09F + t * 0.34F, r = 0.55F + 0.18F * Mth.sin(t * 0.5F + w), q2 = i / 26F;
                    nagare.add(q.x + yoko.x * r * Mth.cos(an), q.y + 1.05 + 0.8 * r * Mth.sin(an), q.z + yoko.z * r * Mth.cos(an), 0.16F * Mth.sin(q2 * Mth.PI), Mth.sin(q2 * Mth.PI));
                }
                d.at(0, 0, 0).ribbon((w == 1 ? OBI_TUKI : OBI).alpha(0.50F * k), nagare);
            }
        }

        /** 指先の一匹。とまって翅を二度ひらき、体がほどけるのと一緒に先頭へ */
        private void hajime(float a) {
            if (a > NAGARE + 4) return;
            Vec3 y = yubi(1), q;
            float tomaru = CoreCurve.smooth(a / 6F), hanareru = CoreCurve.smooth((a - HODOKE - 2) / 10F);
            Vec3 kuru = y.add(0.9 * Math.cos(yaw0) * (1 - tomaru), 0.7 * (1 - tomaru) + 0.12 * Mth.sin(a * 1.3F) * (1 - tomaru), 0.4 * (1 - tomaru));
            q = kuru.lerp(miti(p, 0.06).add(0, 1.9, 0), hanareru);
            float utu = Mth.lerp(tomaru * (1 - hanareru), 0.45F + 0.85F * Mth.sin(a * 1.2F), 0.75F + 0.55F * Mth.sin(a * 0.55F));
            hane.oku(q, new Vec3(-Mth.cos(yaw0), 0.25, Mth.sin(yaw0)).normalize(), 0, utu, 0.26F * CoreCurve.out(a / 3F) * (1 - CoreCurve.smooth((a - NAGARE) / 4F)), 2, 1.1F);
        }

        /** 終わりの一匹。肩にとまっていて、やがて飛び立つ */
        private void owari(float a) {
            float t = a - tuku - 6;
            if (t < 0) return;
            float s = Mth.sin(yaw1), o = Mth.cos(yaw1), tatu = CoreCurve.in((t - 20) / 24F);
            Vec3 kata = me.getPosition(1).add(0.30 * o, 1.52, -0.30 * s), q = kata.add(0.9 * tatu * Mth.sin(t * 0.3F), 3.4 * tatu + 0.10 * tatu * Mth.sin(t * 1.1F), 0.9 * tatu * Mth.cos(t * 0.3F));
            float utu = t < 18 ? 1.0F + 0.35F * Mth.sin(t * 0.35F) : 0.45F + 0.85F * Mth.sin(t * 1.2F);
            hane.oku(q, new Vec3(s * 0.8 + 0.3 * tatu, 0.35, o * 0.8).normalize(), 0, utu, 0.25F * CoreCurve.out(t / 4F), 0, 1.1F);
        }
    }

    // ------------------------------------------------------------ 眠り

    /** 川が抜けた体から鱗粉が流れ出し、頭にとまった一匹が、眠りのあいだゆっくり翅をひらいて閉じる */
    private static void nemuru(FxContext c) {
        Entity e = c.targetEntity(), me = c.entity();
        if (e == null) return;
        int life = Mth.clamp((int) c.param(0, 90), 20, 200);
        Vec3 m = e.position().add(0, e.getBbHeight() * 0.55, 0);
        c.emit("chakra_mote").ramp(RIN).glow(0.7F).bloom(0.3F).at(m).sphere(e.getBbWidth() * 0.6F).outward().speed(0.04F, 0.16F).drag(0.88F).life(14, 28).size(0.05F, 0.12F).burst(26);
        // 命が、細い光の川になって術者へ
        if (me != null) for (int k = 0; k < 14; k++) {
            float dy = c.rand(-0.4F, 0.6F), dx = c.rand(-0.5F, 0.5F);
            FxStyle st = FxStyle.sprite("chakra_mote").ramp(TUKI).glow(0.8F).bloom(0.35F);
            c.draw(k, 16, (d, t, age) -> {
                Vec3 to = me.getPosition(d.partial()).add(0, 1.0, 0), q = m.lerp(to, t * t * (3 - 2 * t)).add(dx * Mth.sin(t * Mth.PI) * 1.4, dy * Mth.sin(t * Mth.PI) * 1.4, 0);
                d.billboard(st.frameAt(0.4F).alpha(1 - t * t * t), q, 0.10F * (1 - 0.4F * t), 0);
            });
        }
        Hane h = new Hane();
        float muki = c.rand(0, 6.28F);
        int iro = c.random.nextInt(4);
        c.draw(3, life, (d, t, age) -> {
            if (!e.isAlive()) return;
            float tomaru = CoreCurve.smooth(age / 9F), saru = CoreCurve.in((age - life + 14) / 14F);
            Vec3 at = e.getPosition(d.partial()).add(0, e.getBbHeight() + 0.06, 0).add((1 - tomaru) * 0.8 * Mth.cos(age * 0.5F), (1 - tomaru) * 0.6 + saru * 1.6, (1 - tomaru) * 0.8 * Mth.sin(age * 0.5F));
            h.hajime(4);
            float utu = tomaru < 1 || saru > 0 ? 0.45F + 0.85F * Mth.sin(age * 1.1F) : 0.80F + 0.55F * Mth.sin(age * 0.13F);
            h.oku(at, new Vec3(Mth.cos(muki), 0.18, Mth.sin(muki)).normalize(), 0, utu, 0.30F, iro, 1.1F);
            h.kaku(d, 1 - saru);
        });
        // 寝息のように、鱗粉の輪がゆっくり上がる
        FxStyle wa = FxStyle.brushRing(0.86F, 0.07F).ramp(RIN).glow(0.35F).bloom(0.12F).lit(0);
        for (int k = 0; k * 26 + 14 < life; k++) {
            float yaw = c.rand(0, 360);
            c.draw(14 + k * 26, 24, (d, t, age) -> {
                if (e.isAlive()) d.at(e.getPosition(d.partial()).add(0, e.getBbHeight() * 0.9 + 0.75 * t, 0)).rotY(yaw + age * 3).floor(wa.alpha(0.55F * (1 - t) * Math.min(1, t * 5)).erode(t * 0.5F), 0.26F + 0.30F * t, 0.26F + 0.30F * t);
            });
        }
    }
}
