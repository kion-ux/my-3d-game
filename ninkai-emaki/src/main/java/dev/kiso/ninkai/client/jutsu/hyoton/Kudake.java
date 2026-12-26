package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 砕け。{@link Kata} の面を不揃いな欠片に割り、1枚ずつ回しながら落とす。割れる前の瞬間は元の形とぴったり重なるので、そのまま差し替えられる。
 * 座標は元の型と同じ（描く側が at で置く）。
 */
final class Kudake {
    /** 欠片1枚の動き出しを決める。x y z=欠片の中心。out: 0..2 初速、3 遅れ(tick)、4 回る速さ(ラジアン/tick) */
    interface Push {
        void at(float x, float y, float z, int i, float[] out);
    }

    private final float[] src;
    private final float[] mid, vel;
    private final Vector3f[] axis;
    private final int count;
    private float[] buf;
    private final Quaternionf q = new Quaternionf();
    private final Vector3f p = new Vector3f();
    float gravity = 0.045F, floor = -1e6F, drag = 0.985F;
    /** 地に落ちた欠片が残る tick */
    float rest = 14;

    /** @param size 欠片のおよその大きさ @param max 欠片の数の上限（多すぎれば粗く割る） */
    Kudake(Kata k, float size, int max, int seed, Push push) {
        float s = size;
        int c;
        while ((c = tally(k, s)) > max) s *= 1.18F;
        count = c;
        src = new float[c * 36];
        mid = new float[c * 3];
        vel = new float[c * 5];
        axis = new Vector3f[c];
        int o = 0;
        for (int f = 0; f + 36 <= k.n; f += 36) {
            int a = cells(k.v, f, 0, 9, 27, 18, s), b = cells(k.v, f, 0, 27, 9, 18, s);
            float[][] g = new float[(a + 1) * (b + 1)][];
            for (int j = 0; j <= b; j++) {
                for (int i = 0; i <= a; i++) {
                    float u = i / (float) a, w = j / (float) b;
                    if (i > 0 && i < a) u += 0.52F / a * (Koori.hash(seed + f + i * 7 + j * 31) - 0.5F);
                    if (j > 0 && j < b) w += 0.52F / b * (Koori.hash(seed + f + i * 17 + j * 3) - 0.5F);
                    float[] t = new float[9];
                    for (int e = 0; e < 9; e++) t[e] = Mth.lerp(w, Mth.lerp(u, k.v[f + e], k.v[f + 9 + e]), Mth.lerp(u, k.v[f + 27 + e], k.v[f + 18 + e]));
                    g[j * (a + 1) + i] = t;
                }
            }
            for (int j = 0; j < b; j++) {
                for (int i = 0; i < a; i++) {
                    float[][] r = {g[j * (a + 1) + i], g[j * (a + 1) + i + 1], g[(j + 1) * (a + 1) + i + 1], g[(j + 1) * (a + 1) + i]};
                    float x = 0, y = 0, z = 0;
                    for (float[] t : r) {
                        x += t[0] * 0.25F;
                        y += t[1] * 0.25F;
                        z += t[2] * 0.25F;
                    }
                    for (int e = 0; e < 4; e++) {
                        System.arraycopy(r[e], 0, src, o * 36 + e * 9, 9);
                        src[o * 36 + e * 9] -= x;
                        src[o * 36 + e * 9 + 1] -= y;
                        src[o * 36 + e * 9 + 2] -= z;
                    }
                    mid[o * 3] = x;
                    mid[o * 3 + 1] = y;
                    mid[o * 3 + 2] = z;
                    float[] out = new float[5];
                    out[4] = 0.10F + 0.34F * Koori.hash(seed + o * 5);
                    push.at(x, y, z, o, out);
                    System.arraycopy(out, 0, vel, o * 5, 5);
                    axis[o] = new Vector3f(Koori.hash(o * 3 + seed) - 0.5F, Koori.hash(o * 7 + seed) - 0.5F, Koori.hash(o * 11 + seed) - 0.5F).normalize();
                    o++;
                }
            }
        }
        buf = new float[count * 36];
    }

    private static int cells(float[] v, int f, int a, int b, int c, int d, float s) {
        float l = Math.max(len(v, f + a, f + b), len(v, f + c, f + d));
        return Mth.clamp(Mth.ceil(l / s), 1, 12);
    }

    private static float len(float[] v, int a, int b) {
        float x = v[a] - v[b], y = v[a + 1] - v[b + 1], z = v[a + 2] - v[b + 2];
        return Mth.sqrt(x * x + y * y + z * z);
    }

    private static int tally(Kata k, float s) {
        int c = 0;
        for (int f = 0; f + 36 <= k.n; f += 36) c += cells(k.v, f, 0, 9, 27, 18, s) * cells(k.v, f, 0, 27, 9, 18, s);
        return c;
    }

    /** d の局所座標に、age tick 後の姿を描く。hot=割れ口の熱の足し分 */
    void draw(FxDraw d, FxStyle s, float age, float hot, float sx, float sy, float sz, float gain) {
        int n = 0;
        for (int i = 0; i < count; i++) {
            float t = age - vel[i * 5 + 3];
            float x = mid[i * 3], y = mid[i * 3 + 1], z = mid[i * 3 + 2], er = 0, h = 0;
            if (t > 0) {
                // 空気に押されて、速さは少しずつ落ちる
                float k = t / (1 + (1 - drag) * t);
                x += vel[i * 5] * k;
                z += vel[i * 5 + 2] * k;
                y += vel[i * 5 + 1] * k - gravity * t * t * 0.5F / (1 + 0.006F * t);
                h = hot * Math.max(0, 1 - t / 7);
                if (y < floor + 0.05F) {
                    // 地に着いた時刻からの長さをおおよそで求め、伏せて欠けていく
                    float fall = Mth.sqrt(Math.max(0, 2 * (mid[i * 3 + 1] - floor) / gravity)) + Math.max(0, vel[i * 5 + 1] / gravity) * 1.4F, down = t - fall;
                    y = floor + 0.04F + 0.05F * Koori.hash(i);
                    er = Mth.clamp(down / rest, 0.0F, 1);
                    t = Math.min(t, fall);
                    if (er >= 1) continue;
                }
                q.setAngleAxis(vel[i * 5 + 4] * t, axis[i].x, axis[i].y, axis[i].z);
            } else q.identity();
            for (int e = i * 36; e < i * 36 + 36; e += 9) {
                q.transform(p.set(src[e], src[e + 1], src[e + 2]));
                buf[n] = p.x + x;
                buf[n + 1] = p.y + y;
                buf[n + 2] = p.z + z;
                buf[n + 3] = src[e + 3];
                buf[n + 4] = src[e + 4];
                buf[n + 5] = src[e + 5];
                buf[n + 6] = src[e + 6] + h;
                buf[n + 7] = src[e + 7];
                buf[n + 8] = Math.max(src[e + 8], er);
                n += 9;
            }
        }
        d.facets(s, buf, n, sx, sy, sz, gain);
    }
}
