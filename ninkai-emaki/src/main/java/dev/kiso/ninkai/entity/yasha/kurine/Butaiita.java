package dev.kiso.ninkai.entity.yasha.kurine;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** 奈落の床。場の真ん中から五枚かける五枚の板で、どれが落ちるかを 25 の印で持つ。世界の床は何も変わらない */
public final class Butaiita {
    /** 一枚の幅・一辺の枚数 */
    public static final double HABA = 3.0;
    public static final int N = 5;

    private Butaiita() {}

    /** 技の五枚四方の真ん中。舞台の板（home から同じ幅で敷かれている）の目に合わせ、場の外へは出さない */
    public static Vec3 snap(Vec3 home, Vec3 p) {
        return new Vec3(home.x + Mth.clamp(Math.round((p.x - home.x) / HABA), -2, 2) * HABA, p.y, home.z + Mth.clamp(Math.round((p.z - home.z) / HABA), -2, 2) * HABA);
    }

    /** p のある板。場の外なら -1 */
    public static int at(Vec3 center, Vec3 p) {
        int x = Mth.floor((p.x - center.x) / HABA + N / 2.0), z = Mth.floor((p.z - center.z) / HABA + N / 2.0);
        return x < 0 || z < 0 || x >= N || z >= N ? -1 : z * N + x;
    }

    public static Vec3 middle(Vec3 center, int i) {
        return center.add((i % N - N / 2) * HABA, 0, (i / N - N / 2) * HABA);
    }

    /** 次に落ちる板を選ぶ。足元の板は必ず落ち、その隣には必ず残る板がある */
    public static int pick(RandomSource r, int[] feet, float share) {
        int m = 0;
        for (int i = 0; i < N * N; i++) if (r.nextFloat() < share) m |= 1 << i;
        for (int f : feet) if (f >= 0) m |= 1 << f;
        for (int f : feet) {
            if (f < 0) continue;
            int[] near = near(f);
            boolean ok = false;
            for (int n : near) ok |= n >= 0 && (m >> n & 1) == 0;
            for (int k = r.nextInt(4), i = 0; !ok && i < 4; i++, k = (k + 1) % 4) {
                int n = near[k];
                if (n < 0) continue;
                boolean foot = false;
                for (int q : feet) foot |= q == n;
                if (foot) continue;
                m &= ~(1 << n);
                ok = true;
            }
        }
        return m;
    }

    private static int[] near(int i) {
        int x = i % N, z = i / N;
        return new int[] {x > 0 ? i - 1 : -1, x < N - 1 ? i + 1 : -1, z > 0 ? i - N : -1, z < N - 1 ? i + N : -1};
    }

    public static boolean open(int mask, int i) {
        return i >= 0 && (mask >> i & 1) != 0;
    }

    /** 配る時は、小数に正しく載る大きさに割る */
    public static float low(int mask) {
        return mask & 0xFFF;
    }

    public static float high(int mask) {
        return mask >> 12;
    }

    public static int join(float low, float high) {
        return Math.round(low) | Math.round(high) << 12;
    }
}
