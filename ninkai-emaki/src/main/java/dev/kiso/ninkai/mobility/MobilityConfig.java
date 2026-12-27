package dev.kiso.ninkai.mobility;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 機動の調整値。サーバーが正本で、接続したクライアントへ同期される（先読みと検証が同じ値を使うため）。 */
public final class MobilityConfig {
    static final ModConfigSpec SPEC;

    private static final ModConfigSpec.DoubleValue RUN_SPEED;
    private static final ModConfigSpec.DoubleValue DASH_FRONT;
    private static final ModConfigSpec.DoubleValue DASH_SIDE;
    private static final ModConfigSpec.IntValue DASH_CHAIN;
    private static final ModConfigSpec.IntValue DASH_WINDOW;
    private static final ModConfigSpec.DoubleValue BOOST_SPEED;
    private static final ModConfigSpec.DoubleValue BOOST_STAMINA;
    private static final ModConfigSpec.IntValue DASH_COOLDOWN;
    private static final ModConfigSpec.IntValue DASH_IFRAMES;
    private static final ModConfigSpec.DoubleValue DASH_STAMINA;
    private static final ModConfigSpec.IntValue AIR_JUMPS;
    private static final ModConfigSpec.IntValue SECOND_AIR_JUMP_LEVEL;
    private static final ModConfigSpec.DoubleValue CHARGED_JUMP;
    private static final ModConfigSpec.BooleanValue WATER;
    private static final ModConfigSpec.BooleanValue WALL;
    private static final ModConfigSpec.BooleanValue LEAVES;
    private static final ModConfigSpec.DoubleValue WATER_CHAKRA;
    private static final ModConfigSpec.DoubleValue WALL_STAMINA;
    private static final ModConfigSpec.DoubleValue SAFE_FALL;
    private static final ModConfigSpec.DoubleValue FALL_MULTIPLIER;
    private static final ModConfigSpec.BooleanValue WIRE;
    private static final ModConfigSpec.DoubleValue WIRE_RANGE;
    private static final ModConfigSpec.DoubleValue WIRE_SPEED;
    private static final ModConfigSpec.DoubleValue WIRE_CHAKRA;
    private static final ModConfigSpec.DoubleValue WIRE_PEG_CHAKRA;
    private static final ModConfigSpec.IntValue WIRE_PEGS;
    private static final ModConfigSpec.IntValue WIRE_LEVEL;
    private static final ModConfigSpec.IntValue SUBSTITUTE_WINDOW;
    private static final ModConfigSpec.IntValue SUBSTITUTE_COOLDOWN;
    private static final ModConfigSpec.DoubleValue SUBSTITUTE_CHAKRA;
    private static final ModConfigSpec.DoubleValue SUBSTITUTE_REFUND;
    private static final ModConfigSpec.DoubleValue RUN_EXHAUSTION;

