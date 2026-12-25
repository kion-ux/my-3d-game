package dev.kiso.ninkai.entity;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 人の設定 {@code config/ninkai/npc-common.toml} */
public final class NpcConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue PATROLS;
    private static final ModConfigSpec.DoubleValue PATROL_RATE, HEALTH, DAMAGE;
    private static final ModConfigSpec.IntValue PRESSERS, GRACE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("patrol");
        PATROLS = b.comment("黒縄衆・鬼哭党の小さな見回りが野を歩く / Small enemy patrols roam the wilds").define("patrols", true);
        PATROL_RATE = b.comment("見回りの出やすさの倍率 / How often patrols appear").defineInRange("rate", 1.0, 0.0, 10.0);
        GRACE = b.comment("新しい世界で、見回りが出始めるまでの日数 / Days before the first patrols of a new world").defineInRange("graceDays", 1, 0, 100);
        b.pop().push("fight");
        HEALTH = b.comment("人型の敵の体力の倍率 / Health factor").defineInRange("health", 1.0, 0.1, 20.0);
        DAMAGE = b.comment("人型の敵の攻めの倍率 / Damage factor").defineInRange("damage", 1.0, 0.0, 20.0);
        PRESSERS = b.comment("同じ相手へ同時に斬り込む人数。0 なら難易度に任せる / How many press one target at once (0 = by difficulty)").defineInRange("pressers", 0, 0, 6);
        b.pop();
        SPEC = b.build();
    }

    private NpcConfig() {}

    private static <T> T get(ModConfigSpec.ConfigValue<T> v) {
        return SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    public static boolean patrols() { return get(PATROLS); }
    public static double patrolRate() { return get(PATROL_RATE); }
    public static int graceDays() { return get(GRACE); }
    public static float health() { return get(HEALTH).floatValue(); }
    public static float damage() { return get(DAMAGE).floatValue(); }
    public static int pressers() { return get(PRESSERS); }
}
