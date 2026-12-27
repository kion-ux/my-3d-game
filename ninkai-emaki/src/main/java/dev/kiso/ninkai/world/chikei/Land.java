package dev.kiso.ninkai.world.chikei;

import static dev.kiso.ninkai.world.chikei.Nami.at;
import static dev.kiso.ninkai.world.chikei.Nami.clamp;
import static dev.kiso.ninkai.world.chikei.Nami.lerp;
import static dev.kiso.ninkai.world.chikei.Nami.step;
import static dev.kiso.ninkai.world.chikei.Nami.unit;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.data.worldgen.TerrainProvider;
import net.minecraft.util.CubicSpline;
import net.minecraft.util.ToFloatFunction;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseRouterData;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * 忍びの国の大地の骨組み。ワールドの種ひとつにつき1つ。
 *
 * <p>平地はバニラの大陸・浸食・川の波からそのまま作り、そこへ「山の帯」を渡す。帯の中では
 * 稜線が帯に沿って何本も並び、バニラの川が帯を横切る所が谷（峡谷）になる。だから谷は必ず
 * 両側の平地へ抜け、山の向こうへ歩いて行ける。
 *
 * <p>4ブロックごとの {@link Knot}（骨）と、1チャンク分を1ブロックごとに均した {@link Tile} を、スレッドごとに覚えておく。
 */
public final class Land {
    public static final int SEA = 63;
    /** 山の帯どうしの間隔のもと */
    static final double BELT = 2500;
    /** 稜線から稜線まで */
    static final double RIDGE = 168;

    /** 4ブロックごとの骨 */
    static final class Knot {
        /** 大陸・浸食・川の波（浸食は平地用にならした値） */
        float c, e, w;
        /** 平地の高さ、山を足した高さ（谷を彫る前） */
        float base, high;
        /** 山である度合い 0〜1 */
        float m;
        /** 川筋までの向きつきの距離 */
        float g;
        /** 川筋の向き（川を横切る向きの単位ベクトル） */
        float nx, nz;
        /** バニラのなめらかさ */
        float factor;
        /** 谷底の持ち上がり（0=川、大きいほど水の無い峠道） */
        float lift;
        /** 稜線の強さ 0〜1（見た目と樹の置き場に使う） */
        float ridge;
    }

    private final NormalNoise shift, cont, ero, river;
    final int seed;
    private final CubicSpline<float[], Axis> offset, factor;
    private final ThreadLocal<Desk> desk = ThreadLocal.withInitial(Desk::new);
    final Strata strata;
    final Rocks rocks = new Rocks(this);
    final Rows rows = new Rows(this);
    final Falls falls = new Falls(this);

    /** スプラインの軸 */
    private record Axis(int i) implements ToFloatFunction<float[]> {
        @Override
        public float apply(float[] v) {
            return v[i];
        }

        @Override
        public float minValue() {
            return Float.NEGATIVE_INFINITY;
        }

        @Override
        public float maxValue() {
            return Float.POSITIVE_INFINITY;
        }
    }

    private static final class Desk {
        final long[] wk = new long[4096], kk = new long[4096];
        final double[] wv = new double[4096];
        final Knot[] kv = new Knot[4096];
        final long[] tk = new long[64];
        final Tile[] tv = new Tile[64];
        final float[] axes = new float[4];

        Desk() {
            Arrays.fill(wk, Long.MIN_VALUE);
            Arrays.fill(kk, Long.MIN_VALUE);
            Arrays.fill(tk, Long.MIN_VALUE);
        }
    }

