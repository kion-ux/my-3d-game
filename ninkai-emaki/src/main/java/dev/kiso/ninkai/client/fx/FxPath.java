package dev.kiso.ninkai.client.fx;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;

/** 帯・管・鎖の通り道（ワールド座標の折れ線）。太さと濃さを点ごとに持つ。使い回せる。 */
public final class FxPath {
    double[] x = new double[32], y = new double[32], z = new double[32];
    float[] w = new float[32], a = new float[32];
    int n;

    public FxPath clear() {
        n = 0;
        return this;
    }

    public int size() {
        return n;
    }

    public FxPath add(double px, double py, double pz, float width, float alpha) {
        if (n == x.length) {
            int c = n * 2;
            x = Arrays.copyOf(x, c);
            y = Arrays.copyOf(y, c);
            z = Arrays.copyOf(z, c);
            w = Arrays.copyOf(w, c);
            a = Arrays.copyOf(a, c);
        }
        x[n] = px;
        y[n] = py;
        z[n] = pz;
        w[n] = width;
        a[n++] = alpha;
        return this;
    }

    /** 点の太さと濃さだけを書き換える（同じ道筋を太さを変えて重ねる時） */
    public void weight(int i, float width, float alpha) {
        w[i] = width;
        a[i] = alpha;
    }

    public FxPath add(Vec3 p, float width) {
        return add(p.x, p.y, p.z, width, 1F);
    }

    public Vec3 point(int i) {
        return new Vec3(x[i], y[i], z[i]);
    }

    /** 点の太さ */
    public float w(int i) {
        return w[i];
    }

    /** 0..1 の位置 */
    public Vec3 at(float t) {
        float f = Math.max(0, Math.min(1, t)) * (n - 1);
        int i = Math.min(n - 2, (int) f);
        return n < 2 ? point(0) : point(i).lerp(point(i + 1), f - i);
    }

    /** 通る点を滑らかにつないだ経路を作る（Catmull-Rom）。width は 0..1 の位置から太さを返す */
    public static FxPath spline(Vec3[] pts, int perSegment, Curve width) {
        FxPath p = new FxPath();
        int total = (pts.length - 1) * perSegment;
        for (int i = 0; i <= total; i++) {
            float f = i / (float) perSegment;
            int k = Math.min(pts.length - 2, (int) f);
            float t = f - k;
            Vec3 p0 = pts[Math.max(0, k - 1)], p1 = pts[k], p2 = pts[k + 1], p3 = pts[Math.min(pts.length - 1, k + 2)];
            p.add(cr(p0.x, p1.x, p2.x, p3.x, t), cr(p0.y, p1.y, p2.y, p3.y, t), cr(p0.z, p1.z, p2.z, p3.z, t), width.at(i / (float) total), 1F);
        }
        return p;
    }

    private static double cr(double a, double b, double c, double d, double t) {
        return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
    }
}
