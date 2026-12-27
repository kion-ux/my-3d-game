package dev.kiso.ninkai.client.jutsu.saton;

import net.minecraft.util.Mth;

/** 硝子の草花と木の形。面を大きく荒く取り、砕けた時に1面が1つの欠片になる */
final class HariKata {
    private static final float TAU = Mth.TWO_PI;

    private HariKata() {}

    private static float h(int i) {
        return SunaNami.hash(i);
    }

    private static float[] p(float x, float y, float z) {
        return new float[] {x, y, z};
    }

    /** 真ん中に稜のある葉。(x,y,z) から a の向きへ、高さ tall・張り出し out・幅 w。droop=先の垂れ */
    private static void ha(HariGl.Mesh m, float x, float y, float z, float a, float tall, float out, float w, float droop, int segs, float tint, int seed) {
        float ca = Mth.cos(a), sa = Mth.sin(a);
        float[][] l = new float[segs + 1][], c = new float[segs + 1][], r = new float[segs + 1][];
        for (int i = 0; i <= segs; i++) {
            float t = i / (float) segs, u = out * t * t * (0.6F + 0.4F * t), v = tall * (t - droop * t * t * t), q = w * (1 - t) * (0.55F + 1.5F * t) + 0.001F;
            float cx = x + ca * u, cz = z + sa * u;
            c[i] = p(cx + ca * q * 0.35F, y + v, cz + sa * q * 0.35F);
            l[i] = p(cx - sa * q, y + v, cz + ca * q);
            r[i] = p(cx + sa * q, y + v, cz - ca * q);
        }
        for (int i = 0; i < segs; i++) {
            m.quad(l[i], c[i], c[i + 1], l[i + 1], tint, 0.6F, seed + i);
            m.quad(c[i], r[i], r[i + 1], c[i + 1], tint, 0.6F, seed + 31 + i);
        }
    }

