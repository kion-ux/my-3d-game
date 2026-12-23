package dev.kiso.ninkai.client.hud;

import net.neoforged.neoforge.common.ModConfigSpec;

/** HUDの設定 {@code config/ninkai/hud-client.toml}。値はその場で反映される。 */
public final class HudConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED, SHOW_HINTS, SHOW_YOMI, CROSSHAIR, CALLOUT, NAMEPLATE, MISSIONS, NOTICES, BOSS_BAR, STATUS, REDUCE_MOTION, HIGH_CONTRAST;
    public static final ModConfigSpec.DoubleValue OPACITY, HEADER_SCALE, CENTER_SCALE, CALLOUT_SCALE, IDLE_ALPHA, IDLE_SECONDS;
    public static final ModConfigSpec.IntValue HEADER_X, HEADER_Y, GAUGE_X, GAUGE_Y;
    public static final ModConfigSpec.BooleanValue IDLE_FADE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("忍モードのHUD").push("general");
        ENABLED = b.comment("HUDを表示する").define("enabled", true);
        OPACITY = b.comment("HUD全体の濃さ").defineInRange("opacity", 1.0, 0.2, 1.0);
        HIGH_CONTRAST = b.comment("文字の縁取りと下地を濃くする（明るい場所や弱視の方向け）").define("highContrast", false);
        REDUCE_MOTION = b.comment("揺れ・拡大・飛沫の動きを減らす").define("reduceMotion", false);
        b.pop().comment("左上: 系統と選択中の術").push("header");
        HEADER_SCALE = b.comment("大きさ").defineInRange("scale", 1.0, 0.5, 2.0);
        HEADER_X = b.comment("左端からの位置").defineInRange("x", 8, 0, 2000);
        HEADER_Y = b.comment("上端からの位置").defineInRange("y", 6, 0, 2000);
        SHOW_HINTS = b.comment("キーの案内を出す（慣れたら消せる）").define("showHints", true);
        SHOW_YOMI = b.comment("術名の読みを出す").define("showReading", true);
        IDLE_FADE = b.comment("何もしない間は薄くする").define("idleFade", true);
        IDLE_SECONDS = b.comment("薄くなるまでの秒数").defineInRange("idleSeconds", 8.0, 1.0, 120.0);
        IDLE_ALPHA = b.comment("薄くなった時の濃さ").defineInRange("idleOpacity", 0.45, 0.0, 1.0);
        b.pop().comment("下: チャクラとスタミナ（バニラの体力や満腹度の一段上に並ぶ）").push("gauges");
        GAUGE_X = b.comment("左右のずれ").defineInRange("x", 0, -2000, 2000);
        GAUGE_Y = b.comment("上下のずれ（正で上）").defineInRange("y", 0, -200, 2000);
        b.pop().comment("中央: 照準・印・溜め・追撃").push("center");
        CROSSHAIR = b.comment("忍モード中は専用の照準を使う").define("crosshair", true);
        CENTER_SCALE = b.comment("印の帯と案内の大きさ").defineInRange("scale", 1.0, 0.5, 2.0);
        CALLOUT = b.comment("発動した術の名を大きく出す").define("callout", true);
        CALLOUT_SCALE = b.comment("術名の大きさ").defineInRange("calloutScale", 1.0, 0.4, 2.0);
        b.pop().comment("そのほか").push("extra");
        STATUS = b.comment("持続中の術と状態異常を出す").define("status", true);
        NAMEPLATE = b.comment("狙っている相手の名札を出す").define("nameplate", true);
        MISSIONS = b.comment("任務の進み具合を出す").define("missions", true);
        NOTICES = b.comment("習得・レベルアップなどの知らせを出す").define("notices", true);
        BOSS_BAR = b.comment("この作品のボスの体力を筆の帯で出す").define("bossBar", true);
        b.pop();
        SPEC = b.build();
    }

    private HudConfig() {}

    static float opacity() {
        return OPACITY.get().floatValue();
    }

    static boolean calm() {
        return REDUCE_MOTION.get();
    }
}
