package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.Rect;
import dev.kiso.ninkai.world.data.Settlement;
import dev.kiso.ninkai.world.data.States;
import dev.kiso.ninkai.world.gen.SitePlan;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * 通りが水を渡る所の反り橋。半ブロック刻みで弧を描き、橋脚を水底まで下ろす。
 * 長さは地形で決まるので、雛形ではなくその場で組む。
 */
public final class BridgePiece extends StructurePiece {
    private final int x, z, len, lo, hi, y0, y1;
    private final Direction dir;
    private final ResourceLocation settlement;

    public BridgePiece(SitePlan.Bridge b, ResourceLocation settlement) {
        super(WorldInit.BRIDGE_PIECE.get(), 0, box(b));
        this.x = b.x();
        this.z = b.z();
        this.dir = b.dir();
        this.len = b.len();
        this.lo = b.lo();
        this.hi = b.hi();
        this.y0 = b.y0();
        this.y1 = b.y1();
        this.settlement = settlement;
    }

    private static BoundingBox box(SitePlan.Bridge b) {
        Direction r = b.dir().getClockWise();
        int ex = b.x() + b.dir().getStepX() * (b.len() - 1), ez = b.z() + b.dir().getStepZ() * (b.len() - 1);
        Rect q = Rect.of(b.x() + r.getStepX() * b.lo(), b.z() + r.getStepZ() * b.lo(), ex + r.getStepX() * b.hi(), ez + r.getStepZ() * b.hi()).grow(2);
        return new BoundingBox(q.x0(), Math.min(b.y0(), b.y1()) - 24, q.z0(), q.x1(), Math.max(b.y0(), b.y1()) + 8, q.z1());
    }

    public BridgePiece(StructurePieceSerializationContext ctx, CompoundTag t) {
        super(WorldInit.BRIDGE_PIECE.get(), t);
        int[] a = t.getIntArray("a");
        x = a[0];
        z = a[1];
        len = a[2];
        lo = a[3];
        hi = a[4];
        y0 = a[5];
        y1 = a[6];
        dir = Direction.from2DDataValue(a[7]);
        settlement = ResourceLocation.parse(t.getString("s"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag t) {
        t.putIntArray("a", new int[] {x, z, len, lo, hi, y0, y1, dir.get2DDataValue()});
        t.putString("s", settlement.toString());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        Settlement def = level.registryAccess().registryOrThrow(Settlement.REGISTRY).get(settlement);
        Map<String, States> m = def == null ? Map.of() : def.materials();
        BlockState deck = get(m, "bridge_deck"), slab = get(m, "bridge_slab"), beam = get(m, "bridge_beam"), post = get(m, "bridge_post"), rail = get(m, "bridge_rail");
        Direction r = dir.getClockWise();
        double rise = Math.clamp(len / 7.0, 0.5, 3.0);
        int[] half = new int[len + 2];
        for (int s = -1; s <= len; s++) {
            double f = (s + 1.0) / (len + 1);
            half[s + 1] = (int) Math.round(2 * (y0 + 1 + (y1 - y0) * f + Math.sin(Math.PI * f) * rise));     // 歩く面の高さ(半ブロック単位)
        }
        for (int s = 0; s < len; s++) {
            int h = half[s + 1], y = Math.floorDiv(h - 1, 2);
            boolean low = Math.floorMod(h, 2) == 1;
            for (int t = lo - 1; t <= hi + 1; t++) {
                BlockPos p = new BlockPos(x + dir.getStepX() * s + r.getStepX() * t, y, z + dir.getStepZ() * s + r.getStepZ() * t);
                if (!box.isInside(p)) {
                    continue;
                }
                boolean edge = t == lo - 1 || t == hi + 1;
                for (int k = 1; k < 4; k++) {
                    if (!level.isEmptyBlock(p.above(k)) && Worldgen.plantLike(level.getBlockState(p.above(k)))) {
                        Worldgen.set(level, p.above(k), Blocks.AIR.defaultBlockState());
                    }
                }
                if (edge) {
                    BlockState b = beam.hasProperty(BlockStateProperties.AXIS) ? beam.setValue(BlockStateProperties.AXIS, dir.getAxis()) : beam;
                    Worldgen.set(level, p, b);
                    boolean pillar = s % 4 == 0 || s == len - 1;
                    BlockState q = rail;
                    if (rail.hasProperty(BlockStateProperties.NORTH)) {
                        boolean a = s > 0 && Math.floorDiv(half[s] - 1, 2) == y, c = s < len - 1 && Math.floorDiv(half[s + 2] - 1, 2) == y;
                        q = side(side(rail, dir, c), dir.getOpposite(), a);
                    }
                    Worldgen.set(level, p.above(), pillar ? post : q);
                    if (pillar) {
                        for (int k = 1; k < 24; k++) {
                            BlockPos f = p.below(k);
                            BlockState now = level.getBlockState(f);
                            if (!Worldgen.plantLike(now) && now.getFluidState().isEmpty()) {
                                break;
                            }
                            Worldgen.set(level, f, post);
                        }
                    }
                } else {
                    Worldgen.set(level, p, low ? slab.hasProperty(BlockStateProperties.SLAB_TYPE) ? slab.setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM) : slab : deck);
                }
            }
        }
    }

    private static BlockState side(BlockState s, Direction d, boolean on) {
        var p = net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(d);
        return s.hasProperty(p) ? s.setValue(p, on) : s;
    }

    private static BlockState get(Map<String, States> m, String k) { return m.getOrDefault(k, DefaultMaterials.get(k)).first(); }
}
