package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.input.MoveClientConfig;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 大跳びの一瞬、踏み切った足元から体を見上げる（三人称だけ）。位置と向きだけを借りるので操作は奪わない。
 * 「大技の短いカメラ演出」の設定が切なら出ない。
 */
public final class LeapCamera {
    private static final double IN = 0.07, OUT = 0.34;
    private static double t = -1, hold;
    private static Vec3 spot = Vec3.ZERO;
    private static float yaw;

    private LeapCamera() {}

    /** @param dir 跳ぶ向き @param charge 溜まり具合 0..1 */
    public static void start(LocalPlayer p, Vec3 dir, float charge) {
        if (!MoveClientConfig.CINEMATIC.get() || Minecraft.getInstance().options.getCameraType() != net.minecraft.client.CameraType.THIRD_PERSON_BACK) return;
        yaw = p.getYRot();
        Vec3 back = Vec3.directionFromRotation(0, yaw).scale(-1.15), side = Vec3.directionFromRotation(0, yaw + 90).scale(0.45);
        Vec3 foot = p.position().add(0, 0.28, 0), d = back.add(side);
        spot = foot.add(d.scale(ShoulderCamera.sweep(p, foot, d)));
        hold = 0.36 + 0.26 * charge;
        t = 0;
    }

    static void clear() {
        t = -1;
    }

    /** @return 足元からの眺めに置き換えた結果。出ていなければ null */
    @Nullable
    static CameraClient.Result place(LocalPlayer p, net.minecraft.client.Camera cam, Vec3 pos, float partial, double dt) {
        if (t < 0) return null;
        t += dt;
        double w = t < IN ? t / IN : t < IN + hold ? 1 : 1 - (t - IN - hold) / OUT;
        if (w <= 0 || p.onGround() && t > 0.3 || !Minecraft.getInstance().options.getCameraType().equals(net.minecraft.client.CameraType.THIRD_PERSON_BACK)) {
            t = -1;
            return null;
        }
        w = w * w * (3 - 2 * w);
        Vec3 d = p.getPosition(partial).add(0, 0.9, 0).subtract(spot);
        double flat = d.horizontalDistance();
        // 真上に近いと向きが暴れるので、跳んだ時の向きへ寄せる
        float to = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F;
        to = yaw + Mth.wrapDegrees(to - yaw) * (float) Mth.clamp((flat - 0.8) / 3, 0, 1);
        float up = (float) -(Mth.atan2(d.y, Math.max(flat, 0.01)) * Mth.RAD_TO_DEG);
        up = Mth.clamp(up + 5F, -86F, 30F);
        float k = (float) w;
        return new CameraClient.Result(pos.lerp(spot, w), cam.getYRot() + Mth.wrapDegrees(to - cam.getYRot()) * k, Mth.lerp(k, cam.getXRot(), up), cam.getRoll() * (1 - k), true, true);
    }
}
