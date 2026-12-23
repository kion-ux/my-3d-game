package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.Settlement;
import dev.kiso.ninkai.world.data.States;
import dev.kiso.ninkai.world.gen.SiteGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * 1チャンク分の地面。計画した高さへ盛り/掘りし、舗装・石垣・石段・柵・草花を置く。
 * 縁(重み<15)は実際の地形の高さと混ぜるので、境目に段ができない。
 */
public final class GroundPiece extends StructurePiece {
    private static final int W = 18;
    private static final BooleanProperty[] SIDES = {BlockStateProperties.SOUTH, BlockStateProperties.WEST, BlockStateProperties.NORTH, BlockStateProperties.EAST};
    private final ResourceLocation settlement;
    private final List<String> mats;
    /** 周囲1マスを含む 18×18。並びは x*18+z */
    private final int[] cells;
    private final int cx, cz;

    private GroundPiece(ResourceLocation settlement, List<String> mats, int[] cells, int cx, int cz, int lo, int hi) {
        super(WorldInit.GROUND_PIECE.get(), 0, new BoundingBox(cx << 4, lo, cz << 4, (cx << 4) + 15, hi, (cz << 4) + 15));
        this.settlement = settlement;
        this.mats = mats;
        this.cells = cells;
        this.cx = cx;
        this.cz = cz;
    }

    public GroundPiece(StructurePieceSerializationContext ctx, CompoundTag t) {
        super(WorldInit.GROUND_PIECE.get(), t);
        this.settlement = ResourceLocation.parse(t.getString("settlement"));
        this.mats = new ArrayList<>();
        ListTag l = t.getList("mats", 8);
        for (int i = 0; i < l.size(); i++) {
            mats.add(l.getString(i));
        }
        this.cells = t.getIntArray("cells");
        this.cx = boundingBox.minX() >> 4;
        this.cz = boundingBox.minZ() >> 4;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag t) {
        t.putString("settlement", settlement.toString());
        ListTag l = new ListTag();
        mats.forEach(m -> l.add(StringTag.valueOf(m)));
        t.put("mats", l);
        t.putIntArray("cells", cells);
    }

    /** 計画の格子から、触るマスのあるチャンクだけを切り出す */
    public static List<GroundPiece> cut(ResourceLocation id, SiteGrid g) {
        List<GroundPiece> out = new ArrayList<>();
        for (int cx = g.x0 >> 4; cx <= g.x0 + g.n - 1 >> 4; cx++) {
            for (int cz = g.z0 >> 4; cz <= g.z0 + g.n - 1 >> 4; cz++) {
                int[] c = new int[W * W];
                boolean any = false;
                int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                for (int i = 0; i < W; i++) {
                    for (int j = 0; j < W; j++) {
                        int x = (cx << 4) + i - 1, z = (cz << 4) + j - 1;
                        if (!g.in(x, z)) {
                            continue;
                        }
                        int k = g.at(x, z);
                        c[i * W + j] = Cells.pack(g.top[k], g.mat[k], g.weight[k], g.flag[k], g.dec[k]);
                        if (i > 0 && j > 0 && i < W - 1 && j < W - 1 && (g.weight[k] > 0 || g.flag[k] != 0)) {
                            any = true;
                            lo = Math.min(lo, Math.min(g.top[k], g.nat[k]));
                            hi = Math.max(hi, Math.max(g.top[k], g.nat[k]));
                        }
                    }
                }
                if (any) {
                    out.add(new GroundPiece(id, g.mats, c, cx, cz, lo - 6, hi + 12));
                }
            }
        }
        return out;
    }

