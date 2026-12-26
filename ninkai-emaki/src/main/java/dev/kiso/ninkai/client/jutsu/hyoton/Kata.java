package dev.kiso.ninkai.client.jutsu.hyoton;

import java.util.Arrays;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 氷の形（面の並び）を組み立てる型。1面=4頂点×9個（x y z u v 陰 熱 濃さ 欠け）。{@code FxDraw.facets} で描き、{@link Kudake} で割る。
 * 模様の貼り方は二通り: {@link #cell} で絵の一区画を指すか、{@link #sheet} で形の大きさのまま敷き詰める（1 = 1 ブロック）。
 */
final class Kata {
    float[] v = new float[36 * 256];
    int n;
    /** これから足す面の 陰・熱・濃さ・欠け */
    float shade = 1, heat = 1, alpha = 1, erode;
    private final Matrix4f m = new Matrix4f();
    private final Vector3f p = new Vector3f();
    private float u0, v0, u1 = 1, v1 = 1, scale;

    Kata clear() {
        n = 0;
        return this;
    }

    int faces() {
        return n / 36;
    }

    Kata at(float x, float y, float z) {
        m.translation(x, y, z);
        return this;
    }

    /** 以後の面をこの行列で置く */
    Matrix4f mat() {
        return m;
    }

    Kata paint(float shade, float heat, float alpha) {
        this.shade = shade;
        this.heat = heat;
        this.alpha = alpha;
        return this;
    }

    /** 絵の一区画（px）。四角の a b が下の辺、c d が上の辺 */
    Kata cell(float x, float y, float w, float h, float size) {
        scale = 0;
        u0 = x / size;
        v0 = y / size;
        u1 = (x + w) / size;
        v1 = (y + h) / size;
        return this;
    }

    /** 形の寸法のまま敷き詰める。s=1 ブロックあたりのくり返し */
    Kata sheet(float s) {
        scale = s;
        return this;
    }

    void put(float x, float y, float z, float u, float w, float heat) {
        if (n + 9 > v.length) v = Arrays.copyOf(v, v.length * 2);
        m.transformPosition(p.set(x, y, z));
        v[n] = p.x;
        v[n + 1] = p.y;
        v[n + 2] = p.z;
        v[n + 3] = u;
        v[n + 4] = w;
        v[n + 5] = shade;
        v[n + 6] = heat;
        v[n + 7] = alpha;
        v[n + 8] = erode;
        n += 9;
    }

    /** 出来た型を行列で置いて足す（骨ごとの部品を、姿勢のついた1つの型にまとめる） */
    Kata add(Kata in, Matrix4f at) {
        while (n + in.n > v.length) v = Arrays.copyOf(v, v.length * 2);
        System.arraycopy(in.v, 0, v, n, in.n);
        for (int i = n; i < n + in.n; i += 9) {
            at.transformPosition(p.set(v[i], v[i + 1], v[i + 2]));
            v[i] = p.x;
            v[i + 1] = p.y;
            v[i + 2] = p.z;
        }
        n += in.n;
        return this;
    }

    /**
     * 背骨にそって太さの変わる、角ばった胴。r={z, 高さ, 半幅, 半分の厚み, …}。両端は閉じる。
     * @param rough 角の不揃い 0..1
     */
    Kata loft(int sides, float rough, int seed, float... r) {
        int rows = r.length / 4;
        float[] g = new float[rows * sides * 3];
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < sides; i++) {
                float a = (i + 0.5F) * Mth.TWO_PI / sides, k = 1 + rough * (Koori.hash(seed + j * 17 + i * 5) - 0.5F);
                int o = (j * sides + i) * 3;
                g[o] = Mth.sin(a) * r[j * 4 + 2] * k;
                g[o + 1] = r[j * 4 + 1] + Mth.cos(a) * r[j * 4 + 3] * k;
                g[o + 2] = r[j * 4] + (j == 0 || j == rows - 1 ? 0 : rough * 0.10F * (Koori.hash(seed + j * 7 + i * 11) - 0.5F));
            }
        }
        float s = shade, h = heat;
        for (int j = 0; j + 1 < rows; j++) {
            for (int i = 0; i < sides; i++) {
                int k = (i + 1) % sides, A = (j * sides + i) * 3, B = (j * sides + k) * 3, C = ((j + 1) * sides + k) * 3, D = ((j + 1) * sides + i) * 3;
                float up = Mth.cos((i + 1) * Mth.TWO_PI / sides);
                shade = s * (0.80F + 0.20F * Koori.hash(seed + i * 3 + j * 29));
                heat = h * (0.95F + 0.30F * up + 0.25F * (Koori.hash(seed + i * 13 + j * 7) - 0.5F));
                quad(g[A], g[A + 1], g[A + 2], g[B], g[B + 1], g[B + 2], g[C], g[C + 1], g[C + 2], g[D], g[D + 1], g[D + 2]);
            }
        }
        shade = s;
        heat = h;
        for (int e = 0; e < 2; e++) {
            int o = (e == 0 ? 0 : (rows - 1) * sides) * 3;
            for (int i = 1; i + 1 < sides; i += 2) {
                int B = o + i * 3, C = o + (i + 1) * 3, D = o + (i + 2) % sides * 3;
                quad(g[o], g[o + 1], g[o + 2], g[B], g[B + 1], g[B + 2], g[C], g[C + 1], g[C + 2], g[D], g[D + 1], g[D + 2]);
            }
        }
        return this;
    }

    /** 四角。a b=下の辺、c d=上の辺（c は b の上） */
    Kata quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        return quad(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, heat, heat);
    }

    /** 下の辺と上の辺で熱を変える四角 */
    Kata quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float low, float high) {
        if (scale > 0) {
            float ex = bx - ax, ey = by - ay, ez = bz - az, w = Mth.sqrt(ex * ex + ey * ey + ez * ez) * scale;
            float gx = dx - ax, gy = dy - ay, gz = dz - az, h = Mth.sqrt(gx * gx + gy * gy + gz * gz) * scale;
            float tx = cx - dx, ty = cy - dy, tz = cz - dz, t = Mth.sqrt(tx * tx + ty * ty + tz * tz) * scale;
            // 面ごとに絵の違う所を貼る（隣の面と柄がつながらない方が、割れた氷に見える）
            int s = Float.floatToIntBits(ax * 3.1F + bz * 7.7F + cy * 1.3F + n * 0.013F);
            float o = Koori.hash(s), q = Koori.hash(s + 91), i = (w - t) * 0.5F;
            put(ax, ay, az, o, q + h, low);
            put(bx, by, bz, o + w, q + h, low);
            put(cx, cy, cz, o + i + t, q, high);
            put(dx, dy, dz, o + i, q, high);
        } else {
            put(ax, ay, az, u0, v1, low);
            put(bx, by, bz, u1, v1, low);
            put(cx, cy, cz, u1, v0, high);
            put(dx, dy, dz, u0, v0, high);
        }
        return this;
    }

    /** 直方体（中心と半分の寸法）。陰は面の向きで付ける */
    Kata box(float x, float y, float z, float hx, float hy, float hz) {
        float s = shade;
        shade = s * 0.92F;
        quad(x - hx, y - hy, z + hz, x + hx, y - hy, z + hz, x + hx, y + hy, z + hz, x - hx, y + hy, z + hz);
        quad(x + hx, y - hy, z - hz, x - hx, y - hy, z - hz, x - hx, y + hy, z - hz, x + hx, y + hy, z - hz);
        shade = s * 0.80F;
        quad(x + hx, y - hy, z + hz, x + hx, y - hy, z - hz, x + hx, y + hy, z - hz, x + hx, y + hy, z + hz);
        quad(x - hx, y - hy, z - hz, x - hx, y - hy, z + hz, x - hx, y + hy, z + hz, x - hx, y + hy, z - hz);
        shade = s;
        quad(x - hx, y + hy, z + hz, x + hx, y + hy, z + hz, x + hx, y + hy, z - hz, x - hx, y + hy, z - hz);
        shade = s * 0.62F;
        quad(x - hx, y - hy, z - hz, x + hx, y - hy, z - hz, x + hx, y - hy, z + hz, x - hx, y - hy, z + hz);
        shade = s;
        return this;
    }

    /**
     * 角ばった氷の柱・針・氷柱。from から to へ細る。段ごとに太さと向きが不揃いで、稜線に白い縁が立つ。
     * @param tip 先の太さ（根元に対する割合。0=尖る） @param rim 稜線の白い縁の太さ（0 で無し）
     */
    Kata toge(Vector3f from, Vector3f to, float r, int sides, int rows, float tip, float rough, float rim, int seed) {
        Vector3f d = new Vector3f(to).sub(from), a = Math.abs(d.y) > 0.9F * d.length() ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), b;
        float len = d.length();
        if (len < 1e-4F) return this;
        a.cross(d).normalize();
        b = new Vector3f(d).cross(a).normalize();
        float[] g = new float[(rows + 1) * sides * 3];
        for (int j = 0; j <= rows; j++) {
            float t = j / (float) rows, q = r * (1 + (tip - 1) * (float) Math.pow(t, 0.82)) * (j == 0 || j == rows ? 1 : 1 + rough * (Koori.hash(seed + j * 41) - 0.5F));
            for (int i = 0; i < sides; i++) {
                float an = (i + rough * 0.7F * (Koori.hash(seed + i * 13 + j * 57) - 0.5F)) * Mth.TWO_PI / sides + seed * 0.7F, e = q * (1 + rough * 0.5F * (Koori.hash(seed + i * 29 + j * 7) - 0.5F));
                float tt = j == 0 || j == rows ? t : t + rough * 0.35F / rows * (Koori.hash(seed + i * 19 + j * 23) - 0.5F);
                int o = (j * sides + i) * 3;
                g[o] = from.x + d.x * tt + (a.x * Mth.cos(an) + b.x * Mth.sin(an)) * e;
                g[o + 1] = from.y + d.y * tt + (a.y * Mth.cos(an) + b.y * Mth.sin(an)) * e;
                g[o + 2] = from.z + d.z * tt + (a.z * Mth.cos(an) + b.z * Mth.sin(an)) * e;
            }
        }
        float s = shade, h = heat, al = alpha;
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < sides; i++) {
                int k = (i + 1) % sides, A = (j * sides + i) * 3, B = (j * sides + k) * 3, C = ((j + 1) * sides + k) * 3, D = ((j + 1) * sides + i) * 3;
                shade = s * (0.80F + 0.20F * Koori.hash(seed + i * 5 + j * 3));
                float t0 = j / (float) rows, t1 = (j + 1F) / rows, k0 = h * (0.72F + 0.55F * t0) * (0.85F + 0.3F * Koori.hash(seed + i * 11 + j)), k1 = h * (0.72F + 0.55F * t1) * (0.85F + 0.3F * Koori.hash(seed + i * 11 + j + 1));
                quad(g[A], g[A + 1], g[A + 2], g[B], g[B + 1], g[B + 2], g[C], g[C + 1], g[C + 2], g[D], g[D + 1], g[D + 2], k0, k1);
                if (rim > 0) {
                    // 稜線: 面から少し浮かせた細い白。氷の硬い縁
                    shade = 1;
                    alpha = 1;
                    float w0 = rim, w1 = j == rows - 1 ? rim * Math.max(0.12F, tip) : rim, cx = (from.x + d.x * t0), cy = (from.y + d.y * t0), cz = (from.z + d.z * t0), f = 1.012F;
                    float ax = cx + (g[A] - cx) * f, ay = cy + (g[A + 1] - cy) * f, az = cz + (g[A + 2] - cz) * f;
                    float ex = from.x + d.x * t1, ey = from.y + d.y * t1, ez = from.z + d.z * t1, dx = ex + (g[D] - ex) * f, dy = ey + (g[D + 1] - ey) * f, dz = ez + (g[D + 2] - ez) * f;
                    float bx = g[B] - g[A], by = g[B + 1] - g[A + 1], bz = g[B + 2] - g[A + 2], bl = Mth.invSqrt(bx * bx + by * by + bz * bz + 1e-8F);
                    quad(ax, ay, az, ax + bx * bl * w0, ay + by * bl * w0, az + bz * bl * w0, dx + bx * bl * w1, dy + by * bl * w1, dz + bz * bl * w1, dx, dy, dz, h * 3.2F, h * 3.4F);
                    alpha = al;
                }
            }
        }
        shade = s;
        if (tip > 0.02F) {
            // 切り口
            for (int i = 1; i + 1 < sides; i += 2) {
                int o = rows * sides * 3, A = o, B = o + i * 3, C = o + (i + 1) * 3, D = o + ((i + 2) % sides) * 3;
                quad(g[A], g[A + 1], g[A + 2], g[B], g[B + 1], g[B + 2], g[C], g[C + 1], g[C + 2], g[D], g[D + 1], g[D + 2], h * 1.5F, h * 1.5F);
            }
        }
        return this;
    }

    /** 回転体。prof={半径, 高さ, …}。大きい絵の区画は一周で1回貼る */
    Kata lathe(float cx, float cz, int sides, float turn, float... prof) {
        float s = shade;
        for (int j = 0; j + 3 < prof.length; j += 2) {
            for (int i = 0; i < sides; i++) {
                float a = (i + turn) * Mth.TWO_PI / sides, b = (i + 1 + turn) * Mth.TWO_PI / sides, r0 = prof[j], y0 = prof[j + 1], r1 = prof[j + 2], y1 = prof[j + 3];
                shade = s * (0.74F + 0.26F * Math.abs(Mth.cos((a + b) * 0.5F - 0.5F)));
                quad(cx + Mth.sin(a) * r0, y0, cz + Mth.cos(a) * r0, cx + Mth.sin(b) * r0, y0, cz + Mth.cos(b) * r0, cx + Mth.sin(b) * r1, y1, cz + Mth.cos(b) * r1, cx + Mth.sin(a) * r1, y1, cz + Mth.cos(a) * r1);
            }
        }
        shade = s;
        return this;
    }
}
