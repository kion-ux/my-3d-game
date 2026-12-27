package dev.kiso.ninkai.world.chikei;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.level.LevelEvent;

/** 名所探し: 始まりの地と、眺めの良い所 */
public final class Meisho {
    /** 種類・場所（谷と岩門は谷底の高さ、岩峰と峰はてっぺん）・向き（度。谷なら流れの向き） */
    public record Sight(String kind, int x, int y, int z, float yaw) {
        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%s %d %d %d 向き%.0f", kind, x, y, z, yaw);
        }
    }

    private Meisho() {}

    // ------------------------------------------------------------ 始まりの地

    /** 新しい忍びの国だけ、始まりの地を「山なみの見える、なだらかな土地」に決める */
    static void start(LevelEvent.CreateSpawnPosition e) {
        if (!(e.getLevel() instanceof ServerLevel l)) return;
        Land land = LandSculpt.of(l.getChunkSource().randomState());
        if (land == null) return;
        Sight s = start(land, (x, y, z) -> l.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, l.getChunkSource().randomState().sampler()));
        if (s == null) return;
        ChunkAccess c = l.getChunk(s.x >> 4, s.z >> 4);
        BlockPos at = null;
        for (int i = 0; i < 256; i++) { // 真ん中に近い、草の上
            int q = (i * 37 + 136) & 255, x = q & 15, z = q >> 4, y = c.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            BlockPos p = c.getPos().getBlockAt(x, y, z);
            if (!c.getBlockState(p).is(BlockTags.DIRT) && !c.getBlockState(p = p.below()).is(BlockTags.DIRT)) continue;
            if (at == null || Math.abs(x - 8) + Math.abs(z - 8) < Math.abs((at.getX() & 15) - 8) + Math.abs((at.getZ() & 15) - 8)) at = p.above();
        }
        if (at == null) return;
        LogUtils.getLogger().info("始まりの地: {} 山なみは {} の方", at.toShortString(), Math.round(s.yaw));
        e.getSettings().setSpawn(at, s.yaw);
        e.setCanceled(true);
    }

    interface Biomes3 {
        Holder<Biome> at(int x, int y, int z);
    }

    static Sight start(Land land, Biomes3 biomes) {
        Sight best = null;
        double top = 0;
        for (int ring = 0; ring <= 34; ring++) {
            for (int j = -ring; j <= ring; j++) {
                for (int i = -ring; i <= ring; i += Math.abs(j) == ring ? 1 : Math.max(1, 2 * ring)) {
                    int x = SectionPos.sectionToBlockCoord(i * 6) + 8, z = SectionPos.sectionToBlockCoord(j * 6) + 8;
                    double[] v = view(land, x, z);
                    if (v == null || v[0] * 1.25 * (1 - ring / 50.0) <= top) continue;
                    Holder<Biome> b = biomes.at(x, (int) v[2], z);
                    float t = b.value().getBaseTemperature();
                    if (t < 0.2F || t > 0.95F || b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_BEACH) || b.is(Biomes.SWAMP) || b.is(Biomes.DARK_FOREST)) continue;
                    double score = v[0] * (1 - ring / 50.0) * (b.is(Biomes.PLAINS) || b.is(Biomes.MEADOW) || b.is(Biomes.SUNFLOWER_PLAINS) || b.is(Biomes.CHERRY_GROVE) ? 1.25 : 0.55); // 森の中では山が見えない
                    if (score <= top) continue;
                    top = score;
                    best = new Sight("始まり", x, (int) v[2], z, (float) v[1]);
                }
            }
            if (ring > 3 && top > 5.5 - ring * 0.2) break;
        }
        return best;
    }

    /** 始まりの地としての良さ・山なみの方角・高さ。向かなければ null */
    private static double[] view(Land land, int x, int z) {
        double lo = 999, hi = 0;
        for (int j = -2; j <= 2; j++) {
            for (int i = -2; i <= 2; i++) {
                Land.Knot k = land.knot(x + i * 24 >> 2, z + j * 24 >> 2);
                if (k.m > 0 || k.c < -0.02 || k.base < 64.5 || k.base > 90 || Math.abs(k.g) < 9) return null;
                lo = Math.min(lo, k.base);
                hi = Math.max(hi, k.base);
            }
        }
        if (hi - lo > 13) return null;
        double score = 0, sx = 0, sz = 0;
        for (int a = 0; a < 24; a++) {
            double dx = Math.cos(a * Math.PI / 12), dz = Math.sin(a * Math.PI / 12);
            for (int d = 140; d <= 420; d += 35) {
                Land.Knot k = land.knot((int) (x + dx * d) >> 2, (int) (z + dz * d) >> 2);
                if (k.m < 0.9 || k.high < lo + 62) continue;
                if (d < 170) return null;
                double w = Math.min(1.4, (k.high - lo) / 75) * (d < 330 ? 1 : 0.7);
                score += w;
                sx += dx * w;
                sz += dz * w;
                break;
            }
        }
        return score < 1.5 ? null : new double[] {Math.min(score, 8), Math.toDegrees(Math.atan2(-sx, sz)), lo};
    }

    // ------------------------------------------------------------ 眺め（開発用）

    /** まわりの谷・岩峰・岩門・大杉の並木・高い峰 */
    public static List<Sight> list(Land land, int x0, int z0, int r) {
        List<Sight> out = new ArrayList<>();
        Sight peak = null;
        for (int z = z0 - r; z <= z0 + r; z += 24) {
            for (int x = x0 - r; x <= x0 + r; x += 24) {
                Land.Knot k = land.knot(x >> 2, z >> 2);
                if (k.m > 0.95 && (peak == null || k.high > peak.y)) peak = new Sight("峰", x, (int) k.high, z, 0);
                if (k.m > 0.97 && Math.abs(k.g) < 12 && k.lift < 1) {
                    double a = land.knot((int) (x + k.nx * 34) >> 2, (int) (z + k.nz * 34) >> 2).high, b = land.knot((int) (x - k.nx * 34) >> 2, (int) (z - k.nz * 34) >> 2).high;
                    if (Math.min(a, b) > 97) add(out, new Sight("谷", x, bed(land, x, z), z, (float) Math.toDegrees(Math.atan2(k.nz, k.nx))), 200);
                }
            }
        }
        if (peak != null) out.add(peak);
        for (Rock k : land.rocks.near(x0, z0, r)) add(out, new Sight(k.gate ? "岩門" : "岩峰", (int) k.x, k.gate ? bed(land, (int) k.x, (int) k.z) : (int) k.top, (int) k.z, k.gate ? (float) Math.toDegrees(Math.atan2(k.lz, k.lx)) : 0), k.gate ? 40 : 150);
        for (int cz = z0 - r >> 4; cz <= z0 + r >> 4; cz++) {
            for (int cx = x0 - r >> 4; cx <= x0 + r >> 4; cx++) {
                for (Rows.Tree t : land.rows.in(cx, cz)) add(out, new Sight(t.sacred() && land.knot(t.x() >> 2, t.z() >> 2).m <= 0 ? "杜" : "大杉", t.x(), (int) land.knot(t.x() >> 2, t.z() >> 2).high, t.z(), 0), 170);
                for (Falls.Fall f : land.falls.in(cx, cz)) add(out, new Sight("滝", (int) f.x(), (int) land.knot((int) f.x() >> 2, (int) f.z() >> 2).high, (int) f.z(), (float) Math.toDegrees(Math.atan2(f.dx(), -f.dz()))), 60);
            }
        }
        return out;
    }

    /** まわりの大杉を1本ずつ（根もとの高さ） */
    public static List<Sight> trees(Land land, int x0, int z0, int r) {
        List<Sight> out = new ArrayList<>();
        for (int cz = z0 - r >> 4; cz <= z0 + r >> 4; cz++) {
            for (int cx = x0 - r >> 4; cx <= x0 + r >> 4; cx++) {
                for (Rows.Tree t : land.rows.in(cx, cz)) out.add(new Sight("大杉", t.x(), (int) land.knot(t.x() >> 2, t.z() >> 2).high, t.z(), 0));
            }
        }
        return out;
    }

    /** 谷底の高さ */
    private static int bed(Land land, int x, int z) {
        return land.tile(x >> 4, z >> 4).floorOf((z & 15) << 4 | x & 15) + 2;
    }

    private static void add(List<Sight> out, Sight s, int apart) {
        for (Sight o : out) if (o.kind.equals(s.kind) && Math.hypot(o.x - s.x, o.z - s.z) < apart) return;
        out.add(s);
    }
}
