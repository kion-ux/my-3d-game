package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.input.MoveClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 画面の揺れ。「衝撃の蓄積」を足し込み、その 1.6 乗で揺らす。小さな揺れは控えめに、重なった時だけ激しくなる。
 * <pre>
 * CameraShake.add(0.3F);                     // 自分だけ（反動・着地）
 * CameraShake.at(pos, 0.6F, 32F);            // 爆発。離れるほど弱い
 * </pre>
 * 目安: 0.15 軽い打撃 / 0.3 強打 / 0.45 爆発 / 0.7 大技 / 1.0 S級の最後。照準の判定には影響しない。
 */
public final class CameraShake {
    private static double trauma;
    private static double hold;
    /** 長さを決めた揺れ。trauma とは別に数え、大きいほうを使う */
    private static double timed, timedRate;

    private CameraShake() {}

    public static void add(float strength) {
        trauma = Mth.clamp(trauma + strength, 0, 1);
    }

    /** 長さを決めた揺れ。エフェクトの {@code FxScreen.shake} もここへ届く */
    public static void timed(float strength, int ticks) {
        double s = Mth.clamp(strength, 0F, 1F);
        if (s < timed) return;
        timed = s;
        timedRate = s / Math.max(1, ticks) * 20;
    }

    public static void at(Vec3 pos, float strength, float radius) {
        if (radius <= 0) {
            add(strength);
            return;
        }
        double d = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(pos);
        double k = 1 - d / radius;
        if (k > 0) add((float) (strength * Math.pow(k, 1.3)));
    }

    /** 地鳴りのように、しばらく続く揺れ。毎tick呼ぶ（足し込まず、最低でも strength を保つ） */
    public static void sustain(float strength) {
        hold = Math.max(hold, Mth.clamp(strength, 0F, 1F));
    }

    static void advance(double dt) {
        trauma = Math.max(trauma, hold);
        hold = Math.max(0, hold - dt * 4);
        timed = Math.max(0, timed - timedRate * dt);
        trauma = Math.max(0, trauma - dt * (0.55 + trauma * 1.1));
    }

    private static double level() {
        return Math.pow(Math.max(trauma, timed), 1.6) * MoveClientConfig.SHAKE.get();
    }

    static float pitch() {
        return (float) (level() * 3.4 * noise(0.0, 21));
    }

    static float yaw() {
        return (float) (level() * 2.8 * noise(7.3, 19));
    }

    static float roll() {
        return (float) (level() * 4.2 * noise(3.1, 16));
    }

    /** 位置の揺れ（カメラの右・上方向、ブロック）。壁を突き抜けない程度に小さい */
    static double shiftX() {
        return level() * 0.07 * noise(11.9, 23);
    }

    static double shiftY() {
        return level() * 0.09 * noise(17.7, 25);
    }

    /** 周期の合わない正弦波の重ね合わせ。-1..1 でなめらかに暴れる */
    private static double noise(double seed, double hz) {
        double t = CameraClock.seconds() * hz;
        return (Math.sin(t * 1.0 + seed) + 0.7 * Math.sin(t * 1.83 + seed * 2.1) + 0.45 * Math.sin(t * 3.37 + seed * 3.7)) / 1.9;
    }

    static void clear() {
        trauma = hold = timed = 0;
    }
}
