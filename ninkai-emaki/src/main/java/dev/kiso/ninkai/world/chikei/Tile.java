package dev.kiso.ninkai.world.chikei;

import static dev.kiso.ninkai.world.chikei.Nami.at;
import static dev.kiso.ninkai.world.chikei.Nami.clamp;
import static dev.kiso.ninkai.world.chikei.Nami.step;

import javax.annotation.Nullable;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** 1チャンク分の、1ブロックごとの地面。山と谷と岩はここで、段や庇のある立体になる。 */
public final class Tile {
    /** 段の高さ（谷底から） */
    private static final int[] SHELF = {11, 23, 36, 50};

    final Land land;
    final int x0, z0;
    /** このチャンクには山も岩も無い */
    public final boolean plain;
    /** 1マスごと: 谷を彫る前の高さ・山の度合い・川筋までの距離・傾き */
    final float[] high = new float[256], m = new float[256], g = new float[256], slope = new float[256];
    private final float[] lift = new float[256];
    private float[] cliff, dip, half, lean, nose, floor, stream;
    /** 枝谷: 谷の片側の壁が寝て、歩いて上へ出られる所（0..1） */
    private float[] ramp;
    private float[] shelf;
    /** この高さより上は必ず空、この高さより下は手を付けない */
    private short[] top, bot;
    final Rock[] rocks;

    Tile(Land land, int cx, int cz) {
        this.land = land;
        x0 = cx << 4;
        z0 = cz << 4;
        Land.Knot[] k = new Land.Knot[49];
        float most = 0;
        for (int j = 0; j < 7; j++) {
            for (int i = 0; i < 7; i++) {
                Land.Knot n = k[j * 7 + i] = land.knot((cx << 2) + i - 1, (cz << 2) + j - 1);
                most = Math.max(most, n.m);
            }
        }
        rocks = land.rocks.near(x0 + 8, z0 + 8, 12);
        double[] a = new double[4], b = new double[4];
        for (int z = 0; z < 16; z++) {
            weights(b, (z & 3) * 0.25);
            for (int x = 0; x < 16; x++) {
                weights(a, (x & 3) * 0.25);
                int o = (z >> 2) * 7 + (x >> 2), i = z << 4 | x;
                double h = 0, mm = 0, gg = 0, ll = 0;
                for (int q = 0; q < 4; q++) {
                    for (int p = 0; p < 4; p++) {
                        Land.Knot n = k[o + q * 7 + p];
                        double w = a[p] * b[q];
                        h += n.high * w;
                        mm += n.m * w;
                        gg += n.g * w;
                        ll += n.lift * w;
                    }
                }
                high[i] = (float) h;
                m[i] = (float) clamp(mm, 0, 1);
                g[i] = (float) gg;
                lift[i] = (float) Math.max(ll, 0);
                Land.Knot e = k[o + 7 + 2], u = k[o + 7], s = k[o + 14 + 1], t = k[o + 1];
                slope[i] = (float) (Math.hypot(e.high - u.high, s.high - t.high) / 8);
            }
        }
        plain = most <= 0 && rocks.length == 0;
        if (!plain) shape();
    }

    boolean holds(int x, int z) {
        return x >> 4 == x0 >> 4 && z >> 4 == z0 >> 4;
    }

    private static void weights(double[] w, double t) {
        double t2 = t * t, t3 = t2 * t;
        w[0] = 0.5 * (-t3 + 2 * t2 - t);
        w[1] = 0.5 * (3 * t3 - 5 * t2 + 2);
        w[2] = 0.5 * (-3 * t3 + 4 * t2 + t);
        w[3] = 0.5 * (t3 - t2);
    }

