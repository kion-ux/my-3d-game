package dev.kiso.ninkai.world.chikei;

import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.world.gen.SiteMask;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * ふつうの世界への小さな足し物: 一本杉と立岩。遠くから見える目印で、糸の掛け所にもなる。およそ {@link #CELL} ブロック四方に多くて1つ。
 * バニラの飾りの乱数には触れないので、設定で切れば土地は元のまま。
 */
public final class Hitori {
    private static final int CELL = 336;
    private static final TagKey<Biome> LAND = TagKey.create(Registries.BIOME, NkId.of("landmarks"));
    private static final ConcurrentHashMap<Integer, Strata> STRATA = new ConcurrentHashMap<>();

    private Hitori() {}

    static boolean place(WorldGenLevel l, int cx, int cz, RandomSource r) {
        int seed = seed(l.getSeed()), ci = Math.floorDiv(cx << 4, CELL), cj = Math.floorDiv(cz << 4, CELL);
        BlockPos spot = spot(seed, ci, cj);
        if (spot == null || spot.getX() >> 4 != cx || spot.getZ() >> 4 != cz) return false;
        int x = spot.getX(), z = spot.getZ();
        BlockPos at = ground(l, x, z);
        if (at == null || !l.getBiome(at).is(LAND) || SiteMask.blocks(at) || Kazari.crowded(l, at)) return false;
        Ki ki = new Ki(l, r);
        if (cedar(seed, ci, cj)) return Kazari.cedarLand(l, at) && ki.oosugi(at, 27 + r.nextInt(9), r.nextInt(4) == 0);
        return crag(l, ki, at, seed, r);
    }

    private static int seed(long world) {
        return (int) (world ^ world >>> 32) + 7100;
    }

    /** この升目の置き場の候補。無ければ null */
    @Nullable
    private static BlockPos spot(int seed, int ci, int cj) {
        if (Nami.unit(seed + 2, ci, cj) > 0.7) return null;
        return new BlockPos(ci * CELL + (int) (Nami.unit(seed, ci, cj) * CELL), 0, cj * CELL + (int) (Nami.unit(seed + 1, ci, cj) * CELL));
    }

    private static boolean cedar(int seed, int ci, int cj) {
        return Nami.unit(seed + 3, ci, cj) < 0.6;
    }

    /** 半径 r の中の候補を、土地の種類で選んで並べる（開発用） */
    public static List<String> list(ServerLevel l, int r) {
        List<String> out = new ArrayList<>();
        int seed = seed(l.getSeed()), n = r / CELL;
        for (int j = -n; j <= n; j++) {
            for (int i = -n; i <= n; i++) {
                BlockPos s = spot(seed, i, j);
                if (s == null) continue;
                var b = l.getUncachedNoiseBiome(s.getX() >> 2, 24, s.getZ() >> 2);
                if (b.is(LAND)) out.add((cedar(seed, i, j) ? "一本杉 " : "立岩 ") + s.getX() + " " + s.getZ() + " " + b.unwrapKey().map(k -> k.location().getPath()).orElse("?"));
            }
        }
        return out;
    }

    /** 樹や草を除いた、土か岩の地面のすぐ上。水辺なら null */
    private static BlockPos ground(WorldGenLevel l, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, l.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
        for (int k = 0; k < 40; k++, p.move(0, -1, 0)) {
            BlockState s = l.getBlockState(p);
            if (!s.getFluidState().isEmpty()) return null;
            if (s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL) || s.is(Blocks.SNOW_BLOCK)) return p.above().immutable();
        }
        return null;
    }

    /** 立岩: 地層の見える楕円の岩。頭に松が一本 */
    private static boolean crag(WorldGenLevel l, Ki ki, BlockPos at, int seed, RandomSource r) {
        double a = 4.2 + r.nextDouble() * 2.4, b = a * (0.62 + r.nextDouble() * 0.25), turn = r.nextDouble() * Math.PI, lean = r.nextDouble() * 0.10;
        int high = 13 + r.nextInt(12), reach = (int) Math.ceil(a) + 3, low = at.getY();
        for (int i = -4; i <= 4; i += 4) {
            for (int j = -4; j <= 4; j += 4) {
                BlockPos g = ground(l, at.getX() + i, at.getZ() + j);
                if (g == null || Math.abs(g.getY() - at.getY()) > 8) return false;
                low = Math.min(low, g.getY());
            }
        }
        Strata strata = STRATA.computeIfAbsent(seed, Strata::new);
        double ca = Math.cos(turn), sa = Math.sin(turn);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int base = low - 4, top = at.getY() + high;
        BlockPos head = null;
        for (int i = -reach; i <= reach; i++) {
            for (int j = -reach; j <= reach; j++) {
                int x = at.getX() + i, z = at.getZ() + j;
                double rough = 0.9 * Nami.at(seed + 5, x, z, 6);
                int last = Integer.MIN_VALUE;
                for (int y = base; y <= top; y++) {
                    double t = Math.max(0, (y - low) / (double) (top - low)), wide = (1.08 - 0.52 * Math.pow(t, 1.7)) * (t > 0.86 ? Math.sqrt(Math.max(0, 1 - (t - 0.86) / 0.17)) : 1);
                    double dx = i - lean * (y - low) * ca, dz = j - lean * (y - low) * sa, u = (dx * ca + dz * sa) / a, v = (-dx * sa + dz * ca) / b;
                    double out = (strata.out(y) * 0.45 + rough) / a;
                    if (Math.sqrt(u * u + v * v) > wide + out) continue;
                    p.set(x, y, z);
                    if (l.getBlockState(p).is(BlockTags.FEATURES_CANNOT_REPLACE)) continue;
                    l.setBlock(p, strata.rock(y, Nami.hash(seed + 6, x * 31 + y, z), false), 2);
                    last = y;
                }
                if (last < at.getY() + high - 7) { // 段の上には苔と草
                    if (last > at.getY() && r.nextInt(3) == 0 && l.isEmptyBlock(p.set(x, last + 1, z))) l.setBlock(p, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                } else if (l.isEmptyBlock(p.set(x, last + 1, z))) {
                    l.setBlock(p.move(0, -1, 0), (r.nextInt(3) == 0 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState(), 2);
                    if (head == null || last > head.getY()) head = new BlockPos(x, last, z);
                }
            }
        }
        if (head != null) ki.matsu(head.above());
        // 足元に転がった岩
        for (int k = 2 + r.nextInt(4); k > 0; k--) {
            double turn2 = r.nextDouble() * 6.28, far = a + 1.5 + r.nextDouble() * 3;
            BlockPos g = ground(l, at.getX() + (int) (Math.cos(turn2) * far), at.getZ() + (int) (Math.sin(turn2) * far));
            if (g == null) continue;
            BlockState s = (r.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.ANDESITE).defaultBlockState();
            for (BlockPos q : BlockPos.betweenClosed(g.offset(0, -1, 0), g.offset(r.nextInt(2), r.nextInt(2), r.nextInt(2)))) if (l.getBlockState(q).canBeReplaced() || l.getBlockState(q).is(BlockTags.DIRT)) l.setBlock(q, s, 2);
        }
        return true;
    }
}
