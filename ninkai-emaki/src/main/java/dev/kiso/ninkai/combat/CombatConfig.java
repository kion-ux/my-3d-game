package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.combat.terrain.TerrainMode;
import net.neoforged.neoforge.common.ModConfigSpec;

/** 戦闘の設定 {@code config/ninkai/combat-common.toml}。読み込み前に呼ばれても既定値で動く。 */
public final class CombatConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.DoubleValue DAMAGE, PVP, NPC_TO_PLAYER, BOSS_CAP, TAIJUTSU;
    private static final ModConfigSpec.BooleanValue FRIENDLY_FIRE, TERRAIN_BY_NPC, VANILLA_EXCHANGE, FOES_DEFLECT;
    private static final ModConfigSpec.EnumValue<TerrainMode> TERRAIN;
    private static final ModConfigSpec.IntValue RESTORE_SECONDS, TERRAIN_BUDGET;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("damage");
        DAMAGE = b.comment("術・体術のダメージ全体の倍率 / Global damage factor").defineInRange("damageFactor", 1.0, 0.0, 20.0);
        TAIJUTSU = b.comment("体術と武器連撃の倍率 / Taijutsu and weapon combo factor").defineInRange("taijutsuFactor", 1.0, 0.0, 20.0);
        PVP = b.comment("プレイヤーがプレイヤーへ与えるダメージの倍率 / Player to player factor").defineInRange("pvpFactor", 0.6, 0.0, 10.0);
        NPC_TO_PLAYER = b.comment("敵がプレイヤーへ与えるダメージの倍率 / Mob to player factor").defineInRange("mobToPlayerFactor", 0.6, 0.0, 10.0);
        BOSS_CAP = b.comment("ボスが1発で受ける最大体力に対する割合の上限 / Per-hit cap for bosses (fraction of max health)").defineInRange("bossHitCap", 0.08, 0.001, 1.0);
        FRIENDLY_FIRE = b.comment("味方にも術を当てる / Techniques also hurt allies").define("friendlyFire", false);
        b.pop().push("terrain");
        TERRAIN = b.comment("術による地形変化: OFF=壊さない / TEMPORARY=しばらくすると元に戻る / PERMANENT=戻らない")
            .defineEnum("mode", TerrainMode.TEMPORARY);
        RESTORE_SECONDS = b.comment("TEMPORARY の時、元に戻るまでの秒数 / Seconds until terrain is restored").defineInRange("restoreSeconds", 90, 5, 3600);
        TERRAIN_BUDGET = b.comment("1tickに変更するブロック数の上限 / Block edits per tick").defineInRange("blocksPerTick", 400, 50, 4000);
        TERRAIN_BY_NPC = b.comment("敵の術でも地形が変わる（mobGriefing が無効なら変わらない）/ Mobs' techniques edit terrain").define("mobTechniques", true);
        b.pop().push("clash");
        VANILLA_EXCHANGE = b.comment("得物を持ったバニラの敵（ヴィンディケーター・ウィザースケルトン・ピグリンブルート・剣を持つゾンビ）も、忍モードの相手と弾き合う",
            "Armed vanilla monsters trade deflected blows with players in ninja mode").define("vanillaExchange", true);
        FOES_DEFLECT = b.comment("敵もこちらの攻めを弾く / Foes deflect your blows").define("foesDeflect", true);
        b.pop();
        SPEC = b.build();
    }

    private CombatConfig() {}

    private static <T> T get(ModConfigSpec.ConfigValue<T> v) {
        return SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    public static float damage() { return get(DAMAGE).floatValue(); }
    public static float taijutsu() { return get(TAIJUTSU).floatValue(); }
    public static float pvp() { return get(PVP).floatValue(); }
    public static float mobToPlayer() { return get(NPC_TO_PLAYER).floatValue(); }
    public static float bossCap() { return get(BOSS_CAP).floatValue(); }
    public static boolean friendlyFire() { return get(FRIENDLY_FIRE); }
    public static TerrainMode terrain() { return get(TERRAIN); }
    public static int restoreTicks() { return get(RESTORE_SECONDS) * 20; }
    public static int terrainBudget() { return get(TERRAIN_BUDGET); }
    public static boolean vanillaExchange() { return get(VANILLA_EXCHANGE); }
    public static boolean foesDeflect() { return get(FOES_DEFLECT); }
    public static boolean terrainByMobs() { return get(TERRAIN_BY_NPC); }
}
