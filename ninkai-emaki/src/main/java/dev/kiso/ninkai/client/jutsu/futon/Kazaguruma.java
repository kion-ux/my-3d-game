package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 紙の風車を組む。羽根は「四角い紙の角を芯へ折り返した」本物の作りで、紙は伸び縮みしない
 * （巻き具合の角度を足し合わせて形を出す）。巻いた紙がほどけて開く動きも、風のはためきも、同じ式から出る。
 * 局所座標: 芯が原点、+Z が表、+Y が上。R=芯から羽根の先まで。
 */
final class Kazaguruma {
    static final int BAMBOO = 12, PIN = 13, ROPE = 15, OO = 16;
    private static final float FOLD_A = 0.20F, FOLD_B = 0.72F, FOLD = Mth.PI * 1.02F;

    float r = 1, angle, open = 1, flutter, time, curlZ = 1;
    /** 表の紙の層。裏は隣の層 */
    int sheet;
    int cols = 14, rows = 9;
    /** 野の風車の型紙として組む（素材番号を、柄の番号と回る印に置き換える） */
    boolean mould;
    private final Matrix4f at = new Matrix4f();
    private final Vector3f a = new Vector3f(), b = new Vector3f();
    private float[] px = new float[0], py = px, pz = px;

    Kazaguruma at(Matrix4f m) {
        at.set(m);
        return this;
    }

    private void put(KazeGl.Mesh m, float x, float y, float z, float nx, float ny, float nz, float u, float v, float mat, float ao) {
        at.transformPosition(a.set(x, y, z));
        at.transformDirection(b.set(nx, ny, nz)).normalize();
        m.vertex(a.x, a.y, a.z, b.x, b.y, b.z, u, v, mat, ao);
    }

    /** 今の置き方のまま、点を1つ足す（吹き流しなど） */
    void raw(KazeGl.Mesh m, float x, float y, float z, float nx, float ny, float nz, float u, float v, float mat, float ao) {
        put(m, x, y, z, nx, ny, nz, u, v, mat, ao);
    }

    /** 羽根1枚の紙の上の点。t=芯から先へ s=骨から切り口へ(0..1-t)。格子 (cols+1)×(rows+1) を px py pz に作る */
    private void grid(float deg, float open, float seed) {
        int n = (cols + 1) * (rows + 1);
        if (px.length < n) {
            px = new float[n];
            py = new float[n];
            pz = new float[n];
        }
        float c = Mth.cos(deg * Mth.DEG_TO_RAD), s0 = Mth.sin(deg * Mth.DEG_TO_RAD);
        int sub = 3;
        // 開き始めは、骨だけが先に伸びる
        float r = this.r * CoreCurve.clamp(open * 2.4F);
        for (int j = 0; j <= rows; j++) {
            float t = j / (float) rows, len = 1 - t, x = 0, z = 0, ds = len / (cols * sub);
            for (int i = 0; i <= cols; i++) {
                int k = j * (cols + 1) + i;
                float ex = -s0 * x + c * t, ey = c * x + s0 * t;
                px[k] = ex * r;
                py[k] = ey * r;
                pz[k] = z * r * curlZ;
                if (i == cols) break;
                for (int q = 0; q < sub; q++) {
                    float s = (i * sub + q + 0.5F) * ds, th = FOLD * CoreCurve.smooth((s - FOLD_A) / (FOLD_B - FOLD_A)) * open + (1 - open) * s * 17;
                    if (flutter > 0) th += flutter * s * Mth.sin(s * 9 + t * 3 - time * 1.1F + seed);
                    x += Mth.cos(th) * ds;
                    z += Mth.sin(th) * ds;
                }
            }
        }
    }