    private static final Map<Long, Land> LANDS = new LinkedHashMap<>(8, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Land> e) {
            return size() > 6;
        }
    };

    /** 同じ波からは、いつも同じ大地を返す（地形・表土・飾りが同じ骨を使うため） */
    @Nullable
    static Land of(DensityFunction.NoiseHolder a, DensityFunction.NoiseHolder b, DensityFunction.NoiseHolder c, DensityFunction.NoiseHolder d) {
        if (a.noise() == null || b.noise() == null || c.noise() == null || d.noise() == null) return null;
        long key = 7;
        for (DensityFunction.NoiseHolder n : new DensityFunction.NoiseHolder[] {a, b, c, d}) {
            for (int i = 0; i < 3; i++) key = key * 0x5851F42D4C957F2DL + Double.doubleToLongBits(n.noise().getValue(5.7 + i * 33.1, 0.3, 11.9 - i * 71.3));
        }
        synchronized (LANDS) {
            return LANDS.computeIfAbsent(key, k -> new Land(a.noise(), b.noise(), c.noise(), d.noise()));
        }
    }

    public Land(NormalNoise shift, NormalNoise cont, NormalNoise ero, NormalNoise river) {
        this.shift = shift;
        this.cont = cont;
        this.ero = ero;
        this.river = river;
        // 種は、種ごとに違う波の値そのものから取り出す
        long s = 0x9E3779B97F4A7C15L;
        for (int i = 0; i < 4; i++) s = (s ^ Double.doubleToLongBits(cont.getValue(17.31 + i * 91.7, 0, -43.9 - i * 57.3))) * 0xBF58476D1CE4E5B9L;
        this.seed = (int) (s ^ s >>> 32);
        Axis c = new Axis(0), e = new Axis(1), w = new Axis(2), pv = new Axis(3);
        this.offset = TerrainProvider.overworldOffset(c, e, pv, false);
        this.factor = TerrainProvider.overworldFactor(c, e, w, pv, false);
        this.strata = new Strata(seed);
    }

    // ------------------------------------------------------------ バニラの波

    private double plain(NormalNoise n, int x, int z) {
        double sx = shift.getValue(x * 0.25, 0, z * 0.25) * 4, sz = shift.getValue(z * 0.25, x * 0.25, 0) * 4;
        return n.getValue(x * 0.25 + sx, 0, z * 0.25 + sz);
    }

    /** 川の波。0 の線が川筋。少し揺らして曲がりを増やす */
    private double w(Desk d, int qx, int qz) {
        long key = (long) qx << 32 | qz & 0xFFFFFFFFL;
        int i = (qx * 31 + qz * 0x9E37) & 4095;
        if (d.wk[i] == key) return d.wv[i];
        double x = qx * 4, z = qz * 4;
        double a = 15 * at(seed + 1, x, z, 92), b = 15 * at(seed + 2, x, z, 92);
        double v = river.getValue((x + a) * 0.25, 0, (z + b) * 0.25);
        d.wk[i] = key;
        d.wv[i] = v;
        return v;
    }

    private double belt(double x, double z) {
        return at(seed + 10, x, z, BELT) + 0.34 * at(seed + 11, x, z, BELT * 0.37);
    }

    // ------------------------------------------------------------ 骨

    Knot knot(int qx, int qz) {
        Desk d = desk.get();
        long key = (long) qx << 32 | qz & 0xFFFFFFFFL;
        int i = (qx * 31 + qz * 0x9E37) & 4095;
        if (d.kk[i] == key) return d.kv[i];
        Knot k = make(d, qx, qz);
        d.kk[i] = key;
        d.kv[i] = k;
        return k;
    }

    Tile tile(int cx, int cz) {
        Desk d = desk.get();
        long key = (long) cx << 32 | cz & 0xFFFFFFFFL;
        int i = (cx * 5 + cz * 41) & 63;
        if (d.tk[i] == key) return d.tv[i];
        Tile t = new Tile(this, cx, cz);
        d.tk[i] = key;
        d.tv[i] = t;
        return t;
    }

    private Knot make(Desk d, int qx, int qz) {
        Knot k = new Knot();
        int bx = qx * 4, bz = qz * 4;
        double x = bx, z = bz;
        double sx = shift.getValue(x * 0.25, 0, z * 0.25) * 4, sz = shift.getValue(z * 0.25, x * 0.25, 0) * 4;
        double c = cont.getValue(x * 0.25 + sx, 0, z * 0.25 + sz), e = ero.getValue(x * 0.25 + sx, 0, z * 0.25 + sz);
        double w = w(d, qx, qz);
        // 川筋までの距離
        double dx = (w(d, qx + 2, qz) - w(d, qx - 2, qz)) / 16, dz = (w(d, qx, qz + 2) - w(d, qx, qz - 2)) / 16;
        double gl = Math.sqrt(dx * dx + dz * dz) + 1.0E-9;
        k.nx = (float) (dx / gl);
        k.nz = (float) (dz / gl);
        double g = w / Math.max(gl, 0.0016);
        k.g = (float) clamp(g, -400, 400);
        // 平地: バニラの山（浸食の弱い所）をならす
        double eb = e < 0 ? e * 0.35 : e;
        k.c = (float) c;
        k.e = (float) eb;
        k.w = (float) w;
        float[] a = d.axes;
        a[0] = (float) c;
        a[1] = (float) eb;
        a[2] = (float) w;
        a[3] = NoiseRouterData.peaksAndValleys((float) w);
        k.base = 128 + 128 * (offset.apply(a) - 0.50375F);
        if (k.base > 71) k.base = 71 + (k.base - 71) * 0.55F; // バニラの高台は低くし、縁の急な坂をゆるめる
        k.factor = Math.max(factor.apply(a), 4.2F); // バニラの「崩れた高台」は、平地をでこぼこにするので抑える
        // 山の帯
        double inland = step(-0.13, 0.07, c), b = belt(x, z), h = 16;
        double strong = step(-0.42, 0.10, at(seed + 12, x, z, 1500)) * inland;
        if (strong > 0) {
            double bx1 = (belt(x + h, z) - belt(x - h, z)) / (2 * h), bz1 = (belt(x, z + h) - belt(x, z - h)) / (2 * h);
            double bl = Math.sqrt(bx1 * bx1 + bz1 * bz1);
            double db = b / Math.max(bl, 0.00030) + 46 * at(seed + 14, x, z, 270) + 20 * at(seed + 15, x, z, 100), half = 255 + 80 * at(seed + 13, x, z, 700);
            double env = strong * step(1.0, 0.25, Math.abs(db) / half);
            if (env > 0) mountain(k, x, z, db, env, g);
        }
        if (k.m <= 0) k.high = k.base;
        return k;
    }

    private void mountain(Knot k, double x, double z, double db, double env, double g) {
        // 稜線: 帯に沿って並ぶ。ところどころで曲がり、分かれる
        double ph = db / RIDGE + 0.30 * at(seed + 20, x, z, 390) + 0.12 * at(seed + 21, x, z, 140);
        double t = 1 - 2 * Math.abs(ph - Math.rint(ph)); // 稜線で1、谷筋で0
        t = t * t * (1.7 - 0.7 * t);
        // 峰と鞍部
        double peak = 0.82 + 0.55 * at(seed + 22, x, z, 215);
        // 支尾根
        double amp = 1, sum = 0, cell = 128, wx = x + 22 * at(seed + 23, x, z, 90), wz = z + 22 * at(seed + 24, x, z, 90), carry = 1;
        for (int o = 0; o < 4; o++) {
            double r = 1 - Math.abs(at(seed + 30 + o, wx, wz, cell)) * 1.55;
            r = r < 0 ? 0 : r * r;
            sum += r * amp * carry;
            carry = clamp(r * 1.3, 0.25, 1);
            amp *= 0.5;
            cell *= 0.5;
        }
        sum /= 1.6;
        double middle = 1 - 0.42 * step(40, 260, Math.abs(db));
        double up = env * (24 + 104 * middle * peak * (0.86 * t + 0.34 * sum));
        // 谷の縁より上は、川から離れるほど高くなれる
        double lift = 40 * step(0.10, 0.46, at(seed + 41, x, z, 560));
        k.lift = (float) (lift * step(0.35, 1, env));
        double rim = 34 + 15 * at(seed + 40, x, z, 170);
        double cap = rim + k.lift * 0.8 + Math.max(0, Math.abs(g) - 20) * 1.15;
        up = Nami.softMin(up, cap, 14);
        double m = step(0.03, 0.22, env);
        k.m = (float) m;
        k.ridge = (float) (t * env);
        double hm = Math.max(k.base, 66) * 0.35 + 66 * 0.65 + up;
        k.high = (float) lerp(m, k.base, hm);
    }

    // ------------------------------------------------------------ 地形の式へ渡す量

    double part(LandPart.Part part, int x, int y, int z) {
        Knot k = knot(x >> 2, z >> 2);
        return switch (part) {
            // 山では、彫りしろの分だけ高く盛っておく（形は Tile が決める）
            case ROCK -> (k.high + 7 * k.m - y) / 128;
            case DEPTH -> (ground(k) - y) / 128;
            case FACTOR -> lerp(k.m, k.factor, 5);
            case ROUGH -> 0.62 - 0.37 * k.m; // 平地の盛り上がりも、バニラより控えめに
            case SKIN -> (k.m > 0 ? lerp(k.m, k.high, skin(k, x >> 2, z >> 2)) - y - 3 : k.high - y) / 128 * k.factor * 4 - 0.55;
            case CONTINENTS -> k.m < 0.5 ? k.c : Math.max(k.c, 0.12);
            case EROSION -> erosion(k, x, y, z);
            case RIDGES -> ridges(k, x, z);
            case MOIST -> 0.26 * k.m; // 山は霧が多く、森になりやすい
            case DAMP -> k.m > 0.3 ? 0.27 : 2;
            case COOL -> lerp(step(0.05, 0.35, k.m), 2, 0.17); // 山は涼しい。密林や荒れ地にはせず、杉の似合う森にする
        };
    }

    /** 谷の中なら谷底、ほかは山肌 */
    private static double ground(Knot k) {
        if (k.m <= 0.02) return k.high;
        return lerp(step(24, 36, Math.abs(k.g)), Math.min(k.high, SEA + 1 + k.lift), k.high);
    }

    /** 土の付く範囲の下の端。急な所と谷のまわりでは低く取る */
    private double skin(Knot k, int qx, int qz) {
        Knot a = knot(qx - 2, qz), b = knot(qx + 2, qz), c = knot(qx, qz - 2), d = knot(qx, qz + 2);
        double steep = Math.hypot(b.high - a.high, d.high - c.high) / 16;
        return lerp(step(44, 62, Math.abs(k.g)), Math.min(k.high, SEA - 4 + k.lift), k.high - 14 * steep);
    }

    private double alt(Knot k, int x, int z) {
        return ground(k) - SEA + 7 * at(seed + 51, x, z, 48);
    }

    private double erosion(Knot k, int x, int y, int z) {
        if (k.m > 0.3 && k.high - y > 78) return Math.min(k.e, -0.85); // 山の芯は深い闇のすみか
        if (k.m < 0.5) return k.e;
        double a = alt(k, x, z);
        return a < 48 || a < 92 && at(seed + 53, x, z, 170) > -0.12 ? 0.0 : a < 92 ? -0.30 : a < 113 ? at(seed + 52, x, z, 210) > 0.05 ? 0.50 : -0.30 : -0.55;
    }

    private double ridges(Knot k, int x, int z) {
        if (k.m < 0.5) return k.w;
        if (Math.abs(k.g) < 13 && k.lift < 1) return clamp(k.w, -0.04, 0.04);
        double a = alt(k, x, z), w = a < 48 ? 0.20 : a < 119 ? 0.48 : 0.66;
        return at(seed + 50, x, z, 820) > 0 ? w : -w;
    }

    // ------------------------------------------------------------ 覗き窓（開発用の絵と数字）

    public record View(double height, double m, double g, double ridge) {}

    public View view(int x, int z) {
        Knot k = knot(x >> 2, z >> 2);
        Tile t = tile(x >> 4, z >> 4);
        int i = (z & 15) << 4 | x & 15;
        return new View(k.m < 1 ? Math.min(t.surface(i) + 1, Math.ceil(t.high[i])) : t.surface(i) + 1, k.m, k.g, k.ridge);
    }
}
