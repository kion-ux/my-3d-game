package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.combat.clash.Mokujin;
import dev.kiso.ninkai.world.NpcSpawner;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 設計図の目印に里の人を立たせる。{@code c.npc(x, y, z, "villager", "south")}。役の名は {@link Yaku#of}。
 * {@code post="patrol"} などを書けば門番の持ち場の守り方が変わる。{@code mokujin} は打ち込み木人を据える。
 */
final class Hitobito {
    private static final String[] VILLAGES = {"homura", "mio", "hayate", "ikazuchi", "iwao"};

    private Hitobito() {}

    static boolean spawn(ServerLevelAccessor world, NpcSpawner.Spot spot) {
        BlockPos p = spot.pos();
        float yaw = spot.facing().toYRot();
        if (spot.role().equals("mokujin")) {
            Mokujin m = Mokujin.TYPE.get().create(world.getLevel());
            if (m == null) return false;
            put(world, m, p, yaw);
            world.addFreshEntityWithPassengers(m);
            return true;
        }
        Yaku y = Yaku.of(spot.role());
        if (y == null) return false;
        // 同じ場所には、世界ごとに決まった人
        long seed = mix(p.asLong() * 0x9E3779B97F4A7C15L ^ world.getLevel().getSeed());
        String village = "";
        for (String v : VILLAGES) if (spot.settlement().getPath().contains(v) || spot.building().getPath().startsWith(v + "/")) village = v;
        if (y == Yaku.SATOBITO && Math.floorMod(seed, 8L) == 0) y = Yaku.SOUJI;
        return stand(world, p, yaw, y, seed, village, spot.data().getOrDefault("post", "watch")) != null;
    }

    @Nullable
    static Mob stand(ServerLevelAccessor world, BlockPos p, float yaw, Yaku y, long seed, String village, String post) {
        Mob who;
        if (y.guards()) {
            SatoShinobi s = (y == Yaku.MONBAN ? SatoInit.MONBAN : SatoInit.NINJA).get().create(world.getLevel());
            if (s == null) return null;
            s.belong(village);
            put(world, s, p, yaw);
            s.station(p, y == Yaku.MONBAN ? post : "", yaw);
            who = s;
        } else {
            Satobito s = SatoInit.SATOBITO.get().create(world.getLevel());
            if (s == null) return null;
            s.dress(y, seed, village);
            put(world, s, p, yaw);
            s.station(p, yaw);
            who = s;
        }
        who.finalizeSpawn(world, world.getCurrentDifficultyAt(p), MobSpawnType.STRUCTURE, null);
        world.addFreshEntityWithPassengers(who);
        return who;
    }

    /** 半ブロックの床や畳の上なら、その高さへ */
    private static void put(ServerLevelAccessor world, Mob who, BlockPos p, float yaw) {
        BlockState s = world.getBlockState(p);
        var shape = s.getCollisionShape(world, p);
        double up = shape.isEmpty() ? 0 : Math.min(1, shape.max(net.minecraft.core.Direction.Axis.Y));
        who.moveTo(p.getX() + 0.5, p.getY() + up, p.getZ() + 0.5, yaw, 0F);
        who.yBodyRot = yaw;
        who.setYHeadRot(yaw);
    }

    private static long mix(long v) {
        v = (v ^ v >>> 30) * 0xBF58476D1CE4E5B9L;
        v = (v ^ v >>> 27) * 0x94D049BB133111EBL;
        return v ^ v >>> 31;
    }
}
