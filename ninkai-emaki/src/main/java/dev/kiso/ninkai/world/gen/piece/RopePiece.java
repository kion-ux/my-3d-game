package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.block.RopeHookBlock;
import dev.kiso.ninkai.world.block.RopeHookBlockEntity;
import dev.kiso.ninkai.world.gen.SitePlan;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.Vec3;

/** 提灯の綱。両端に鉤を置き、灯りの位置に見えない光源を並べる */
public final class RopePiece extends StructurePiece {
    private final BlockPos a, b;
    private final String style;

    public RopePiece(SitePlan.Rope r) {
        super(WorldInit.ROPE_PIECE.get(), 0, BoundingBox.fromCorners(r.a(), r.b()).inflatedBy(1, 6, 1));
        this.a = r.a();
        this.b = r.b();
        this.style = r.style();
    }

    public RopePiece(StructurePieceSerializationContext ctx, CompoundTag t) {
        super(WorldInit.ROPE_PIECE.get(), t);
        a = BlockPos.of(t.getLong("a"));
        b = BlockPos.of(t.getLong("b"));
        style = t.getString("style");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag t) {
        t.putLong("a", a.asLong());
        t.putLong("b", b.asLong());
        t.putString("style", style);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        hook(level, box, a, b, true);
        hook(level, box, b, a, false);
        int n = RopeHookBlockEntity.lamps(a, b);
        for (int i = 0; i < n; i++) {
            Vec3 q = RopeHookBlockEntity.point(Vec3.atCenterOf(a), Vec3.atCenterOf(b), (i + 0.5) / n);
            BlockPos p = BlockPos.containing(q.x, q.y - 0.7, q.z);
            if (i % 2 == 0 && box.isInside(p) && level.isEmptyBlock(p)) {
                Worldgen.set(level, p, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13));
            }
        }
    }

    private void hook(WorldGenLevel level, BoundingBox box, BlockPos at, BlockPos to, boolean owner) {
        if (!box.isInside(at) || !level.isEmptyBlock(at) && !level.getBlockState(at).is(Blocks.LIGHT)) {
            return;
        }
        Worldgen.set(level, at, WorldInit.ROPE_HOOK.get().defaultBlockState().setValue(RopeHookBlock.STYLE, RopeHookBlock.Style.byName(style)));
        if (owner && level.getBlockEntity(at) instanceof RopeHookBlockEntity be) {
            be.link(to);
        }
    }
}
