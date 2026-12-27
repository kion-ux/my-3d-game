package dev.kiso.ninkai.entity.yasha;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 七忍夜叉の設定 {@code config/ninkai/yasha-common.toml} */
public final class YashaConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.DoubleValue HEALTH, DAMAGE, LETTER;
    private static final ModConfigSpec.BooleanValue NIGHT;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("yasha");
        HEALTH = b.comment("夜叉の体力の倍率 / Health factor of the seven").defineInRange("health", 1.0, 0.1, 20.0);
        DAMAGE = b.comment("夜叉の攻めの倍率 / Damage factor of the seven").defineInRange("damage", 1.0, 0.0, 20.0);
        NIGHT = b.comment("果たし状は夜にだけ開ける / Letters open only at night").define("onlyAtNight", true);
        LETTER = b.comment("組頭や大将が果たし状を落とす割合（初めの一通は必ず） / Chance of a letter from captains (the first one is certain)").defineInRange("letterChance", 0.12, 0.0, 1.0);
        b.pop();
        SPEC = b.build();
    }

    private YashaConfig() {}

    private static <T> T get(ModConfigSpec.ConfigValue<T> v) {
        return SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    public static float health() { return get(HEALTH).floatValue(); }
    public static float damage() { return get(DAMAGE).floatValue(); }
    public static boolean night() { return get(NIGHT); }
    public static float letter() { return get(LETTER).floatValue(); }
}
