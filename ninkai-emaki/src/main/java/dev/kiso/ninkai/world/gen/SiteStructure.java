package dev.kiso.ninkai.world.gen;

import dev.kiso.ninkai.world.Settlements;
import dev.kiso.ninkai.world.data.Settlement;
import dev.kiso.ninkai.world.gen.piece.BridgePiece;
import dev.kiso.ninkai.world.gen.piece.BuildingPiece;
import dev.kiso.ninkai.world.gen.piece.GroundPiece;
import dev.kiso.ninkai.world.gen.piece.InfoPiece;
import dev.kiso.ninkai.world.gen.piece.RopePiece;
import dev.kiso.ninkai.world.gen.piece.WallPiece;
import dev.kiso.ninkai.world.gen.piece.Worldgen;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * 地上の集落・名所の共通部分。
 *
 * <p>{@link #findGenerationPoint} は /locate でも大量に呼ばれるので、生物群系と粗い標高だけで合否を決める。
 * 重い町割りは、実際に建つと決まった時に {@code GenerationStub} の中で1回だけ行う。
 */
public abstract class SiteStructure extends Structure {
    protected SiteStructure(StructureSettings settings) {
        super(settings);
    }

    protected abstract Holder<Settlement> definition();

    /** 計画を立てる。置けなければ false */
    protected abstract boolean plan(SitePlan plan);

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        ChunkPos chunk = c.chunkPos();
        int x0 = chunk.getMiddleBlockX(), z0 = chunk.getMiddleBlockZ();
        if (!biomeOk(c, x0, z0)) {
            return Optional.empty();
        }
        Settlement def = definition().value();
        Settlement.Terrain t = def.terrain();
        HeightField hf = new HeightField(c.chunkGenerator(), c.heightAccessor(), c.randomState(), x0, z0, t.radius() + t.search() + 8);
        long t0 = System.nanoTime();
        BlockPos best = centre(hf, t, x0, z0);
        Worldgen.trace("候補 {} @ {} {} → {} 標高調べ{}点 {}ms", definition().getRegisteredName(), x0, z0, best == null ? "不可" : best.toShortString(), hf.samples(),
            (System.nanoTime() - t0) / 1_000_000);
        if (best == null || !biomeOk(c, best.getX(), best.getZ())) {
            return Optional.empty();
        }
        ResourceLocation id = definition().unwrapKey().map(k -> k.location()).orElse(null);
        if (id == null) {
            return Optional.empty();
        }
        return Optional.of(new GenerationStub(best, b -> build(c, def, id, hf, best, b)));
    }

    private static boolean biomeOk(GenerationContext c, int x, int z) {
        Holder<Biome> b = c.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(80), QuartPos.fromBlock(z), c.randomState().sampler());
        return c.validBiome().test(b);
    }

    /** 粗い格子で、平らで乾いた中心を探す。条件に合わなければ null */
    private static BlockPos centre(HeightField hf, Settlement.Terrain t, int x0, int z0) {
        int step = Math.max(8, t.radius() / 4 & ~3), n = t.radius() / step;
        double bestScore = 1e9;
        BlockPos best = null;
        int s = t.search();
        for (int ox : s > 0 ? new int[] {0, -s, s} : new int[] {0}) {
            for (int oz : s > 0 ? new int[] {0, -s, s} : new int[] {0}) {
                int cx = x0 + ox, cz = z0 + oz, wet = 0, count = 0;
                double[] h = new double[(2 * n + 1) * (2 * n + 1)];
                double near = 0, c = hf.height(cx, cz);
                for (int i = -n; i <= n; i++) {
                    for (int j = -n; j <= n; j++) {
                        if (i * i + j * j > n * n + 1) {
                            continue;
                        }
                        int x = cx + i * step, z = cz + j * step;
                        wet += hf.water(x, z) != HeightField.DRY ? 1 : 0;
                        h[count++] = hf.height(x, z);
                    }
                }
                for (int k = 0; k < 8; k++) {
                    near = Math.max(near, Math.abs(hf.height(cx + (int) (Math.cos(k * 0.785) * 12), cz + (int) (Math.sin(k * 0.785) * 12)) - c));
                }
                if (hf.water(cx, cz) != HeightField.DRY || wet > count * t.maxWater()) {
                    continue;
                }
                Arrays.sort(h, 0, count);
                double relief = h[count * 9 / 10] - h[count / 10];
                if (relief > t.maxRelief()) {
                    continue;
                }
                double score = relief + near * 3 + wet * 30.0 / count + (ox == 0 && oz == 0 ? 0 : 2);
                if (score < bestScore) {
                    bestScore = score;
                    best = new BlockPos(cx, (int) Math.round(c) + 1, cz);
                }
            }
        }
        return best;
    }

    private void build(GenerationContext c, Settlement def, ResourceLocation id, HeightField hf, BlockPos centre, StructurePiecesBuilder out) {
        long t0 = System.nanoTime();
        RandomSource rand = RandomSource.create(c.seed() ^ centre.asLong() * 0x9E3779B97F4A7C15L);
        SitePlan p = new SitePlan(id, def, c.registryAccess(), rand, hf, centre);
        if (!plan(p)) {
            return;
        }
        String name = def.info().names().get(rand.nextInt(def.info().names().size()));
        out.addPiece(new InfoPiece(p, name));
        GroundPiece.cut(id, p.grid).forEach(out::addPiece);
        p.bridges.forEach(b -> out.addPiece(new BridgePiece(b, id)));
        def.perimeter().ifPresent(cfg -> p.walls.forEach(w -> out.addPiece(new WallPiece(w, cfg, p, id))));
        p.placed.forEach(q -> out.addPiece(new BuildingPiece(q, id)));
        p.ropes.forEach(r -> out.addPiece(new RopePiece(r)));
        Worldgen.trace("{} @ {} {}: 建物{} 通り{} 塀{} 綱{} 標高調べ{}点 計画{}ms", id, centre.getX(), centre.getZ(), p.placed.size(), p.streets.size(),
            p.walls.size(), p.ropes.size(), hf.samples(), (System.nanoTime() - t0) / 1_000_000);
    }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, PiecesContainer pieces) {
        register(level, this, pieces);
    }

    /** 台帳へ登録する。生成スレッドから呼ばれるので、書き込みはサーバースレッドへ回す */
    static void register(WorldGenLevel level, Structure structure, PiecesContainer pieces) {
        for (StructurePiece p : pieces.pieces()) {
            if (p instanceof InfoPiece info) {
                if (info.claim()) {
                    var server = level.getLevel().getServer();
                    ResourceLocation sid = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(structure);
                    server.execute(() -> Settlements.get(level.getLevel()).add(info.record(sid)));
                }
                return;
            }
        }
    }
}
