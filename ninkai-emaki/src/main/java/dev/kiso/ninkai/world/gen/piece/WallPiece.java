package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.data.Rect;
import dev.kiso.ninkai.world.data.Settlement;
import dev.kiso.ninkai.world.gen.Placement;
import dev.kiso.ninkai.world.gen.SitePlan;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** 塀の1続き。幅1の断面を地形の段に合わせて並べる */
public final class WallPiece extends StructurePiece {
    private final int x, z, every;
    private final Direction along, out;
    private final int[] levels;
    private final ResourceLocation slice, settlement;
    private final String post;

    public WallPiece(SitePlan.WallRun w, Settlement.Perimeter cfg, SitePlan p, ResourceLocation settlement) {
        super(WorldInit.WALL_PIECE.get(), 0, box(w, p.building(cfg.slice())));
        this.x = w.x();
        this.z = w.z();
        this.along = w.dir();
        this.out = w.out();
        this.levels = w.levels();
        this.every = cfg.every();
        this.slice = cfg.slice();
        this.post = cfg.post().map(ResourceLocation::toString).orElse("");
        this.settlement = settlement;
    }

    private static BoundingBox box(SitePlan.WallRun w, Building b) {
        int n = w.levels().length - 1, lo = Arrays.stream(w.levels()).min().orElse(0), hi = Arrays.stream(w.levels()).max().orElse(0), d = b.size().getZ() + 1;
        Rect r = Rect.of(w.x(), w.z(), w.x() + w.dir().getStepX() * n, w.z() + w.dir().getStepZ() * n).grow(d);
        return new BoundingBox(r.x0(), lo - 14, r.z0(), r.x1(), hi + b.size().getY() + 2, r.z1());
    }

    public WallPiece(StructurePieceSerializationContext ctx, CompoundTag t) {
        super(WorldInit.WALL_PIECE.get(), t);
        x = t.getInt("x");
        z = t.getInt("z");
        every = t.getInt("every");
        along = Direction.from2DDataValue(t.getInt("along"));
        out = Direction.from2DDataValue(t.getInt("out"));
        levels = t.getIntArray("levels");
        slice = ResourceLocation.parse(t.getString("slice"));
        post = t.getString("post");
        settlement = ResourceLocation.parse(t.getString("s"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag t) {
        t.putInt("x", x);
        t.putInt("z", z);
        t.putInt("every", every);
        t.putInt("along", along.get2DDataValue());
        t.putInt("out", out.get2DDataValue());
        t.putIntArray("levels", levels);
        t.putString("slice", slice.toString());
        t.putString("post", post);
        t.putString("s", settlement.toString());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        Registry<Building> reg = level.registryAccess().registryOrThrow(Building.REGISTRY);
        StructureTemplateManager tm = level.getLevel().getStructureManager();
        Building s = reg.get(slice), q = post.isEmpty() ? null : reg.get(ResourceLocation.parse(post));
        if (s == null) {
            return;
        }
        for (int i = 0; i < levels.length; i++) {
            // 段が変わる所と両端は必ず柱
            boolean pillar = q != null && (i == 0 || i == levels.length - 1 || i % every == 0 || levels[i] != levels[i - 1]);
            Building b = pillar ? q : s;
            int px = x + along.getStepX() * i, pz = z + along.getStepZ() * i;
            if (px + 4 < box.minX() || px - 4 > box.maxX() || pz + 4 < box.minZ() || pz - 4 > box.maxZ()) {
                continue;
            }
            int d = b.lot().depth() - 1;
            Rect r = Rect.of(px, pz, px - out.getStepX() * d, pz - out.getStepZ() * d);
            BuildingPiece.place(level, Placement.at(pillar ? ResourceLocation.parse(post) : slice, b, out, false, r.x0(), r.z0(), levels[i], Map.of(), "wall"), settlement, tm, box);
        }
    }
}
