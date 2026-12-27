package dev.kiso.ninkai.dev.world;

import com.mojang.logging.LogUtils;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import java.util.TreeMap;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

/**
 * 専用サーバーで本物のチャンクを作り、地形を数字にする（tools/dev/chikei_probe.sh）。台本(-Dninkai.chikei) 1行1命令:
 * {@code time x z 半径} 作る速さ / {@code land x z 半径 [絵の名前]} なだらかさ・起伏・歩き / {@code near} 始まりの地 / {@code towns 半径} 構造物の数
 */
@Mod(value = "ninkai_dev", dist = Dist.DEDICATED_SERVER)
public final class ChikeiProbe {
    private static final Logger LOG = LogUtils.getLogger();
    /** 調べる高さの範囲 */
    private static final int LO = 40, HI = 296;

    public ChikeiProbe(IEventBus modBus) {
        String script = System.getProperty("ninkai.chikei");
        if (script == null) return;
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
            try {
                for (String line : Files.readAllLines(Path.of(script))) {
                    if (!line.isBlank() && !line.startsWith("#")) run(e.getServer(), line.trim().split("\\s+"));
                }
            } catch (Exception x) {
                LOG.error("[CHIKEI] 失敗", x);
            }
            e.getServer().halt(false);
        });
    }

    private static void say(String f, Object... a) {
        LOG.info("[CHIKEI] {}", String.format(Locale.ROOT, f, a));
    }

    private static void run(MinecraftServer server, String[] a) throws IOException {
        ServerLevel l = server.overworld();
        switch (a[0]) {
            case "time" -> time(l, n(a[1]), n(a[2]), n(a[3]));
            case "land" -> land(l, n(a[1]), n(a[2]), n(a[3]), a.length > 4 ? a[4] : null);
            case "near" -> say("始まりの地 %s", l.getSharedSpawnPos().toShortString());
            case "towns" -> towns(l, n(a[1]));
            default -> say("不明な命令 %s", a[0]);
        }
    }

    private static int n(String s) {
        return Integer.parseInt(s);
    }

    // ------------------------------------------------------------ 速さ

    /** まだ無いチャンクを1つずつ最後まで作る。外周の作りかけの分も込みなので、比べる時は同じ半径で */
    private static void time(ServerLevel l, int x, int z, int r) {
        int cx = x >> 4, cz = z >> 4;
        for (int i = -6; i <= 6; i++) for (int j = -6; j <= 6; j++) l.getChunk(cx + 90 + i, cz + j); // 温め
        long t = System.nanoTime();
        int n = 0;
        for (int i = -r; i <= r; i++) {
            for (int j = -r; j <= r; j++) {
                l.getChunk(cx + i, cz + j);
                n++;
            }
        }
        double ms = (System.nanoTime() - t) / 1e6;
        say("time %d,%d: %d チャンク %.0f ms = %.2f ms/チャンク", x, z, n, ms, ms / n);
    }

    // ------------------------------------------------------------ 地形

    /** 実際に作ったチャンクの写し: 地面の高さ（樹と葉は除く）・水・固い物 */
    static final class Copy {
        final int n, bx, bz;
        final int[] h;
        final boolean[] wet;
        final long[] solid;

        Copy(ServerLevel l, int x0, int z0, int r) {
            n = r * 2 >> 4 << 4;
            bx = x0 - n / 2 >> 4 << 4;
            bz = z0 - n / 2 >> 4 << 4;
            h = new int[n * n];
            wet = new boolean[n * n];
            solid = new long[n * n * 4];
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int cz = 0; cz < n / 16; cz++) {
                for (int cx = 0; cx < n / 16; cx++) {
                    ChunkAccess c = l.getChunk((bx >> 4) + cx, (bz >> 4) + cz, ChunkStatus.FULL);
                    int top = Math.min(HI - 1, c.getHighestSectionPosition() + 15);
                    for (int j = 0; j < 16; j++) {
                        for (int i = 0; i < 16; i++) {
                            int k = (cz * 16 + j) * n + cx * 16 + i, g = -99;
                            for (int y = top; y >= LO; y--) {
                                BlockState b = c.getBlockState(p.set(i, y, j));
                                if (b.isAir()) continue;
                                if (b.blocksMotion()) {
                                    solid[k * 4 + (y - LO >> 6)] |= 1L << (y - LO & 63);
                                    if (g == -99 && !b.is(BlockTags.LOGS) && !(b.getBlock() instanceof LeavesBlock) && !b.is(Blocks.MUSHROOM_STEM)) g = y;
                                } else if (g == -99 && !b.getFluidState().isEmpty()) {
                                    wet[k] = true;
                                    g = y;
                                }
                            }
                            h[k] = g == -99 ? LO : g;
                        }
                    }
                }
            }
        }

        boolean solid(int x, int y, int z) {
            if (x < 0 || z < 0 || x >= n || z >= n || y >= HI) return false;
            return y < LO || (solid[(z * n + x) * 4 + (y - LO >> 6)] >>> (y - LO & 63) & 1) != 0;
        }

        double slope(int k) {
            return Math.hypot(h[k + 8] - h[k - 8], h[k + 8 * n] - h[k - 8 * n]) / 16;
        }
    }

    private static void land(ServerLevel l, int x0, int z0, int r, String name) throws IOException {
        long t = System.nanoTime();
        Copy c = new Copy(l, x0, z0, r);
        double gen = (System.nanoTime() - t) / 1e9;
        int n = c.n, dry = 0, gentle = 0;
        for (int j = 8; j < n - 8; j++) {
            for (int i = 8; i < n - 8; i++) {
                int k = j * n + i;
                if (c.wet[k]) continue;
                dry++;
                if (c.slope(k) < 0.364) gentle++; // 16ブロックで20度より緩い
            }
        }
        StringBuilder rel = new StringBuilder();
        int[] sorted = c.h.clone();
        Arrays.sort(sorted);
        for (int j = 0; j + 256 <= n; j += 256) {
            for (int i = 0; i + 256 <= n; i += 256) {
                int a = 999, b = -999;
                for (int q = 0; q < 256; q += 2) {
                    for (int w = 0; w < 256; w += 2) {
                        int v = c.h[(j + q) * n + i + w];
                        a = Math.min(a, v);
                        b = Math.max(b, v);
                    }
                }
                rel.append(b - a).append(' ');
            }
        }
        say("land %d,%d %d四方 (%.0f s): 陸 %.0f%%  なだらか %.1f%%  高さ 最低%d 中央%d 95%%点%d 最高%d", x0, z0, n, gen, 100.0 * dry / ((n - 16) * (n - 16)), 100.0 * gentle / Math.max(1, dry),
            sorted[0], sorted[n * n / 2], sorted[(int) (n * n * 0.95)], sorted[n * n - 1]);
        say("  256四方ごとの高低差: %s", rel);
        walk(c);
        if (name != null) {
            float[] f = new float[n * n];
            for (int i = 0; i < f.length; i++) f[i] = c.wet[i] ? 58 : c.h[i] + 1;
            ImageIO.write(ChikeiLab.shade(f, n, 1), "png", new File(System.getProperty("ninkai.out", "."), name + ".png"));
        }
    }

    /** なだらかな地点どうしを、歩いて（1段上る・3段下りる・泳ぐ）行けるか */
    private static void walk(Copy c) {
        Random r = new Random(5);
        int tries = 0, ok = 0, never = 0;
        double worst = 0;
        StringBuilder far = new StringBuilder();
        for (int t = 0; t < 400 && tries < 40; t++) {
            int a = spot(c, r), b = spot(c, r);
            if (a < 0 || b < 0) continue;
            double straight = Math.hypot(a % c.n - b % c.n, a / c.n - b / c.n);
            if (straight < 200) continue;
            tries++;
            double d = path(c, a, b);
            if (d < 0) {
                never++;
                continue;
            }
            double q = d / straight;
            worst = Math.max(worst, q);
            if (q <= 2.2) ok++;
            else far.append(String.format(Locale.ROOT, "%.1f ", q));
        }
        say("  歩き: %d 組のうち 2.2倍以内 %d、着けない %d、最大 %.1f 倍 %s", tries, ok, never, worst, far);
    }

    private static int spot(Copy c, Random r) {
        for (int t = 0; t < 50; t++) {
            int k = (10 + r.nextInt(c.n - 20)) * c.n + 10 + r.nextInt(c.n - 20);
            if (!c.wet[k] && c.slope(k) < 0.3) return k;
        }
        return -1;
    }

    @SuppressWarnings("unchecked")
    private static double path(Copy c, int a, int b) {
        int n = c.n;
        int[] d = new int[n * n];
        Arrays.fill(d, -1);
        // 直を10、斜めを14 と数える、桶の幅優先
        ArrayDeque<Integer>[] bucket = new ArrayDeque[15];
        for (int i = 0; i < 15; i++) bucket[i] = new ArrayDeque<>();
        bucket[0].add(a);
        d[a] = 0;
        int left = 1;
        for (int s = 0; left > 0; s++) {
            ArrayDeque<Integer> q = bucket[s % 15];
            while (!q.isEmpty()) {
                int k = q.poll();
                left--;
                if (d[k] != s) continue;
                if (k == b) return s / 10.0;
                int x = k % n, z = k / n;
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dz == 0 || x + dx < 0 || z + dz < 0 || x + dx >= n || z + dz >= n) continue;
                        int m = k + dz * n + dx, up = c.h[m] - c.h[k];
                        if (up > 1 || up < -3 && !c.wet[m]) continue;
                        int e = s + (dx != 0 && dz != 0 ? 14 : 10);
                        if (d[m] >= 0 && d[m] <= e) continue;
                        d[m] = e;
                        bucket[e % 15].add(m);
                        left++;
                    }
                }
            }
        }
        return -1;
    }

    // ------------------------------------------------------------ 構造物

    /** 起点だけを作って、種類ごとに数える */
    private static void towns(ServerLevel l, int r) {
        var all = l.registryAccess().registryOrThrow(Registries.STRUCTURE);
        TreeMap<String, Integer> count = new TreeMap<>();
        long t = System.nanoTime();
        for (int i = -r >> 4; i < r >> 4; i++) {
            for (int j = -r >> 4; j < r >> 4; j++) {
                for (var e : l.getChunk(i, j, ChunkStatus.STRUCTURE_STARTS).getAllStarts().entrySet()) {
                    if (e.getValue() != StructureStart.INVALID_START && e.getValue().isValid()) count.merge(all.getKey(e.getKey()).toString().replace("minecraft:", ""), 1, Integer::sum);
                }
            }
        }
        say("towns %d四方 (%.0f s): %s", r * 2, (System.nanoTime() - t) / 1e9, count);
    }
}
