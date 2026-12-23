package dev.kiso.ninkai.world.gen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.data.IRange;
import dev.kiso.ninkai.world.data.Rect;
import dev.kiso.ninkai.world.data.Settlement;
import dev.kiso.ninkai.world.data.Underground;
import dev.kiso.ninkai.world.gen.piece.BuildingPiece;
import dev.kiso.ninkai.world.gen.piece.GroundPiece;
import dev.kiso.ninkai.world.gen.piece.InfoPiece;
import dev.kiso.ninkai.world.gen.piece.TunnelPiece;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.resources.RegistryFileCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * 地下の巣・巻物庫。地上の入口 → 螺旋階段の坑 → 格子の上を曲がりながら続く部屋 → 奥の間。
 * 部屋は南向きに作り、入口が手前の部屋を向くよう回す。通路は壁を2マス貫いて部屋へ届く。
 */
public final class UndergroundStructure extends net.minecraft.world.level.levelgen.structure.Structure {
    public static final MapCodec<UndergroundStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        settingsCodec(i), RegistryFileCodec.create(Underground.REGISTRY, Underground.CODEC, false).fieldOf("underground").forGetter(s -> s.def)
    ).apply(i, UndergroundStructure::new));

    private final Holder<Underground> def;

    public UndergroundStructure(StructureSettings settings, Holder<Underground> def) {
        super(settings);
        this.def = def;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int x = c.chunkPos().getMiddleBlockX(), z = c.chunkPos().getMiddleBlockZ();
        if (!c.validBiome().test(c.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(64), QuartPos.fromBlock(z), c.randomState().sampler()))) {
            return Optional.empty();
        }
        HeightField hf = new HeightField(c.chunkGenerator(), c.heightAccessor(), c.randomState(), x, z, 32);
        double lo = 1e9, hi = -1e9;
        for (int dx = -8; dx <= 8; dx += 8) {
            for (int dz = -8; dz <= 8; dz += 8) {
                if (hf.water(x + dx, z + dz) != HeightField.DRY) {
                    return Optional.empty();
                }
                lo = Math.min(lo, hf.height(x + dx, z + dz));
                hi = Math.max(hi, hf.height(x + dx, z + dz));
            }
        }
        ResourceLocation id = def.unwrapKey().map(k -> k.location()).orElse(null);
        if (hi - lo > 7 || id == null) {
            return Optional.empty();
        }
        int y = (int) Math.round(hf.height(x, z));
        // 生物群系は構造物の位置(地上)で判定される。地下にするとディープダーク等に引っかかる
        return Optional.of(new GenerationStub(new BlockPos(x, y + 1, z), b -> build(c, id, hf, x, y, z, b)));
    }

    private void build(GenerationContext c, ResourceLocation id, HeightField hf, int x, int y, int z, StructurePiecesBuilder out) {
        Underground u = def.value();
        RandomSource rand = RandomSource.create(c.seed() ^ BlockPos.asLong(x, y, z) * 0x9E3779B97F4A7C15L);
        Registry<Building> reg = c.registryAccess().registryOrThrow(Building.REGISTRY);
        int floor = Math.max(y - u.depth().pick(rand), c.heightAccessor().getMinBuildHeight() + 12);
        Map<String, BlockPos> points = new HashMap<>();
        points.put("gate", new BlockPos(x, y + 1, z));

        List<BuildingPiece> rooms = new ArrayList<>();
        List<TunnelPiece> tunnels = new ArrayList<>();
        Settlement site = new Settlement(u.info(), new Settlement.Terrain(20, 0, 20, 0, 4, 6, 8),
            new Settlement.Layout("single", street(), street(), new IRange(0, 0), false, Optional.empty(), Optional.empty(), List.of()),
            u.materials(), List.of(), List.of(), Optional.empty(), Optional.empty(), Map.of(), List.of());
        SitePlan p = new SitePlan(id, site, c.registryAccess(), rand, hf, new BlockPos(x, y + 1, z));
        if (!u.entrance().isEmpty()) {
            ResourceLocation rl = p.any(u.entrance());
            Building b = p.building(rl);
            Direction front = Direction.from2DDataValue(rand.nextInt(4));
            Placement q = Placement.centered(rl, b, front, false, x, z, y, Map.of(), "entrance");
            p.put(q.withGround(p.grid.survey(q.lot())[2]));
            p.grid.relax(8);
            y = p.placed.getFirst().floor() - 1;
        }
        tunnels.add(TunnelPiece.shaft(id, x, z, floor, y));

        // 部屋の並び: 同じ向きへ続けて曲がり過ぎず、来た道へ戻らない
        int n = Math.max(1, u.count().pick(rand)), cell = u.cell(), gx = 0, gz = 0;
        Set<Long> seen = new HashSet<>();
        seen.add(0L);
        Direction d = Direction.from2DDataValue(rand.nextInt(4));
        Rect prev = new Rect(x - 3, z - 3, x + 3, z + 3);
        int px = x, pz = z, py = floor;
        for (int i = 0; i < n; i++) {
            for (int t = 0; t < 8; t++) {
                Direction e = t == 0 && rand.nextInt(3) > 0 ? d : rand.nextBoolean() ? d.getClockWise() : d.getCounterClockWise();
                if (Math.abs(gx + e.getStepX()) * cell < 104 && Math.abs(gz + e.getStepZ()) * cell < 104 && !seen.contains(ChunkPos.asLong(gx + e.getStepX(), gz + e.getStepZ()))) {
                    d = e;
                    break;
                }
            }
            gx += d.getStepX();
            gz += d.getStepZ();
            seen.add(ChunkPos.asLong(gx, gz));
            boolean last = i == n - 1;
            ResourceLocation rl = last ? u.finale().get(rand.nextInt(u.finale().size())) : u.rooms().get((i + (int) (x & 7)) % u.rooms().size());
            Building b = reg.get(rl);
            if (b == null) {
                throw new IllegalStateException("部屋が見つからない: " + rl);
            }
            int cx = x + gx * cell, cz = z + gz * cell, cy = Math.max(py - rand.nextInt(4), c.heightAccessor().getMinBuildHeight() + 12);
            Placement q = Placement.centered(rl, b, d.getOpposite(), rand.nextBoolean(), cx, cz, cy, Map.of(), "room");
            rooms.add(new BuildingPiece(q, id));
            Rect r = q.lot();
            boolean ax = d.getAxis() == Direction.Axis.X;
            // 前の部屋の縁の2マス内側 → 次の部屋の縁の2マス内側
            int a0 = ax ? (d.getStepX() > 0 ? prev.x1() - 1 : prev.x0() + 1) : (d.getStepZ() > 0 ? prev.z1() - 1 : prev.z0() + 1);
            int a1 = ax ? (d.getStepX() > 0 ? r.x0() + 1 : r.x1() - 1) : (d.getStepZ() > 0 ? r.z0() + 1 : r.z1() - 1);
            tunnels.add(TunnelPiece.tunnel(id, ax ? a0 : px, ax ? pz : a0, ax ? a1 : cx, ax ? cz : a1, py, cy, u.tunnel()));
            points.put(last ? "finale" : "room" + (i + 1), new BlockPos(cx, cy + 1, cz));
            prev = r;
            px = cx;
            pz = cz;
            py = cy;
        }
        String name = u.info().names().get(rand.nextInt(u.info().names().size()));
        out.addPiece(new InfoPiece(id, u.info(), name, new BlockPos(x, floor + 1, z), cell * 2, points));
        GroundPiece.cut(id, p.grid).forEach(out::addPiece);
        rooms.forEach(out::addPiece);
        tunnels.forEach(out::addPiece);
        p.placed.forEach(q -> out.addPiece(new BuildingPiece(q, id)));
        tunnels.stream().filter(TunnelPiece::isShaft).forEach(t -> out.addPiece(t.mouth()));
    }

    private static Settlement.Street street() { return new Settlement.Street(3, new IRange(0, 0), new IRange(0, 0), 4, List.of()); }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, PiecesContainer pieces) {
        SiteStructure.register(level, this, pieces);
    }

    @Override
    public StructureType<?> type() { return WorldInit.UNDERGROUND.get(); }
}
