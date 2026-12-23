package dev.kiso.ninkai.dev;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 撮影用カメラの状態。固定視点か、対象を中心とした周回視点。 */
public final class DevCamera {
    public record View(Vec3 pos, float yaw, float pitch) {}

    private enum Mode { OFF, FIXED, ORBIT }

    private static Mode mode = Mode.OFF;
    private static Vec3 fixedPos = Vec3.ZERO;
    private static float yaw, pitch;
    private static double distance, height;
    private static boolean relativeToBody;

    private DevCamera() {}

    public static boolean active() {
        return mode != Mode.OFF;
    }

    public static void off() {
        mode = Mode.OFF;
    }

    public static void fixed(Vec3 pos, float yaw, float pitch) {
        mode = Mode.FIXED;
        fixedPos = pos;
        DevCamera.yaw = yaw;
        DevCamera.pitch = pitch;
    }

    /** pos から target を見る固定カメラ */
    public static void lookAt(Vec3 pos, Vec3 target) {
        Vec3 d = target.subtract(pos);
        fixed(pos, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F, (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    /** プレイヤー中心の周回カメラ。yawOffset=0 で正面から、180 で背後から写す。 */
    public static void orbit(double distance, float yawOffset, float pitch, double height, boolean relativeToBody) {
        mode = Mode.ORBIT;
        DevCamera.distance = distance;
        DevCamera.yaw = yawOffset;
        DevCamera.pitch = pitch;
        DevCamera.height = height;
        DevCamera.relativeToBody = relativeToBody;
    }

    public static View resolve(Entity entity, float partial) {
        switch (mode) {
            case FIXED:
                return new View(fixedPos, yaw, pitch);
            case ORBIT: {
                float base = relativeToBody ? entity.getViewYRot(partial) : 0F;
                float viewYaw = base + yaw + 180F;
                Vec3 center = entity.getPosition(partial).add(0, height, 0);
                Vec3 dir = Vec3.directionFromRotation(pitch, viewYaw);
                return new View(center.subtract(dir.scale(distance)), viewYaw, pitch);
            }
            default:
                return null;
        }
    }
}
