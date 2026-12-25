package dev.kiso.ninkai.client.cloth;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** 格子の点から、なめらかで襞のある、厚みを持った面を作って流す */
final class ClothMesh {
    private final ClothSheet s;
    private final ClothGrid g;
    float unit = 1F / 16F;
    /** 表の向き。骨の +Z（背）を表にする */
    private final float side;

    private int nu, nv, built;
    private float[] cu, cv, pos, nor, tmp, amp;
    private boolean ready;

    ClothMesh(ClothSheet s, ClothGrid g) {
        this.s = s;
        this.g = g;
        float dx = s.pins[s.pins.length - 1][0] - s.pins[0][0];
        side = dx > 0 ? -1F : 1F; // 列の向き × 下向き が前を向くなら裏返す
    }

    void stale() {
        ready = false;
    }

    /** 0=近い 1=中ほど 2=遠い */
    void build(int lod) {
        if (ready && built == lod) return;
        if (built != lod || cu == null) grid(lod);
        built = lod;
        ready = true;
        int cols = g.cols, rows = g.rows;
        float[] p = g.shown;
        // 襞の深さ: 本当の幅より縮んでいるぶん、布は波打つ
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
            float d = 0F;
            int n = 0;
            for (int k = Math.max(1, c); k <= Math.min(cols - 1, c + 1); k++) {
                int a = (r * cols + k) * 3, b = a - 3;
                float x = p[a] - p[b], y = p[a + 1] - p[b + 1], z = p[a + 2] - p[b + 2];
                d += (float) Math.sqrt(x * x + y * y + z * z);
                n++;
            }
            d /= n;
            float q = s.folds <= 0F ? 0F : g.wide[r] / Math.max(d, g.wide[r] * 0.12F);
            float wave = d * (cols - 1) / Math.max(1F, s.folds);
            amp[r * cols + c] = q <= 1F ? 0F : Math.min(1.25F * unit, wave / Mth.PI * (float) Math.sqrt(q - 1F) * 0.62F) * Math.min(1F, r / 1.6F);
        }
        for (int j = 0; j < nv; j++) for (int c = 0; c < cols; c++) for (int k = 0; k < 3; k++) {
            float t = 0F;
            for (int r = 0; r < rows; r++) t += cv[j * rows + r] * p[(r * cols + c) * 3 + k];
            tmp[(j * cols + c) * 3 + k] = t;
        }
        for (int j = 0; j < nv; j++) for (int i = 0; i < nu; i++) {
            float x = 0F, y = 0F, z = 0F;
            for (int c = 0; c < cols; c++) {
                float w = cu[i * cols + c];
                int a = (j * cols + c) * 3;
                x += w * tmp[a];
                y += w * tmp[a + 1];
                z += w * tmp[a + 2];
            }
            int o = (j * nu + i) * 3;
            pos[o] = x;
            pos[o + 1] = y;
            pos[o + 2] = z;
        }
        normals();
        if (s.folds > 0F && lod < 2) {
            for (int j = 1; j < nv; j++) {
                float v = j / (float) (nv - 1), fr = v * (rows - 1);
                int r = Math.min(rows - 2, (int) fr);
                float f = fr - r;
                for (int i = 0; i < nu; i++) {
                    float u = i / (float) (nu - 1), fc = u * (cols - 1);
                    int c = Math.min(cols - 2, (int) fc);
                    float h = fc - c, a = Mth.lerp(f, Mth.lerp(h, amp[r * cols + c], amp[r * cols + c + 1]), Mth.lerp(h, amp[(r + 1) * cols + c], amp[(r + 1) * cols + c + 1]));
                    if (a <= 0F) continue;
                    float w = Mth.TWO_PI * s.folds * u + 0.5F * Mth.sin(v * 4F + s.phase) + s.phase;
                    float d = a * (0.9F + Mth.sin(w + 0.55F * Mth.sin(w)));
                    int o = (j * nu + i) * 3;
                    tmpN[o] = nor[o] * d;
                    tmpN[o + 1] = nor[o + 1] * d;
                    tmpN[o + 2] = nor[o + 2] * d;
                }
            }
            for (int o = nu * 3; o < pos.length; o++) {
                pos[o] += tmpN[o];
                tmpN[o] = 0F;
            }
            normals();
        }
    }

    private float[] tmpN;

    private void grid(int lod) {
        nu = lod == 0 ? s.fineU : lod == 1 ? Math.max(g.cols, (s.fineU + 1) / 2) : g.cols;
        nv = lod == 0 ? s.fineV : g.rows;
        cu = weights(nu, g.cols);
        cv = weights(nv, g.rows);
        pos = new float[nu * nv * 3];
        nor = new float[nu * nv * 3];
        tmpN = new float[nu * nv * 3];
        tmp = new float[nv * g.cols * 3];
        amp = new float[g.cols * g.rows];
    }

    /** なめらかな曲線の重み。両端は折り返した点で補う */
    private static float[] weights(int n, int k) {
        float[] w = new float[n * k];
        for (int i = 0; i < n; i++) {
            float x = i / (float) (n - 1) * (k - 1);
            int a = Math.min(k - 2, (int) x);
            float t = x - a, t2 = t * t, t3 = t2 * t;
            float[] c = {-0.5F * t + t2 - 0.5F * t3, 1F - 2.5F * t2 + 1.5F * t3, 0.5F * t + 2F * t2 - 1.5F * t3, -0.5F * t2 + 0.5F * t3};
            for (int q = 0; q < 4; q++) {
                int b = a - 1 + q;
                if (b < 0) {
                    w[i * k] += 2F * c[q];
                    w[i * k + 1] -= c[q];
                } else if (b >= k) {
                    w[i * k + k - 1] += 2F * c[q];
                    w[i * k + k - 2] -= c[q];
                } else w[i * k + b] += c[q];
            }
        }
        return w;
    }

    private void normals() {
        for (int j = 0; j < nv; j++) for (int i = 0; i < nu; i++) {
            int l = (j * nu + Math.max(0, i - 1)) * 3, q = (j * nu + Math.min(nu - 1, i + 1)) * 3, u = (Math.max(0, j - 1) * nu + i) * 3, d = (Math.min(nv - 1, j + 1) * nu + i) * 3;
            float ax = pos[q] - pos[l], ay = pos[q + 1] - pos[l + 1], az = pos[q + 2] - pos[l + 2], bx = pos[d] - pos[u], by = pos[d + 1] - pos[u + 1], bz = pos[d + 2] - pos[u + 2];
            float x = (ay * bz - az * by) * side, y = (az * bx - ax * bz) * side, z = (ax * by - ay * bx) * side, k = (float) Math.sqrt(x * x + y * y + z * z);
            int o = (j * nu + i) * 3;
            if (k < 1e-8F) {
                nor[o] = 0F;
                nor[o + 1] = 1F;
                nor[o + 2] = 0F;
                continue;
            }
            nor[o] = x / k;
            nor[o + 1] = y / k;
            nor[o + 2] = z / k;
        }
    }

    private float thick(float v) {
        return Mth.lerp(Mth.clamp((v - 0.80F) / 0.12F, 0F, 1F), s.thick, s.hem) * unit;
    }

    // ------------------------------------------------------------ 流す

    private static final float[] A = new float[6], B = new float[6];
    /** 目の位置（布の座標）。向こうを向いた面は初めから送らない。画面の中の人形などでは使わない */
    private static final org.joml.Vector3f EYE = new org.joml.Vector3f();
    private static boolean cull;

    /** 続く draw と rim のための、目の位置。@param m 布 → 目が原点の空間。null なら面を省かない */
    static void eye(@javax.annotation.Nullable Matrix4f m) {
        cull = m != null;
        if (cull) m.invert(new Matrix4f()).transformPosition(EYE.set(0F));
    }

    /** この点の表が、目のほうを向いている度合い（符号だけ使う） */
    private float faces(int o) {
        return (EYE.x - pos[o]) * nor[o] + (EYE.y - pos[o + 1]) * nor[o + 1] + (EYE.z - pos[o + 2]) * nor[o + 2];
    }

    /** @param shade 縁の光の脈（v と時刻で濃さを変える）。負なら色をそのまま使う */
    void draw(Matrix4f m, VertexConsumer out, int color, int light, int overlay, float shade, float top) {
        int from = Math.min(nv - 2, Math.max(0, (int) (top * (nv - 1))));
        for (int j = from; j < nv - 1; j++) {
            float v0 = j / (float) (nv - 1), v1 = (j + 1) / (float) (nv - 1);
            for (int i = 0; i < nu - 1; i++) {
                float u0 = i / (float) (nu - 1), u1 = (i + 1) / (float) (nu - 1);
                int a = (j * nu + i) * 3, b = a + 3, c = a + nu * 3, d = c + 3;
                float lo = -1F, hi = 1F;
                if (cull) {
                    float p = faces(a), q = faces(b), r = faces(c), s = faces(d);
                    lo = Math.min(Math.min(p, q), Math.min(r, s));
                    hi = Math.max(Math.max(p, q), Math.max(r, s));
                }
                for (int f = 0; f < 2; f++) {
                    if (f == 0 ? hi <= 0F : lo >= 0F) continue;
                    float t0 = f == 0 ? 0F : thick(v0), t1 = f == 0 ? 0F : thick(v1), n = f == 0 ? 1F : -1F;
                    boolean turn = side > 0 == (f == 0);
                    if (turn) {
                        vert(m, out, a, t0, u0, v0, n, f, color, light, overlay, shade);
                        vert(m, out, b, t0, u1, v0, n, f, color, light, overlay, shade);
                        vert(m, out, d, t1, u1, v1, n, f, color, light, overlay, shade);
                        vert(m, out, c, t1, u0, v1, n, f, color, light, overlay, shade);
                    } else {
                        vert(m, out, a, t0, u0, v0, n, f, color, light, overlay, shade);
                        vert(m, out, c, t1, u0, v1, n, f, color, light, overlay, shade);
                        vert(m, out, d, t1, u1, v1, n, f, color, light, overlay, shade);
                        vert(m, out, b, t0, u1, v0, n, f, color, light, overlay, shade);
                    }
                }
            }
        }
    }

    private int tint(int color, float u, float v, float shade) {
        if (shade < 0F) return color;
        float k = 0.72F + 0.28F * Mth.sin(shade + u * 5F + v * 3F + s.phase);
        return (int) ((color >>> 24) * k) << 24 | color & 0xFFFFFF;
    }

    private void vert(Matrix4f m, VertexConsumer out, int o, float t, float u, float v, float n, int back, int color, int light, int overlay, float shade) {
        float x = pos[o] - nor[o] * t, y = pos[o + 1] - nor[o + 1] * t, z = pos[o + 2] - nor[o + 2] * t;
        float w = fan(v);
        float a = back == 0 ? Mth.lerp(u * w, s.u0, s.u1) : Mth.lerp(u * w, s.bu0, s.bu1), b = back == 0 ? Mth.lerp(v, s.v0, s.v1) : Mth.lerp(v, s.bv0, s.bv1);
        emit(m, out, x, y, z, nor[o] * n, nor[o + 1] * n, nor[o + 2] * n, a, b, tint(color, u, v, shade), light, overlay);
    }

    private static void emit(Matrix4f m, VertexConsumer out, float x, float y, float z, float nx, float ny, float nz, float u, float v, int color, int light, int overlay) {
        float a = m.m00() * nx + m.m10() * ny + m.m20() * nz, b = m.m01() * nx + m.m11() * ny + m.m21() * nz, c = m.m02() * nx + m.m12() * ny + m.m22() * nz;
        float k = (float) Math.sqrt(a * a + b * b + c * c);
        if (k > 1e-8F) {
            a /= k;
            b /= k;
            c /= k;
        }
        out.addVertex(m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(), m.m02() * x + m.m12() * y + m.m22() * z + m.m32(),
            color, u, v, overlay, light, a, b, c);
    }

    /** 扇に裁った布は、型紙も扇の形で描いてある。その高さで画像の幅のどこまでを使うか */
    private float fan(float v) {
        return s.folds <= 0F ? 1F : s.wide(v) / s.hemWide;
    }

    /** 面の上の点 (u,v) の表の位置と向き */
    void sample(float u, float v, float[] out) {
        float x = Mth.clamp(u, 0F, 1F) * (nu - 1), y = Mth.clamp(v, 0F, 1F) * (nv - 1);
        int i = Math.min(nu - 2, (int) x), j = Math.min(nv - 2, (int) y);
        float f = x - i, h = y - j;
        int a = (j * nu + i) * 3, c = a + nu * 3;
        for (int k = 0; k < 3; k++) {
            out[k] = Mth.lerp(h, Mth.lerp(f, pos[a + k], pos[a + 3 + k]), Mth.lerp(f, pos[c + k], pos[c + 3 + k]));
            out[3 + k] = Mth.lerp(h, Mth.lerp(f, nor[a + k], nor[a + 3 + k]), Mth.lerp(f, nor[c + k], nor[c + 3 + k]));
        }
    }

    /** 破れた縁の画素の形に沿って、厚みの面を立てる。rim は {u0,v0,u1,v1,画素の中心u,中心v}（この布の中の 0..1）の並び */
    void rim(Matrix4f m, VertexConsumer out, float[] rim, int color, int light, int overlay, float shade) {
        for (int i = 0; i + 5 < rim.length; i += 6) {
            float ua = rim[i] / fan(rim[i + 1]), ub = rim[i + 2] / fan(rim[i + 3]);
            if (ua > 1.002F && ub > 1.002F) continue;
            sample(ua, rim[i + 1], A);
            sample(ub, rim[i + 3], B);
            float t0 = thick(rim[i + 1]), t1 = thick(rim[i + 3]);
            float u = Mth.lerp(rim[i + 4], s.u0, s.u1), v = Mth.lerp(rim[i + 5], s.v0, s.v1);
            // 外向き = 縁の向き × 面の向き
            float ex = B[0] - A[0], ey = B[1] - A[1], ez = B[2] - A[2];
            float nx = ey * A[5] - ez * A[4], ny = ez * A[3] - ex * A[5], nz = ex * A[4] - ey * A[3];
            int c = tint(color, rim[i + 4], rim[i + 5], shade);
            float to = cull ? (EYE.x - A[0]) * nx + (EYE.y - A[1]) * ny + (EYE.z - A[2]) * nz : 0F;
            for (int f = 0; f < 2; f++) { // 向きを問わず見えるよう、目のほうを向いた側を（わからなければ両面）
                if (to != 0F && to > 0F == (f == 0)) continue;
                float n = f == 0 ? -1F : 1F;
                float[] p = f == 0 ? A : B, q = f == 0 ? B : A;
                float tp = f == 0 ? t0 : t1, tq = f == 0 ? t1 : t0;
                emit(m, out, p[0], p[1], p[2], nx * n, ny * n, nz * n, u, v, c, light, overlay);
                emit(m, out, q[0], q[1], q[2], nx * n, ny * n, nz * n, u, v, c, light, overlay);
                emit(m, out, q[0] - q[3] * tq, q[1] - q[4] * tq, q[2] - q[5] * tq, nx * n, ny * n, nz * n, u, v, c, light, overlay);
                emit(m, out, p[0] - p[3] * tp, p[1] - p[4] * tp, p[2] - p[5] * tp, nx * n, ny * n, nz * n, u, v, c, light, overlay);
            }
        }
    }
}
