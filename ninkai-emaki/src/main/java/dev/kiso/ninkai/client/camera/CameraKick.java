package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.input.MoveClientConfig;

/**
 * 視点を一瞬はじいて、すぐ元へ戻す（反動・衝撃・踏み込み）。角度は度。負の pitch で上へ跳ねる。
 * 実際の視線は変えないので、照準はずれない。
 */
public final class CameraKick {
    /** ばねの速さ。約0.06秒で最大になり、約0.3秒で戻る */
    private static final double W = 16;
    private static final double[] X = new double[3];
    private static final double[] V = new double[3];
    private static double fov, fovRate;

    private CameraKick() {}

    public static void add(float pitch, float yaw, float roll) {
        double k = W * Math.E;
        V[0] += pitch * k;
        V[1] += yaw * k;
        V[2] += roll * k;
    }

    /** 視野角を一瞬だけ変える。amount=割合（0.15 で広がる、負で寄る）。ticks かけて戻る */
    public static void fov(float amount, int ticks) {
        fov = amount;
        fovRate = Math.abs(amount) / Math.max(1, ticks) * 20;
    }

    static void advance(double dt) {
        for (int n = (int) Math.ceil(dt / 0.008); n > 0; n--) {
            double h = dt / Math.ceil(dt / 0.008);
            for (int i = 0; i < 3; i++) {
                V[i] += (-W * W * X[i] - 2 * W * V[i]) * h;
                X[i] += V[i] * h;
            }
        }
        fov = fov > 0 ? Math.max(0, fov - fovRate * dt) : Math.min(0, fov + fovRate * dt);
    }

    static float get(int axis) {
        return (float) (X[axis] * MoveClientConfig.KICK.get());
    }

    static double fovScale() {
        return 1 + fov * MoveClientConfig.SPEED_FOV.get();
    }

    static void clear() {
        for (int i = 0; i < 3; i++) X[i] = V[i] = 0;
        fov = 0;
    }
}
