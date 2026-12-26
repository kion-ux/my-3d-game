package dev.kiso.ninkai.client.input;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/** 入力・カメラ・照準の個人設定（{@code config/ninkai/move-client.toml}）。忍の書の設定画面からもこの項目を読み書きできる。 */
public final class MoveClientConfig {
    public static final ModConfigSpec SPEC;

    // ---- 入力
    public static final ModConfigSpec.BooleanValue TOGGLE_WEAVE;
    public static final ModConfigSpec.BooleanValue TOGGLE_CHAKRA;
    public static final ModConfigSpec.BooleanValue TOGGLE_GUARD;
    public static final ModConfigSpec.BooleanValue SNEAK_INTERACT, ITEM_FIRST;
    public static final ModConfigSpec.IntValue WEAVE_GRACE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WEAVE_KEYS;
    public static final ModConfigSpec.BooleanValue AUTO_RUN;
    public static final ModConfigSpec.BooleanValue NEUTRAL_DASH_BACK;
    public static final ModConfigSpec.BooleanValue AUTO_WALL;
    public static final ModConfigSpec.BooleanValue AUTO_VAULT;
    public static final ModConfigSpec.BooleanValue WIRE_TOGGLE;
    public static final ModConfigSpec.BooleanValue WIRE_MARK;

    // ---- カメラ
    public static final ModConfigSpec.BooleanValue SHOULDER;
    public static final ModConfigSpec.BooleanValue SHOULDER_BY_DEFAULT;
    public static final ModConfigSpec.DoubleValue SHOULDER_DISTANCE;
    public static final ModConfigSpec.DoubleValue SHOULDER_SIDE;
    public static final ModConfigSpec.DoubleValue SHOULDER_HEIGHT;
    public static final ModConfigSpec.BooleanValue SHOULDER_LEFT;
    public static final ModConfigSpec.BooleanValue SHOULDER_AUTO_SWAP;
    public static final ModConfigSpec.DoubleValue FOLLOW_SMOOTH;
    public static final ModConfigSpec.DoubleValue SHAKE;
    public static final ModConfigSpec.DoubleValue KICK;
    public static final ModConfigSpec.DoubleValue SPEED_FOV;
    public static final ModConfigSpec.DoubleValue ROLL;
    public static final ModConfigSpec.DoubleValue SPEED_LINES;
    public static final ModConfigSpec.DoubleValue WIND;
    public static final ModConfigSpec.BooleanValue STEP_SMOOTH;
    public static final ModConfigSpec.BooleanValue CINEMATIC;
    public static final ModConfigSpec.BooleanValue CUTIN;
    public static final ModConfigSpec.EnumValue<dev.kiso.ninkai.client.camera.CutMode> CUTS;

    // ---- ロックオン
    public static final ModConfigSpec.DoubleValue LOCK_RANGE;
    public static final ModConfigSpec.DoubleValue LOCK_STRENGTH;
    public static final ModConfigSpec.DoubleValue LOCK_FLICK;
    public static final ModConfigSpec.BooleanValue LOCK_CHAIN;

