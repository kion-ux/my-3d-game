package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.entity.EntityInit;
import dev.kiso.ninkai.entity.NpcConfig;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.world.Settlements;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 野を行く見回りを、まれに湧かせる。昼も夜も出るが、必ずプレイヤーから 44 ブロック以上離れた、目の届かない所。
 * 夜は少し多く、影走りが混じる。
 */
public final class Patrols {
    private static final int EVERY = 400;

    private Patrols() {}

    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % EVERY != 0) return;
        if (!NpcConfig.patrols() || level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        if (level.getDayTime() < NpcConfig.graceDays() * 24000L) return;
        RandomSource r = level.random;
        List<ServerPlayer> players = level.players();
        for (ServerPlayer p : players) {
            // 平均して 昼 20 分・夜 11 分に一度
            double chance = EVERY / (level.isNight() ? 13000.0 : 24000.0) * NpcConfig.patrolRate();
            if (p.isSpectator() || p.isCreative() || r.nextDouble() > chance) continue;
            spawn(level, p, r);
        }
    }

    /** @return 湧いた人数 */
    public static int spawn(ServerLevel level, ServerPlayer p, RandomSource r) {
        if (!level.getEntitiesOfClass(Shinobi.class, p.getBoundingBox().inflate(110)).isEmpty()) return 0;
        for (int i = 0; i < 12; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 44 + r.nextInt(26);
            int x = (int) Math.floor(p.getX() + Math.cos(a) * d), z = (int) Math.floor(p.getZ() + Math.sin(a) * d);
            if (!level.hasChunksAt(x - 8, z - 8, x + 8, z + 8)) continue;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (!suits(level, at)) continue;
            if (level.getNearestPlayer(x, at.getY(), z, 40, false) != null) continue;
            int n = squad(level, at, NinjaData.of(p).level, r);
            if (n > 0) return n;
        }
        return 0;
    }

    private static boolean suits(ServerLevel level, BlockPos at) {
        Holder<Biome> b = level.getBiome(at);
        if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_DEEP_OCEAN) || b.is(Tags.Biomes.IS_MUSHROOM) || !level.canSeeSky(at) || !level.getFluidState(at.below()).isEmpty()) return false;
        if (!level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) return false;
        // 里と村の近くには出ない
        if (Settlements.at(level, at).isPresent()) return false;
        return level.getPoiManager().getCountInRange(h -> h.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.MEETING), at, 80, PoiManager.Occupancy.ANY) == 0;
    }

    private static int squad(ServerLevel level, BlockPos at, int lv, RandomSource r) {
        Holder<Biome> b = level.getBiome(at);
        // 荒れ地と砂漠は鬼哭党、森と山は黒縄衆の縄張り
        boolean kikoku = r.nextInt(100) < (b.is(Tags.Biomes.IS_DESERT) || b.is(BiomeTags.IS_BADLANDS) || b.is(BiomeTags.IS_SAVANNA) ? 80 : b.is(Tags.Biomes.IS_PLAINS) ? 50 : 15), night = level.isNight();
        int n = Math.min(lv < 5 ? 2 : lv < 15 ? 3 : 4, 2 + r.nextInt(3)) - (level.getDifficulty() == Difficulty.EASY ? 1 : 0);
        Shinobi head = null;
        int made = 0;
        for (int i = 0; i < Math.max(1, n); i++) {
            EntityType<Shinobi> type;
            int k = r.nextInt(100);
            if (kikoku) type = i > 0 && lv >= 8 && k < 25 ? EntityInit.KIKOKU_KANABOU.get() : k < 60 ? EntityInit.KIKOKU_YATOU.get() : EntityInit.KIKOKU_YUMI.get();
            else type = night && lv >= 6 && k < 35 ? EntityInit.KOKUJOU_KAGE.get() : lv >= 12 && k < 50 && i > 1 ? EntityInit.KOKUJOU_GOURIKI.get() : lv >= 3 && k > 70 ? EntityInit.KOKUJOU_JUTSUSHI.get() : EntityInit.KOKUJOU_SHITAPPA.get();
            BlockPos q = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.offset(r.nextInt(5) - 2, 0, r.nextInt(5) - 2));
            if (Math.abs(q.getY() - at.getY()) > 3) q = at;
            Shinobi s = type.create(level);
            if (s == null) continue;
            s.moveTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5, r.nextFloat() * 360, 0);
            if (!level.noCollision(s)) continue;
            s.finalizeSpawn(level, level.getCurrentDifficultyAt(q), MobSpawnType.PATROL, null);
            if (head == null) head = s;
            else s.follow(head);
            level.addFreshEntity(s);
            made++;
        }
        return made;
    }
}
