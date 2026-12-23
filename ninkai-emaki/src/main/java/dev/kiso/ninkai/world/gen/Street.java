package dev.kiso.ninkai.world.gen;

import net.minecraft.core.Direction;

/** 通り1本。s=進む方向の距離、t=右手方向のずれ。中心線は横へゆるく曲がり、段は {@link #level} で変わる。 */
public final class Street {
    public final String kind;
    public final Direction dir;
    public final Direction right;
    public final int x, z;
    /** 中心線の横ずれ・右側の端・左側の端(t) */
    public final int[] c, hi, lo;
    public final int[] level;
    /** 橋で渡る区間 */
    public final boolean[] bridge;

    public Street(String kind, Direction dir, int x, int z, int len, int width) {
        this.kind = kind;
        this.dir = dir;
        this.right = dir.getClockWise();
        this.x = x;
        this.z = z;
        c = new int[len];
        hi = new int[len];
        lo = new int[len];
        level = new int[len];
        bridge = new boolean[len];
        java.util.Arrays.fill(hi, width / 2);
        java.util.Arrays.fill(lo, -((width - 1) / 2));
    }

    public int len() { return c.length; }

    public int wx(int s, int t) { return x + dir.getStepX() * s + right.getStepX() * t; }

    public int wz(int s, int t) { return z + dir.getStepZ() * s + right.getStepZ() * t; }

    /** side=+1:右 -1:左 の、通りのすぐ外側の t */
    public int edge(int s, int side) { return side > 0 ? c[s] + hi[s] + 1 : c[s] + lo[s] - 1; }

    /**
     * 段の決め方: 自然の高さ raw に沿い、1歩に1段まで。緩い所では minRun マスは同じ段を保つ(店先を水平にするため)。
     *
     * @param from 起点の段
     */
    public static int[] profile(double[] raw, int from, int minRun) {
        int n = raw.length;
        double[] r = new double[n];
        for (int i = 0; i < n; i++) {
            double a = 0, w = 0;
            for (int k = -5; k <= 5; k++) {
                int j = Math.clamp(i + k, 0, n - 1);
                double q = 6 - Math.abs(k);
                a += raw[j] * q;
                w += q;
            }
            r[i] = a / w;
        }
        int[] out = new int[n];
        int cur = from, hold = 2;
        for (int i = 0; i < n; i++) {
            double slope = Math.abs(r[Math.min(n - 1, i + 6)] - r[Math.max(0, i - 6)]) / 12;
            double d = r[Math.min(n - 1, i + 1)] - cur;
            int run = (int) Math.clamp(Math.round(0.75 / Math.max(slope, 0.05)), 1, minRun);
            if (Math.abs(d) > 2.5) {
                run = Math.min(run, 2);
            }
            if (Math.abs(d) > 0.62 && hold >= run && i > 0) {
                cur += d > 0 ? 1 : -1;
                hold = 0;
            }
            hold++;
            out[i] = cur;
        }
        return out;
    }
}
