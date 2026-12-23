package dev.kiso.ninkai.mobility;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 照準の生データの置き場。使う側は {@link dev.kiso.ninkai.ninja.Aim} を通すこと。 */
public final class AimData {
    private AimData() {}

    /** カメラ位置 − 目の位置。一人称なら 0 */
    public static Vec3 offset(LivingEntity who) {
        return who.getData(MobilityInit.RUNTIME).aimOffset;
    }

    public static int locked(LivingEntity who) {
        return who.getData(MobilityInit.RUNTIME).lockedId;
    }

    /** 本人のクライアントが自分の画面用に書く（サーバーへは AimPayload で送る） */
    public static void set(LivingEntity who, Vec3 offset, int lockedId) {
        MobilityRuntime rt = who.getData(MobilityInit.RUNTIME);
        rt.aimOffset = offset;
        rt.lockedId = lockedId;
    }
}
