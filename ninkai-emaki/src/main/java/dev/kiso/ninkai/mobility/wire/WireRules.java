package dev.kiso.ninkai.mobility.wire;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.mobility.MobilityConfig;
import dev.kiso.ninkai.ninja.NinjaData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 先読み（クライアント）と検証（サーバー）が同じ答えを出すための決まり */
public final class WireRules {
    /** 糸を握る手の高さ（足元から）。振り子はこの点で計算する */
    public static final double GRIP = 1.55;

    private WireRules() {}

    public static Vec3 grip(Entity e) {
        return e.position().add(0, GRIP * e.getBbHeight() / 1.8, 0);
    }

    /** 鉤糸を覚えているか。初めは忍具の鉤縄だけで、忍レベルが上がると身につく */
    public static boolean learned(Player p) {
        return p.isCreative() || NinjaData.of(p).level >= MobilityConfig.wireLevel();
    }

    /** 糸が届くまでの tick */
    public static int flight(double distance) {
        return distance < 18 ? 2 : 3;
    }

    /** 鉤が掛かる固さがあるか */
    public static boolean holds(Level level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** 糸引きの相手にできるか */
    public static boolean target(LivingEntity who, Entity e) {
        return e instanceof LivingEntity t && !t.isPassengerOfSameVehicle(who) && Allies.canHarm(who, t);
    }

    /** 手元へ引き寄せられる軽さか。重い相手には自分のほうが飛び込む */
    public static boolean light(LivingEntity t) {
        return !Boss.is(t) && t.getMaxHealth() <= 45F && t.getBbWidth() * t.getBbHeight() < 2.6F;
    }

    /** 糸をつかむ所。生き物は胸 */
    public static Vec3 chest(Entity e) {
        return e.position().add(0, e.getBbHeight() * 0.62, 0);
    }
}
