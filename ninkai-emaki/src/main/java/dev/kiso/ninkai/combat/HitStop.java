package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.combat.net.HitStopPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 当たった瞬間の「間」。その実体だけが数tick止まり、明けた瞬間に吹き飛ぶ。世界全体は止めないので多人数でも破綻しない。
 * クライアント側では {@code client.combat.HitStopClient} がアニメの時間と体の震えを扱う。
 */
public final class HitStop {
    private HitStop() {}

    public static void apply(ServerLevel level, int ticks, LivingEntity... who) {
        long until = level.getGameTime() + ticks;
        for (LivingEntity e : who) {
            if (e == null) continue;
            CombatState s = CombatState.of(e);
            if (s.hitstopUntil >= until) continue;
            s.hitstopUntil = until;
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, new HitStopPayload(e.getId(), (byte) ticks));
        }
    }

    /** ヒットストップが明けたら velocity で飛ばす。止まっていなければすぐ飛ばす */
    static void launch(ServerLevel level, LivingEntity target, Vec3 velocity, int stop) {
        CombatState s = CombatState.of(target);
        if (stop <= 0) {
            set(target, velocity);
            return;
        }
        boolean waiting = s.pendingVelocity != null;
        s.pendingVelocity = velocity;
        if (waiting) return;
        Later.repeat(level, 0, i -> {
            if (target.isRemoved() || s.pendingVelocity == null) return false;
            if (level.getGameTime() < s.hitstopUntil) {
                target.setDeltaMovement(Vec3.ZERO);
                return true;
            }
            Vec3 v = s.pendingVelocity;
            s.pendingVelocity = null;
            set(target, v);
            return false;
        });
    }

    /** 実体へ速度を与え、プレイヤー本人にも届ける */
    public static void set(LivingEntity target, Vec3 velocity) {
        target.setDeltaMovement(velocity);
        target.hasImpulse = true;
        target.hurtMarked = true;
        if (velocity.y > 0.05) target.setOnGround(false);
    }
}
