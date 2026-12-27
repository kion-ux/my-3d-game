package dev.kiso.ninkai.client.jutsu.mokuton;

import java.util.Arrays;
import net.minecraft.util.Mth;

/** 毎フレーム作り直す小さな面の束。{@link dev.kiso.ninkai.client.fx.FxDraw#mesh} へそのまま渡す（使わなかった分は潰れた面になる） */
final class Nui {
    final float[] v;
    int n;
    /** 絵の一辺のドット数の逆数 */
    private final float px;

    Nui(int quads, int texture) {
        v = new float[quads * 24];
        px = 1F / texture;
    }

    void begin() {
        n = 0;
    }

    float[] end() {
        if (n < v.length) Arrays.fill(v, n, v.length, 0);
        return v;
    }

    boolean full() {
        return n + 24 > v.length;
    }

    /** 頂点を1つ。絵の場所はドットで */
    void p(float x, float y, float z, float u, float w, float shade) {
        v[n] = x;
        v[n + 1] = y;
        v[n + 2] = z;
        v[n + 3] = u * px;
        v[n + 4] = w * px;
        v[n + 5] = shade;
        n += 6;
    }

    /**
     * 根元の中央 (x,y,z) から a の向きへ伸び、b の向きへ半幅ずつ広がる板。絵は u0→u1 が a の向き、v0→v1 が b の向き。
     */
    void ita(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, float u0, float v0, float u1, float v1, float s0, float s1) {
        if (full()) return;
        p(x - bx, y - by, z - bz, u0, v0, s0);
        p(x + bx, y + by, z + bz, u0, v1, s0);
        p(x + ax + bx, y + ay + by, z + az + bz, u1, v1, s1);
        p(x + ax - bx, y + ay - by, z + az - bz, u1, v0, s1);
    }

    /** 上と同じ形で、絵の縦の向きが a の向き（下端が根元） */
    void tate(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, float u0, float v0, float u1, float v1, float s0, float s1) {
        if (full()) return;
        p(x - bx, y - by, z - bz, u0, v1, s0);
        p(x + bx, y + by, z + bz, u1, v1, s0);
        p(x + ax + bx, y + ay + by, z + az + bz, u1, v0, s1);
        p(x + ax - bx, y + ay - by, z + az - bz, u0, v0, s1);
    }

    /** #eda の絵の、縦の始まり（ドット） */
    float moto;

    private final float[] c = new float[3 * 13], d = new float[3 * 13];

    /** 芯 (x,y,z の並び pt、n+1 点) に沿った幹や枝。太さは r[i]。絵は u0..u1 が一回り、縦は長さ1ブロックあたり tv ドットで繰り返さずに往復する */
    void eda(float[] pt, float[] r, int n, int sides, float u0, float u1, float vmax, float tv, float shade) {
        float len = 0, ox = 0, oy = 0, oz = 0;
        for (int i = 0; i <= n; i++) {
            int a = Math.max(0, i - 1) * 3, b = Math.min(n, i + 1) * 3, q = i * 3;
            float tx = pt[b] - pt[a], ty = pt[b + 1] - pt[a + 1], tz = pt[b + 2] - pt[a + 2], l = Mth.invSqrt(tx * tx + ty * ty + tz * tz + 1e-9F);
            tx *= l;
            ty *= l;
            tz *= l;
            // 枝に直角な二つの向き。前の輪からねじれずに受け継ぐ
            float e1x, e1y, e1z;
            if (i == 0) {
                float hx = Math.abs(ty) > 0.8F ? 1 : 0, hy = 1 - hx;
                e1x = hy * tz;
                e1y = -hx * tz;
                e1z = hx * ty - hy * tx;
            } else {
                float q0 = ox * tx + oy * ty + oz * tz;
                e1x = ox - tx * q0;
                e1y = oy - ty * q0;
                e1z = oz - tz * q0;
            }
            float k = Mth.invSqrt(e1x * e1x + e1y * e1y + e1z * e1z + 1e-9F);
            e1x *= k;
            e1y *= k;
            e1z *= k;
            ox = e1x;
            oy = e1y;
            oz = e1z;
            float e2x = ty * e1z - tz * e1y, e2y = tz * e1x - tx * e1z, e2z = tx * e1y - ty * e1x;
            float step = i == 0 ? 0 : (float) Math.sqrt((pt[q] - pt[q - 3]) * (pt[q] - pt[q - 3]) + (pt[q + 1] - pt[q - 2]) * (pt[q + 1] - pt[q - 2]) + (pt[q + 2] - pt[q - 1]) * (pt[q + 2] - pt[q - 1]));
            float w0 = len * tv, w1 = (len += step) * tv;
            for (int s = 0; s <= sides; s++) {
                float an = Mth.TWO_PI * s / sides, ca = Mth.cos(an), sa = Mth.sin(an);
                d[s * 3] = pt[q] + (e1x * ca + e2x * sa) * r[i];
                d[s * 3 + 1] = pt[q + 1] + (e1y * ca + e2y * sa) * r[i];
                d[s * 3 + 2] = pt[q + 2] + (e1z * ca + e2z * sa) * r[i];
            }
            if (i > 0) for (int s = 0; s < sides && !full(); s++) {
                float an = Mth.TWO_PI * (s + 0.5F) / sides, nx = e1x * Mth.cos(an) + e2x * Mth.sin(an), ny = e1y * Mth.cos(an) + e2y * Mth.sin(an), nz = e1z * Mth.cos(an) + e2z * Mth.sin(an);
                float li = shade * (0.60F + 0.40F * Mth.clamp(nx * 0.45F + ny * 0.62F + nz * 0.35F + 0.30F, 0, 1)), ua = Mth.lerp(s / (float) sides, u0, u1), ub = Mth.lerp((s + 1F) / sides, u0, u1), va = moto + ofuku(w0, vmax), vb = moto + ofuku(w1, vmax);
                p(c[s * 3], c[s * 3 + 1], c[s * 3 + 2], ua, va, li);
                p(c[s * 3 + 3], c[s * 3 + 4], c[s * 3 + 5], ub, va, li);
                p(d[s * 3 + 3], d[s * 3 + 4], d[s * 3 + 5], ub, vb, li);
                p(d[s * 3], d[s * 3 + 1], d[s * 3 + 2], ua, vb, li);
            }
            System.arraycopy(d, 0, c, 0, d.length);
        }
    }

    private static float ofuku(float w, float max) {
        float q = w % (2 * max);
        return Mth.clamp(q < max ? q : 2 * max - q, 0.3F, max - 0.3F);
    }
}