    /** 設定画面の項目名の言語キー */
    private static final String T = "ninkai.configuration.move_server.";

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.translation(T + "run").push("run");
        RUN_SPEED = b.comment("忍者走りの速さ（ブロック/tick。0.28=バニラのダッシュ）").translation(T + "speed").defineInRange("speed", 0.50, 0.28, 1.0);
        RUN_EXHAUSTION = b.comment("忍モード中の移動による満腹度消費の倍率").translation(T + "exhaustion").defineInRange("exhaustion", 0.35, 0.0, 1.0);
        b.pop().translation(T + "dash").push("dash");
        DASH_FRONT = b.comment("前への瞬身の距離（ブロック）").translation(T + "dashFront").defineInRange("front", 7.0, 2.0, 12.0);
        DASH_SIDE = b.comment("横への瞬身の距離（ブロック）。後ろはこれより少し短い").translation(T + "dashSide").defineInRange("side", 5.0, 2.0, 12.0);
        DASH_COOLDOWN = b.comment("瞬身の再使用まで（tick）").translation(T + "cooldown").defineInRange("cooldown", 14, 4, 200);
        DASH_IFRAMES = b.comment("瞬身の無敵時間（tick）").translation(T + "iframes").defineInRange("iframes", 7, 0, 20);
        DASH_STAMINA = b.comment("瞬身のスタミナ消費").translation(T + "stamina").defineInRange("stamina", 12.0, 0.0, 100.0);
        DASH_CHAIN = b.comment("稲妻走り: 向きを変えながら続けて出せる瞬身の数（1=続かない）").translation(T + "dashChain").defineInRange("chain", 3, 1, 6);
        DASH_WINDOW = b.comment("稲妻走り: 瞬身が終わってから次を受け付ける時間（tick）").translation(T + "dashWindow").defineInRange("chainWindow", 7, 0, 20);
        BOOST_SPEED = b.comment("疾駆（前への瞬身のまま押し続ける）の速さ（ブロック/tick）").translation(T + "boostSpeed").defineInRange("boostSpeed", 0.86, 0.3, 1.4);
        BOOST_STAMINA = b.comment("疾駆の間のスタミナ消費（毎秒）").translation(T + "boostStamina").defineInRange("boostStamina", 14.0, 0.0, 100.0);
        b.pop().translation(T + "jump").push("jump");
        AIR_JUMPS = b.comment("空中跳躍の最大回数").translation(T + "airJumps").defineInRange("airJumps", 2, 0, 5);
        SECOND_AIR_JUMP_LEVEL = b.comment("2回目の空中跳躍が解放される忍レベル（クリエイティブでは常に解放）").translation(T + "secondAirJumpLevel").defineInRange("secondAirJumpLevel", 10, 1, 100);
        CHARGED_JUMP = b.comment("溜め跳躍の最大初速（1.4でおよそ10ブロック）").translation(T + "chargedJump").defineInRange("chargedJump", 1.4, 0.5, 2.0);
        b.pop().translation(T + "surface").push("surface");
        WATER = b.comment("水上走りを許可").translation(T + "waterRun").define("waterRun", true);
        WALL = b.comment("壁走り・駆け上がり・張り付きを許可").translation(T + "wallMoves").define("wallMoves", true);
        LEAVES = b.comment("葉くぐり: 走る・跳ぶ・糸で渡る間は、木の葉が体を止めない").translation(T + "leafPass").define("leafPass", true);
        WATER_CHAKRA = b.comment("水面に立つ間のチャクラ消費（毎秒）").translation(T + "waterChakra").defineInRange("waterChakra", 1.2, 0.0, 50.0);
        WALL_STAMINA = b.comment("壁にいる間のスタミナ消費（毎秒）").translation(T + "wallStamina").defineInRange("wallStamina", 9.0, 0.0, 100.0);
        b.pop().translation(T + "fall").push("fall");
        SAFE_FALL = b.comment("忍モード中に無傷で降りられる高さ").translation(T + "safeDistance").defineInRange("safeDistance", 10.0, 3.0, 256.0);
        FALL_MULTIPLIER = b.comment("それを超えた分の落下ダメージ倍率（受け身を取るとさらに半分）").translation(T + "multiplier").defineInRange("multiplier", 0.35, 0.0, 1.0);
        b.pop().translation(T + "wire").push("wire");
        WIRE = b.comment("鉤糸を許可").translation(T + "wireOn").define("enabled", true);
        WIRE_RANGE = b.comment("鉤糸の届く距離（ブロック）").translation(T + "wireRange").defineInRange("range", 48.0, 8.0, 96.0);
        WIRE_SPEED = b.comment("鉤糸で出せる最大の速さ（ブロック/tick。2.0=秒速40）").translation(T + "wireSpeed").defineInRange("maxSpeed", 2.0, 0.8, 4.0);
        WIRE_CHAKRA = b.comment("糸を1本放つチャクラ消費").translation(T + "wireChakra").defineInRange("chakra", 1.0, 0.0, 50.0);
        WIRE_PEG_CHAKRA = b.comment("空杭・糸引きのチャクラ消費").translation(T + "wirePegChakra").defineInRange("pegChakra", 6.0, 0.0, 100.0);
        WIRE_PEGS = b.comment("空杭（掛ける物のない所で、チャクラの杭を宙に打つ）を、地面か壁に触れるまでに打てる数。0=使わない（糸は実物にだけ掛かる）").translation(T + "wirePegs").defineInRange("pegs", 0, 0, 20);
        WIRE_LEVEL = b.comment("鉤糸を覚える忍レベル（1=初めから使える）").translation(T + "wireLevel").defineInRange("level", 5, 1, 100);
        b.pop().translation(T + "substitute").push("substitute");
        SUBSTITUTE_WINDOW = b.comment("被弾後、変わり身を受け付ける時間（tick）").translation(T + "window").defineInRange("window", 8, 1, 40);
        SUBSTITUTE_COOLDOWN = b.comment("変わり身の再使用まで（tick）").translation(T + "cooldown").defineInRange("cooldown", 240, 0, 12000);
        SUBSTITUTE_CHAKRA = b.comment("変わり身のチャクラ消費").translation(T + "chakra").defineInRange("chakra", 18.0, 0.0, 200.0);
        SUBSTITUTE_REFUND = b.comment("変わり身が成功した時に、直前のダメージを帳消しにする割合").translation(T + "refund").defineInRange("refund", 0.8, 0.0, 1.0);
        b.pop();
        SPEC = b.build();
    }

    private MobilityConfig() {}

    /** 設定が読み込まれる前（タイトル画面など）は既定値を返す */
    private static <T> T get(ModConfigSpec.ConfigValue<T> v) {
        return SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    public static double runSpeed() { return get(RUN_SPEED); }
    public static double dashFront() { return get(DASH_FRONT); }
    public static double dashSide() { return get(DASH_SIDE); }
    public static int dashChain() { return get(DASH_CHAIN); }
    public static int dashWindow() { return get(DASH_WINDOW); }
    public static double boostSpeed() { return get(BOOST_SPEED); }
    public static float boostStamina() { return get(BOOST_STAMINA).floatValue(); }
    public static int dashCooldown() { return get(DASH_COOLDOWN); }
    public static int dashIframes() { return get(DASH_IFRAMES); }
    public static float dashStamina() { return get(DASH_STAMINA).floatValue(); }
    public static int airJumps() { return get(AIR_JUMPS); }
    public static int secondAirJumpLevel() { return get(SECOND_AIR_JUMP_LEVEL); }
    public static double chargedJump() { return get(CHARGED_JUMP); }
    public static boolean waterRun() { return get(WATER); }
    public static boolean wallMoves() { return get(WALL); }
    public static boolean leafPass() { return get(LEAVES); }
    public static float waterChakra() { return get(WATER_CHAKRA).floatValue(); }
    public static float wallStamina() { return get(WALL_STAMINA).floatValue(); }
    public static float safeFall() { return get(SAFE_FALL).floatValue(); }
    public static float fallMultiplier() { return get(FALL_MULTIPLIER).floatValue(); }
    public static boolean wire() { return get(WIRE); }
    public static double wireRange() { return get(WIRE_RANGE); }
    public static double wireSpeed() { return get(WIRE_SPEED); }
    public static float wireChakra() { return get(WIRE_CHAKRA).floatValue(); }
    public static float wirePegChakra() { return get(WIRE_PEG_CHAKRA).floatValue(); }
    public static int wireLevel() { return get(WIRE_LEVEL); }
    public static int wirePegs() { return get(WIRE_PEGS); }
    public static int substituteWindow() { return get(SUBSTITUTE_WINDOW); }
    public static int substituteCooldown() { return get(SUBSTITUTE_COOLDOWN); }
    public static float substituteChakra() { return get(SUBSTITUTE_CHAKRA).floatValue(); }
    public static float substituteRefund() { return get(SUBSTITUTE_REFUND).floatValue(); }
    public static float runExhaustion() { return get(RUN_EXHAUSTION).floatValue(); }
}
