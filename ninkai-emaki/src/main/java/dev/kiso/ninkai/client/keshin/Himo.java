package dev.kiso.ninkai.client.keshin;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 長い緒の一本。根元だけを握り、残りは遅れて付いてくる。世界の座標で動く */
final class Himo {
    private final int n;
    private final double[] p, o;
    private final float link, wide;
    /** 絵の段（道具の絵の画素） */
    private final float row, tall;
    private final float phase;
    private boolean fresh = true;

    Himo(int n, float length, float wide, float row, float tall, float phase) {
        this.n = n;
        link = length / (n - 1);
        this.wide = wide;
        this.row = row;
        this.tall = tall;
        this.phase = phase;
        p = new double[n * 3];
        o = new double[n * 3];
    }

    void tick(Vec3 root, float time, double gravity, double wx, double wz) {
        if (fresh || root.distanceToSqr(p[0], p[1], p[2]) > 400) {
            for (int i = 0; i < n; i++) {
                p[i * 3] = o[i * 3] = root.x;
                p[i * 3 + 1] = o[i * 3 + 1] = root.y - i * link;
                p[i * 3 + 2] = o[i * 3 + 2] = root.z;
            }
            fresh = false;
        }
        for (int i = 1; i < n; i++) {
            double w = 0.6 + 0.8 * i / n, s = Math.sin(time * 0.13 + phase * 2 + i * 0.55), c = Math.cos(time * 0.10 + phase * 3 + i * 0.42);
            for (int k = 0; k < 3; k++) {
                int a = i * 3 + k;
                double v = (p[a] - o[a]) * 0.93;
                o[a] = p[a];
                p[a] += v + (k == 1 ? -gravity + 0.010 * s * w : k == 0 ? (wx + 0.020 * c) * w : (wz + 0.020 * s) * w);
            }
        }
        for (int k = 0; k < 3; k++) o[k] = p[k];
        p[0] = root.x;
        p[1] = root.y;
        p[2] = root.z;
        for (int q = 0; q < 6; q++) {
            for (int i = 1; i < n; i++) {
                int a = i * 3 - 3, b = i * 3;
                double x = p[b] - p[a], y = p[b + 1] - p[a + 1], z = p[b + 2] - p[a + 2], l = Math.sqrt(x * x + y * y + z * z) + 1.0E-6, f = (l - link) / l, sa = i == 1 ? 0 : 0.5, sb = i == 1 ? 1 : 0.5;
                p[a] += x * f * sa;
                p[a + 1] += y * f * sa;
                p[a + 2] += z * f * sa;
                p[b] -= x * f * sb;
                p[b + 1] -= y * f * sb;
                p[b + 2] -= z * f * sb;
            }
        }
    }

    /** 先の方の点（世界） */
    Vec3 tip(int back) {
        int i = (n - 1 - back) * 3;
        return new Vec3(p[i], p[i + 1], p[i + 2]);
    }

    private final Vector3f a = new Vector3f(), b = new Vector3f(), d = new Vector3f(), s = new Vector3f(), nn = new Vector3f(), was = new Vector3f();

    /** @param root このフレームの根元（世界） */
    void draw(Nui.Fude f, float t, Vec3 root, Vec3 cam, int fine) {
        if (fresh || f.gone()) return;
        double ex = root.x - Mth.lerp(t, o[0], p[0]), ey = root.y - Mth.lerp(t, o[1], p[1]), ez = root.z - Mth.lerp(t, o[2], p[2]);
        int rows = (n - 1) * fine;
        float px = 0, py = 0, pz = 0, qx = 0, qy = 0, qz = 0, nx = 0, ny = 0, nz = 0;
        was.set(1, 0, 0);
        for (int i = 0; i <= rows; i++) {
            float g = i / (float) fine;
            spot(g, t, ex, ey, ez, cam, a);
            spot(Math.min(n - 1, g + 0.35F), t, ex, ey, ez, cam, b);
            spot(Math.max(0, g - 0.35F), t, ex, ey, ez, cam, d);
            d.sub(b).negate().normalize();
            // 幅の向きは、前の段から滑らかに引き継ぎながら、ゆっくりねじれる
            s.set(was).fma(-was.dot(d), d);
            if (s.lengthSquared() < 1.0E-4F) s.set(0, 0, 1).fma(-d.z, d);
            s.normalize().rotateAxis(0.10F / fine * Mth.sin(phase + g * 0.7F), d.x, d.y, d.z);
            was.set(s);
            nn.set(s).cross(d);
            float w = wide * (g < 0.6F ? 0.55F + 0.45F * g / 0.6F : 1), k = i / (float) rows;
            float x0 = a.x - s.x * w, y0 = a.y - s.y * w, z0 = a.z - s.z * w, x1 = a.x + s.x * w, y1 = a.y + s.y * w, z1 = a.z + s.z * w;
            if (i > 0) {
                float u0 = (i - 1) / (float) rows, v0 = row / 640F, v1 = (row + tall) / 640F;
                f.v(px, py, pz, u0, v0, nx, ny, nz);
                f.v(qx, qy, qz, u0, v1, nx, ny, nz);
                f.v(x1, y1, z1, k, v1, nn.x, nn.y, nn.z);
                f.v(x0, y0, z0, k, v0, nn.x, nn.y, nn.z);
            }
            px = x0;
            py = y0;
            pz = z0;
            qx = x1;
            qy = y1;
            qz = z1;
            nx = nn.x;
            ny = nn.y;
            nz = nn.z;
        }
    }

    private void spot(float g, float t, double ex, double ey, double ez, Vec3 cam, Vector3f out) {
        int i = Math.min(n - 2, (int) g);
        float u = g - i, u2 = u * u, u3 = u2 * u, w0 = -0.5F * u3 + u2 - 0.5F * u, w1 = 1.5F * u3 - 2.5F * u2 + 1, w2 = -1.5F * u3 + 2 * u2 + 0.5F * u, w3 = 0.5F * u3 - 0.5F * u2;
        double x = 0, y = 0, z = 0;
        for (int k = -1; k <= 2; k++) {
            int c = Mth.clamp(i + k, 0, n - 1) * 3;
            double w = k == -1 ? w0 : k == 0 ? w1 : k == 1 ? w2 : w3;
            x += Mth.lerp(t, o[c], p[c]) * w;
            y += Mth.lerp(t, o[c + 1], p[c + 1]) * w;
            z += Mth.lerp(t, o[c + 2], p[c + 2]) * w;
        }
        double left = 1 - g / (n - 1);
        out.set((float) (x + ex * left - cam.x), (float) (y + ey * left - cam.y), (float) (z + ez * left - cam.z));
    }
}
