package dev.kiso.ninkai.client.model;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * モデル共通の時計。ゲームの tick で進み、一時停止・{@code /tick freeze} で止まる。インベントリの試着人形のように tick されない実体も
 * 同じ時計で動かせる。
 */
public final class NkClock {
    private static long ticks;
    private static int frame;
    private static boolean world;

    private NkClock() {}

    /** 今の時刻(tick、端数込み)。描画中に呼ぶ */
    public static double now() {
        Minecraft mc = Minecraft.getInstance();
        boolean frozen = mc.level != null && !mc.level.tickRateManager().runsNormally();
        return ticks + (frozen ? 0 : mc.getTimer().getGameTimeDeltaPartialTick(false));
    }

    /** 描画フレームの通し番号。1フレームに何度描かれても（影・輪郭・試着人形）姿勢の計算は1回で済ませるための鍵 */
    public static int frame() {
        return frame;
    }

    /** いま描いているのがワールドの中か（false = GUI）。PoseStack がカメラ基準・ワールド軸の時だけ true */
    public static boolean inWorld() {
        return world;
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused() && mc.level.tickRateManager().runsNormally()) ticks++;
    }

    static void beginFrame() {
        frame++;
        world = false;
    }

    static void beginWorld() {
        world = true;
    }

    static void endWorld() {
        world = false;
    }

    public static Vec3 camera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }
}