    /** 折れ線に沿う、面の荒い管。r0→r1 */
    private static void kuki(HariGl.Mesh m, float[][] path, float r0, float r1, int sides, float tint, float thick, int seed) {
        int n = path.length;
        float[][][] ring = new float[n][sides][];
        for (int i = 0; i < n; i++) {
            float[] a = path[Math.max(0, i - 1)], b = path[Math.min(n - 1, i + 1)];
            float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], l = Mth.invSqrt(dx * dx + dy * dy + dz * dz + 1e-9F);
            dx *= l; dy *= l; dz *= l;
            float ux = dy, uy = -dx, uz = 0;
            if (Math.abs(dy) < 0.3F && Math.abs(dx) < 0.3F) { ux = 0; uy = dz; uz = -dy; }
            float k = Mth.invSqrt(ux * ux + uy * uy + uz * uz + 1e-9F);
            ux *= k; uy *= k; uz *= k;
            float vx = dy * uz - dz * uy, vy = dz * ux - dx * uz, vz = dx * uy - dy * ux, r = Mth.lerp(i / (float) (n - 1), r0, r1) * (0.88F + 0.24F * h(seed + i));
            for (int j = 0; j < sides; j++) {
                float q = TAU * (j + 0.5F * i) / sides, c = Mth.cos(q) * r, s = Mth.sin(q) * r;
                ring[i][j] = p(path[i][0] + ux * c + vx * s, path[i][1] + uy * c + vy * s, path[i][2] + uz * c + vz * s);
            }
        }
        for (int i = 0; i + 1 < n; i++) for (int j = 0; j < sides; j++) m.quad(ring[i][j], ring[i][(j + 1) % sides], ring[i + 1][(j + 1) % sides], ring[i + 1][j], tint, thick, seed + i * 7 + j);
    }

    /** 小さな粒（両尖りの玉） */
    private static void tama(HariGl.Mesh m, float x, float y, float z, float r, float tall, float tint, int seed) {
        float[] t = p(x, y + tall, z), b = p(x, y - tall, z);
        for (int j = 0; j < 4; j++) {
            float a = TAU * j / 4 + h(seed), e = a + TAU / 4;
            float[] p0 = p(x + Mth.cos(a) * r, y, z + Mth.sin(a) * r), p1 = p(x + Mth.cos(e) * r, y, z + Mth.sin(e) * r);
            m.quad(b, p1, t, p0, tint, 1, seed + j);
        }
    }

    /** 芒の株。細い葉と、玉を連ねた穂が一本。高さ 1.5 */
    static HariGl.Mesh susuki() {
        HariGl.Mesh m = new HariGl.Mesh();
        for (int i = 0; i < 7; i++) {
            float a = TAU * i / 7 + h(i) * 0.9F, rr = 0.03F + 0.09F * h(i + 20);
            ha(m, Mth.cos(a) * rr, 0, Mth.sin(a) * rr, a, 0.45F + 0.65F * h(i + 40), 0.18F + 0.45F * h(i + 60), 0.055F + 0.035F * h(i + 80), 0.10F + 0.25F * h(i + 90), 3, 0.15F + 0.25F * h(i + 7), i * 50);
        }
        kuki(m, new float[][] {p(0, 0, 0), p(0.03F, 0.5F, 0.01F), p(0.08F, 0.98F, 0.02F), p(0.24F, 1.38F, 0.05F)}, 0.022F, 0.011F, 3, 0.1F, 0.8F, 400);
        for (int i = 0; i < 6; i++) {
            float t = i / 5F;
            tama(m, 0.08F + 0.16F * t + 0.10F * t * t, 1.00F + 0.42F * t - 0.12F * t * t, 0.03F + 0.05F * (h(i + 300) - 0.5F), 0.045F * (1.2F - 0.6F * t), 0.085F, 0.55F, 500 + i * 9);
        }
        return m;
    }

    /** 桔梗。五つに裂けた星の鐘が一つと、膨らんだつぼみが一つ。高さ 1 */
    static HariGl.Mesh kikyou() {
        HariGl.Mesh m = new HariGl.Mesh();
        kuki(m, new float[][] {p(0, 0, 0), p(-0.02F, 0.3F, 0.01F), p(0.02F, 0.62F, 0), p(0.05F, 0.84F, 0)}, 0.026F, 0.018F, 4, 0.2F, 0.9F, 10);
        for (int i = 0; i < 4; i++) ha(m, 0, 0.16F + 0.13F * i, 0, 2.4F * i + 0.4F, 0.10F, 0.24F, 0.055F, 0.6F, 2, 0.2F, 60 + i * 9);
        hoshi(m, 0.05F, 0.84F, 0, 1, 100);
        kuki(m, new float[][] {p(0.01F, 0.56F, 0), p(-0.09F, 0.70F, 0.05F), p(-0.13F, 0.80F, 0.07F)}, 0.010F, 0.008F, 3, 0.2F, 0.6F, 200);
        // つぼみ: 紙風船のような五角の玉
        for (int j = 0; j < 5; j++) {
            float a = TAU * j / 5, e = a + TAU / 5, x = -0.13F, y = 0.80F, z = 0.07F, r = 0.075F;
            m.quad(p(x, y, z), p(x + Mth.cos(e) * r, y + 0.07F, z + Mth.sin(e) * r), p(x + Mth.cos(e) * r * 0.2F, y + 0.15F, z + Mth.sin(e) * r * 0.2F), p(x + Mth.cos(a) * r, y + 0.07F, z + Mth.sin(a) * r), 0.9F, 1, 230 + j);
        }
        return m;
    }

    /** 五裂の星の鐘。(x,y,z)=萼、口は上へ開く */
    private static void hoshi(HariGl.Mesh m, float x, float y, float z, float s, int seed) {
        float[] rr = {0.035F, 0.12F, 0.20F, 0.36F}, yy = {0, 0.07F, 0.15F, 0.20F}, half = {0.63F, 0.63F, 0.50F, 0.0F};
        for (int j = 0; j < 5; j++) {
            float a = TAU * j / 5;
            for (int i = 0; i < 3; i++) {
                float r0 = rr[i] * s, r1 = rr[i + 1] * s, y0 = y + yy[i] * s, y1 = y + yy[i + 1] * s, d = 0.018F * s;
                float[] c0 = p(x + Mth.cos(a) * r0, y0 - d, z + Mth.sin(a) * r0), c1 = p(x + Mth.cos(a) * r1, y1 - d * (i == 2 ? 0 : 1), z + Mth.sin(a) * r1);
                for (int q = -1; q <= 1; q += 2) {
                    float b0 = a + q * half[i], b1 = a + q * half[i + 1];
                    m.quad(c0, p(x + Mth.cos(b0) * r0, y0, z + Mth.sin(b0) * r0), p(x + Mth.cos(b1) * r1, y1, z + Mth.sin(b1) * r1), c1, 0.86F + 0.1F * i, 0.9F, seed + j * 9 + i * 2 + q);
                }
            }
            float b = a + 0.63F;
            m.quad(p(x, y + 0.03F * s, z), p(x + Mth.cos(b) * 0.03F * s, y + 0.10F * s, z + Mth.sin(b) * 0.03F * s), p(x + Mth.cos(b) * 0.055F * s, y + 0.22F * s, z + Mth.sin(b) * 0.055F * s), p(x, y + 0.12F * s, z), 0.55F, 1, seed + 80 + j);
        }
    }

    /** 蛍袋。弓なりの茎から、釣鐘の花が下がる。高さ 1.1 */
    static HariGl.Mesh hotarubukuro() {
        HariGl.Mesh m = new HariGl.Mesh();
        float[][] w = {p(0, 0, 0), p(0.01F, 0.42F, 0), p(0.08F, 0.80F, 0), p(0.26F, 1.06F, 0), p(0.50F, 1.10F, 0)};
        kuki(m, w, 0.018F, 0.009F, 3, 0.2F, 0.7F, 10);
        for (int i = 0; i < 4; i++) ha(m, 0, 0.05F + 0.14F * i, 0, 2.2F * i + 1.2F, 0.16F, 0.26F, 0.06F, 0.5F, 2, 0.2F, 40 + i * 9);
        float[][] at = {p(0.14F, 0.90F, 0.02F), p(0.26F, 1.02F, -0.05F), p(0.38F, 1.05F, 0.05F), p(0.50F, 1.07F, 0)};
        for (int k = 0; k < 4; k++) {
            float s = 1.05F - 0.15F * k, x = at[k][0], y = at[k][1], z = at[k][2];
            float[] rr = {0.012F, 0.070F, 0.075F, 0.115F}, yy = {0, -0.05F, -0.20F, -0.27F};
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 5; j++) {
                    float a = TAU * j / 5 + k, b = a + TAU / 5, r0 = rr[i] * s, r1 = rr[i + 1] * s;
                    m.quad(p(x + Mth.cos(a) * r0, y + yy[i] * s, z + Mth.sin(a) * r0), p(x + Mth.cos(b) * r0, y + yy[i] * s, z + Mth.sin(b) * r0), p(x + Mth.cos(b) * r1, y + yy[i + 1] * s, z + Mth.sin(b) * r1), p(x + Mth.cos(a) * r1, y + yy[i + 1] * s, z + Mth.sin(a) * r1), 0.70F + 0.1F * i, 0.9F, 100 + k * 20 + i * 5 + j);
                }
            }
        }
        return m;
    }

    /** 銀杏の木。扇の葉。高さ 6.5 */
    static HariGl.Mesh ichou(int seed) {
        HariGl.Mesh m = new HariGl.Mesh();
        float[][] miki = new float[7][];
        for (int i = 0; i < 7; i++) {
            float t = i / 6F;
            miki[i] = p(0.34F * Mth.sin(t * 3.1F + h(seed) * 6) * t, 5.9F * t, 0.28F * Mth.sin(t * 2.6F + h(seed + 1) * 6) * t);
        }
        kuki(m, miki, 0.40F, 0.05F, 7, 0.05F, 1, seed + 10);
        for (int i = 0; i < 5; i++) {
            float a = TAU * i / 5 + h(seed + 5);
            kuki(m, new float[][] {p(Mth.cos(a) * 0.62F, -0.05F, Mth.sin(a) * 0.62F), p(Mth.cos(a) * 0.33F, 0.10F, Mth.sin(a) * 0.33F), p(Mth.cos(a) * 0.10F, 0.55F, Mth.sin(a) * 0.10F)}, 0.05F, 0.12F, 4, 0.05F, 1, seed + 20 + i);
        }
        int leaf = 0;
        for (int i = 0; i < 13; i++) {
            float t = 0.26F + 0.70F * i / 12F, a = 2.4F * i + h(seed + i) * 0.7F, len = (2.35F - 1.75F * t) * (0.8F + 0.4F * h(seed + 40 + i));
            float[] o = lerp(miki, t);
            float ca = Mth.cos(a), sa = Mth.sin(a);
            float[][] eda = {o, p(o[0] + ca * len * 0.4F, o[1] + len * 0.34F, o[2] + sa * len * 0.4F), p(o[0] + ca * len, o[1] + len * 0.62F, o[2] + sa * len)};
            kuki(m, eda, 0.12F * (1.2F - t), 0.03F, 4, 0.05F, 0.9F, seed + 60 + i);
            for (int k = 0; k < 13; k++) {
                float u = 0.25F + 0.80F * k / 12F, b = a + (h(leaf + seed + 200) - 0.5F) * 5.2F, off = 0.10F + 0.34F * h(leaf + seed + 260);
                float[] e = lerp(eda, Math.min(1, u));
                ougi(m, e[0] + Mth.cos(b) * off, e[1] + (h(leaf + seed + 300) - 0.35F) * 0.42F, e[2] + Mth.sin(b) * off, b, 0.34F + 0.24F * h(leaf + seed + 340), seed + 500 + leaf * 5);
                leaf++;
            }
        }
        return m;
    }

    private static float[] lerp(float[][] w, float t) {
        float a = Mth.clamp(t, 0, 1) * (w.length - 1);
        int i = Math.min(w.length - 2, (int) a);
        float u = a - i;
        return p(Mth.lerp(u, w[i][0], w[i + 1][0]), Mth.lerp(u, w[i][1], w[i + 1][1]), Mth.lerp(u, w[i][2], w[i + 1][2]));
    }

    /** 扇の葉。真ん中に切れ込み、少し反る */
    private static void ougi(HariGl.Mesh m, float x, float y, float z, float a, float s, int seed) {
        float tilt = (h(seed) - 0.5F) * 1.5F, ca = Mth.cos(a), sa = Mth.sin(a), ct = Mth.cos(tilt), st = Mth.sin(tilt), tint = 0.35F + 0.4F * h(seed + 1);
        float[] o = p(x, y, z);
        for (int q = -1; q <= 1; q += 2) {
            float[][] e = new float[4][];
            for (int i = 0; i < 4; i++) {
                float b = q * (0.06F + i * 0.36F), r = s * (i == 0 ? 0.74F : i == 3 ? 0.86F : 1), u = Mth.sin(b) * r, v = Mth.cos(b) * r, w = 0.16F * r * i / 3;
                float py = -v * st * 0.9F - 0.25F * v + w, ph = v * ct;
                e[i] = p(x + ca * ph - sa * u, y + py, z + sa * ph + ca * u);
            }
            m.quad(o, e[0], e[1], e[2], tint, 0.8F, seed + q);
            m.quad(o, e[2], e[3], o, tint, 0.8F, seed + 3 + q);
        }
    }
}
