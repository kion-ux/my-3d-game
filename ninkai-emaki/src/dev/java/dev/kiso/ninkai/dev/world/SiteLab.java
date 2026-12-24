package dev.kiso.ninkai.dev.world;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.world.SettlementRecord;
import dev.kiso.ninkai.world.Settlements;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

/**
 * 画面なしの専用サーバーで集落を建て、区画をファイルへ写し取る。絵は tools/build/lab.py が scene.py で描く(何枚でも、実機の枠を使わない)。
 * 台本(-Dninkai.lab): {@code place 構造物 x z 名前 [半径]} / {@code locate 構造物 名前 [半径]} / {@code flat 構造物 x z 名前}
 */
@Mod(value = "ninkai_dev", dist = Dist.DEDICATED_SERVER)
public final class SiteLab {
    private static final Logger LOG = LogUtils.getLogger();

    public SiteLab(IEventBus modBus) {
        String script = System.getProperty("ninkai.lab");
        if (script == null) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
            try {
                for (String line : Files.readAllLines(Path.of(script))) {
                    if (!line.isBlank() && !line.startsWith("#")) {
                        run(e.getServer(), line.trim().split("\\s+"));
                    }
                }
            } catch (Exception x) {
                LOG.error("[LAB] 失敗", x);
            }
            e.getServer().halt(false);
        });
    }

    private static void run(MinecraftServer server, String[] a) throws IOException {
        ServerLevel level = server.overworld();
        Path out = Path.of(System.getProperty("ninkai.out", "."));
        switch (a[0]) {
            case "place" -> place(level, a[1], new BlockPos(Integer.parseInt(a[2]), 0, Integer.parseInt(a[3])), out.resolve(a[4]), a.length > 5 ? Integer.parseInt(a[5]) : 0);
            case "locate" -> locate(level, a[1], out.resolve(a[2]), a.length > 3 ? Integer.parseInt(a[3]) : 0);
            case "cmd" -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length)));
            default -> LOG.warn("[LAB] 不明な命令 {}", a[0]);
        }
    }

    private static Holder.Reference<Structure> structure(ServerLevel level, String id) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.parse(id)));
    }

    /** /place と同じ手順。周りのチャンクを先に作っておく */
    private static void place(ServerLevel level, String id, BlockPos at, Path file, int radius) throws IOException {
        var gen = level.getChunkSource().getGenerator();
        long t0 = System.nanoTime();
        StructureStart start = structure(level, id).value().generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
            level.getStructureManager(), level.getSeed(), new ChunkPos(at), 0, level, b -> true);
        long t1 = System.nanoTime();
        if (!start.isValid()) {
            LOG.info("[LAB] {} は {} に建てられない ({}ms)", id, at.toShortString(), (t1 - t0) / 1_000_000);
            return;
        }
        BoundingBox b = start.getBoundingBox();
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(b.minX() >> 4, b.minZ() >> 4), new ChunkPos(b.maxX() >> 4, b.maxZ() >> 4)).toList();
        chunks.forEach(c -> level.getChunk(c.x, c.z));
        long t2 = System.nanoTime(), worst = 0;
        for (ChunkPos c : chunks) {
            long t = System.nanoTime();
            start.placeInChunk(level, level.structureManager(), gen, level.getRandom(),
                new BoundingBox(c.getMinBlockX(), level.getMinBuildHeight(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxBuildHeight(), c.getMaxBlockZ()), c);
            worst = Math.max(worst, System.nanoTime() - t);
        }
        LOG.info("[LAB] {} @ {}: 計画{}ms 配置 平均{}µs 最悪{}ms {}チャンク 部品{}", id, at.toShortString(), (t1 - t0) / 1_000_000, (System.nanoTime() - t2) / 1000 / chunks.size(),
            worst / 1_000_000, chunks.size(), start.getPieces().size());
        dump(level, b, file, radius, id);
    }

    /** 自然生成: 探して、周りのチャンクを普通に作る */
    private static void locate(ServerLevel level, String id, Path file, int radius) throws IOException {
        long t = System.nanoTime();
        var hit = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(structure(level, id)), BlockPos.ZERO, 100, false);
        LOG.info("[LAB] locate {} → {} ({}ms)", id, hit == null ? "なし" : hit.getFirst().toShortString(), (System.nanoTime() - t) / 1_000_000);
        if (hit == null) {
            return;
        }
        StructureStart start = null;
        ChunkPos c = new ChunkPos(hit.getFirst());
        for (int dx = -2; dx <= 2 && start == null; dx++) {
            for (int dz = -2; dz <= 2 && start == null; dz++) {
                for (var e : level.getChunk(c.x + dx, c.z + dz, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getAllStarts().entrySet()) {
                    if (e.getKey() == structure(level, id).value() && e.getValue().isValid()) {
                        start = e.getValue();
                    }
                }
            }
        }
        if (start == null) {
            LOG.warn("[LAB] 起点が見つからない");
            return;
        }
        BoundingBox b = start.getBoundingBox();
        t = System.nanoTime();
        ChunkPos.rangeClosed(new ChunkPos(b.minX() >> 4, b.minZ() >> 4), new ChunkPos(b.maxX() >> 4, b.maxZ() >> 4)).forEach(p -> level.getChunk(p.x, p.z));
        LOG.info("[LAB] 自然生成 {}ms", (System.nanoTime() - t) / 1_000_000);
        dump(level, b, file, radius, id);
    }

    private static void dump(ServerLevel level, BoundingBox b, Path file, int radius, String id) throws IOException {
        int cx = b.getCenter().getX(), cz = b.getCenter().getZ(), pad = 24;
        int x0 = radius > 0 ? cx - radius : b.minX() - pad, x1 = radius > 0 ? cx + radius : b.maxX() + pad;
        int z0 = radius > 0 ? cz - radius : b.minZ() - pad, z1 = radius > 0 ? cz + radius : b.maxZ() + pad;
        int y0 = 400, y1 = -64;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x += 2) {
            for (int z = z0; z <= z1; z += 2) {
                level.getChunk(x >> 4, z >> 4);
                y1 = Math.max(y1, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
                y0 = Math.min(y0, level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 3);
            }
        }
        boolean deep = b.maxY() < y0 + 8;
        y0 = Math.max(level.getMinBuildHeight(), deep ? b.minY() - 1 : y0);
        Map<BlockState, Integer> pal = new IdentityHashMap<>();
        List<String> names = new ArrayList<>();
        List<String> ropes = new ArrayList<>();
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp)), 1 << 16))) {
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y <= y1; y++) {
                    for (int z = z0; z <= z1; z++) {
                        BlockState s = level.getBlockState(m.set(x, y, z));
                        o.writeShort(pal.computeIfAbsent(s, k -> {
                            names.add(BlockStateParser.serialize(k));
                            return names.size() - 1;
                        }));
                        if (s.hasBlockEntity() && level.getBlockEntity(m) instanceof dev.kiso.ninkai.world.block.RopeHookBlockEntity r) {
                            r.links().forEach(d -> ropes.add("[" + (r.getBlockPos().getX()) + "," + r.getBlockPos().getY() + "," + r.getBlockPos().getZ() + "," + d.getX() + "," + d.getY() + "," + d.getZ() + "]"));
                        }
                    }
                }
            }
        }
        Files.move(tmp, file.resolveSibling(file.getFileName() + ".bin.gz"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        StringBuilder j = new StringBuilder("{\"id\":\"" + id + "\",\"org\":[" + x0 + "," + y0 + "," + z0 + "],\"size\":[" + (x1 - x0 + 1) + "," + (y1 - y0 + 1) + "," + (z1 - z0 + 1) + "],\"palette\":[");
        for (int i = 0; i < names.size(); i++) {
            j.append(i > 0 ? "," : "").append('"').append(names.get(i)).append('"');
        }
        j.append("],\"ropes\":[").append(String.join(",", ropes)).append("],\"points\":{");
        SettlementRecord r = Settlements.get(level).nearest(b.getCenter(), s -> true).orElse(null);
        if (r != null) {
            j.append("\"centre\":[").append(r.centre().getX()).append(',').append(r.centre().getY()).append(',').append(r.centre().getZ()).append(']');
            r.points().forEach((k, v) -> j.append(",\"").append(k).append("\":[").append(v.getX()).append(',').append(v.getY()).append(',').append(v.getZ()).append(']'));
        }
        Files.writeString(file.resolveSibling(file.getFileName() + ".json"), j.append("}}").toString());
        LOG.info("[LAB] 書き出し {} {}x{}x{}", file, x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1);
    }
}
