package dev.kiso.ninkai.dev;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 撮影用カメラ。固定・対象を中心とした周回・追い撮り（その場から対象を見続ける）。どれも時間をかけて別の構図へ滑らかに移れる。 */
public final class DevCamera {
    public record View(Vec3 pos, float yaw, float pitch) {}

    private enum Mode { OFF, LOOK, ORBIT, TRACK }

    private static Mode mode = Mode.OFF;
    /** LOOK: 位置xyz 注視点xyz / ORBIT: 距離 方位 俯角 高さ / TRACK: 位置xyz 注視の高さ */
    private static double[] from = new double[6], to = new double[6];
    private static double start, length;
    private static boolean relativeToBody = true;
    private static int tick;

    private DevCamera() {}

    static void tick() {
        tick++;
    }

    public static boolean active() {
        return mode != Mode.OFF;
    }

    public static void off() {
        mode = Mode.OFF;
    }

    private static void set(Mode m, int ticks, double... v) {
        double[] next = new double[6];
        System.arraycopy(v, 0, next, 0, v.length);
        from = ticks > 0 && m == mode ? now(tick) : next;
        to = next;
        mode = m;
        start = tick;
        length = ticks;
    }

    private static double[] now(double time) {
        double k = length <= 0 ? 1 : Mth.clamp((time - start) / length, 0, 1);
        k = k * k * k * (k * (k * 6 - 15) + 10);
        double[] v = new double[6];
        for (int i = 0; i < 6; i++) v[i] = from[i] + (to[i] - from[i]) * k;
        return v;
    }

    public static void fixed(Vec3 pos, float yaw, float pitch) {
        lookAt(pos, pos.add(Vec3.directionFromRotation(pitch, yaw).scale(10)), 0);
    }

    /** pos から target を見る */
    public static void lookAt(Vec3 pos, Vec3 target, int ticks) {
        set(Mode.LOOK, ticks, pos.x, pos.y, pos.z, target.x, target.y, target.z);
    }

    /** pos に立ってプレイヤーを追い続ける */
    public static void track(Vec3 pos, double height, int ticks) {
        set(Mode.TRACK, ticks, pos.x, pos.y, pos.z, height);
    }

    /** プレイヤー中心の周回カメラ。yaw=0 で正面から、180 で背後から写す。 */
    public static void orbit(double distance, float yawOffset, float pitch, double height, boolean relative, int ticks) {
        relativeToBody = relative;
        set(Mode.ORBIT, ticks, distance, yawOffset, pitch, height);
    }

    public static View resolve(Entity entity, float partial) {
        if (mode == Mode.OFF) return null;
        double[] v = now(tick + partial);
        if (mode == Mode.ORBIT) {
            float viewYaw = (relativeToBody ? entity.getViewYRot(partial) : 0F) + (float) v[1] + 180F;
            Vec3 center = entity.getPosition(partial).add(0, v[3], 0);
            return new View(center.subtract(Vec3.directionFromRotation((float) v[2], viewYaw).scale(v[0])), viewYaw, (float) v[2]);
        }
        Vec3 pos = new Vec3(v[0], v[1], v[2]);
        Vec3 d = (mode == Mode.LOOK ? new Vec3(v[3], v[4], v[5]) : entity.getPosition(partial).add(0, v[3], 0)).subtract(pos);
        return new View(pos, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F, (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
    }
}
