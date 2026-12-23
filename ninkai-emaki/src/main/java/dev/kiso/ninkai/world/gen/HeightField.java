package dev.kiso.ninkai.world.gen;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * まだ生成されていない場所の地面の高さ。生成器の高さ計算は1点0.1ms前後と重いので、
 * 4ブロック格子(ノイズの粗さと同じ)でだけ調べ、間は双線形で補う。
 */
public final class HeightField {
    private static final int STEP = 4;
    private final ChunkGenerator gen;
    private final LevelHeightAccessor heights;
    private final RandomState random;
    private final int gx0, gz0, n;
    private final short[] floor;
    private final short[] water;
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
    }

    private int node(int i, int j) {
        i = Math.clamp(i, 0, n - 1);
        j = Math.clamp(j, 0, n - 1);
        int k = i * n + j;
        if (floor[k] == Short.MAX_VALUE) {
            int x = (gx0 + i) * STEP, z = (gz0 + j) * STEP;
            samples++;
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
