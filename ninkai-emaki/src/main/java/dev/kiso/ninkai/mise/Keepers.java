package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.world.NpcSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;

/** 設計図の目印に商人を立たせる。{@code c.npc(x, y, z, "shopkeeper", facing, shop="makimono")} */
final class Keepers {
    private Keepers() {}

    static boolean spawn(ServerLevelAccessor world, NpcSpawner.Spot spot) {
        String shop = spot.data().getOrDefault("shop", "");
        if (shop.isEmpty() || shop.equals("yado")) return false;
        BlockPos p = spot.pos();
        // 帳場が半段高い店は、目印のあった所の床をここで塞ぐ(目印は置く時に空になる)
        Block dan = spot.data().containsKey("dan") ? BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(spot.data().get("dan"))) : Blocks.AIR;
        if (dan instanceof SlabBlock) world.setBlock(p, dan.defaultBlockState(), Block.UPDATE_CLIENTS);
        // 店ごとに決まった人。里が同じでも場所が違えば別人
        long seed = p.asLong() * 0x9E3779B97F4A7C15L ^ world.getLevel().getSeed();
        String from = spot.settlement().getPath(), village = "";
        for (String v : new String[] {"homura", "mio", "hayate", "ikazuchi", "iwao"}) if (from.contains(v) || spot.building().getPath().startsWith(v)) village = v;
        return stand(world, p, spot.facing().toYRot(), Trade.of(shop), seed, village) != null;
    }

    static Shounin stand(ServerLevelAccessor world, BlockPos p, float yaw, Trade trade, long seed, String village) {
        Shounin s = MiseInit.SHOUNIN.get().create(world.getLevel());
        if (s == null) return null;
        s.dress(trade, seed, village);
        s.moveTo(p.getX() + 0.5, p.getY() + (world.getBlockState(p).getBlock() instanceof SlabBlock ? 0.5 : 0), p.getZ() + 0.5, yaw, 0F);
        s.yBodyRot = yaw;
        s.setYHeadRot(yaw);
        s.station(p, yaw);
        s.finalizeSpawn(world, world.getCurrentDifficultyAt(p), MobSpawnType.STRUCTURE, null);
        world.addFreshEntityWithPassengers(s);
        return s;
    }
}
