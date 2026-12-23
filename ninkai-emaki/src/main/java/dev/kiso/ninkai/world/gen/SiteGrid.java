package dev.kiso.ninkai.world.gen;

import dev.kiso.ninkai.world.data.Rect;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/** 予定地の1ブロック格子。計画の途中経過(高さ・舗装・占有)をここに書き込み、最後にチャンクごとの地面ピースへ切り分ける。 */
public final class SiteGrid {
    /** 自然の草木を生やさない */
    public static final int NOVEG = 1;
    /** 上にある木や斜面を取り除く */
    public static final int CLEAR = 2;
    /** 人の手で作った面。段差に石垣を見せる */
    public static final int BUILT = 4;
    /** この里の草花を生やしてよい */
    public static final int COVER = 8;
    /** 水路 */
    public static final int WATER = 16;
    /** 地形に触らない(橋の下など) */
    public static final int KEEP = 32;

    /** 占有の種類。大きいほど他に譲らない */
    public static final short FREE = 0, YARD = 1, SHOULDER = 2, PROP = 3, STREET = 4, LOT = 10;

    public static final int DEC_RAIL = 5;

    public final int x0, z0, n;
    public final short[] nat;
    public final short[] water;
    public final short[] top;
    public final boolean[] fixed;
    public final byte[] weight;
    public final byte[] mat;
    public final byte[] flag;
    public final byte[] dec;
    public final short[] occ;
    /** 材料名(0番は「自然のまま」) */
    public final List<String> mats = new ArrayList<>(List.of(""));

    public SiteGrid(HeightField hf, int cx, int cz, int r) {
        this.n = r * 2 + 1;
        this.x0 = cx - r;
        this.z0 = cz - r;
        int s = n * n;
        nat = new short[s];
        water = new short[s];
        top = new short[s];
        fixed = new boolean[s];
        weight = new byte[s];
        mat = new byte[s];
        flag = new byte[s];
        dec = new byte[s];
        occ = new short[s];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int k = i * n + j;
                nat[k] = (short) Math.round(hf.height(x0 + i, z0 + j));
                water[k] = (short) hf.water(x0 + i, z0 + j);
                top[k] = nat[k];
            }
        }
    }

    public Rect area() { return new Rect(x0, z0, x0 + n - 1, z0 + n - 1); }

    public boolean in(int x, int z) { return x >= x0 && z >= z0 && x < x0 + n && z < z0 + n; }

    public int at(int x, int z) { return (x - x0) * n + z - z0; }

    public int nat(int x, int z) { return nat[at(Math.clamp(x, x0, x0 + n - 1), Math.clamp(z, z0, z0 + n - 1))]; }

    public boolean wet(int x, int z) { return in(x, z) && water[at(x, z)] != HeightField.DRY; }

    public int occ(int x, int z) { return in(x, z) ? occ[at(x, z)] : Short.MAX_VALUE; }

    public byte mat(String name) {
        int i = mats.indexOf(name);
        if (i < 0) {
            i = mats.size();
            mats.add(name);
        }
        return (byte) i;
    }

    /** 高さを決めて舗装する */
    public void fix(int x, int z, int y, byte m, int flags, short who) {
        if (!in(x, z)) {
            return;
        }
        int k = at(x, z);
        top[k] = (short) y;
        fixed[k] = true;
        weight[k] = 15;
        mat[k] = m;
        flag[k] = (byte) flags;
        occ[k] = who;
    }

    public boolean free(Rect r, int limit) {
        if (!r.inside(area())) {
            return false;
        }
        for (int x = r.x0(); x <= r.x1(); x++) {
            for (int z = r.z0(); z <= r.z1(); z++) {
                if (occ[at(x, z)] > limit) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 矩形の中の自然の高さ: {最小, 最大, 平均, 水の割合(百分率)} */
    public int[] survey(Rect r) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, wet = 0, c = 0;
        long sum = 0;
        for (int x = r.x0(); x <= r.x1(); x++) {
            for (int z = r.z0(); z <= r.z1(); z++) {
                int h = nat(x, z);
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
                sum += h;
                wet += wet(x, z) ? 1 : 0;
                c++;
            }
        }
        return new int[] {lo, hi, Math.round(sum / (float) c), wet * 100 / c};
    }

    /** 決まっていないマスの高さを、周りの敷地と自然の地形の間でなめらかにつなぐ */
    public void relax(int blend) {
        int s = n * n;
        float[] dist = new float[s];
        for (int k = 0; k < s; k++) {
            dist[k] = fixed[k] ? 0 : 1e9F;
        }
        for (int pass = 0; pass < 2; pass++) {
            boolean f = pass == 0;
            for (int a = 0; a < n; a++) {
                for (int b = 0; b < n; b++) {
                    int i = f ? a : n - 1 - a, j = f ? b : n - 1 - b, d = f ? -1 : 1, k = i * n + j;
                    float v = dist[k];
                    boolean ii = i + d >= 0 && i + d < n, jj = j + d >= 0 && j + d < n, jo = j - d >= 0 && j - d < n;
                    if (ii) v = Math.min(v, dist[k + d * n] + 1);
                    if (jj) v = Math.min(v, dist[k + d] + 1);
                    if (ii && jj) v = Math.min(v, dist[k + d * n + d] + 1.414F);
                    if (ii && jo) v = Math.min(v, dist[k + d * n - d] + 1.414F);
                    dist[k] = v;
                }
            }
        }
        float[] t = new float[s];
        for (int k = 0; k < s; k++) {
            t[k] = top[k];
        }
        for (int it = 0; it < 28; it++) {
            for (int i = 1; i < n - 1; i++) {
                for (int j = 1 + (i + it & 1); j < n - 1; j += 2) {
                    int k = i * n + j;
                    if (fixed[k] || dist[k] > blend + 2) {
                        continue;
                    }
                    float pull = 0.06F + 0.5F * dist[k] / blend;
                    t[k] = ((t[k - 1] + t[k + 1] + t[k - n] + t[k + n]) * 0.25F + nat[k] * pull) / (1 + pull);
                }
            }
        }
        for (int k = 0; k < s; k++) {
            if (fixed[k]) {
                continue;
            }
            float d = dist[k] / blend;
            if (d >= 1) {
                weight[k] = 0;
                continue;
            }
            float w = 1 - d * d * (3 - 2 * d);
            top[k] = (short) Math.round(t[k]);
            weight[k] = (byte) Math.round(15 * w);
            flag[k] |= CLEAR;
            if (dist[k] < 5) {
                flag[k] |= NOVEG;
            }
        }
    }

    public static byte dir(Direction d) { return (byte) (1 + d.get2DDataValue()); }
}
