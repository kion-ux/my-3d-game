package dev.kiso.ninkai.world.gen;

import javax.annotation.Nullable;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * まだ生成されていない場所の地面の高さ。
 *
 * <p>生成器の getBaseHeight は1点ごとに高さ全段の密度を4列ぶん計算するので数ms掛かり、里1つに数百点は使えない。
 * 地形の密度は 4×8×4 の格子点で計算されて間は線形に補われるだけなので、格子点の列を地表の近くだけ調べれば、同じ答えが百倍速く出る。
 */
public final class HeightField {
    private static final int STEP = 4;
    private final ChunkGenerator gen;
    private final LevelHeightAccessor heights;
    private final RandomState random;
    private final int gx0, gz0, n;
    private final short[] floor;
    private final short[] water;
    /** 密度を直接読める生成器(ノイズ地形)の時だけ使う */
    @Nullable
    private final DensityFunction density;
    private final int cell, minCell, maxCell, sea;
    private int guess = Integer.MIN_VALUE;
    private int samples;

    public static final int DRY = Short.MIN_VALUE;

    /** (cx,cz) を中心に ±reach ブロックを扱う */
    public HeightField(ChunkGenerator gen, LevelHeightAccessor heights, RandomState random, int cx, int cz, int reach) {
        this.gen = gen;
        this.heights = heights;
        this.random = random;
        this.gx0 = Math.floorDiv(cx - reach, STEP) - 1;
        this.gz0 = Math.floorDiv(cz - reach, STEP) - 1;
        this.n = reach * 2 / STEP + 4;
        this.floor = new short[n * n];
        this.water = new short[n * n];
        java.util.Arrays.fill(floor, Short.MAX_VALUE);
        NoiseSettings ns = gen instanceof NoiseBasedChunkGenerator g ? g.generatorSettings().value().noiseSettings() : null;
        // 洞窟次元のように天井のある地形は、上から調べる普通の方法に任せる
        this.density = ns != null && ns.getCellWidth() == STEP && ns.minY() + ns.height() > 256 ? random.router().finalDensity() : null;
        this.cell = ns == null ? 8 : ns.getCellHeight();
        this.minCell = ns == null ? 0 : Math.floorDiv(ns.minY(), cell);
        this.maxCell = ns == null ? 0 : Math.floorDiv(ns.minY() + ns.height(), cell);
        this.sea = gen.getSeaLevel();
    }

    /** 格子点の密度。squeeze(0.64d) を元の尺度へ戻し、段の間を実際の地形と同じように補えるようにする */
    private double dense(int x, int k, int z) {
        double v = density.compute(new DensityFunction.SinglePointContext(x, k * cell, z)), t = v * 2;
        for (int i = 0; i < 3; i++) {
            t = 2 * v + t * t * t / 12;
        }
        return t;
    }

    /** 格子点 (x,z) の一番上の固い段 */
    private int surface(int x, int z) {
        int k = guess == Integer.MIN_VALUE ? Math.floorDiv(sea, cell) + 1 : guess;
        k = Math.clamp(k, minCell, maxCell - 1);
        double here = dense(x, k, z), above = dense(x, k + 1, z);
        // 上へ: 2段続けて空くまで(張り出した崖の上に出る)
        while (k + 2 < maxCell) {
            double next = above > 0 ? 0 : dense(x, k + 2, z);
            if (above <= 0 && next <= 0) {
                break;
            }
            k += above > 0 ? 1 : 2;
            here = above > 0 ? above : next;
            above = dense(x, k + 1, z);
        }
        while (here <= 0 && k > minCell) {
            above = here;
            here = dense(x, --k, z);
        }
        guess = k;
        return here <= 0 ? k * cell - 1 : k * cell + (int) Math.ceil(here / (here - above) * cell) - 1;
    }

    private int node(int i, int j) {
        i = Math.clamp(i, 0, n - 1);
        j = Math.clamp(j, 0, n - 1);
        int k = i * n + j;
        if (floor[k] == Short.MAX_VALUE) {
            int x = (gx0 + i) * STEP, z = (gz0 + j) * STEP;
            samples++;
            if (density != null) {
                int f = surface(x, z);
                floor[k] = (short) f;
                water[k] = (short) (f < sea - 1 ? sea - 1 : DRY);
                return k;
            }
            int f = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, heights, random) - 1;
            floor[k] = (short) f;
            int w = DRY;
            if (f < gen.getSeaLevel() + 1) {
                int s = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, heights, random) - 1;
                if (s > f) {
                    w = s;
                }
            }
            water[k] = (short) w;
        }
        return k;
    }

    /** 一番上の固い地面の段(水底を含む) */
    public double height(int x, int z) {
        int i = Math.floorDiv(x, STEP), j = Math.floorDiv(z, STEP);
        double fx = (x - i * STEP) / (double) STEP, fz = (z - j * STEP) / (double) STEP;
        i -= gx0;
        j -= gz0;
        double a = floor[node(i, j)];
        double b = fx > 0 ? floor[node(i + 1, j)] : a;
        double c = fz > 0 ? floor[node(i, j + 1)] : a;
        double d = fx > 0 && fz > 0 ? floor[node(i + 1, j + 1)] : fx > 0 ? b : c;
        return (a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz;
    }

    /** 水面の段。水が無ければ {@link #DRY} */
    public int water(int x, int z) {
        int k = node(Math.floorDiv(x + STEP / 2, STEP) - gx0, Math.floorDiv(z + STEP / 2, STEP) - gz0);
        int w = water[k];
        return w == DRY || height(x, z) >= w ? DRY : w;
    }

    public int samples() { return samples; }
}
