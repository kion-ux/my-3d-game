package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.util.Mth;

/**
 * 正方形の紙を、本当に折って鶴にする。紙の上の三十三の点を、平らな紙 → 半分 → また半分 → 細い菱 → 折鶴 と動かす。
 * 紙の四隅がそれぞれ頭・尾・左右の翼の先になるのは、本物の折鶴と同じ。柄は紙に付いているので、折っても柄がずれない。
 */
final class Origami {
    /** 折りの段: 平ら 0、鶴 4 */
    static final float TURU = 4;
    private static final int MEN = 24, TEN = 33;
    /** 四隅の向き（頭・右翼・尾・左翼）と、その両どなりの辺の中点 */
    private static final float[][] KADO = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}}, NAKA = {{0.5F, 0.5F}, {0.5F, -0.5F}, {-0.5F, -0.5F}, {-0.5F, 0.5F}};
    /** 紙の上の場所 */
    private static final float[] SX = new float[TEN], SZ = new float[TEN];
    /** 細い菱・鶴 */
    private static final float[][] HISI = new float[TEN][3], TSURU = new float[TEN][3];

    static {
        ten(0, 0, 0);
        for (int i = 0; i < 4; i++) ten(1 + i, NAKA[i][0], NAKA[i][1]);
        for (int q = 0; q < 4; q++) {
            float[] k = KADO[q], a = NAKA[(q + 3) % 4], b = NAKA[q];
            int o = 5 + q * 7;
            ten(o, k[0], k[1]);
            ten(o + 1, k[0] * 0.45F, k[1] * 0.45F);
            ten(o + 2, k[0] * 0.80F, k[1] * 0.80F);
            ten(o + 3, Mth.lerp(0.40F, a[0], k[0]), Mth.lerp(0.40F, a[1], k[1]));
            ten(o + 4, Mth.lerp(0.40F, b[0], k[0]), Mth.lerp(0.40F, b[1], k[1]));
            ten(o + 5, Mth.lerp(0.75F, a[0], k[0]), Mth.lerp(0.75F, a[1], k[1]));
            ten(o + 6, Mth.lerp(0.75F, b[0], k[0]), Mth.lerp(0.75F, b[1], k[1]));
            // 細い菱: 四隅が下でそろう
            oku(HISI, o, k[0] * 0.03F, -0.95F, k[1] * 0.03F);
            oku(HISI, o + 1, k[0] * 0.07F, 0, k[1] * 0.07F);
            oku(HISI, o + 2, k[0] * 0.05F, -0.60F, k[1] * 0.05F);
            oku(HISI, o + 3, a[0] * 0.22F, -0.36F, a[1] * 0.22F);
            oku(HISI, o + 4, b[0] * 0.22F, -0.36F, b[1] * 0.22F);
            oku(HISI, o + 5, a[0] * 0.10F, -0.70F, a[1] * 0.10F);
            oku(HISI, o + 6, b[0] * 0.10F, -0.70F, b[1] * 0.10F);
        }
        oku(HISI, 0, 0, 0.50F, 0);
        for (int i = 0; i < 4; i++) oku(HISI, 1 + i, NAKA[i][0] * 0.36F, -0.02F, NAKA[i][1] * 0.36F);
        // 鶴: 背の山
        oku(TSURU, 0, 0, 0.27F, 0);
        for (int i = 0; i < 4; i++) oku(TSURU, 1 + i, Math.signum(NAKA[i][0]) * 0.075F, -0.20F, Math.signum(NAKA[i][1]) * 0.20F);
        // 頭（首は立ち、嘴で折れる）と尾
        hire(0, new float[][] {{0, 0.52F, 1.08F}, {0, 0.13F, 0.34F}, {0, 0.76F, 0.80F}, {-0.042F, -0.03F, 0.42F}, {0.042F, -0.03F, 0.42F}, {-0.034F, 0.66F, 0.88F}, {0.034F, 0.66F, 0.88F}});
        hire(2, new float[][] {{0, 0.86F, -1.12F}, {0, 0.12F, -0.32F}, {0, 0.56F, -0.82F}, {0.040F, -0.03F, -0.38F}, {-0.040F, -0.03F, -0.38F}, {0.030F, 0.48F, -0.86F}, {-0.030F, 0.48F, -0.86F}});
        // 翼
        hire(1, new float[][] {{1.32F, 0.34F, -0.10F}, {0.40F, 0.25F, 0.02F}, {0.90F, 0.36F, -0.02F}, {0.36F, 0.10F, 0.25F}, {0.36F, 0.09F, -0.24F}, {0.88F, 0.26F, 0.13F}, {0.88F, 0.24F, -0.17F}});
        hire(3, new float[][] {{-1.32F, 0.34F, -0.10F}, {-0.40F, 0.25F, 0.02F}, {-0.90F, 0.36F, -0.02F}, {-0.36F, 0.09F, -0.24F}, {-0.36F, 0.10F, 0.25F}, {-0.88F, 0.24F, -0.17F}, {-0.88F, 0.26F, 0.13F}});
    }

    private final float[] p = new float[TEN * 3], v = new float[MEN * 24];
    private int n;

    private static void ten(int i, float x, float z) {
        SX[i] = x;
        SZ[i] = z;
    }

    private static void oku(float[][] t, int i, float x, float y, float z) {
        t[i] = new float[] {x, y, z};
    }

    private static void hire(int q, float[][] t) {
        for (int i = 0; i < 7; i++) TSURU[5 + q * 7 + i] = t[i];
    }

    /**
     * 形を決める。@param dan 折りの段 0..4 @param tubasa 翼の角度（度、上が正） @param saki 翼の先の遅れ（度） @param kubi 首の振り（度）
     */
    Origami oru(float dan, float tubasa, float saki, float kubi) {
        float a = Mth.PI * yuru(dan), b = Mth.PI * yuru(dan - 1), c = yuru(dan - 2), d = yuru(dan - 3);
        for (int i = 0; i < TEN; i++) {
            float x = SX[i], y = 0, z = SZ[i];
            if (z < 0) { // 手前の半分を向こうへ
                y = -z * Mth.sin(a);
                z = z * Mth.cos(a);
            }
            if (x < 0) { // 左の半分を右へ
                float u = -x;
                x = -u * Mth.cos(b) - y * Mth.sin(b) * 0.2F;
                y = u * Mth.sin(b) + y * Mth.cos(b);
            }
            if (c > 0) {
                x = Mth.lerp(c, x, HISI[i][0]);
                y = Mth.lerp(c, y, HISI[i][1]);
                z = Mth.lerp(c, z, HISI[i][2]);
            }
            if (d > 0) {
                x = Mth.lerp(d, x, TSURU[i][0]);
                y = Mth.lerp(d, y, TSURU[i][1]);
                z = Mth.lerp(d, z, TSURU[i][2]);
            }
            p[i * 3] = x;
            p[i * 3 + 1] = y;
            p[i * 3 + 2] = z;
        }
        if (d > 0) {
            hane(1, 1, tubasa * d, saki * d);
            hane(3, -1, tubasa * d, saki * d);
            for (int j = 0; j < 7; j++) furu(5 + j, 0, 0.20F, kubi * d * (j == 0 ? 1.5F : 1));
        }
        n = 0;
        for (int q = 0; q < 4; q++) {
            int o = 5 + q * 7, m1 = 1 + (q + 3) % 4, m2 = 1 + q;
            men(0, m1, o + 3, o + 1, 1);
            men(0, o + 1, o + 4, m2, 0.88F);
            men(o + 1, o + 3, o + 5, o + 2, 0.97F);
            men(o + 1, o + 2, o + 6, o + 4, 0.86F);
            men(o + 2, o + 5, o, o, 1);
            men(o + 2, o, o, o + 6, 0.90F);
        }
        return this;
    }

    private static float yuru(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** 翼をつけ根から起こし、先はさらに遅れて曲がる */
    private void hane(int q, int s, float du, float saki) {
        int o = 5 + q * 7;
        for (int j = 0; j < 7; j++) mawasu(o + j, s * 0.075F, 0.06F, s * du);
        boolean[] soto = {true, false, true, false, false, true, true};
        float mx = p[(o + 1) * 3], my = p[(o + 1) * 3 + 1];
        for (int j = 0; j < 7; j++) if (soto[j]) mawasu(o + j, mx, my, s * saki);
    }

    /** z 軸まわり */
    private void mawasu(int i, float ox, float oy, float deg) {
        float c = Mth.cos(deg * Mth.DEG_TO_RAD), n = Mth.sin(deg * Mth.DEG_TO_RAD), x = p[i * 3] - ox, y = p[i * 3 + 1] - oy;
        p[i * 3] = ox + x * c - y * n;
        p[i * 3 + 1] = oy + x * n + y * c;
    }

    /** y 軸まわり（首） */
    private void furu(int i, float ox, float oz, float deg) {
        float c = Mth.cos(deg * Mth.DEG_TO_RAD), n = Mth.sin(deg * Mth.DEG_TO_RAD), x = p[i * 3] - ox, z = p[i * 3 + 2] - oz;
        p[i * 3] = ox + x * c + z * n;
        p[i * 3 + 2] = oz - x * n + z * c;
    }

    private void men(int a, int b, int c, int d, float kage) {
        kado(a, kage);
        kado(b, kage);
        kado(c, kage);
        kado(d, kage);
    }

    private void kado(int i, float kage) {
        v[n++] = p[i * 3];
        v[n++] = p[i * 3 + 1];
        v[n++] = p[i * 3 + 2];
        v[n++] = (1 + SX[i] + SZ[i]) * 0.5F;
        v[n++] = (1 + SX[i] - SZ[i]) * 0.5F;
        v[n++] = kage;
    }

    /** 頭が +Z。size = 紙の対角線の半分 */
    void draw(FxDraw d, FxStyle s, float size) {
        d.push().scale(size).mesh(s, v).pop();
    }
}
