package dev.kiso.ninkai.client.hud;

import net.neoforged.neoforge.common.ModConfigSpec;

/** HUDの設定 {@code config/ninkai/hud-client.toml}。値はその場で反映される。 */
public final class HudConfig {
    private static final String T = "ninkai.configuration.hud_client.";
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED, SHOW_HINTS, SHOW_YOMI, CROSSHAIR, CALLOUT, NAMEPLATE, MISSIONS, NOTICES, BOSS_BAR, STATUS, REDUCE_MOTION, HIGH_CONTRAST;
    public static final ModConfigSpec.DoubleValue OPACITY, HEADER_SCALE, CENTER_SCALE, CALLOUT_SCALE, IDLE_ALPHA, IDLE_SECONDS;
    public static final ModConfigSpec.IntValue HEADER_X, HEADER_Y, GAUGE_X, GAUGE_Y;
    public static final ModConfigSpec.BooleanValue IDLE_FADE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("忍モードのHUD").translation(T + "general").push("general");
        ENABLED = b.comment("HUDを表示する").translation(T + "enabled").define("enabled", true);
        OPACITY = b.comment("HUD全体の濃さ").translation(T + "opacity").defineInRange("opacity", 1.0, 0.2, 1.0);
        HIGH_CONTRAST = b.comment("文字の縁取りと下地を濃くする（明るい場所や弱視の方向け）").translation(T + "highContrast").define("highContrast", false);
        REDUCE_MOTION = b.comment("揺れ・拡大・飛沫の動きを減らす").translation(T + "reduceMotion").define("reduceMotion", false);
        b.pop().comment("左上: 系統と選択中の術").translation(T + "header").push("header");
        HEADER_SCALE = b.comment("大きさ").translation(T + "scale").defineInRange("scale", 1.0, 0.5, 2.0);
        HEADER_X = b.comment("左端からの位置").translation(T + "x").defineInRange("x", 8, 0, 2000);
        HEADER_Y = b.comment("上端からの位置").translation(T + "y").defineInRange("y", 6, 0, 2000);
        SHOW_HINTS = b.comment("キーの案内を出す（慣れたら消せる）").translation(T + "showHints").define("showHints", true);
        SHOW_YOMI = b.comment("術名の読みを出す").translation(T + "showReading").define("showReading", true);
        IDLE_FADE = b.comment("何もしない間は薄くする").translation(T + "idleFade").define("idleFade", true);
        IDLE_SECONDS = b.comment("薄くなるまでの秒数").translation(T + "idleSeconds").defineInRange("idleSeconds", 8.0, 1.0, 120.0);
        IDLE_ALPHA = b.comment("薄くなった時の濃さ").translation(T + "idleOpacity").defineInRange("idleOpacity", 0.45, 0.0, 1.0);
        b.pop().comment("下: チャクラとスタミナ（バニラの体力や満腹度の一段上に並ぶ）").translation(T + "gauges").push("gauges");
        GAUGE_X = b.comment("左右のずれ").translation(T + "x").defineInRange("x", 0, -2000, 2000);
        GAUGE_Y = b.comment("上下のずれ（正で上）").translation(T + "y").defineInRange("y", 0, -200, 2000);
        b.pop().comment("中央: 照準・印・溜め・追撃").translation(T + "center").push("center");
        CROSSHAIR = b.comment("忍モード中は専用の照準を使う").translation(T + "crosshair").define("crosshair", true);
        CENTER_SCALE = b.comment("印の帯と案内の大きさ").translation(T + "scale").defineInRange("scale", 1.0, 0.5, 2.0);
        CALLOUT = b.comment("発動した術の名を大きく出す").translation(T + "callout").define("callout", true);
        CALLOUT_SCALE = b.comment("術名の大きさ").translation(T + "calloutScale").defineInRange("calloutScale", 1.0, 0.4, 2.0);
        b.pop().comment("そのほか").translation(T + "extra").push("extra");
        STATUS = b.comment("持続中の術と状態異常を出す").translation(T + "status").define("status", true);
        NAMEPLATE = b.comment("狙っている相手の名札を出す").translation(T + "nameplate").define("nameplate", true);
        MISSIONS = b.comment("任務の進み具合を出す").translation(T + "missions").define("missions", true);
        NOTICES = b.comment("習得・レベルアップなどの知らせを出す").translation(T + "notices").define("notices", true);
        BOSS_BAR = b.comment("この作品のボスの体力を筆の帯で出す").translation(T + "bossBar").define("bossBar", true);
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