    /** 紙4枚。deg=向きの加算 opens=1枚ごとの開き（null なら全部 open） */
    void blades(KazeGl.Mesh m, float deg, float[] opens, int from) {
        for (int k = 0; k < 4; k++) {
            float o = opens == null ? open : opens[from + k];
            if (o <= 0.001F) continue;
            grid(angle + deg + k * 90, o, k * 1.7F + deg);
            float mat = mould ? 100.5F : sheet;
            int w = cols + 1;
            for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
                corner(m, i, j, w, mat);
                corner(m, i + 1, j, w, mat);
                corner(m, i + 1, j + 1, w, mat);
                corner(m, i, j + 1, w, mat);
            }
        }
    }

    private void corner(KazeGl.Mesh m, int i, int j, int w, float mat) {
        int k = j * w + i, i0 = Math.max(0, i - 1), i1 = Math.min(cols, i + 1), j0 = Math.max(0, j - 1), j1 = Math.min(rows, j + 1);
        if (j >= rows) { // 先は1点に集まるので、ひとつ手前の向きを借りる
            j0 = rows - 2;
            j1 = rows - 1;
        }
        int a0 = Math.min(j, rows - 1) * w + i0, a1 = Math.min(j, rows - 1) * w + i1, b0 = j0 * w + i, b1 = j1 * w + i;
        float ux = px[a1] - px[a0], uy = py[a1] - py[a0], uz = pz[a1] - pz[a0], vx = px[b1] - px[b0], vy = py[b1] - py[b0], vz = pz[b1] - pz[b0];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = Mth.invSqrt(nx * nx + ny * ny + nz * nz + 1e-12F);
        float t = j / (float) rows, s = (1 - t) * i / cols, rho = Mth.sqrt(px[k] * px[k] + py[k] * py[k]) / this.r;
        // 折り返しの懐と芯のまわりは暗い
        float ao = 1 - 0.42F * (float) Math.exp(-rho * rho * 14) - 0.30F * CoreCurve.clamp(1 - Math.abs(s - 0.42F) * 3.2F) * (s < 0.46F ? 1 : 0.4F);
        put(m, px[k], py[k], pz[k], nx * l, ny * l, nz * l, s, t, mat, ao);
    }

    /** 大風車の竹の骨。羽根の紙に沿って曲がる */
    void ribs(KazeGl.Mesh m, float deg, float[] opens, int from, float thick) {
        for (int k = 0; k < 4; k++) {
            float o = opens[from + k];
            if (o <= 0.001F) continue;
            float an = angle + deg + k * 90;
            grid(an, o, k * 1.7F + deg);
            float c = Mth.cos(an * Mth.DEG_TO_RAD), s = Mth.sin(an * Mth.DEG_TO_RAD);
            float g = r * CoreCurve.clamp(o * 2.4F);
            tube(m, 0, 0, 0, c * g * 1.02F, s * g * 1.02F, 0, thick * 1.7F, thick * 0.8F, 6, BAMBOO, r / 5);
            for (int q = 0; q < 4; q++) {
                int j = Math.round((0.12F + 0.21F * q) * rows);
                for (int i = 0; i < cols; i++) {
                    int p = j * (cols + 1) + i;
                    tube(m, px[p], py[p], pz[p] - thick * 0.4F, px[p + 1], py[p + 1], pz[p + 1] - thick * 0.4F, thick * (1 - 0.4F * i / cols), thick * (1 - 0.4F * (i + 1) / cols), 4, BAMBOO, 0.3F);
                }
            }
        }
    }

    /** 2点を結ぶ丸棒 */
    void tube(KazeGl.Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, float r0, float r1, int sides, float mat, float vLen) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, l = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1e-5F) return;
        dx /= l;
        dy /= l;
        dz /= l;
        // 軸に直角な2つの向き
        float ax = Math.abs(dy) > 0.9F ? 1 : 0, ay = Math.abs(dy) > 0.9F ? 0 : 1;
        float ux = ay * dz, uy = -ax * dz, uz = ax * dy - ay * dx, ul = Mth.invSqrt(ux * ux + uy * uy + uz * uz);
        ux *= ul;
        uy *= ul;
        uz *= ul;
        float vx = dy * uz - dz * uy, vy = dz * ux - dx * uz, vz = dx * uy - dy * ux;
        for (int i = 0; i < sides; i++) {
            for (int q = 0; q < 4; q++) {
                int e = i + (q == 1 || q == 2 ? 1 : 0);
                boolean top = q >= 2;
                float an = e * Mth.TWO_PI / sides, c = Mth.cos(an), s = Mth.sin(an), nx = ux * c + vx * s, ny = uy * c + vy * s, nz = uz * c + vz * s, rr = top ? r1 : r0;
                put(m, (top ? x1 : x0) + nx * rr, (top ? y1 : y0) + ny * rr, (top ? z1 : z0) + nz * rr, nx, ny, nz, e / (float) sides, top ? vLen : 0, mat, 1);
            }
        }
    }

    /** 芯の飾り。表へ膨らむ小さな円盤と、羽根を貫く串 */
    void pin(KazeGl.Mesh m, float rr, int segs) {
        float z = 0.335F * r * curlZ, mat = mould ? PIN + 0.5F : PIN;
        tube(m, 0, 0, -0.08F * r, 0, 0, z, rr * 0.24F, rr * 0.24F, 5, mould ? BAMBOO + 0.5F : BAMBOO, 0.2F);
        for (int i = 0; i < segs; i++) for (int ring = 0; ring < 2; ring++) for (int q = 0; q < 4; q++) {
            int e = i + (q == 1 || q == 2 ? 1 : 0), g = ring + (q >= 2 ? 1 : 0);
            float an = (e * 360F / segs + angle) * Mth.DEG_TO_RAD, k = g == 0 ? 1 : g == 1 ? 0.62F : 0, h = g == 0 ? 0 : g == 1 ? 0.30F : 0.42F, c = Mth.cos(an), s = Mth.sin(an), tilt = g == 2 ? 0 : 0.6F;
            put(m, c * rr * k, s * rr * k, z + rr * h, c * tilt, s * tilt, 0.8F, 0.5F + 0.5F * k * Mth.cos(e * Mth.TWO_PI / segs), 0.5F + 0.5F * k * Mth.sin(e * Mth.TWO_PI / segs), mat, 1);
        }
    }

    // ------------------------------------------------------------ 一人称の手元（術の層で描く）

    private static final FxStyle KO = FxStyle.texture(NkId.of("textures/jutsu/washi/ko.png")).solid(true).soft(0).lit(0.22F).front();
    private float[] flat = new float[0];

    /** 組んだ形を、手元の層へ描く。sun=光の来る向き（d の局所座標）、eye=目の位置（同） warm=光の色 */
    static void draw(FxDraw d, KazeGl.Mesh m, Kazaguruma k, Vector3f sun, Vector3f eye, int warm, float dim) {
        int q = m.quads();
        if (k.flat.length != q * 24) k.flat = new float[q * 24];
        for (int i = 0; i < q; i++) {
            int o = i * 4 * KazeGl.Mesh.V;
            float cx = 0, cy = 0, cz = 0;
            for (int p = 0; p < 4; p++) {
                cx += m.v[o + p * 10] / 4;
                cy += m.v[o + p * 10 + 1] / 4;
                cz += m.v[o + p * 10 + 2] / 4;
            }
            float nx = m.v[o + 3] + m.v[o + 23], ny = m.v[o + 4] + m.v[o + 24], nz = m.v[o + 5] + m.v[o + 25];
            boolean front = nx * (eye.x - cx) + ny * (eye.y - cy) + nz * (eye.z - cz) > 0;
            int mat = (int) m.v[o + 8], cell = mat < 12 && !front ? mat ^ 1 : mat;
            for (int p = 0; p < 4; p++) {
                int v = o + p * 10, w = i * 24 + p * 6;
                float nl = (m.v[v + 3] * sun.x + m.v[v + 4] * sun.y + m.v[v + 5] * sun.z) * (front ? 1 : -1), up = m.v[v + 4] * (front ? 1 : -1);
                float light = 0.72F + 0.12F * up + 0.46F * CoreCurve.smooth((nl + 0.02F) / 0.2F) + 0.10F * Math.max(0, nl) + (mat < 12 ? 0.34F * CoreCurve.smooth(-nl / 0.6F) : 0);
                k.flat[w] = m.v[v];
                k.flat[w + 1] = m.v[v + 1];
                k.flat[w + 2] = m.v[v + 2];
                k.flat[w + 3] = (cell % 4 + Mth.clamp(m.v[v + 6], 0.01F, 0.99F)) / 4;
                k.flat[w + 4] = (cell / 4 + Mth.clamp(m.v[v + 7], 0.01F, 0.99F)) / 4;
                k.flat[w + 5] = Mth.clamp(light * m.v[v + 9] * dim, 0, 1);
            }
        }
        d.mesh(KO.tint(warm), k.flat);
    }
}
