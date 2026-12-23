package dev.shirushi.engine.mesh;

import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.math.Noise;
import dev.shirushi.engine.math.Rand;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * エフェクト用の基本形状。単位はブロック、上は +Y、前は +Z。
 * uv は特記なければ u=周方向/長さ方向, v=根元0→先端1。
 */
public final class Shapes {
    private Shapes() {}

    /** XY平面の一辺1の板。中心原点、法線 +Z。 */
    public static MeshData quad() {
        MeshData m = new MeshData();
        int a = m.vertex(-.5f, -.5f, 0, 0, 1, 0, 0, 1);
        m.vertex(.5f, -.5f, 0, 1, 1, 0, 0, 1);
        m.vertex(.5f, .5f, 0, 1, 0, 0, 0, 1);
        m.vertex(-.5f, .5f, 0, 0, 0, 0, 0, 1);
        return m.quad(a, a + 1, a + 2, a + 3);
    }

    /** 地面に寝た一辺1の板（法線 +Y）。 */
    public static MeshData ground() {
        MeshData m = new MeshData();
        int a = m.vertex(-.5f, 0, .5f, 0, 1, 0, 1, 0);
        m.vertex(.5f, 0, .5f, 1, 1, 0, 1, 0);
        m.vertex(.5f, 0, -.5f, 1, 0, 0, 1, 0);
        m.vertex(-.5f, 0, -.5f, 0, 0, 0, 1, 0);
        return m.quad(a, a + 1, a + 2, a + 3);
    }

    /** 寝かせた円環。v は内縁0→外縁1。inner=0 で円板。 */
    public static MeshData ring(float inner, float outer, int seg, int rings) {
        MeshData m = new MeshData();
        for (int j = 0; j <= rings; j++) {
            float v = j / (float) rings, r = MathX.lerp(inner, outer, v);
            for (int i = 0; i <= seg; i++) {
                float u = i / (float) seg, a = u * MathX.TAU;
                m.vertex(MathX.sin(a) * r, 0, MathX.cos(a) * r, u, v, 0, 1, 0);
            }
        }
        return grid(m, seg, rings, false);
    }

    /** 側面だけの円錐台。y=0 で r0、y=h で r1。法線は外向き。 */
    public static MeshData cylinder(float r0, float r1, float h, int seg, int rows) {
        MeshData m = new MeshData();
        float slope = (r0 - r1) / Math.max(1e-4f, h), k = 1f / (float) Math.sqrt(1 + slope * slope);
        for (int j = 0; j <= rows; j++) {
            float v = j / (float) rows, r = MathX.lerp(r0, r1, v);
            for (int i = 0; i <= seg; i++) {
                float u = i / (float) seg, a = u * MathX.TAU, s = MathX.sin(a), c = MathX.cos(a);
                m.vertex(s * r, v * h, c * r, u, v, s * k, slope * k, c * k);
            }
        }
        return grid(m, seg, rows, false);
    }

    /** 経緯度の球。v は下の極0→上の極1。 */
    public static MeshData sphere(float r, int seg, int rows) { return dome(r, seg, rows, -MathX.PI / 2, MathX.PI / 2); }

    public static MeshData hemisphere(float r, int seg, int rows) { return dome(r, seg, rows, 0, MathX.PI / 2); }

    private static MeshData dome(float r, int seg, int rows, float lat0, float lat1) {
        MeshData m = new MeshData();
        for (int j = 0; j <= rows; j++) {
            float v = j / (float) rows, lat = MathX.lerp(lat0, lat1, v), y = MathX.sin(lat), c = MathX.cos(lat);
            for (int i = 0; i <= seg; i++) {
                float u = i / (float) seg, a = u * MathX.TAU, x = MathX.sin(a) * c, z = MathX.cos(a) * c;
                m.vertex(x * r, y * r, z * r, u, v, x, y, z);
            }
        }
        return grid(m, seg, rows, false);
    }

    /** 斬撃の弧。XZ平面、+Z を中央に angle[rad] 広がる。u=始点→終点, v=内縁→外縁。中央ほど太い三日月。 */
    public static MeshData arc(float radius, float width, float angle, int seg, int rings, float taper) {
        MeshData m = new MeshData();
        for (int j = 0; j <= rings; j++) {
            float v = j / (float) rings;
            for (int i = 0; i <= seg; i++) {
                float u = i / (float) seg, a = (u - 0.5f) * angle;
                float w = width * (float) Math.pow(Math.max(0, MathX.sin(u * MathX.PI)), taper);
                float r = radius - w * (1 - v);
                m.vertex(MathX.sin(a) * r, 0, MathX.cos(a) * r, u, v, 0, 1, 0);
            }
        }
        return grid(m, seg, rings, false);
    }

