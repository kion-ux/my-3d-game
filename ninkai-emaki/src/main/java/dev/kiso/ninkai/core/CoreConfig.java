package dev.kiso.ninkai.core;

import net.neoforged.neoforge.common.ModConfigSpec;

/** コアの共通設定 {@code config/ninkai/core-common.toml}。クライアントの予測に要る値は {@link CoreRules} で配る。 */
public final class CoreConfig {
    static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue POWER;
    public static final ModConfigSpec.DoubleValue CHAKRA_COST;
    public static final ModConfigSpec.DoubleValue CHAKRA_REGEN;
    public static final ModConfigSpec.DoubleValue COOLDOWN;
    public static final ModConfigSpec.DoubleValue EXP;
    public static final ModConfigSpec.DoubleValue MASTERY;
    public static final ModConfigSpec.DoubleValue SIGN_SPEED;
    public static final ModConfigSpec.BooleanValue INTERRUPT;
    public static final ModConfigSpec.DoubleValue INTERRUPT_THRESHOLD;
    public static final ModConfigSpec.DoubleValue MANUAL_POWER;
    public static final ModConfigSpec.DoubleValue MANUAL_COST;
    public static final ModConfigSpec.IntValue MAX_LEVEL;
    public static final ModConfigSpec.IntValue POINTS_PER_LEVEL;
    public static final ModConfigSpec.IntValue STAT_CAP;
    public static final ModConfigSpec.BooleanValue LEVEL_REQUIRED;
    public static final ModConfigSpec.BooleanValue CREATIVE_NO_COOLDOWN;
    public static final ModConfigSpec.BooleanValue NPC_CASTING;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("術の威力・消費・待ち時間の倍率 / Multipliers for jutsu power, chakra cost and cooldown").push("balance");
        POWER = b.comment("術の威力 / Jutsu power").defineInRange("power", 1.0, 0.0, 10.0);
        CHAKRA_COST = b.comment("消費チャクラ / Chakra cost").defineInRange("chakraCost", 1.0, 0.0, 10.0);
        CHAKRA_REGEN = b.comment("チャクラの回復量 / Chakra regeneration").defineInRange("chakraRegen", 1.0, 0.0, 20.0);
        COOLDOWN = b.comment("クールダウン / Cooldown").defineInRange("cooldown", 1.0, 0.0, 10.0);
        CREATIVE_NO_COOLDOWN = b.comment("クリエイティブではクールダウンを無くす / No cooldown in creative mode").define("creativeNoCooldown", false);
        NPC_CASTING = b.comment("NPCやボスが術を使う / Allow NPCs and bosses to cast jutsu").define("npcCasting", true);
        b.pop();
        b.comment("印 / Hand signs").push("signs");
        SIGN_SPEED = b.comment("印を結ぶ速さ / Weaving speed").defineInRange("speed", 1.0, 0.1, 10.0);
        INTERRUPT = b.comment("強い攻撃を受けると印が崩れる / Heavy hits break the signs").define("interruption", true);
        INTERRUPT_THRESHOLD = b.comment("印が崩れるダメージ（最大体力に対する割合） / Damage (fraction of max health) that breaks the signs")
            .defineInRange("interruptionThreshold", 0.15, 0.0, 1.0);
        MANUAL_POWER = b.comment("手動結印の威力 / Power when woven by hand").defineInRange("manualPower", 1.25, 1.0, 5.0);
        MANUAL_COST = b.comment("手動結印の消費 / Chakra cost when woven by hand").defineInRange("manualCost", 0.8, 0.0, 1.0);
        b.pop();
        b.comment("成長 / Progression").push("growth");
        EXP = b.comment("経験値 / Experience").defineInRange("exp", 1.0, 0.0, 100.0);
        MASTERY = b.comment("熟練度の伸び / Mastery gain").defineInRange("mastery", 1.0, 0.0, 100.0);
        MAX_LEVEL = b.comment("忍レベルの上限 / Maximum ninja level").defineInRange("maxLevel", 100, 1, 100);
        POINTS_PER_LEVEL = b.comment("1レベルごとの修練点 / Training points per level").defineInRange("pointsPerLevel", 1, 0, 20);
        STAT_CAP = b.comment("能力値1つの上限 / Cap for a single stat").defineInRange("statCap", 50, 1, 1000);
        LEVEL_REQUIRED = b.comment("術の習得に忍レベルが要る / Learning a jutsu requires its ninja level").define("levelRequired", true);
        b.pop();
        SPEC = b.build();
    }

    private CoreConfig() {}
}
