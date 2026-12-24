package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.data.States;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** ピース共通の小道具。乱数はすべて座標から決める(チャンクの生成順で結果が変わらないように)。 */
public final class Worldgen {
    private static final boolean TRACE = Boolean.getBoolean("ninkai.world.trace");

    /** 隣への形の更新をしない(設計図の時点で形は確定している) */
    static final int FLAGS = 2 | 16;

    private Worldgen() {}

    /** -Dninkai.world.trace=true で、候補地の判定・町割り・配置の時間をログへ出す */
    public static void trace(String msg, Object... args) {
        if (TRACE) {
            dev.kiso.ninkai.Ninkai.LOG.info("[world] " + msg, args);
        }
    }

    static double hash(int x, int y, int z, int salt) {
        long h = Mth.getSeed(x, y + salt * 7919, z) * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    /** なめらかな2次元の雑音 0..1 */
    static double noise(double x, double z, int salt) {
        int i = Mth.floor(x), j = Mth.floor(z);
        double fx = Mth.smoothstep(x - i), fz = Mth.smoothstep(z - j);
        return Mth.lerp2(fx, fz, hash(i, 0, j, salt), hash(i + 1, 0, j, salt), hash(i, 0, j + 1, salt), hash(i + 1, 0, j + 1, salt));
    }

    /** 群れになる選び方: 1マスごとの乱数に大きな雑音を混ぜる */
    static BlockState mix(States s, int x, int y, int z) {
        return s.pick(Math.min(0.9999, hash(x, y, z, 3) * 0.55 + noise(x * 0.23, z * 0.23, 5) * 0.45));
    }

    static boolean plantLike(BlockState s) {
        return s.isAir() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(Blocks.SNOW) || s.is(Blocks.BAMBOO) || s.is(Blocks.CACTUS)
            || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON)
            || s.is(Blocks.BEE_NEST) || s.getFluidState().isEmpty() && !s.blocksMotion();
    }

    /** 木や草を除いた、自然の一番上の固い地面 */
    static int ground(LevelAccessor level, int x, int z, BlockPos.MutableBlockPos m) {
        int y = level.getHeight(level instanceof WorldGenRegion ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
        int min = level.getMinBuildHeight();
        while (y > min) {
            BlockState s = level.getBlockState(m.set(x, y, z));
            if (!plantLike(s) && s.getFluidState().isEmpty()) {
                break;
            }
            y--;
        }
        return y;
    }

    /** 木の葉まで含めた一番上。生成用の高さの表は、出来上がったチャンク(/place)には無い */
    static int top(LevelAccessor level, int x, int z) {
        return level.getHeight(level instanceof WorldGenRegion ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.WORLD_SURFACE, x, z);
    }

    static boolean soil(BlockState s) { return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM); }

    static void set(WorldGenLevel level, BlockPos p, BlockState s) { level.setBlock(p, s, FLAGS); }
}