    public static MeshData torus(float radius, float tube, int seg, int sides) {
        MeshData m = new MeshData();
        for (int j = 0; j <= sides; j++) {
            float v = j / (float) sides, b = v * MathX.TAU, cb = MathX.cos(b), sb = MathX.sin(b);
            for (int i = 0; i <= seg; i++) {
                float u = i / (float) seg, a = u * MathX.TAU, s = MathX.sin(a), c = MathX.cos(a), r = radius + tube * cb;
                m.vertex(s * r, tube * sb, c * r, u, v, s * cb, sb, c * cb);
            }
        }
        return grid(m, seg, sides, false);
    }

    /** 折れ線に沿う管。radii は各点の半径。 */
    public static MeshData tube(List<Vector3f> path, float[] radii, int sides) {
        MeshData m = new MeshData();
        int n = path.size();
        Vector3f t = new Vector3f(), up = new Vector3f(), side = new Vector3f(), d = new Vector3f();
        for (int j = 0; j < n; j++) {
            t.set(path.get(Math.min(n - 1, j + 1))).sub(path.get(Math.max(0, j - 1)));
            if (t.lengthSquared() < 1e-10f) t.set(0, 1, 0);
            t.normalize();
            if (j == 0) MathX.basis(t, side, up);
            else { // 平行移動フレームでねじれを防ぐ
                side.sub(new Vector3f(t).mul(side.dot(t)));
                if (side.lengthSquared() < 1e-8f) MathX.basis(t, side, up); else side.normalize();
                up.set(t).cross(side).normalize();
            }
            Vector3f p = path.get(j);
            for (int i = 0; i <= sides; i++) {
                float u = i / (float) sides, a = u * MathX.TAU;
                d.set(side).mul(MathX.cos(a)).add(new Vector3f(up).mul(MathX.sin(a)));
                m.vertex(p.x + d.x * radii[j], p.y + d.y * radii[j], p.z + d.z * radii[j], u, j / (float) (n - 1), d.x, d.y, d.z);
            }
        }
        return grid(m, sides, n - 1, true);
    }

    /** 角ばった岩。icosphere を割れ面で削る。detail 1〜3。 */
    public static MeshData rock(long seed, int detail, float roughness) {
        Rand r = new Rand(seed);
        List<int[]> tris = new ArrayList<>();
        List<Vector3f> pts = icosphere(detail, tris);
        // 平面で切り落として面を作る
        int cuts = 7 + r.nextInt(5);
        List<Vector3f> dirs = new ArrayList<>();
        float[] dist = new float[cuts];
        for (int i = 0; i < cuts; i++) { dirs.add(r.onSphere(new Vector3f())); dist[i] = r.range(0.62f, 0.9f); }
        float ox = r.range(0, 50), sx = r.range(0.85f, 1.15f), sy = r.range(0.75f, 1.05f), sz = r.range(0.85f, 1.15f);
        for (Vector3f p : pts) {
            for (int i = 0; i < cuts; i++) {
                float over = p.dot(dirs.get(i)) - dist[i];
                if (over > 0) p.sub(new Vector3f(dirs.get(i)).mul(over));
            }
            float n = Noise.fbm(p.x * 2.3f + ox, p.y * 2.3f, p.z * 2.3f, 3);
            p.mul(1f + n * roughness).mul(sx, sy, sz);
        }
        MeshData m = new MeshData();
        for (int[] t : tris) m.flatTri(pts.get(t[0]), pts.get(t[1]), pts.get(t[2]));
        return m;
    }

    /** 先の尖った多角柱（氷・石筍）。y=0 が根元、高さ h。 */
    public static MeshData spike(long seed, float radius, float h, int sides, float lean) {
        Rand r = new Rand(seed);
        MeshData m = new MeshData();
        int rows = 4;
        Vector3f[][] p = new Vector3f[rows][sides];
        float lx = r.sym() * lean, lz = r.sym() * lean;
        float[] jitter = new float[sides];
        for (int i = 0; i < sides; i++) jitter[i] = r.range(0.75f, 1.2f);
        for (int j = 0; j < rows; j++) {
            float v = j / (float) rows, w = radius * (1f - (float) Math.pow(v, 1.35)) * (j == 0 ? 1.12f : 1f);
            for (int i = 0; i < sides; i++) {
                float a = (i + r.sym() * 0.12f) / sides * MathX.TAU, k = w * jitter[i];
                p[j][i] = new Vector3f(MathX.sin(a) * k + lx * v * v * h, v * h * r.range(0.95f, 1.05f), MathX.cos(a) * k + lz * v * v * h);
            }
        }
        Vector3f tip = new Vector3f(lx * h, h, lz * h);
        for (int j = 0; j < rows; j++) {
            float v = j / (float) rows;
            for (int i = 0; i < sides; i++) {
                int k = (i + 1) % sides;
                m.data(v, i / (float) sides, 0, 0);
                if (j == rows - 1) m.flatTri(p[j][i], p[j][k], tip);
                else { m.flatTri(p[j][i], p[j][k], p[j + 1][k]); m.flatTri(p[j][i], p[j + 1][k], p[j + 1][i]); }
            }
        }
        return m;
    }

