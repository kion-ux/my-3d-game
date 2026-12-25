package dev.kiso.ninkai.client.hud;

import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.GameType;

/**
 * 1フレームぶんの「いま」。各部品はここから読むだけにして、値の取り方と時間の数え方を1か所に集める。
 * 時間は秒。一時停止中は進まない。
 */
final class Hud {
    static final Minecraft MC = Minecraft.getInstance();
    static Ink ink;
    static KitSprites art;
    /** 画面の広さ（GUI単位） */
    static float w, h;
    /** 前のフレームからの秒数と、起動からの秒数 */
    static float dt, now;
    static float partial;
    static LocalPlayer player;
    static NinjaData data;
    static NinjaStatus status;
    static CastState cast;
    /** 0=忍モード外、1=忍モード。切替時に滑らかに動く */
    static float mode;
    /** 左上の情報が占める範囲。ほかの部品とバニラの表示が避けるために使う */
    static float headerRight, headerRowBottom, headerBottom, infoRight;
    /** ボスの体力が並ぶ下端（0=無し）と、バニラの効果アイコンの列数 */
    static float bossBottom;
    /** 右上の効果アイコンの下端（0=無し） */
    static float effectBottom;
    /** 照準の下に積む部品の、次の位置（中心からの距離） */
    static float below;
    private static long last;
    private static double clock;

    private Hud() {}

    /** フレームの最初の部品が呼ぶ。表示してよい状況なら true */
    static boolean begin(DeltaTracker tracker) {
        long t = net.minecraft.Util.getNanos();
        float step = last == 0 ? 0F : Math.min(0.1F, (t - last) / 1.0E9F);
        last = t;
        player = MC.player;
        if (player == null || MC.level == null) {
            mode = 0F;
            return false;
        }
        dt = MC.isPaused() ? 0F : step;
        clock += dt;
        now = (float) (clock % 100_000.0);
        partial = tracker.getGameTimeDeltaPartialTick(false);
        data = NinjaData.of(player);
        status = NinjaStatus.of(player);
        cast = CastState.of(player);
        art = KitSprites.get();
        below = 20F;
        boolean on = status.ninjaMode && HudConfig.ENABLED.get() && MC.gameMode != null && MC.gameMode.getPlayerMode() != GameType.SPECTATOR;
        mode = dev.kiso.ninkai.client.gui.kit.Motion.toward(mode, on && !Stage.isQuiet() ? 1F : 0F, dt * 5F);
        return true;
    }

    static boolean ready() {
        return player != null && MC.level != null && player == MC.player;
    }

    static Ink on(GuiGraphics g) {
        ink = Ink.on(g).alpha(HudConfig.opacity());
        w = g.guiWidth();
        h = g.guiHeight();
        return ink;
    }

    /** F3 を開いている間は左上を空ける */
    static boolean debugOpen() {
        return MC.getDebugOverlay().showDebugScreen();
    }

    /** 明るい背景でも読めるようにする文字の縁 */
    static void outline() {
        boolean strong = HudConfig.HIGH_CONTRAST.get();
        ink.outline(Kit.alpha(0xFF0C0A10, strong ? 1F : 0.72F), strong ? 0.8F : 0.5F);
    }
}
