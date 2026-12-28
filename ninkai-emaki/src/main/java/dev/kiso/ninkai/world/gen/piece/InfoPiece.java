package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.SettlementRecord;
import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.Basho;
import dev.kiso.ninkai.world.data.Settlement;
import dev.kiso.ninkai.world.gen.SitePlan;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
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

/** ブロックを置かない名札。集落の名前・中心・範囲・主な地点・人の居場所を運び、最初に置かれた時に台帳へ載せる */
public final class InfoPiece extends StructurePiece {
    private final CompoundTag data;
    private final AtomicBoolean claimed = new AtomicBoolean();

    public InfoPiece(SitePlan p, String name) {
        this(p.id, p.def.info(), name, p.centre, p.def.terrain().radius(), p.points);
        data.put("basho", Basho.save(p.basho));
    }

    public InfoPiece(ResourceLocation id, Settlement.Info info, String name, BlockPos centre, int radius, Map<String, BlockPos> points) {
        super(WorldInit.INFO_PIECE.get(), 0, new BoundingBox(centre));
        data = new CompoundTag();
        data.putString("id", id.toString());
        data.putString("kind", info.kind());
        data.putString("name", name);
        data.putString("village", info.village().orElse(""));
        data.putBoolean("guard", info.guard());
        data.putInt("radius", radius);
        data.putLong("centre", centre.asLong());
        CompoundTag q = new CompoundTag();
        points.forEach((k, v) -> q.putLong(k, v.asLong()));
        data.put("points", q);
    }

    public InfoPiece(StructurePieceSerializationContext ctx, CompoundTag t) {
        super(WorldInit.INFO_PIECE.get(), t);
        data = t.getCompound("info");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag t) { t.put("info", data); }

    /** 最初の1回だけ true(読み込みのたびに1回。台帳側も重複を弾く) */
    public boolean claim() { return claimed.compareAndSet(false, true); }

    public SettlementRecord record(ResourceLocation structure) {
        Map<String, BlockPos> points = new LinkedHashMap<>();
        CompoundTag q = data.getCompound("points");
        q.getAllKeys().forEach(k -> points.put(k, BlockPos.of(q.getLong(k))));
        return new SettlementRecord(structure, ResourceLocation.parse(data.getString("id")), data.getString("kind"), data.getString("name"), data.getString("village"),
            BlockPos.of(data.getLong("centre")), data.getInt("radius"), data.getBoolean("guard"), points, Basho.load(data, "basho"));
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {}
}