    /** 蓮の花弁一枚。根元原点、+Z へ反りながら +Y へ立つ。open 0=蕾 1=満開（頂点シェーダで動かす場合は0で作る）。 */
    public static MeshData petal(float length, float width, float cup, float open, int su, int sv) {
        MeshData m = new MeshData();
        for (int j = 0; j <= sv; j++) {
            float v = j / (float) sv;
            float bend = open * MathX.PI * 0.5f * v; // 先へ行くほど外へ倒れる
            float w = width * (float) (Math.pow(MathX.sin(MathX.PI * (float) Math.pow(v * 0.97f + 0.015f, 0.72)), 0.8));
            float y = length * MathX.sin(MathX.PI / 2 - bend) * v, z = length * v * MathX.sin(bend) + 0.02f;
            for (int i = 0; i <= su; i++) {
                float u = i / (float) su, s = u * 2 - 1;
                m.vertex(s * w * 0.5f, y, z + cup * w * (s * s) * (1 - open * 0.5f) * -1f, u, v, 0, 0, 1);
            }
        }
        return grid(m, su, sv, false).smoothNormals();
    }

    /** 原点中心の箱。 */
    public static MeshData box(float sx, float sy, float sz) {
        MeshData m = new MeshData();
        float x = sx / 2, y = sy / 2, z = sz / 2;
        face(m, -x, -y, z, x, -y, z, x, y, z, -x, y, z, 0, 0, 1);
        face(m, x, -y, -z, -x, -y, -z, -x, y, -z, x, y, -z, 0, 0, -1);
        face(m, x, -y, z, x, -y, -z, x, y, -z, x, y, z, 1, 0, 0);
        face(m, -x, -y, -z, -x, -y, z, -x, y, z, -x, y, -z, -1, 0, 0);
        face(m, -x, y, z, x, y, z, x, y, -z, -x, y, -z, 0, 1, 0);
        face(m, -x, -y, -z, x, -y, -z, x, -y, z, -x, -y, z, 0, -1, 0);
        return m;
    }

    private static void face(MeshData m, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, float nx, float ny, float nz) {
        int i = m.vertex(ax, ay, az, 0, 1, nx, ny, nz);
        m.vertex(bx, by, bz, 1, 1, nx, ny, nz);
        m.vertex(cx, cy, cz, 1, 0, nx, ny, nz);
        m.vertex(dx, dy, dz, 0, 0, nx, ny, nz);
        m.quad(i, i + 1, i + 2, i + 3);
    }

    /** (seg+1)x(rows+1) の格子を面にする。 */
    private static MeshData grid(MeshData m, int seg, int rows, boolean flip) {
        int w = seg + 1, base = m.vertexCount() - w * (rows + 1);
        for (int j = 0; j < rows; j++)
            for (int i = 0; i < seg; i++) {
                int a = base + j * w + i, b = a + 1, c = b + w, d = a + w;
                if (flip) m.quad(a, d, c, b); else m.quad(a, b, c, d);
            }
        return m;
    }

    /** 単位球を三角で近似した点群。 */
    public static List<Vector3f> icosphere(int detail, List<int[]> outTris) {
        float t = (1f + (float) Math.sqrt(5)) / 2f;
        List<Vector3f> p = new ArrayList<>();
        float[][] v = {{-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0}, {0, -1, t}, {0, 1, t}, {0, -1, -t}, {0, 1, -t}, {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}};
        for (float[] a : v) p.add(new Vector3f(a[0], a[1], a[2]).normalize());
        int[][] f = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
                {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
        List<int[]> tris = new ArrayList<>(List.of(f));
        for (int d = 0; d < detail; d++) {
            Map<Long, Integer> mid = new HashMap<>();
            List<int[]> next = new ArrayList<>();
            for (int[] q : tris) {
                int a = mid(p, mid, q[0], q[1]), b = mid(p, mid, q[1], q[2]), c = mid(p, mid, q[2], q[0]);
                next.add(new int[]{q[0], a, c}); next.add(new int[]{q[1], b, a}); next.add(new int[]{q[2], c, b}); next.add(new int[]{a, b, c});
            }
            tris = next;
        }
        outTris.addAll(tris);
        return p;
    }

    private static int mid(List<Vector3f> p, Map<Long, Integer> cache, int a, int b) {
        long k = ((long) Math.min(a, b) << 32) | Math.max(a, b);
        return cache.computeIfAbsent(k, x -> { p.add(new Vector3f(p.get(a)).add(p.get(b)).normalize()); return p.size() - 1; });
    }
}