    /** 自然の草木をここに生やしてよいか(座標は世界座標、同じチャンクのみ) */
    public boolean blocks(BlockPos p) {
        if (p.getX() >> 4 != cx || p.getZ() >> 4 != cz) {
            return false;
        }
        int c = cells[((p.getX() & 15) + 1) * W + (p.getZ() & 15) + 1];
        return (Cells.flag(c) & SiteGrid.NOVEG) != 0 && p.getY() >= Cells.top(c) - 5;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        if (chunk.x != cx || chunk.z != cz) {
            return;
        }
        Settlement def = level.registryAccess().registryOrThrow(Settlement.REGISTRY).get(settlement);
        Map<String, States> table = def == null ? Map.of() : def.materials();
        States[] mat = new States[mats.size()];
        for (int i = 1; i < mat.length; i++) {
            mat[i] = table.getOrDefault(mats.get(i), DefaultMaterials.get(mats.get(i)));
        }
        States wall = table.getOrDefault("wall", DefaultMaterials.get("wall")), stair = table.getOrDefault("stair", DefaultMaterials.get("stair")),
            rail = table.getOrDefault("rail", DefaultMaterials.get("rail"));

        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int[] was = new int[W * W], now = new int[W * W];
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                int k = i * W + j, c = cells[k], w = Cells.weight(c);
                int a = Worldgen.ground(level, (cx << 4) + i - 1, (cz << 4) + j - 1, m);
                was[k] = a;
                now[k] = w == 0 || (Cells.flag(c) & SiteGrid.KEEP) != 0 ? a : Math.round(a + (Cells.top(c) - a) * w / 15F);
            }
        }
        for (int i = 1; i < W - 1; i++) {
            for (int j = 1; j < W - 1; j++) {
                int k = i * W + j, c = cells[k];
                if (Cells.weight(c) == 0 && Cells.flag(c) == 0) {
                    continue;
                }
                column(level, m, (cx << 4) + i - 1, (cz << 4) + j - 1, k, c, was[k], now, mat, wall, stair, rail);
            }
        }
        if (def != null && !def.cover().isEmpty()) {
            cover(level, m, now, def.cover());
        }
    }

    private void column(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int k, int c, int a, int[] now, States[] mat, States wall, States stair, States rail) {
        int y = now[k], flag = Cells.flag(c), min = Integer.MAX_VALUE;
        if ((flag & SiteGrid.KEEP) != 0) {
            return;
        }
        BlockState surface = level.getBlockState(m.set(x, a, z)), under = level.getBlockState(m.set(x, a - 2, z));
        boolean soil = Worldgen.soil(surface);
        BlockState fill = soil ? Blocks.DIRT.defaultBlockState() : under.isAir() || !under.getFluidState().isEmpty() ? Blocks.STONE.defaultBlockState() : under;
        if (soil && surface.is(Blocks.DIRT) && y >= level.getSeaLevel()) {
            surface = Blocks.GRASS_BLOCK.defaultBlockState();
        }
        for (int d : new int[] {-1, 1, -W, W}) {
            min = Math.min(min, now[k + d]);
        }
        // 掘る / 木や岩を除く
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
        boolean clear = (flag & SiteGrid.CLEAR) != 0 && Cells.weight(c) == 15 || y != a;
        for (int yy = y + 1; yy <= Math.max(top, a); yy++) {
            BlockState s = level.getBlockState(m.set(x, yy, z));
            if (s.isAir()) {
                continue;
            }
            if (yy <= a || clear && Worldgen.plantLike(s)) {
                boolean flood = yy < level.getSeaLevel() && a < level.getSeaLevel() - 1;
                Worldgen.set(level, m, flood ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
        }
        // 盛る。洞穴の口も3段ぶんは塞いで、舗装の下が抜けないようにする
        for (int yy = y - 1; yy >= Math.min(a + 1, y - 4); yy--) {
            m.set(x, yy, z);
            if (yy > a || level.getBlockState(m).isAir() || Cells.weight(c) == 15 && !level.getBlockState(m).getFluidState().isEmpty()) {
                Worldgen.set(level, m, fill);
            }
        }
        int mi = Cells.mat(c);
        States ms = mi > 0 && mi < mat.length ? mat[mi] : null;
        m.set(x, y, z);
        if ((flag & SiteGrid.WATER) != 0) {
            Worldgen.set(level, m, Blocks.WATER.defaultBlockState());
            Worldgen.set(level, m.move(0, -1, 0), Blocks.WATER.defaultBlockState());
            Worldgen.set(level, m.move(0, -1, 0), Worldgen.mix(wall, x, y - 2, z));
            return;
        }
        if (ms != null) {
            Worldgen.set(level, m, Worldgen.mix(ms, x, y, z));
        } else if (y != a) {
            Worldgen.set(level, m, surface);
        }
        // 人の手の段差には石垣
        if ((flag & SiteGrid.BUILT) != 0 && min < y - (ms == null ? 0 : 1)) {
            for (int yy = y; yy > min; yy--) {
                Worldgen.set(level, m.set(x, yy, z), Worldgen.mix(wall, x, yy, z));
            }
        }
        int dec = Cells.dec(c);
        if (dec >= 1 && dec <= 4) {
            BlockState s = Worldgen.mix(stair, x, y, z);
            Direction d = Direction.from2DDataValue(dec - 1);
            if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
            }
            Worldgen.set(level, m.set(x, y + 1, z), s);
        } else if (dec == SiteGrid.DEC_RAIL) {
            BlockState s = rail.first();
            int[] nb = {1, -W, -1, W};
            for (int q = 0; q < 4; q++) {
                int o = k + nb[q];
                if (s.hasProperty(SIDES[q])) {
                    s = s.setValue(SIDES[q], Cells.dec(cells[o]) == SiteGrid.DEC_RAIL && now[o] == y);
                }
            }
            Worldgen.set(level, m.set(x, y + 1, z), s);
        }
    }

    private void cover(WorldGenLevel level, BlockPos.MutableBlockPos m, int[] now, List<Settlement.Cover> list) {
        for (int i = 1; i < W - 1; i++) {
            for (int j = 1; j < W - 1; j++) {
                int k = i * W + j;
                if ((Cells.flag(cells[k]) & SiteGrid.COVER) == 0) {
                    continue;
                }
                int x = (cx << 4) + i - 1, z = (cz << 4) + j - 1, y = now[k];
                if (!Worldgen.soil(level.getBlockState(m.set(x, y, z))) || !level.isEmptyBlock(m.set(x, y + 1, z))) {
                    continue;
                }
                int salt = 11;
                for (Settlement.Cover c : list) {
                    salt += 7;
                    double p = c.p();
                    if (c.patch() > 0) {
                        double n = Worldgen.noise(x / c.patch(), z / c.patch(), salt + 3);
                        p *= n > 0.62 ? 3 : n > 0.5 ? 0.6 : 0;
                    }
                    if (Worldgen.hash(x, 1, z, salt) >= p) {
                        continue;
                    }
                    BlockState s = c.plant().pick(Worldgen.hash(x, 2, z, salt));
                    BlockPos at = new BlockPos(x, y + 1, z);
                    if (s.canSurvive(level, at)) {
                        if (s.getBlock() instanceof DoublePlantBlock) {
                            DoublePlantBlock.placeAt(level, s, at, Worldgen.FLAGS);
                        } else {
                            Worldgen.set(level, at, s);
                        }
                        break;
                    }
                }
            }
        }
    }
}
