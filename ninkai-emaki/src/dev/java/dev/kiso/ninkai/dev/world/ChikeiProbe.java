package dev.kiso.ninkai.dev.world;

import com.mojang.logging.LogUtils;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import dev.kiso.ninkai.world.chikei.Land;
import dev.kiso.ninkai.world.chikei.LandSculpt;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

/**
 * 専用サーバーで本物のチャンクを作り、地形を数字にする（tools/dev/chikei_probe.sh）。台本(-Dninkai.chikei) 1行1命令:
 * {@code time x z 半径} 作る速さ / {@code land x z 半径 [絵の名前]} なだらかさ・起伏・歩き / {@code share 半径 分け数 一辺} 広い範囲から抜き出したなだらかさ
 * / {@code ito x z 半径} 糸の掛かり / {@code near} 始まりの地 / {@code sights x z 半径} 名所 / {@code towns 半径} 構造物の数 / {@code gen x0 z0 x1 z1} 作っておくだけ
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
            case "share" -> share(l, n(a[1]), n(a[2]), n(a[3]));
            case "ito" -> ito(l, n(a[1]), n(a[2]), n(a[3]));
            case "marks" -> dev.kiso.ninkai.world.chikei.Hitori.list(l, n(a[1])).forEach(s -> say("%s", s));
            case "hash" -> hash(l, n(a[1]), n(a[2]), n(a[3]));
            case "gen" -> gen(l, n(a[1]), n(a[2]), n(a[3]), n(a[4]));
            case "near" -> say("始まりの地 %s", l.getSharedSpawnPos().toShortString());
            case "sights" -> dev.kiso.ninkai.world.chikei.Meisho.list(LandSculpt.of(l.getChunkSource().randomState()), n(a[1]), n(a[2]), n(a[3])).forEach(s -> say("%s", s));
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

    /** チャンクごとの中身の指紋。設定や版を変えても土地が同じかを比べる。hashes.txt に書く */
    private static void hash(ServerLevel l, int x, int z, int r) throws IOException {
        StringBuilder out = new StringBuilder();
        long all = 0;
        for (int j = -r; j <= r; j++) {
            for (int i = -r; i <= r; i++) {
                ChunkAccess c = l.getChunk((x >> 4) + i, (z >> 4) + j);
                long h = 1;
                for (var s : c.getSections()) {
                    for (int k = 0; k < 4096; k++) h = h * 1099511628211L + net.minecraft.world.level.block.Block.getId(s.getBlockState(k & 15, k >> 8, k >> 4 & 15));
                }
                out.append(c.getPos()).append(' ').append(Long.toHexString(h)).append('\n');
                all = all * 31 + h;
            }
        }
        Files.writeString(Path.of(System.getProperty("ninkai.out", "."), "hashes.txt"), out);
        say("hash %d チャンク %x", (2 * r + 1) * (2 * r + 1), all);
    }

    /** 四角い範囲を作っておくだけ。できた世界は run/chikei*&#47;world に残り、台本の {@code world load=…} で開ける */
    private static void gen(ServerLevel l, int x0, int z0, int x1, int z1) {
        long t = System.nanoTime();
        int n = 0;
        for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
            for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
                l.getChunk(cx, cz);
                n++;
            }
            if ((cz & 3) == 0) l.getChunkSource().tick(() -> true, false); // 済んだチャンクを手放す
        }
        l.save(null, true, false);
        say("gen %d チャンク %.0f 秒", n, (System.nanoTime() - t) / 1e9);
    }

    // ------------------------------------------------------------ 地形

    /** 実際に作ったチャンクの写し: 地面の高さ（樹と葉は除く）・水・固い物 */
    static final class Copy {
        final int n, bx, bz;
        final int[] h;
        final boolean[] wet;
        final long[] solid;

        /** ゲームを動かさず、式の高さだけで作る写し（歩きの下調べ用） */
        Copy(Land land, int x0, int z0, int r) {
            n = r * 2 >> 4 << 4;
            bx = x0 - n / 2 >> 4 << 4;
            bz = z0 - n / 2 >> 4 << 4;
            h = new int[n * n];
            wet = new boolean[n * n];
            solid = null;
            java.util.stream.IntStream.range(0, n * n).parallel().forEach(k -> {
                int y = (int) land.view(bx + k % n, bz + k / n).height() - 1;
                wet[k] = y < 62;
                h[k] = Math.max(y, 62);
            });
        }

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
        say("%s", walk(c, 40));
        if (name != null) {
            float[] f = new float[n * n];
            for (int i = 0; i < f.length; i++) f[i] = c.wet[i] ? 58 : c.h[i] + 1;
            ImageIO.write(ChikeiLab.shade(f, n, 1), "png", new File(System.getProperty("ninkai.out", "."), name + ".png"));
        }
    }

    /** ±半径 を 分け数×分け数 に割り、それぞれの中の1か所（一辺 size）を本当に作って、全体の割合を見積もる */
    private static void share(ServerLevel l, int r, int k, int size) {
        long t = System.nanoTime();
        int dry = 0, gentle = 0, all = 0, chunks = 0, same = 0, plain = 0, plainOk = 0;
        Land land = LandSculpt.of(l.getChunkSource().randomState());
        StringBuilder each = new StringBuilder();
        Random rnd = new Random(11);
        for (int j = 0; j < k; j++) {
            for (int i = 0; i < k; i++) {
                int cell = 2 * r / k, x = -r + i * cell + size / 2 + rnd.nextInt(cell - size), z = -r + j * cell + size / 2 + rnd.nextInt(cell - size), d = 0, g = 0;
                Copy c = new Copy(l, x, z, size / 2);
                chunks += c.n * c.n / 256;
                for (int b = 8; b < c.n - 8; b++) {
                    for (int a = 8; a < c.n - 8; a++) {
                        int q = b * c.n + a;
                        all++;
                        if (c.wet[q]) continue;
                        d++;
                        boolean ok = c.slope(q) < 0.364;
                        if (ok) g++;
                        if (land == null || (a & 1) + (b & 1) > 0) continue;
                        int wx = c.bx + a, wz = c.bz + b; // 骨だけで見た値とくらべる
                        if (Math.hypot(land.view(wx + 8, wz).height() - land.view(wx - 8, wz).height(), land.view(wx, wz + 8).height() - land.view(wx, wz - 8).height()) / 16 < 0.364) same += 4;
                        if (land.view(wx, wz).m() > 0) continue;
                        plain++;
                        if (ok) plainOk++;
                    }
                }
                dry += d;
                gentle += g;
                each.append(d < 500 ? "- " : 100 * g / d + " ");
            }
        }
        say("share ±%d %d か所（%d チャンク %.0f s）: 陸 %.0f%%  なだらか %.1f%%  | %s", r, k * k, chunks, (System.nanoTime() - t) / 1e9, 100.0 * dry / all, 100.0 * gentle / Math.max(1, dry), each);
        if (land != null) say("  同じ場所を骨だけで見ると %.1f%%。山でない所（陸の %.0f%%）だけなら、本物で %.1f%%", 100.0 * same / Math.max(1, dry), 400.0 * plain / Math.max(1, dry), 100.0 * plainOk / Math.max(1, plain));
    }

    /** 谷すじと山腹を12ブロックずつ進み、48ブロック以内・上10〜60度・左右50度に糸の掛かる所があるかを数える */
    private static void ito(ServerLevel l, int x0, int z0, int r) {
        Copy c = new Copy(l, x0, z0, r);
        Land land = LandSculpt.of(l.getChunkSource().randomState());
        StringBuilder miss = new StringBuilder();
        for (int kind = 0; kind < 3; kind++) {
            int n = 0, ok = 0, run = 0, worst = 0, roads = 0;
            double sum = 0;
            for (int j = 24; j < c.n - 24; j += 48) {
                for (int i = 24; i < c.n - 24; i += 48) {
                    double x = i, z = j, px = 0, pz = 0;
                    run = 0;
                    boolean any = false;
                    for (int s = 0; s < 20; s++) {
                        if (x < 8 || z < 8 || x >= c.n - 8 || z >= c.n - 8) break;
                        int bx = c.bx + (int) x, bz = c.bz + (int) z, q = (int) z * c.n + (int) x;
                        Land.View v = land.view(bx, bz);
                        boolean fit = switch (kind) {
                            case 0 -> v.m() > 0.9 && Math.abs(v.g()) < 9;
                            case 1 -> v.m() > 0.9 && Math.abs(v.g()) > 50;
                            default -> v.m() <= 0 && !c.wet[q];
                        };
                        if (!fit) break;
                        // 進む向き: 谷は流れ、山は等高線、平地はまっすぐ
                        double gx = 1, gz = 0;
                        if (kind == 0) {
                            gx = land.view(bx + 8, bz).g() - land.view(bx - 8, bz).g();
                            gz = land.view(bx, bz + 8).g() - land.view(bx, bz - 8).g();
                        } else if (kind == 1) {
                            gx = c.h[q + 8] - c.h[q - 8];
                            gz = c.h[q + 8 * c.n] - c.h[q - 8 * c.n];
                        }
                        double gl = Math.max(0.01, Math.hypot(gx, gz)), tx = -gz / gl, tz = gx / gl;
                        if (tx * px + tz * pz < 0) {
                            tx = -tx;
                            tz = -tz;
                        }
                        px = tx;
                        pz = tz;
                        double y = c.h[q] + 12, best = 99;
                        for (int a = -5; a <= 5; a++) {
                            for (int b = 1; b <= 6; b++) best = Math.min(best, ray(c, x, y, z, Math.atan2(tz, tx) + a * 0.1745, b * 0.1745));
                        }
                        any = true;
                        n++;
                        if (best <= 48) {
                            ok++;
                            sum += best;
                            run = 0;
                        } else {
                            worst = Math.max(worst, run += 12);
                            if (kind == 1) miss.append(String.format(Locale.ROOT, "%d/%s ", c.h[q], l.getBiome(new BlockPos(bx, c.h[q], bz)).unwrapKey().get().location().getPath()));
                        }
                        x += tx * 12;
                        z += tz * 12;
                    }
                    if (any) roads++;
                }
            }
            say("  糸 %s: %d 本 %d 点のうち %.1f%%、掛かり先まで平均 %.0f、最長の途切れ %d", kind == 0 ? "谷" : kind == 1 ? "山腹" : "平地", roads, n, 100.0 * ok / Math.max(1, n), sum / Math.max(1, ok), worst);
            if (kind == 1) say("  掛からない山腹（高さ/バイオーム）: %s", miss);
        }
    }

    private static double ray(Copy c, double x, double y, double z, double yaw, double pitch) {
        double dx = Math.cos(yaw) * Math.cos(pitch), dy = Math.sin(pitch), dz = Math.sin(yaw) * Math.cos(pitch);
        for (double d = 5; d <= 48; d += 0.7) {
            if (c.solid((int) Math.floor(x + dx * d), (int) Math.floor(y + dy * d), (int) Math.floor(z + dz * d))) return d;
        }
        return 99;
    }

    /** なだらかな地点どうしを、歩いて（1段上る・3段下りる・泳ぐ）行けるか */
    static String walk(Copy c, int want) {
        Random r = new Random(5);
        int tries = 0, ok = 0, never = 0;
        double worst = 0;
        StringBuilder far = new StringBuilder();
        for (int t = 0; t < want * 10 && tries < want; t++) {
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
        return String.format(Locale.ROOT, "  歩き: %d 組のうち 2.2倍以内 %d、着けない %d、最大 %.1f 倍 %s", tries, ok, never, worst, want > 40 ? "" : far);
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

    /** 置き場の候補のチャンクだけ起点を作って、種類ごとに数える */
    private static void towns(ServerLevel l, int r) {
        var all = l.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var state = l.getChunkSource().getGeneratorState();
        TreeMap<String, Integer> count = new TreeMap<>();
        TreeSet<Long> spots = new TreeSet<>();
        for (var set : state.possibleStructureSets()) {
            if (!(set.value().placement() instanceof RandomSpreadStructurePlacement p) || p.spacing() < 16) continue;
            for (int i = -(r >> 4); i < r >> 4; i += p.spacing()) {
                for (int j = -(r >> 4); j < r >> 4; j += p.spacing()) spots.add(p.getPotentialStructureChunk(state.getLevelSeed(), i, j).toLong());
            }
        }
        long t = System.nanoTime();
        for (long k : spots) {
            for (var e : l.getChunk(ChunkPos.getX(k), ChunkPos.getZ(k), ChunkStatus.STRUCTURE_STARTS).getAllStarts().entrySet()) {
                if (e.getValue().isValid()) count.merge(all.getKey(e.getKey()).toString().replace("minecraft:", ""), 1, Integer::sum);
            }
        }
        int villages = count.entrySet().stream().filter(e -> e.getKey().startsWith("village")).mapToInt(java.util.Map.Entry::getValue).sum();
        say("towns ±%d 候補 %d (%.0f s): 村 %d | %s", r, spots.size(), (System.nanoTime() - t) / 1e9, villages, count);
    }
}
