package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.world.Settlements;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** 旅の行商人。日に一度ほど、道や里の近くで荷を下ろして店を開き、日が変わる頃に発つ */
final class Peddlers {
    /** 見回りの間(tick)と、その度に来る見込み。昼の間に一度会うか会わないか */
    private static final int EVERY = 1200;
    private static final float CHANCE = 0.05F;

    private Peddlers() {}

    static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD || level.getGameTime() % EVERY != 517) return;
        if (!MiseConfig.PEDDLERS.get() || !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DO_TRADER_SPAWNING)) return;
        long time = level.getDayTime() % 24000;
        if (time > 11500 && time < 23500 || level.isRaining()) return;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || level.random.nextFloat() >= CHANCE) continue;
            if (!level.getEntitiesOfClass(Shounin.class, new AABB(p.blockPosition()).inflate(96), s -> s.trade().roams()).isEmpty()) continue;
            BlockPos at = find(level, p.blockPosition(), level.random);
            if (at == null) continue;
            float yaw = (float) Math.toDegrees(Math.atan2(-(p.getX() - at.getX()), p.getZ() - at.getZ()));
            String village = Settlements.at(level, at).map(s -> s.village()).orElse("");
            Shounin s = Keepers.stand(level, at, yaw, Trade.GYOUSHOU, level.random.nextLong(), village);
            if (s != null) s.leaveAt(level.getGameTime() + (24000 - time) + 11000);
        }
    }

    /** 道を先に、無ければ開けた草地。プレイヤーの見ていない間合い */
    private static BlockPos find(ServerLevel level, BlockPos from, RandomSource r) {
        BlockPos meadow = null;
        for (int i = 0; i < 48; i++) {
            float a = r.nextFloat() * Mth.TWO_PI, d = 26 + r.nextFloat() * 26;
            int x = from.getX() + Mth.floor(Mth.cos(a) * d), z = from.getZ() + Mth.floor(Mth.sin(a) * d);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (Math.abs(p.getY() - from.getY()) > 14 || !level.getFluidState(p.below()).isEmpty()) continue;
            boolean flat = true;
            for (int dx = -1; dx <= 1 && flat; dx++) for (int dz = -1; dz <= 1 && flat; dz++) {
                flat = Math.abs(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - p.getY()) <= 0 && level.getFluidState(p.offset(dx, -1, dz)).isEmpty();
            }
            if (!flat || !level.canSeeSky(p)) continue;
            BlockState on = level.getBlockState(p.below());
            String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(on.getBlock()).getPath();
            if (on.is(net.minecraft.world.level.block.Blocks.DIRT_PATH) || name.startsWith("michi") || name.contains("path")) return p;
            if (meadow == null && on.is(BlockTags.DIRT)) meadow = p;
        }
        return meadow;
    }
}
