package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.NpcSpawner;
import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.gen.Placement;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** 建物1棟。雛形を置き、色替え・柱の延長・戦利品・NPCの目印を処理する。 */
public final class BuildingPiece extends StructurePiece {
    private final ResourceLocation id;
    private final ResourceLocation settlement;
    private final Rotation rot;
    private final boolean mirror;
    private final int ox, oy, oz;
    private final Map<String, String> swap;

    public BuildingPiece(Placement p, ResourceLocation settlement) {
        super(WorldInit.BUILDING_PIECE.get(), 0, box(p));
        this.id = p.id();
        this.settlement = settlement;
        this.rot = p.rot();
        this.mirror = p.mirror();
        this.ox = p.ox();
        this.oy = p.oy();
        this.oz = p.oz();
        this.swap = p.swap();
    }

    private static BoundingBox box(Placement p) {
        var r = p.bounds();
        // 柱を下へ伸ばす分も含める
        int down = p.b().foundation() == Building.Foundation.NONE ? 0 : 24;
        return new BoundingBox(r.x0(), p.oy() - down, r.z0(), r.x1(), p.oy() + p.b().size().getY() - 1, r.z1());
    }

    public BuildingPiece(StructurePieceSerializationContext ctx, CompoundTag t) {
        super(WorldInit.BUILDING_PIECE.get(), t);
        id = ResourceLocation.parse(t.getString("b"));
        settlement = ResourceLocation.parse(t.getString("s"));
        rot = Rotation.values()[t.getByte("r")];
        mirror = t.getBoolean("m");
        ox = t.getInt("x");
        oy = t.getInt("y");
        oz = t.getInt("z");
        swap = new HashMap<>();
        CompoundTag w = t.getCompound("w");
        w.getAllKeys().forEach(k -> swap.put(k, w.getString(k)));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag t) {
        t.putString("b", id.toString());
        t.putString("s", settlement.toString());
        t.putByte("r", (byte) rot.ordinal());
        t.putBoolean("m", mirror);
        t.putInt("x", ox);
        t.putInt("y", oy);
        t.putInt("z", oz);
        if (!swap.isEmpty()) {
            CompoundTag w = new CompoundTag();
            swap.forEach(w::putString);
            t.put("w", w);
        }
    }

    public ResourceLocation buildingId() { return id; }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        Building b = level.registryAccess().registryOrThrow(Building.REGISTRY).get(id);
        if (b == null) {
            return;
        }
        Placement p = new Placement(id, b, rot, mirror, ox, oy, oz, swap, "");
        place(level, p, settlement, level.getLevel().getStructureManager(), box);
    }

    /** 雛形を box の中にだけ置く。塀の断面など、他のピースからも使う */
    static void place(WorldGenLevel level, Placement p, ResourceLocation settlement, StructureTemplateManager templates, BoundingBox box) {
        Building b = p.b();
        StructureTemplate tpl = templates.getOrCreate(b.template());
        List<StructureTemplate.StructureBlockInfo> blocks = Templates.blocks(tpl);
        IdentityHashMap<BlockState, BlockState> map = new IdentityHashMap<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean extend = b.foundation() != Building.Foundation.NONE;
        for (StructureTemplate.StructureBlockInfo info : blocks) {
            BlockPos q = info.pos();
            int x = p.wx(q.getX(), q.getZ()), z = p.wz(q.getX(), q.getZ()), y = p.oy() + q.getY();
            if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) {
                continue;
            }
            m.set(x, y, z);
            if (info.state().is(Blocks.STRUCTURE_BLOCK)) {
                level.setBlock(m, Blocks.AIR.defaultBlockState(), Worldgen.FLAGS);   // 立つ人が土に埋まらない
                marker(level, p, settlement, m.immutable(), info.nbt());
                continue;
            }
            BlockState s = map.computeIfAbsent(info.state(), k -> p.state(swapped(k, p.swap())));
            if (b.soft() && !level.isEmptyBlock(m) && !Worldgen.plantLike(level.getBlockState(m))) {
                continue;            // 枝葉は建物を壊さない
            }
            if (info.nbt() != null) {
                level.setBlock(m, Blocks.BARRIER.defaultBlockState(), 20);
            }
            if (!level.setBlock(m, s, Worldgen.FLAGS)) {
                continue;
            }
            if (info.nbt() != null) {
                BlockEntity be = level.getBlockEntity(m);
                if (be != null) {
                    CompoundTag tag = info.nbt().copy();
                    if (be instanceof RandomizableContainer) {
                        tag.putLong("LootTableSeed", (long) (Worldgen.hash(x, y, z, 91) * 0xFFFFFFL) << 20 ^ level.getSeed() ^ m.asLong());
                    }
                    be.loadWithComponents(tag, level.registryAccess());
                    be.setChanged();
                }
            }
            if (extend && q.getY() == 0 && !s.isAir() && s.getFluidState().isEmpty()) {
                foot(level, m, x, y - 1, z, s, b.foundation());
            }
        }
    }

    /** 最下段を地面まで伸ばす。地面の凹みや崖の上に建っても宙に浮かない */
    private static void foot(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int y, int z, BlockState s, Building.Foundation f) {
        int max = f == Building.Foundation.STILT ? 24 : 12;
        for (int i = 0; i < max; i++) {
            BlockState now = level.getBlockState(m.set(x, y - i, z));
            if (!Worldgen.plantLike(now) && now.getFluidState().isEmpty()) {
                return;
            }
            Worldgen.set(level, m, s);
        }
    }

    private static void marker(WorldGenLevel level, Placement p, ResourceLocation settlement, BlockPos at, CompoundTag nbt) {
        if (nbt == null) {
            return;
        }
        // 書式: 種類;鍵=値;鍵=値…
        String[] parts = nbt.getString("metadata").split(";");
        Map<String, String> data = new HashMap<>();
        for (int i = 1; i < parts.length; i++) {
            int eq = parts[i].indexOf('=');
            if (eq > 0) {
                data.put(parts[i].substring(0, eq), parts[i].substring(eq + 1));
            }
        }
        if (parts[0].equals("npc")) {
            Direction d = Direction.byName(data.getOrDefault("facing", "south"));
            NpcSpawner.dispatch(level, new NpcSpawner.Spot(data.getOrDefault("role", "villager"), at, p.dir(d == null ? Direction.SOUTH : d), data, p.id(), settlement));
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static BlockState swapped(BlockState s, Map<String, String> swap) {
        if (swap.isEmpty()) {
            return s;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        String path = id.toString();
        for (Map.Entry<String, String> e : swap.entrySet()) {
            if (path.contains(e.getKey())) {
                ResourceLocation to = ResourceLocation.tryParse(path.replace(e.getKey(), e.getValue()));
                Block nb = to == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(to);
                if (nb == Blocks.AIR) {
                    return s;
                }
                BlockState n = nb.defaultBlockState();
                for (Property q : s.getProperties()) {
                    if (n.hasProperty(q)) {
                        n = n.setValue(q, s.getValue(q));
                    }
                }
                return n;
            }
        }
        return s;
    }
}
