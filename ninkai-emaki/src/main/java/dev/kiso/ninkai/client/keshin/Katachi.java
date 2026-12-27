package dev.kiso.ninkai.client.keshin;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 道具の形を組む手: 回転体・板・箱・帯。絵は道具の絵（1024×640）の画素で指す */
final class Katachi {
    private static final Vector3f T = new Vector3f(), D = new Vector3f();

    private Katachi() {}

    static void put(Nui.Fude f, Matrix4f m, float x, float y, float z, float nx, float ny, float nz, float px, float py) {
        m.transformPosition(x, y, z, T);
        m.transformDirection(nx, ny, nz, D).normalize();
        f.v(T.x, T.y, T.z, px / 1024F, py / 640F, D.x, D.y, D.z);
    }

    /**
     * Y 軸まわりの回転体
     *
     * @param ry 半径と高さの並び（上から下でも下から上でもよい。外向きの面は dir で決める）
     * @param dir 1=外を向く -1=内を向く
     */
    static void lathe(Nui.Fude f, Matrix4f m, float[] ry, int segs, float px, float py, float pw, float ph, float dir, float wave) {
        int n = ry.length / 2;
        boolean rising = ry[n * 2 - 1] > ry[1];
        for (int i = 0; i + 1 < n; i++) {
            float r0 = ry[i * 2], y0 = ry[i * 2 + 1], r1 = ry[i * 2 + 2], y1 = ry[i * 2 + 3], dr = r1 - r0, dy = y1 - y0, l = Math.max(1.0E-4F, Mth.sqrt(dr * dr + dy * dy));
            float nr = -dy / l * dir, ny = dr / l * dir;
            if (rising) {
                nr = -nr;
                ny = -ny;
            }
            for (int s = 0; s < segs; s++) {
                for (int k = 0; k < 4; k++) {
                    int c = s + (k == 1 || k == 2 ? 1 : 0);
                    boolean low = k >= 2;
                    float a = c * Mth.TWO_PI / segs, sa = Mth.sin(a), ca = Mth.cos(a), r = (low ? r1 : r0) * (1 - (c % 2 == 0 ? 0 : wave));
                    put(f, m, sa * r, low ? y1 : y0, ca * r, sa * nr, ny, ca * nr, px + pw * c / segs, py + ph * (i + (low ? 1 : 0)) / (n - 1F));
                }
            }
        }
    }

    /** 箱。寸法は半分の長さ。表裏は (px,py,pw,ph)、小口は (qx,qy,qw,qh)。mirror で表の絵を裏返す */
    static void box(Nui.Fude f, Matrix4f m, float cx, float cy, float cz, float hx, float hy, float hz, float[] front, float[] back, float[] side, boolean mirror) {
        quad(f, m, cx, cy, cz, hx, hy, hz, 0, front, mirror);
        quad(f, m, cx, cy, cz, hx, hy, hz, 1, back, !mirror);
        for (int i = 2; i < 6; i++) quad(f, m, cx, cy, cz, hx, hy, hz, i, side, false);
    }

    private static final float[][] N = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};

    private static void quad(Nui.Fude f, Matrix4f m, float cx, float cy, float cz, float hx, float hy, float hz, int side, float[] uv, boolean mirror) {
        float[] n = N[side];
        for (int k = 0; k < 4; k++) {
            float a = k == 0 || k == 3 ? -1 : 1, b = k < 2 ? 1 : -1, x, y, z;
            if (side < 2) {
                x = a;
                y = b;
                z = n[2];
            } else if (side < 4) {
                x = n[0];
                y = b;
                z = a;
            } else {
                x = a;
                y = n[1];
                z = b;
            }
            float u = (a + 1) / 2;
            put(f, m, cx + x * hx, cy + y * hy, cz + z * hz, n[0], n[1], n[2], uv[0] + uv[2] * (mirror ? 1 - u : u), uv[1] + uv[3] * (1 - b) / 2);
        }
    }

    /** 平らな円盤（法線は +Y×dir）。絵は中心 (px,py) 半径 pr の円 */
    static void disc(Nui.Fude f, Matrix4f m, float r, float y, float dome, int segs, float px, float py, float pr, float dir) {
        for (int i = 0; i < segs; i++) {
            float a = i * Mth.TWO_PI / segs, b = (i + 1) * Mth.TWO_PI / segs, sa = Mth.sin(a), ca = Mth.cos(a), sb = Mth.sin(b), cb = Mth.cos(b);
            for (int q = 0; q < 2; q++) {
                float r0 = q * r / 2, r1 = (q + 1) * r / 2, y0 = y + dome * (1 - q * q / 4F), y1 = y + dome * (1 - (q + 1) * (q + 1) / 4F), t0 = q / 2F * pr, t1 = (q + 1) / 2F * pr;
                put(f, m, sa * r0, y0, ca * r0, 0, dir, 0, px + sa * t0, py - ca * t0);
                put(f, m, sb * r0, y0, cb * r0, 0, dir, 0, px + sb * t0, py - cb * t0);
                put(f, m, sb * r1, y1, cb * r1, 0, dir, 0, px + sb * t1, py - cb * t1);
                put(f, m, sa * r1, y1, ca * r1, 0, dir, 0, px + sa * t1, py - ca * t1);
            }
        }
    }
}
