package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.client.hud.NinkaiHud;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 術の演出で画面が重くなった時だけ、品質を一段ずつ自動で下げる番人。
 *
 * <p>「術が出ていない時の1枚の時間」と「術が出ている時の1枚の時間」を比べ、術のせいで遅くなったと言える時だけ働く。
 * もともと遅い環境（地形や他のMODが重い）や、上限FPSを低くしている人の品質は下げない。下げた品質はその回の起動の間だけ続く。
 */
final class FxGovernor {
    /** 見張りの窓。この秒数ぶん術の出ている画面を見てから決める */
    private static final double WINDOW = 2.0;
    private static final double SLOW = 1 / 40.0, RATIO = 1.45;
    /** 「術が出ている」とみなす四角形の数 */
    private static final int BUSY = 500, IDLE = 60;

    private static long last;
    private static double base, busyTime, busyFrames, slowFrames;
    private static int drop;
    /** 撮影では品質が途中で変わらないように止める */
    static boolean enabled = true;

    private FxGovernor() {}

    /** 設定の品質から、自動で下げた段数を引く */
    static FxQuality limit(FxQuality q) {
        return drop == 0 || !on() ? q : FxQuality.values()[Math.max(0, q.ordinal() - drop)];
    }

    private static boolean on() {
        return enabled && FxConfig.loaded() && FxConfig.AUTO.get() && !FxQuality.pinned();
    }

    /** 1枚描くたびに1回。{@code quads} はその1枚で術が使った四角形の数 */
    static void frame(int quads) {
        long now = System.nanoTime();
        double dt = (now - last) / 1e9;
        last = now;
        Minecraft mc = Minecraft.getInstance();
        // 画面を開いている間・裏に回っている間・地形の読み込みなどの一瞬の引っかかりは数えない
        if (!on() || dt <= 0 || dt > 0.25 || mc.screen != null || mc.isPaused() || !mc.isWindowActive()) return;
        if (quads <= IDLE) {
            base = base == 0 ? dt : base + (dt - base) * Math.min(1, dt / 1.5);
        } else if (quads >= BUSY && base > 0) {
            busyTime += dt;
            busyFrames++;
            if (dt > SLOW && dt > base * RATIO) slowFrames++;
            if (busyTime < WINDOW) return;
            boolean slow = slowFrames / busyFrames > 0.6;
            busyTime = busyFrames = slowFrames = 0;
            if (slow && FxQuality.current() != FxQuality.LOW) {
                if (drop++ == 0) NinkaiHud.notice(NinkaiHud.Seal.INFO, Component.translatable("hud.ninkai.fx_lighter"), Component.translatable("hud.ninkai.fx_lighter.detail"));
            }
        }
    }

    /** 設定を変えた時は、その人の選んだ品質からやり直す */
    static void reset() {
        drop = 0;
        busyTime = busyFrames = slowFrames = 0;
    }
}
