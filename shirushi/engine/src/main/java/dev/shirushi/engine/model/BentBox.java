package dev.shirushi.engine.model;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 関節で曲がる直方体。スキン画像の展開図をそのまま貼る。 */
public final class BentBox {
    /** 面の並び。uv は {u0,v0,u1,v1}（画素、左上→右下）。 */
    public static final int RIGHT = 0, FRONT = 1, LEFT = 2, BACK = 3, TOP = 4, BOTTOM = 5;

    private BentBox() {}

    /** スキンの箱展開（左上角 u,v と 幅・高さ・奥行）から六面のuvを作る。scale はスキンの解像度倍率。 */
    public static float[][] unwrap(float u, float v, float w, float h, float d) {
        return new float[][]{
                {u, v + d, u + d, v + d + h},
                {u + d, v + d, u + d + w, v + d + h},
                {u + d + w, v + d, u + d + w + d, v + d + h},
                {u + d + w + d, v + d, u + 2 * d + 2 * w, v + d + h},
                {u + d, v, u + d + w, v + d},
                {u + d + w, v, u + d + 2 * w, v + d}
        };
    }

    /**
     * @param cutY この高さより下を切り落とす（手の模型を付けるとき）。切らないなら NaN
     * @param shade 面ごとの明るさ（null なら 1）
     */
    public static void emit(VertexSink out, Matrix4f m, LimbBend bend, float x0, float y0, float z0, float x1, float y1, float z1,
                            float inflate, float[][] uv, float texW, float texH, float cutY, int argb, int light, int overlay) {
        float X0 = x0 - inflate, X1 = x1 + inflate, Y0 = y0 - inflate, Y1 = y1 + inflate, Z0 = z0 - inflate, Z1 = z1 + inflate;
        float bottom = Float.isNaN(cutY) ? Y0 : Math.max(Y0, cutY);
        float[] rings;
        int n = 0;
        if (bend == null || bend.straight()) { rings = new float[]{Y1, bottom}; n = 2; }
        else {
            float[] r = bend.rings();
            rings = new float[r.length + 2];
            rings[n++] = Y1;
            for (float y : r) if (y < Y1 - 1e-3f && y > bottom + 1e-3f) rings[n++] = y;
            rings[n++] = bottom;
        }
        LimbBend b = bend == null || bend.straight() ? null : bend;
        Vector3f p = new Vector3f(), q = new Vector3f();
        for (int i = 0; i < n - 1; i++) {
            float ya = rings[i], yb = rings[i + 1];
            float ta = (Y1 - ya) / (Y1 - Y0), tb = (Y1 - yb) / (Y1 - Y0);
            side(out, m, b, uv[RIGHT], X0, Z0, X0, Z1, ya, yb, ta, tb, -1, 0, texW, texH, argb, light, overlay, p, q);
            side(out, m, b, uv[FRONT], X0, Z1, X1, Z1, ya, yb, ta, tb, 0, 1, texW, texH, argb, light, overlay, p, q);
            side(out, m, b, uv[LEFT], X1, Z1, X1, Z0, ya, yb, ta, tb, 1, 0, texW, texH, argb, light, overlay, p, q);
            side(out, m, b, uv[BACK], X1, Z0, X0, Z0, ya, yb, ta, tb, 0, -1, texW, texH, argb, light, overlay, p, q);
        }
        float[] t = uv[TOP];
        cap(out, m, b, X0, Z0, X1, Z0, X1, Z1, X0, Z1, Y1, t[0], t[1], t[2], t[3], 1, texW, texH, argb, light, overlay, p, q);
        float[] d = uv[BOTTOM];
        // 底面は手前が画像の上側
        cap(out, m, b, X0, Z1, X1, Z1, X1, Z0, X0, Z0, bottom, d[0], d[3], d[2], d[1], -1, texW, texH, argb, light, overlay, p, q);
    }

    /** (xa,za)→(xb,zb) が画像の左→右。外から見て反時計回りに出す。 */
    private static void side(VertexSink out, Matrix4f m, LimbBend b, float[] uv, float xa, float za, float xb, float zb, float ya, float yb,
                             float ta, float tb, float nx, float nz, float tw, float th, int argb, int light, int overlay, Vector3f p, Vector3f q) {
        float va = uv[1] + (uv[3] - uv[1]) * ta, vb = uv[1] + (uv[3] - uv[1]) * tb;
        put(out, m, b, xa, yb, za, uv[0] / tw, vb / th, nx, 0, nz, argb, light, overlay, p, q);
        put(out, m, b, xb, yb, zb, uv[2] / tw, vb / th, nx, 0, nz, argb, light, overlay, p, q);
        put(out, m, b, xb, ya, zb, uv[2] / tw, va / th, nx, 0, nz, argb, light, overlay, p, q);
        put(out, m, b, xa, ya, za, uv[0] / tw, va / th, nx, 0, nz, argb, light, overlay, p, q);
    }

    /** 上面と底面。a→b が画像の左→右、a→d が上→下。 */
    private static void cap(VertexSink out, Matrix4f m, LimbBend b, float ax, float az, float bx, float bz, float cx, float cz, float dx, float dz, float y,
                            float u0, float v0, float u1, float v1, float ny, float tw, float th, int argb, int light, int overlay, Vector3f p, Vector3f q) {
        put(out, m, b, dx, y, dz, u0 / tw, v1 / th, 0, ny, 0, argb, light, overlay, p, q);
        put(out, m, b, cx, y, cz, u1 / tw, v1 / th, 0, ny, 0, argb, light, overlay, p, q);
        put(out, m, b, bx, y, bz, u1 / tw, v0 / th, 0, ny, 0, argb, light, overlay, p, q);
        put(out, m, b, ax, y, az, u0 / tw, v0 / th, 0, ny, 0, argb, light, overlay, p, q);
    }

    private static void put(VertexSink out, Matrix4f m, LimbBend b, float x, float y, float z, float u, float v, float nx, float ny, float nz,
                            int argb, int light, int overlay, Vector3f p, Vector3f n) {
        p.set(x, y, z); n.set(nx, ny, nz);
        if (b != null) b.apply(p, n);
        m.transformPosition(p);
        m.transformDirection(n).normalize();
        out.vertex(p.x, p.y, p.z, u, v, argb, light, overlay, n.x, n.y, n.z);
    }
}
