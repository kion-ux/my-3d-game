package dev.shirushi.engine.math;

import org.joml.Vector3f;

/** 勾配ノイズと、渦を作るカールノイズ。 */
public final class Noise {
    private static final int[] P = new int[512];

    static {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) p[i] = i;
        Rand r = new Rand(20260823L);
        for (int i = 255; i > 0; i--) { int j = r.nextInt(i + 1); int t = p[i]; p[i] = p[j]; p[j] = t; }
        for (int i = 0; i < 512; i++) P[i] = p[i & 255];
    }

    private Noise() {}

    private static float fade(float t) { return t * t * t * (t * (t * 6 - 15) + 10); }

    private static float grad(int h, float x, float y, float z) {
        h &= 15;
        float u = h < 8 ? x : y, v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /** おおよそ -1..1 */
    public static float perlin(float x, float y, float z) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        x -= xi; y -= yi; z -= zi;
        xi &= 255; yi &= 255; zi &= 255;
        float u = fade(x), v = fade(y), w = fade(z);
        int a = P[xi] + yi, aa = P[a] + zi, ab = P[a + 1] + zi, b = P[xi + 1] + yi, ba = P[b] + zi, bb = P[b + 1] + zi;
        return MathX.lerp(
                MathX.lerp(MathX.lerp(grad(P[aa], x, y, z), grad(P[ba], x - 1, y, z), u),
                        MathX.lerp(grad(P[ab], x, y - 1, z), grad(P[bb], x - 1, y - 1, z), u), v),
                MathX.lerp(MathX.lerp(grad(P[aa + 1], x, y, z - 1), grad(P[ba + 1], x - 1, y, z - 1), u),
                        MathX.lerp(grad(P[ab + 1], x, y - 1, z - 1), grad(P[bb + 1], x - 1, y - 1, z - 1), u), v), w);
    }

    public static float perlin(float x) { return perlin(x, 13.7f, 71.3f); }

    public static float fbm(float x, float y, float z, int octaves) {
        float s = 0, a = 0.5f, n = 0;
        for (int i = 0; i < octaves; i++) { s += a * perlin(x, y, z); n += a; a *= 0.5f; x *= 2.03f; y *= 2.03f; z *= 2.03f; }
        return s / n;
    }

    /** 発散のない渦の流れ。煙・炎・木の葉の漂いに使う。 */
    public static Vector3f curl(float x, float y, float z, Vector3f out) {
        final float e = 0.1f;
        float a = perlin(x, y + e, z + 31.4f) - perlin(x, y - e, z + 31.4f);
        float b = perlin(x + 47.2f, y, z + e) - perlin(x + 47.2f, y, z - e);
        float c = perlin(x + e, y + 19.1f, z) - perlin(x - e, y + 19.1f, z);
        float d = perlin(x, y + 19.1f, z + e) - perlin(x, y + 19.1f, z - e);
        float f = perlin(x + e, y, z + 31.4f) - perlin(x - e, y, z + 31.4f);
        float g = perlin(x + 47.2f, y + e, z) - perlin(x + 47.2f, y - e, z);
        float k = 1f / (2f * e);
        return out.set((a - b) * k, (d - f) * k, (g - c) * k);
    }
}
