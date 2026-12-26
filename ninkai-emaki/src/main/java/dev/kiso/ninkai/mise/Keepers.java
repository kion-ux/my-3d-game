package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.world.NpcSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ServerLevelAccessor;

/** 設計図の目印に商人を立たせる。{@code c.npc(x, y, z, "shopkeeper", facing, shop="makimono")} */
final class Keepers {
    private Keepers() {}

    static boolean spawn(ServerLevelAccessor world, NpcSpawner.Spot spot) {
        String shop = spot.data().getOrDefault("shop", "");
        if (shop.isEmpty() || shop.equals("yado")) return false;
        BlockPos p = spot.pos();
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
        s.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, yaw, 0F);
        s.yBodyRot = yaw;
        s.setYHeadRot(yaw);
        s.station(p, yaw);
        s.finalizeSpawn(world, world.getCurrentDifficultyAt(p), MobSpawnType.STRUCTURE, null);
        world.addFreshEntityWithPassengers(s);
        return s;
    }
}
