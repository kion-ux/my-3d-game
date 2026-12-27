package dev.kiso.ninkai.world.chikei;

import dev.kiso.ninkai.world.gen.SiteMask;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/** 忍びの国の飾り。1チャンクに1回: 大杉の並木、岩の松、崖の苔と根と蔦、崖の足元の礫、滝、高い峰の雪。ほかの世界では {@link Hitori} だけを、設定で許された時に呼ぶ。 */
public final class Kazari extends Feature<NoneFeatureConfiguration> {
    public Kazari() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        WorldGenLevel l = c.level();
        Land land = LandSculpt.of(l.getLevel().getChunkSource().randomState());
        int cx = c.origin().getX() >> 4, cz = c.origin().getZ() >> 4;
        if (land == null) return ChikeiConfig.hitori() && Hitori.place(l, cx, cz, c.random());
        RandomSource r = c.random();
        Ki ki = new Ki(l, r);
        for (Rows.Tree t : land.rows.in(cx, cz)) {
            BlockPos at = new BlockPos(t.x(), l.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, t.x(), t.z()), t.z());
            if (SiteMask.blocks(at) || !cedarLand(l, at) || crowded(l, at)) continue;
            ki.oosugi(at, t.high(), t.sacred());
        }
        Tile t = land.tile(cx, cz);
        if (t.plain) return true;
        woods(l, t, ki, r);
        cliffs(l, t, ki, r);
        falls(l, land, t, r);
        peaks(l, t);
        return true;
    }

    /** 山肌の杉林。濃い所と、開けた所を作る */
    private static void woods(WorldGenLevel l, Tile t, Ki ki, RandomSource r) {
        double thick = Nami.at(t.land.seed + 98, t.x0 + 8, t.z0 + 8, 74) + 0.46;
        int n = (int) (Nami.clamp(thick, 0.17, 0.9) * 13);
        for (int k = 0; k < n; k++) {
            int i = r.nextInt(256), x = t.x0 + (i & 15), z = t.z0 + (i >> 4);
            if (t.m[i] < 0.35F || t.high[i] > 188 || t.land.rows.near(x, z, 9)) continue; // 大杉の並木の間は、飛び抜けられるように空けておく
            if (t.valley(i) && r.nextInt(7) != 0) continue; // 谷底も、両岸の壁と流れが見通せるように
            BlockPos at = new BlockPos(x, l.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z), z);
            if (!SiteMask.blocks(at) && cedarLand(l, at) && !crowded(l, at)) ki.sugi(at);
        }
    }

    static boolean cedarLand(WorldGenLevel l, BlockPos at) {
        var b = l.getBiome(at);
        if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_JUNGLE) || b.is(BiomeTags.IS_BADLANDS) || b.is(BiomeTags.IS_SAVANNA) || b.is(BiomeTags.IS_BEACH)) return false;
        Biome v = b.value();
        return v.getBaseTemperature() < 1.2F && l.getFluidState(at).isEmpty();
    }

    /** 村などの敷地には植えない */
    static boolean crowded(WorldGenLevel l, BlockPos at) {
        if (!(l instanceof net.minecraft.server.level.WorldGenRegion region)) return false;
        var m = l.getLevel().structureManager().forWorldGenRegion(region);
        return m.getStructureWithPieceAt(at, StructureTags.VILLAGE).isValid();
    }

    // ------------------------------------------------------------ 崖

    private static void cliffs(WorldGenLevel l, Tile t, Ki ki, RandomSource r) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int n = 0; n < 72; n++) {
            int i = r.nextInt(256), x = t.x0 + (i & 15), z = t.z0 + (i >> 4);
            if (t.m[i] < 0.5F && t.rocks.length == 0) continue;
            int hi = l.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), lo = Math.max(62, t.floorOf(i));
            Biome b = l.getBiome(p.set(x, hi, z)).value();
            boolean warm = b.getBaseTemperature() > 0.15F, dry = b.getBaseTemperature() > 1.5F;
            if (dry) continue;
            boolean above = false; // 上のマスが空気か
            int shown = 0;
            for (int y = hi + 1; y >= lo && shown < 5; y--) {
                BlockState s = l.getBlockState(p.set(x, y, z));
                if (s.isAir()) {
                    if (!above && y < hi) { // 庇の裏
                        BlockState roof = l.getBlockState(p.set(x, y + 1, z));
                        if (roof.is(BlockTags.BASE_STONE_OVERWORLD) || roof.is(BlockTags.DIRT)) {
                            if (r.nextInt(6) == 0) set(l, p.set(x, y, z), Blocks.HANGING_ROOTS.defaultBlockState());
                            shown++;
                        }
                    }
                    // 面に沿う蔦
                    if (warm && r.nextInt(26) == 0) {
                        Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
                        if (l.getBlockState(p.set(x, y, z).move(d)).is(BlockTags.BASE_STONE_OVERWORLD)) ki.vine(new BlockPos(x, y, z), d, 2 + r.nextInt(7));
                    }
                    above = true;
                    continue;
                }
                if (above && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS)) {
                    shown++;
                    boolean rock = s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.COBBLESTONE);
                    int k = r.nextInt(12);
                    p.set(x, y + 1, z);
                    if (rock && warm) {
                        if (k < 5) moss(l, x, y, z, r);
                        else if (k < 7) set(l, p, Blocks.MOSS_CARPET.defaultBlockState());
                    } else if (s.is(BlockTags.DIRT) && warm && y > lo + 5 && y < hi - 2) {
                        set(l, p, (k < 5 ? Blocks.FERN : k < 9 ? Blocks.SHORT_GRASS : k < 10 ? Blocks.AZALEA : Blocks.MOSS_CARPET).defaultBlockState());
                    }
                    boolean rockTop = t.rocks.length > 0 && t.onRock(x, y, z);
                    if (rockTop ? r.nextInt(3) == 0 : y > lo + 8 && t.edge(i, y) && r.nextInt(9) == 0) ki.matsu(new BlockPos(x, y + 1, z));
                }
                above = false;
            }
            foot(l, t, i, x, z, r);
        }
    }

    private static void moss(WorldGenLevel l, int x, int y, int z, RandomSource r) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                if (i * j != 0 && r.nextBoolean()) continue;
                if (l.getBlockState(p.set(x + i, y, z + j)).is(BlockTags.BASE_STONE_OVERWORLD) && l.getBlockState(p.set(x + i, y + 1, z + j)).isAir()) {
                    set0(l, p.set(x + i, y, z + j), r.nextInt(4) == 0 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.MOSS_BLOCK.defaultBlockState());
                }
            }
        }
    }

    /** 崖の足元の礫と転石 */
    private static void foot(WorldGenLevel l, Tile t, int i, int x, int z, RandomSource r) {
        double d = t.wall(i);
        if (d < 0 || d > 5) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int y = t.floorOf(i);
        for (int k = y + 3; k > y - 3; k--) {
            BlockState s = l.getBlockState(p.set(x, k, z));
            if (s.isAir() || !s.is(BlockTags.DIRT)) continue;
            set0(l, p, (switch (r.nextInt(6)) {
                case 0, 1 -> Blocks.GRAVEL;
                case 2 -> Blocks.MOSSY_COBBLESTONE;
                case 3 -> Blocks.COARSE_DIRT;
                default -> Blocks.COBBLESTONE;
            }).defaultBlockState());
            if (d < 3.5 && r.nextInt(5) == 0) {
                BlockState rock = (r.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE).defaultBlockState();
                set(l, p.set(x, k + 1, z), rock);
                if (r.nextInt(3) == 0) set(l, p.set(x, k + 2, z), rock);
                set(l, p.set(x + 1, k + 1, z), rock);
            }
            return;
        }
    }

    private static void set(WorldGenLevel l, BlockPos p, BlockState s) {
        if (l.getBlockState(p).isAir() && s.canSurvive(l, p)) set0(l, p, s);
    }

    private static void set0(WorldGenLevel l, BlockPos p, BlockState s) {
        if (l.ensureCanWrite(p)) l.setBlock(p, s, 2 | 16);
    }

    // ------------------------------------------------------------ 滝

    /** 谷の縁から落ちる細い滝。縁に小さな溝を切り、源を置く */
    private static void falls(WorldGenLevel l, Land land, Tile t, RandomSource r) {
        for (Falls.Fall f : land.falls.in(t.x0 >> 4, t.z0 >> 4)) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            // 縁を谷へ向かって探す
            int lip = -1;
            for (int s = 0; s < 14 && lip < 0; s++) {
                int x = (int) Math.floor(f.x() - f.dx() * s), z = (int) Math.floor(f.z() - f.dz() * s);
                int here = l.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z), next = l.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, (int) Math.floor(x + 0.5 - f.dx() * 2), (int) Math.floor(z + 0.5 - f.dz() * 2));
                if (here - next > 12) lip = s;
            }
            if (lip < 0) continue;
            double lx = f.x() - f.dx() * lip, lz = f.z() - f.dz() * lip;
            int y = l.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, (int) Math.floor(lx), (int) Math.floor(lz)) - 1;
            if (SiteMask.blocks(p.set(lx, y, lz)) || l.getBiome(p).value().getBaseTemperature() < 0.15F || l.getBiome(p).value().getBaseTemperature() > 1.5F) continue;
            for (int s = 6; s >= -2; s--) {
                for (int w = -1; w <= f.wide(); w++) {
                    int x = (int) Math.floor(lx + f.dx() * s - f.dz() * w), z = (int) Math.floor(lz + f.dz() * s + f.dx() * w);
                    boolean bank = w < 0 || w >= f.wide() || s == 6;
                    for (int k = 4; k >= 1; k--) {
                        BlockState o = l.getBlockState(p.set(x, y + k, z));
                        if (!bank && !o.isAir() && !o.is(BlockTags.LOGS)) set0(l, p, Blocks.AIR.defaultBlockState());
                    }
                    if (s < 0) { // 縁の先は落ち口: 引っ掛かる出っ張りを落とす
                        if (!bank && l.getBlockState(p.set(x, y, z)).isSolid()) set0(l, p, Blocks.AIR.defaultBlockState());
                        continue;
                    }
                    if (bank) {
                        if (!l.getBlockState(p.set(x, y, z)).isSolid()) set0(l, p, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                    } else {
                        if (!l.getBlockState(p.set(x, y - 1, z)).isSolid()) set0(l, p, Blocks.STONE.defaultBlockState());
                        set0(l, p.set(x, y, z), Blocks.WATER.defaultBlockState());
                        l.scheduleTick(p.immutable(), Fluids.WATER, 0);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ 峰の雪

    private static void peaks(WorldGenLevel l, Tile t) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 256; i++) {
            if (t.high[i] < 182 || t.m[i] < 0.5F) continue;
            int x = t.x0 + (i & 15), z = t.z0 + (i >> 4);
            double line = 190 + 6 * Nami.at(t.land.seed + 97, x, z, 21);
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (y < line) continue;
            BlockState s = l.getBlockState(p.set(x, y - 1, z));
            if (s.is(BlockTags.DIRT) && y > line + 5) set0(l, p, Blocks.SNOW_BLOCK.defaultBlockState());
            int deep = (int) Nami.clamp(1 + (y - line) / 4, 1, 5);
            set(l, p.set(x, y, z), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, deep));
        }
    }
}
