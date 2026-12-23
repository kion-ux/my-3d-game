package dev.kiso.ninkai.client.core;

import dev.kiso.ninkai.jutsu.HandSign;
import net.minecraft.resources.ResourceLocation;

/**
 * 入力 → サーバーへの操作窓口（クライアント専用）。入力担当と HUD はこのメソッドだけを呼ぶ。通信と検証はコア担当が実装する。
 */
public final class CastControl {
    private CastControl() {}

    public static void setNinjaMode(boolean on) {}

    /** 発動キー押下: 術の詠唱を始める（印は自動で結ばれる） */
    public static void press(ResourceLocation jutsu) {}

    /** 発動キーを離した（CHARGE の発射 / CHANNEL の終了） */
    public static void release() {}

    /** 詠唱・持続・術装モードの中断 */
    public static void cancel() {}

    /** 手動結印: 開始 → 1つずつ結ぶ → 終了（cast=true なら一致した術を発動） */
    public static void manualBegin() {}

    public static void manualSign(HandSign sign) {}

    public static void manualEnd(boolean cast) {}

    /** 追撃（派生技）の受付中か。HUD の「左クリックで◯◯」表示にも使う */
    public static boolean followUpReady() {
        return false;
    }

    /** 受付中の追撃技の言語キー。受付中でなければ null */
    public static String followUpKey() {
        return null;
    }

    public static void followUp() {}

    /** 術装モード中の操作 */
    public static void modeSlot(int slot) {}

    public static void modePrimary(boolean pressed) {}

    public static void modeSecondary(boolean pressed) {}

    public static void modeSpecial(boolean pressed) {}
}
