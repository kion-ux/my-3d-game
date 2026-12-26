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

    /** 欠片を大きな塊へまとめる。負なら、どの塊にも入れず初めから粉々 */
    interface Kumi {
        int of(float x, float y, float z);
    }

    /** 塊ひとつの動き。c=塊の真ん中。out: 0..2 初速、3 遅れ、4 倒れる速さ(ラジアン/tick)、5..7 倒れる軸、8 宙で割れるまでの tick */
    interface Oshi {
        void at(int g, float cx, float cy, float cz, float[] out);
    }

    /** 塊の動き。割れるまでは元の形のまま落ち、地に着くか時が来ると欠片へほどける */
    static final class Katamari {
        final float[][] mid, move;
        /** 割れる時刻と、その時の真ん中 */
        final float[] when;
        final float[][] at;
        /** 地に当たって割れた塊か */
        final boolean[] hit;

        private Katamari(int n) {
            mid = new float[n][];
            move = new float[n][];
            when = new float[n];
            at = new float[n][];
            hit = new boolean[n];
        }
    }

    private int[] kumi;
    private Katamari katamari;
    private float[] niji = new float[0];
    private int drawn;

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
        // 面の数より少なくは割れない。面ひとつが欠片ひとつになったら、そこで止める
        while ((c = tally(k, s)) > max && c > k.faces()) s *= 1.18F;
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

    /** 塊にまとめる。same を渡すと、別の型の塊と同じ動きをさせる（氷と、その上の雪など） */
    Katamari matomeru(int groups, Kumi of, Oshi push, @javax.annotation.Nullable Katamari same) {
        kumi = new int[count];
        float[][] sum = new float[groups][5];
        for (float[] f : sum) f[4] = 1e6F;
        for (int i = 0; i < count; i++) {
            int g = kumi[i] = of.of(mid[i * 3], mid[i * 3 + 1], mid[i * 3 + 2]);
            if (g < 0) continue;
            for (int e = 0; e < 3; e++) sum[g][e] += mid[i * 3 + e];
            sum[g][3]++;
            sum[g][4] = Math.min(sum[g][4], mid[i * 3 + 1]);
        }
        if (same != null) return katamari = same;
        Katamari k = new Katamari(groups);
        for (int g = 0; g < groups; g++) {
            float n = Math.max(1, sum[g][3]);
            float[] c = k.mid[g] = new float[]{sum[g][0] / n, sum[g][1] / n, sum[g][2] / n}, out = k.move[g] = new float[9];
            out[6] = 1;
            out[8] = 999;
            push.at(g, c[0], c[1], c[2], out);
            float high = Math.max(0.2F, c[1] - Math.max(0, c[1] - sum[g][4]) * 0.55F - floor), fall = (out[1] + Mth.sqrt(out[1] * out[1] + 2 * gravity * high)) / gravity;
            k.hit[g] = fall < out[8];
            float t = Math.min(fall, out[8]);
            k.when[g] = out[3] + t;
            k.at[g] = new float[]{c[0] + out[0] * t, c[1] + out[1] * t - gravity * t * t * 0.5F, c[2] + out[2] * t};
        }
        return katamari = k;
    }

    private static float tilt(float w, float t) {
        return w * t * t / (t + 5);
    }

    /** 塊のまま動いている欠片の場所と向き。ほどけていれば、その後の tick を返し p q に始まりを入れる。まだなら負 */
    private float katamari(int i, float age) {
        int g = kumi[i];
        float[] c = katamari.mid[g], m = katamari.move[g];
        float brk = katamari.when[g], t = Math.max(0, Math.min(age, brk) - m[3]);
        q.setAngleAxis(tilt(m[4], t), m[5], m[6], m[7]);
        q.transform(p.set(mid[i * 3] - c[0], mid[i * 3 + 1] - c[1], mid[i * 3 + 2] - c[2]));
        p.add(c[0] + m[0] * t, c[1] + m[1] * t - gravity * t * t * 0.5F, c[2] + m[2] * t);
        return age - brk;
    }

    /** 割れ口の細い縁に、氷の虹を差す。{@link #draw} の直後に、同じ場所で呼ぶ */
    void niji(FxDraw d, FxStyle s, int step, float width) {
        if (niji.length < drawn) niji = new float[drawn];
        int n = 0;
        for (int o = 0; o + 36 <= drawn; o += 36 * step) {
            float hue = (Koori.hash(o) * 0.75F + 0.35F * Math.abs(buf[o + 1] - buf[o + 10])) % 0.92F;
            for (int e = 0; e < 4; e++) {
                int a = o + (e == 0 || e == 3 ? 0 : 9), b = o + (e == 0 || e == 3 ? 27 : 18);
                float k = e < 2 ? -0.01F : width;
                for (int j = 0; j < 3; j++) niji[n + j] = Mth.lerp(k, buf[a + j], buf[b + j]);
                niji[n + 3] = 0.5F;
                niji[n + 4] = 0.5F;
                niji[n + 5] = 1;
                niji[n + 6] = hue + (e % 2) * 0.12F;
                niji[n + 7] = 1;
                niji[n + 8] = buf[a + 8];
                n += 9;
            }
        }
        if (n > 0) d.facets(s, niji, n, 0, 1, 0, 0);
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
            boolean g = kumi != null && kumi[i] >= 0;
            float t = g ? katamari(i, age) : age - vel[i * 5 + 3];
            float x = g ? p.x : mid[i * 3], y = g ? p.y : mid[i * 3 + 1], z = g ? p.z : mid[i * 3 + 2], er = 0, h = 0, top = y, vx = vel[i * 5], vy = vel[i * 5 + 1], vz = vel[i * 5 + 2];
            if (g && t > 0) {
                float[] m = katamari.move[kumi[i]];
                boolean hit = katamari.hit[kumi[i]];
                float f = katamari.when[kumi[i]] - m[3];
                vx += m[0] * 0.8F;
                vz += m[2] * 0.8F;
                vy = hit ? Math.abs(vy) * 1.6F : vy + m[1] - gravity * f * 0.55F;
            }
            if (t > 0) {
                // 空気に押されて、速さは少しずつ落ちる
                float k = t / (1 + (1 - drag) * t);
                x += vx * k;
                z += vz * k;
                y += vy * k - gravity * t * t * 0.5F / (1 + 0.006F * t);
                h = hot * Math.max(0, 1 - t / 7);
                if (y < floor + 0.05F) {
                    // 地に着いた時刻からの長さをおおよそで求め、伏せて欠けていく
                    float fall = Mth.sqrt(Math.max(0, 2 * (top - floor) / gravity)) + Math.max(0, vy / gravity) * 1.4F, down = t - fall;
                    y = floor + 0.04F + 0.05F * Koori.hash(i);
                    er = Mth.clamp(down / rest, 0.0F, 1);
                    t = Math.min(t, fall);
                    if (er >= 1) continue;
                }
                if (g) q.rotateAxis(vel[i * 5 + 4] * t, axis[i]);
                else q.setAngleAxis(vel[i * 5 + 4] * t, axis[i].x, axis[i].y, axis[i].z);
            } else if (!g) q.identity();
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
        drawn = n;
        d.facets(s, buf, n, sx, sy, sz, gain);
    }
}
