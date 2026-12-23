package dev.kiso.ninkai.ninja;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/**
 * 術者が「どこを狙っているか」（サーバー側）。肩越し三人称ではカメラの視線と目の視線がずれるため、
 * クライアントが送った照準点を検証して使う。無ければ目の視線で代用する。実装は移動・入力・カメラ担当が育てる。
 */
public final class Aim {
    private Aim() {}

    /** 照準点（地形に当たる点、または maxRange 先）。エンティティへの吸着はしない */
    public static Vec3 point(LivingEntity who, double maxRange) {
        Vec3 eye = who.getEyePosition();
        Vec3 end = eye.add(who.getLookAngle().scale(maxRange));
        return who.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getLocation();
    }

    /** 目の位置から照準点への向き */
    public static Vec3 direction(LivingEntity who, double maxRange) {
        Vec3 d = point(who, maxRange).subtract(who.getEyePosition());
        return d.lengthSqr() < 1.0E-4 ? who.getLookAngle() : d.normalize();
    }

    /** ロックオン中の相手のID。無ければ -1 */
    public static int lockedTarget(LivingEntity who) {
        return -1;
    }
}
