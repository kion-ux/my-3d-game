package dev.kiso.ninkai.client.entity.look;

/**
 * 1色から、影は青紫へ・明は黄へ寄る色の階段を作る。tools/nk/paint.py の shades と Ramp と同じ計算（OKLab）で、道具で見た色がそのままゲームに出る。
 */
final class Shades {
    static final int STEPS = 10;
    private static final double[][] M1 = {{.4122214708, .5363325363, .0514459929}, {.2119034982, .6806995451, .1073969566}, {.0883024619, .2817188376, .6299787005}};
    private static final double[][] M2 = {{.2104542553, .7936177850, -.0040720468}, {1.9779984951, -2.4285922050, .4505937099}, {.0259040371, .7827717662, -.8086757660}};
    private static final double[][] M1I = inverse(M1), M2I = inverse(M2);
    private static final double[] KEYS = {0, .2, .5, .8, 1};

    private Shades() {}

    /** @return (段+1)×RGB。0..1 */
    static float[] of(int rgb) {
        double[] l = lab(rgb);
        double chroma = Math.hypot(l[1], l[2]), hue = Math.atan2(l[2], l[1]);
        return table(tone(l[0], chroma, hue, -0.20 - 0.10 * l[0], Math.toRadians(290), .18, .92), rgb, tone(l[0], chroma, hue, 0.17 * (1.25 - l[0] * .6), Math.toRadians(95), .16, .95));
    }

    private static int tone(double light, double chroma, double hue, double dl, double target, double k, double cs) {
        double d = floorMod(target - hue + Math.PI, 2 * Math.PI) - Math.PI, h = hue + d * k, c = chroma * cs + 0.008;
        double[] s = srgb(new double[] {clamp(light + dl, .05, .99), c * Math.cos(h), c * Math.sin(h)});
        return (int) Math.rint(s[0] * 255) << 16 | (int) Math.rint(s[1] * 255) << 8 | (int) Math.rint(s[2] * 255);
    }

    /** 影・基調・明の3色を 0.2 / 0.5 / 0.8 に置き、両端はさらに伸ばす */
    static float[] table(int dark, int base, int bright) {
        double[] d = lab(dark), b = lab(base), l = lab(bright), lo = new double[3], hi = new double[3];
        boolean gray = Math.abs(b[1]) + Math.abs(b[2]) < 0.012 && Math.abs(d[1]) + Math.abs(d[2]) < 0.012;
        for (int i = 0; i < 3; i++) {
            lo[i] = d[i] + (d[i] - b[i]) * 0.45;
            hi[i] = l[i] + (l[i] - b[i]) * 0.45;
        }
        if (!gray) {
            lo[1] += 0.004;
            lo[2] -= 0.012;
            hi[2] += 0.010;
        }
        lo[0] = Math.max(lo[0], b[0] < 0.4 ? 0.05 : 0.12);
        hi[0] = Math.min(hi[0], 1.0);
        if (hi[0] > 0.95) {
            hi[1] *= 0.75;
            hi[2] *= 0.75;
        }
        double[][] v = {lo, d, b, l, hi};
        float[] out = new float[(STEPS + 1) * 3];
        for (int s = 0; s <= STEPS; s++) {
            double t = s / (double) STEPS;
            int k = 0;
            while (k < 3 && t > KEYS[k + 1]) k++;
            double f = (t - KEYS[k]) / (KEYS[k + 1] - KEYS[k]);
            double[] m = new double[3];
            for (int i = 0; i < 3; i++) m[i] = v[k][i] + (v[k + 1][i] - v[k][i]) * f;
            double[] c = srgb(m);
            for (int i = 0; i < 3; i++) out[s * 3 + i] = (float) c[i];
        }
        return out;
    }

    private static double[] lab(int rgb) {
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = (rgb >> 16 - i * 8 & 255) / 255.0;
            c[i] = v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
        }
        c = mul(M1, c);
        for (int i = 0; i < 3; i++) c[i] = Math.cbrt(c[i]);
        return mul(M2, c);
    }

    private static double[] srgb(double[] lab) {
        double[] c = mul(M2I, lab);
        for (int i = 0; i < 3; i++) c[i] = c[i] * c[i] * c[i];
        c = mul(M1I, c);
        for (int i = 0; i < 3; i++) {
            double v = clamp(c[i], 0, 1);
            c[i] = v <= .0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1 / 2.4) - .055;
        }
        return c;
    }

    private static double[] mul(double[][] m, double[] v) {
        double[] r = new double[3];
        for (int i = 0; i < 3; i++) r[i] = m[i][0] * v[0] + m[i][1] * v[1] + m[i][2] * v[2];
        return r;
    }

    private static double[][] inverse(double[][] m) {
        double[][] r = new double[3][3];
        double det = 0;
        for (int i = 0; i < 3; i++) det += m[0][i] * (m[1][(i + 1) % 3] * m[2][(i + 2) % 3] - m[1][(i + 2) % 3] * m[2][(i + 1) % 3]);
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                int a = (j + 1) % 3, b = (j + 2) % 3, c = (i + 1) % 3, d = (i + 2) % 3;
                r[i][j] = (m[a][c] * m[b][d] - m[a][d] * m[b][c]) / det;
            }
        }
        return r;
    }

    private static double floorMod(double a, double b) {
        return a - Math.floor(a / b) * b;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
