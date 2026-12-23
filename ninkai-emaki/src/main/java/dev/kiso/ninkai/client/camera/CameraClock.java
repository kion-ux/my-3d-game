package dev.kiso.ninkai.client.camera;

/** カメラ演出の時計。ゲーム時間で進むので、一時停止や /tick rate の影響を世界と同じだけ受ける。 */
final class CameraClock {
    private static int ticks;
    private static double last = -1;
    private static double now;

    private CameraClock() {}

    static void tick() {
        ticks++;
    }

    /** フレームの始めに1回。戻り値は前フレームからの経過秒（同じフレームで再び呼ばれたら 0） */
    static double advance(float partial) {
        now = (ticks + partial) / 20.0;
        double dt = last < 0 ? 0 : Math.max(0, Math.min(0.25, now - last));
        last = now;
        return dt;
    }

    static double seconds() {
        return now;
    }

    /** 1秒あたり rate の速さで目標へ寄る割合 */
    static double approach(double rate, double dt) {
        return 1 - Math.exp(-rate * dt);
    }
}
