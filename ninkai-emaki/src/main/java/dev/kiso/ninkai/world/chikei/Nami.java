package dev.kiso.ninkai.world.chikei;

/** 地形に使う波（なめらかな乱数）。種と座標だけで決まり、どのスレッドから呼んでも同じ値になる。 */
final class Nami {
    private static final double[] GX = new double[16], GZ = new double[16];

    static {
        for (int i = 0; i < 16; i++) {
            GX[i] = StrictMath.cos(Math.PI * i / 8 + 0.2) * 1.55;
            GZ[i] = StrictMath.sin(Math.PI * i / 8 + 0.2) * 1.55;
        }
    }

    private Nami() {}

    static int hash(int seed, int x, int z) {
        int h = seed ^ x * 0x27D4EB2D ^ z * 0x165667B1;
        h = (h ^ h >>> 15) * 0x85EBCA6B;
        h = (h ^ h >>> 13) * 0xC2B2AE35;
        return h ^ h >>> 16;
    }

    /** 0 以上 1 未満 */
    static double unit(int seed, int x, int z) {
        return (hash(seed, x, z) >>> 8) * 0x1.0p-24;
    }

    /** だいたい -1 から 1。cell = 1つの起伏の大きさ（ブロック） */
    static double at(int seed, double x, double z, double cell) {
        x /= cell;
        z /= cell;
        int xi = floor(x), zi = floor(z);
        double fx = x - xi, fz = z - zi;
        double u = fx * fx * fx * (fx * (fx * 6 - 15) + 10), v = fz * fz * fz * (fz * (fz * 6 - 15) + 10);
        double a = grad(hash(seed, xi, zi), fx, fz), b = grad(hash(seed, xi + 1, zi), fx - 1, fz);
        double c = grad(hash(seed, xi, zi + 1), fx, fz - 1), d = grad(hash(seed, xi + 1, zi + 1), fx - 1, fz - 1);
        double p = a + (b - a) * u, q = c + (d - c) * u;
        return p + (q - p) * v;
    }

    private static double grad(int h, double x, double z) {
        h &= 15;
        return GX[h] * x + GZ[h] * z;
    }

    static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    /** lo で 0、hi で 1。間はなめらか */
    static double step(double lo, double hi, double v) {
        double t = clamp((v - lo) / (hi - lo), 0, 1);
        return t * t * (3 - 2 * t);
    }

    static double lerp(double t, double a, double b) {
        return a + (b - a) * t;
    }

    /** 小さいほうを、角を丸めて選ぶ */
    static double softMin(double a, double b, double k) {
        double h = clamp(0.5 + 0.5 * (b - a) / k, 0, 1);
        return lerp(h, b, a) - k * h * (1 - h);
    }
}
