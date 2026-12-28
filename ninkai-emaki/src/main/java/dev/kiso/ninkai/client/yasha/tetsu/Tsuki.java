package dev.kiso.ninkai.client.yasha.tetsu;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 大橋の月。段ごとに在りかと大きさが変わり、月落としの間は罅が入って、暗くなる */
final class Tsuki {
    /** 目からの長さ。遠山（128）の向こう */
    private static final double TOOI = 158;
    /** 右・先・高さ（度）・見かけの半径（度）。今と、始めと、行き先 */
    private static final float[] V = new float[4], O = new float[4], A = new float[4], B = new float[4];
    private static int kakaru = 1, at = 1;
    private static float yami, yamiO, yamiTo, ware, wareO, wareTo;
    /** 光の色 */
    private static int iro = 0xFFFFFF, iroTo = 0xFFFFFF;
    private static float iroU = 1;

    private Tsuki() {}

    /** すぐにそこへ出す */
    static void oku(float s, float d, float alt, float size) {
        B[0] = s;
        B[1] = d;
        B[2] = alt;
        B[3] = size;
        System.arraycopy(B, 0, A, 0, 4);
        System.arraycopy(B, 0, V, 0, 4);
        System.arraycopy(B, 0, O, 0, 4);
        at = kakaru = 1;
        yami = yamiO = yamiTo = ware = wareO = wareTo = 0;
        iro = iroTo = 0xFFFFFF;
    }

    /** ticks かけて、そこへ動く */
    static void ugoku(float s, float d, float alt, float size, int ticks) {
        System.arraycopy(V, 0, A, 0, 4);
        B[0] = s;
        B[1] = d;
        B[2] = alt;
        B[3] = size;
        at = 0;
        kakaru = Math.max(1, ticks);
    }

    static void iro(int rgb) {
        if (rgb == iroTo) return;
        iro = ima();
        iroTo = rgb;
        iroU = 0;
    }

    private static int ima() {
        return dev.kiso.ninkai.client.fx.FxRamp.mix(iro, iroTo, iroU);
    }

    /** 0=満月 1=闇 */
    static void yami(float to) {
        yamiTo = to;
    }

    static void ware(float to) {
        wareTo = to;
        if (to > 0) ware = wareO = to;
    }

    static void tick() {
        System.arraycopy(V, 0, O, 0, 4);
        if (at < kakaru) {
            float u = CoreCurve.smooth(++at / (float) kakaru);
            for (int i = 0; i < 4; i++) V[i] = Mth.lerp(u, A[i], B[i]);
        }
        yamiO = yami;
        yami += Mth.clamp(yamiTo - yami, -0.05F, 0.12F);
        wareO = ware;
        ware += Mth.clamp(wareTo - ware, -0.03F, 1);
        iroU = Math.min(1, iroU + 0.02F);
    }

    private static float v(int i, float p) {
        return Mth.lerp(p, O[i], V[i]);
    }

    static float kurasa(float p) {
        return Mth.lerp(p, yamiO, yami);
    }

    /** 目から月へ */
    static Vec3 muki(float p) {
        Vec3 j = Ohashi.jiku(), m = new Vec3(-j.z, 0, j.x), h = m.scale(v(0, p)).add(j.scale(v(1, p))).normalize();
        float a = v(2, p) * Mth.DEG_TO_RAD;
        return h.scale(Mth.cos(a)).add(0, Mth.sin(a), 0);
    }

    /** 水平の向き */
    static Vec3 hou() {
        return muki(1).multiply(1, 0, 1).normalize();
    }

    private static double hankei(float p, double l) {
        return Math.tan(v(3, p) * Mth.DEG_TO_RAD) * l;
    }

    /** 大橋の台紙の月を、目からの長さ {@link #TOOI} の所に置く */
    static void kaku(BufferBuilder b, float p, float k) {
        Vec3 f = muki(p), r = new Vec3(-f.z, 0, f.x).normalize(), u = r.cross(f).normalize(), c = f.scale(TOOI);
        float y = kurasa(p), h = 1 - 0.93F * y;
        int rgb = ima();
        double l = hankei(p, TOOI) * 128 / 124;
        men(b, c, r, u, l, 0, 192, rgb(rgb, h, k));
        float w = Mth.lerp(p, wareO, ware);
        if (w > 0.01F) men(b, c.scale(0.995), r, u, l, 256, 192, rgb(0x141A34, 1, k * Math.min(1, w)));
    }

    private static int rgb(int c, float k, float a) {
        int o = Mth.clamp((int) (a * 255), 0, 255) << 24;
        for (int s = 0; s <= 16; s += 8) o |= Mth.clamp((int) ((c >> s & 255) * k), 0, 255) << s;
        return o;
    }

    private static void men(BufferBuilder b, Vec3 c, Vec3 r, Vec3 u, double l, int x, int y, int col) {
        for (int i = 0; i < 4; i++) {
            int a = i == 0 || i == 3 ? -1 : 1, e = i < 2 ? -1 : 1;
            b.addVertex((float) (c.x + r.x * l * a + u.x * l * e), (float) (c.y + r.y * l * a + u.y * l * e), (float) (c.z + r.z * l * a + u.z * l * e)).setUv((x + 128 + 127.9F * a) / 1024F, (y + 128 - 127.9F * e) / 512F).setColor(col);
        }
    }

    /** 月の暈。山の稜線の上へ、少しこぼれる */
    static void kasa(FxDraw d, float k) {
        float p = d.partial(), a = k * (1 - kurasa(p));
        Vec3 at = Akari.cam().add(muki(p).scale(104));
        float r = (float) hankei(p, 104);
        if (a > 0.01F) {
            d.billboard(FxStyle.glow().ramp(Akari.TSUKI).heat(0.60F).glow(1).bloom(0).soft(0).alpha(0.24F * a), at, r * 3.4F, 0);
            d.billboard(FxStyle.glow().ramp(Akari.TSUKI).heat(0.75F).glow(1).bloom(0.2F).soft(0).alpha(0.13F * a), at, r * 1.8F, 0);
            d.billboard(FxStyle.ring(0.88F, 0.05F).ramp(Akari.TSUKI).heat(0.6F).glow(1).bloom(0).soft(0).alpha(0.05F * a), at, r * 2.9F, 0);
        }
        // 闇の月の、縁だけの光
        float y = k * kurasa(p);
        if (y > 0.05F) d.billboard(FxStyle.ring(0.93F, 0.05F).ramp(Akari.TSUKI).heat(0.7F).glow(1).bloom(0.4F).soft(0).alpha(0.40F * y), at, r * 1.05F, 0);
    }

    /** 目から見た月の、その長さの所の場所と半径 */
    static Vec3 soko(double l) {
        return Akari.cam().add(muki(1).scale(l));
    }

    static double soko(float p, double l) {
        return hankei(p, l);
    }
}