    private void shape() {
        cliff = new float[256];
        dip = new float[256];
        half = new float[256];
        lean = new float[256];
        nose = new float[256];
        ramp = new float[256];
        floor = new float[256];
        stream = new float[256];
        shelf = new float[256 * 4];
        top = new short[256];
        bot = new short[256];
        int s = land.seed;
        for (int i = 0; i < 256; i++) {
            double x = x0 + (i & 15), z = z0 + (i >> 4);
            double sl = slope[i], mm = m[i], up = high[i] - Land.SEA - lift[i];
            dip[i] = (float) (10 * at(s + 60, x, z, 330) + 3 * at(s + 61, x, z, 62));
            double rough = clamp(sl * 1.3, 0.12, 1) * mm;
            high[i] += (float) (rough * (1.3 * at(s + 62, x, z, 13) + 0.7 * at(s + 63, x, z, 5.5)));
            cliff[i] = (float) (mm * step(0.42, 0.95, sl) * (0.25 + 0.75 * step(-0.30, 0.20, at(s + 64, x, z, 78))));
            top[i] = (short) Math.ceil(high[i] + (1 - mm) * 14 + 4);
            bot[i] = (short) (high[i] - 9);
            // 谷
            double gg = Math.abs(g[i]);
            half[i] = -1;
            if (mm > 0.02 && gg < 90) {
                int side = g[i] > 0 ? 0 : 5000;
                double deep = step(6, 20, up);
                half[i] = (float) (11 + 2.4 * at(s + 70, x, z, 115) + (1 - mm) * (1 - mm) * 46 + (1 - deep) * 16);
                lean[i] = (float) (0.13 * clamp(1.5 * at(s + 71, x, z, 150), -1, 1) * mm);
                for (int k = 0; k < 4; k++) shelf[i << 2 | k] = (float) (3.6 * step(-0.22, 0.25, at(s + 72 + k, x + side, z, 27 + k * 4)));
                nose[i] = (float) (6.5 * step(0.30, 0.62, at(s + 77, x + side, z, 31)));
                ramp[i] = (float) (step(0.05, 0.28, at(s + 81, x + side, z, 88)) * step(74, 52, up) * step(0.5, 0.9, mm));
                double mid = Math.abs(g[i] + 5 * at(s + 78, x, z, 44));
                double sw = 3.4 + 1.1 * at(s + 79, x, z, 60);
                sw = sw * (1 - lift[i] * 2);
                stream[i] = (float) (mid - sw);
                floor[i] = lift[i] + (float) (sw > 0 && mid < sw ? Math.max(58.6, 61.8 - (sw - mid) * 0.9) : 63.2 + Math.min(2.6, (mid - Math.max(sw, 0)) * 0.16) + 0.8 * at(s + 80, x, z, 9));
                if (gg < half[i] + 34 + 46 * ramp[i]) bot[i] = (short) Math.min(bot[i], 50 + lift[i]);
                if (gg > half[i] && gg < half[i] + 1.4 * up) slope[i] = Math.max(slope[i], 0.62F * ramp[i]);
            }
            for (Rock r : rocks) {
                double d = Math.hypot(x - r.x, z - r.z);
                if (d > r.reach) continue;
                top[i] = (short) Math.max(top[i], Math.ceil(r.top) + 3);
                bot[i] = (short) Math.min(bot[i], r.low - 1);
            }
        }
    }

    /** 谷底の高さ。谷の外では、飾りを探す下の端 */
    int floorOf(int i) {
        return half != null && half[i] >= 0 && Math.abs(g[i]) < half[i] + 24 ? (int) floor[i] - 2 : (int) high[i] - 26;
    }

    /** 谷底から見た、崖の足元までの距離。谷底でなければ負 */
    double wall(int i) {
        return half != null && half[i] >= 0 && stream[i] > 1 ? half[i] - Math.abs(g[i]) : -1;
    }

    /** 段や縁の、谷に面した所か */
    boolean edge(int i, int y) {
        return half != null && half[i] >= 0 && Math.abs(g[i]) < half[i] + 16 && y > floor[i] + 9;
    }

    /** 岩峰の頭か */
    boolean onRock(int x, int y, int z) {
        for (Rock r : rocks) if (!r.gate && y > r.top - 9 && r.inside(land, x, y, z, 0) > -1) return true;
        return false;
    }

    /** 地面の表からどれだけ中か（ブロック）。正なら岩の中 */
    double inside(int i, int y) {
        double yd = y + dip[i], o = land.strata.out(yd);
        double t = high[i] + (1 - m[i]) * 14 - y + Math.min(slope[i], 1.9) * o * cliff[i];
        if (half[i] >= 0) t = Math.min(t, gorge(i, y, o));
        if (rocks.length > 0) {
            int x = x0 + (i & 15), z = z0 + (i >> 4);
            for (Rock r : rocks) t = Math.max(t, r.inside(land, x, y, z, o));
        }
        return t;
    }

    private double gorge(int i, int y, double o) {
        double k = y - Land.SEA - lift[i], w = half[i] + 0.05 * k, kj = k + dip[i] * 0.4;
        double wild = 1 - ramp[i];
        for (int s = 0; s < 4; s++) if (kj > SHELF[s]) w += shelf[i << 2 | s] * wild;
        if (ramp[i] > 0 && k > 0) w += k * 1.35 * ramp[i];
        if (k < 7) w -= (7 - k) * 0.35;
        double under = high[i] - y;
        if (nose[i] > 0 && under < 11) w -= nose[i] * step(11, 7, under) * wild;
        w -= o * 0.85 * wild;
        double side = Math.abs(g[i] + lean[i] * k) - w, bed = floor[i] - y;
        return Math.max(side, bed);
    }