    /** 設定画面の項目名の言語キー */
    private static final String T = "ninkai.configuration.move_client.";

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.translation(T + "input").push("input");
        TOGGLE_WEAVE = b.comment("手動結印: true=押すたびに開始/終了、false=押している間").translation(T + "toggleWeave").define("toggleWeave", false);
        TOGGLE_CHAKRA = b.comment("チャクラを練る: true=押すたびに切替、false=押している間").translation(T + "toggleChakra").define("toggleChakra", false);
        TOGGLE_GUARD = b.comment("受け: true=押すたびに切替、false=押している間").translation(T + "toggleGuard").define("toggleGuard", false);
        SNEAK_INTERACT = b.comment("忍モード中、しゃがみながらの右クリックで扉やチェストを使う").translation(T + "sneakInteract").define("sneakInteract", true);
        ITEM_FIRST = b.comment("忍モード中でも、食べ物・飲み物・弓・投げる物などを手に持っている間は、右クリックで術より先にそれを使う").translation(T + "itemFirst").define("itemFirst", true);
        WEAVE_GRACE = b.comment("手動結印を終えた後、遅れて押された印のキーを無視する時間（ミリ秒）").translation(T + "weaveGraceMs").defineInRange("weaveGraceMs", 450, 0, 2000);
        WEAVE_KEYS = b.comment("印のキー。子丑寅卯 辰巳午未 申酉戌亥 合 の順。QWERTY配列での位置で書く（AZERTY等でも同じ場所のキーになる）")
            .translation(T + "weaveKeys").defineList("weaveKeys", List.of("q", "w", "e", "r", "a", "s", "d", "f", "z", "x", "c", "v", "space"), () -> "q", o -> o instanceof String);
        b.pop().translation(T + "move").push("move");
        AUTO_RUN = b.comment("忍モード中、前へ進むだけで忍者走りになる").translation(T + "autoRun").define("autoRun", false);
        NEUTRAL_DASH_BACK = b.comment("方向を入れずに瞬身した時: true=後ろへ下がる、false=前へ出る").translation(T + "neutralDashBack").define("neutralDashBack", true);
        AUTO_WALL = b.comment("壁へ走り込むと自動で駆け上がる").translation(T + "autoWall").define("autoWall", true);
        AUTO_VAULT = b.comment("忍者走り中、柵や小さな隙間を自動で飛び越える").translation(T + "autoVault").define("autoVault", true);
        WIRE_TOGGLE = b.comment("鉤糸: true=押すたびに次の手で掛け替え、跳躍キーの短い一押しで離す、false=押している間つかまる").translation(T + "wireToggle").define("wireToggle", false);
        WIRE_MARK = b.comment("鉤の掛かる所に筆の印を出す").translation(T + "wireMark").define("wireMark", true);
        b.pop().translation(T + "camera").push("camera");
        SHOULDER = b.comment("肩越し視点を使う。他のカメラMODと重なる時は false にする（照準の一致はどちらでも働く）").translation(T + "shoulder").define("shoulder", true);
        SHOULDER_BY_DEFAULT = b.comment("忍モードに入った時、自動で肩越し視点にする").translation(T + "shoulderByDefault").define("shoulderByDefault", false);
        SHOULDER_DISTANCE = b.translation(T + "shoulderDistance").defineInRange("shoulderDistance", 3.1, 1.0, 8.0);
        SHOULDER_SIDE = b.translation(T + "shoulderSide").defineInRange("shoulderSide", 0.85, 0.0, 2.0);
        SHOULDER_HEIGHT = b.translation(T + "shoulderHeight").defineInRange("shoulderHeight", 0.12, -0.5, 1.5);
        SHOULDER_LEFT = b.comment("左肩越しにする").translation(T + "shoulderLeft").define("shoulderLeft", false);
        SHOULDER_AUTO_SWAP = b.comment("壁がカメラ側にある時、自動で反対の肩へ移る").translation(T + "shoulderAutoSwap").define("shoulderAutoSwap", true);
        FOLLOW_SMOOTH = b.comment("カメラの追従のなめらかさ（0=ぴったり追う）").translation(T + "followSmooth").defineInRange("followSmooth", 0.5, 0.0, 1.0);
        SHAKE = b.comment("画面の揺れの強さ（0=なし）").translation(T + "shake").defineInRange("shake", 1.0, 0.0, 2.0);
        KICK = b.comment("反動・着地の視点の動きの強さ").translation(T + "kick").defineInRange("kick", 1.0, 0.0, 2.0);
        SPEED_FOV = b.comment("速さに応じた視野の広がり（バニラの「視野角の変化」設定とも掛け合わさる）").translation(T + "speedFov").defineInRange("speedFov", 1.0, 0.0, 2.0);
        ROLL = b.comment("鉤糸・壁走り・急な曲がりでの視点の傾き（0=なし、0.7=三人称は最大22度・一人称は最大10度、1=三人称32度・一人称14度）").translation(T + "roll").defineInRange("roll", 0.7, 0.0, 1.0);
        SPEED_LINES = b.comment("速く動く時に画面の縁から出る白い筋の強さ（0=なし）").translation(T + "speedLines").defineInRange("speedLines", 1.0, 0.0, 1.0);
        WIND = b.comment("速さで変わる風の音の大きさ（0=なし）").translation(T + "wind").defineInRange("wind", 1.0, 0.0, 1.0);
        STEP_SMOOTH = b.comment("段差を上り下りする時の視点の跳ねをならす").translation(T + "stepSmooth").define("stepSmooth", true);
        CINEMATIC = b.comment("大技の短いカメラ演出").translation(T + "cinematic").define("cinematic", true);
        CUTIN = b.comment("A級・S級の目元のカットイン").translation(T + "cutin").define("cutin", true);
        CUTS = b.comment("奥義のカット割り: ALL=すべて S_ONLY=S級だけ OFF=切。X かスニークでいつでも抜けられる").translation(T + "cuts").defineEnum("cuts", dev.kiso.ninkai.client.camera.CutMode.ALL);
        b.pop().translation(T + "lock").push("lock");
        LOCK_RANGE = b.translation(T + "range").defineInRange("range", 32.0, 8.0, 64.0);
        LOCK_STRENGTH = b.comment("照準固定で視点が相手を追う強さ").translation(T + "strength").defineInRange("strength", 0.6, 0.05, 1.0);
        LOCK_FLICK = b.comment("対象を切り替えるのに必要なマウスの払いの大きさ（度）").translation(T + "flick").defineInRange("flick", 14.0, 4.0, 60.0);
        LOCK_CHAIN = b.comment("固定中の相手を倒したら、近くの次の敵へ移る").translation(T + "chain").define("chain", true);
        b.pop();
        SPEC = b.build();
    }

    private MoveClientConfig() {}
}
