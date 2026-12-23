package dev.shirushi.engine.fx;

import dev.shirushi.engine.math.MathX;
import org.joml.Vector3d;

/** 地形と生き物を実際に照らす点光源の一覧。1フレームごとに積み直す。 */
public final class LightList {
    public static final int MAX = 32;
    final double[] x = new double[MAX], y = new double[MAX], z = new double[MAX];
    final float[] r = new float[MAX], g = new float[MAX], b = new float[MAX], radius = new float[MAX];
    int count;

    void clear() { count = 0; }

    /** @param rgb 0xRRGGBB @param power 明るさ（1で松明の間近くらい、大技で3〜6） @param rad 届く距離[ブロック] */
    public void add(double px, double py, double pz, int rgb, float power, float rad) {
        if (count >= MAX || power <= 0.003f || rad <= 0.05f) return;
        x[count] = px; y[count] = py; z[count] = pz;
        r[count] = ((rgb >> 16) & 255) / 255f * power; g[count] = ((rgb >> 8) & 255) / 255f * power; b[count] = (rgb & 255) / 255f * power;
        radius[count++] = rad;
    }

    public void add(Vector3d p, int rgb, float power, float rad) { add(p.x, p.y, p.z, rgb, power, rad); }

    /** 炎のように不規則に揺らぐ明るさの係数。 */
    public static float flicker(float t, float seed) {
        return 0.86f + 0.14f * MathX.sin(t * 23f + seed) * MathX.sin(t * 37.3f + seed * 1.7f) + 0.06f * MathX.sin(t * 61f + seed * 3.1f);
    }
}