    private static final double SCALE = 0.05;

    /** 地下の様子（洞窟など）と、この地面を重ねる */
    double sculpt(int x, int y, int z, double under) {
        int i = (z & 15) << 4 | x & 15;
        if (y < bot[i]) return under;
        if (y > top[i]) return Math.min(under, -0.1);
        double t = inside(i, y);
        if (t <= 0) return Math.min(under, Math.max(t, -6) * SCALE);
        // 谷底と岩峰に穴は開けない
        if (half[i] >= 0 && y < floor[i] && y > floor[i] - 6 && Math.abs(g[i]) < half[i] + 6) return Math.max(under, 0.05 + t * SCALE);
        for (Rock r : rocks) if (r.inside(land, x, y, z, 0) > -2 && y > r.low) return Math.max(under, t * SCALE);
        return under;
    }

    /** 谷の底（流れと川原、壁の足もとまで）か */
    boolean valley(int i) {
        return half != null && half[i] >= 0 && Math.abs(g[i]) < half[i] + 3;
    }

    /** 隣のチャンクへはみ出してもよい {@link #inside}。山でない所は「空」扱いにはしない */
    double insideAt(int x, int y, int z) {
        Tile t = holds(x, z) ? this : land.tile(x >> 4, z >> 4);
        int i = (z & 15) << 4 | x & 15;
        return t.plain ? t.high[i] - y : t.inside(i, y);
    }

    /** 崖の面なら地層の岩、土の付く所と地の底なら null。急な斜面では、草の下は土でなく岩にする */
    @Nullable
    BlockState bare(int x, int y, int z, boolean sandy) {
        if (plain) return null;
        int i = (z & 15) << 4 | x & 15;
        if (y < bot[i] || y > top[i] || m[i] < 0.4F && rocks.length == 0) return null;
        double t = inside(i, y);
        if (t <= 0 || t > 6) return null;
        double steep = slope[i] * m[i] + 0.22 * at(land.seed + 94, x, z, 17);
        if (inside(i, y + 1) > 0) {
            if (steep < 0.72 && (t > 3.2 || !open(x, y, z))) return null;
        } else if (steep < 1.22) {
            boolean drop = false, wall = false;
            for (int d = 0; d < 4; d++) {
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (insideAt(nx, y, nz) <= 0) drop |= insideAt(nx, y - 3, nz) <= 0;
                else wall |= insideAt(nx, y + 3, nz) > 0;
            }
            if (!(drop && wall && Nami.unit(land.seed + 95, x, z) < 0.7)) return null;
        }
        return land.strata.rock(y + dip[i], Nami.hash(land.seed + 96, x * 31 + y, z), sandy);
    }

    /**
     * 中くらいの坂の、段の縁になる表土。草の土は横腹が茶色く見えるので、急になるほど苔や岩に替わる。
     * 草の生えない所（雪の積もる寒さ・高い岩場）は岩だけにする
     */
    @Nullable
    BlockState edge(int x, int y, int z, Biome b) {
        int i = (z & 15) << 4 | x & 15;
        if (y < bot[i] || y > top[i] || m[i] < 0.25F) return null;
        if (slope[i] * m[i] < 0.12) return null;
        double steep = slope[i] * m[i] + 0.16 * at(land.seed + 97, x, z, 11);
        if (steep < 0.26 || inside(i, y) <= 0 || inside(i, y + 1) > 0 || !open(x, y, z)) return null;
        double u = Nami.unit(land.seed + 99, x * 7 + y, z);
        if (u > (steep - 0.22) / 0.26) return null;
        boolean bleak = y > 150 || b.getBaseTemperature() < 0.15F;
        if (bleak || u < (steep - 0.62) * 0.9) return land.strata.rock(y + dip[i], Nami.hash(land.seed + 96, x * 31 + y, z), false);
        return Blocks.MOSS_BLOCK.defaultBlockState();
    }

    /** 横のどこかが空いているか */
    private boolean open(int x, int y, int z) {
        return insideAt(x + 1, y, z) <= 0 || insideAt(x - 1, y, z) <= 0 || insideAt(x, y, z + 1) <= 0 || insideAt(x, y, z - 1) <= 0;
    }

    /** 一番上の固い面の高さ（洞窟は数えない） */
    int surface(int i) {
        if (plain || m[i] <= 0 && rocks.length == 0) return (int) Math.ceil(high[i]) - 1;
        int y = top[i];
        while (y > bot[i] && inside(i, y) <= 0) y--;
        return y;
    }
}
