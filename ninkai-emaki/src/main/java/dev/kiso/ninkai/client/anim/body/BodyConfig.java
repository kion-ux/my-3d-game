package dev.kiso.ninkai.client.anim.body;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 設定 {@code config/ninkai/body-client.toml} */
public final class BodyConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue PHYSICS;
    private static final ModConfigSpec.BooleanValue VANILLA_MOBS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        PHYSICS = b.comment("体の重さの表現（着地の沈み・傾き・被弾ののけぞり・段差の足）の強さ。0で切 / How strongly bodies react to weight, hits and uneven ground")
            .translation("config.ninkai.body.physics").defineInRange("physics", 100, 0, 100);
        VANILLA_MOBS = b.comment("ゾンビやスケルトンなどバニラの人型の敵にも、肘と膝の曲げ・被弾・足の接地を掛ける / Also bend and move vanilla humanoid mobs")
            .translation("config.ninkai.body.vanilla_mobs").define("vanillaMobs", true);
        SPEC = b.build();
    }

    private BodyConfig() {}

    public static float strength() {
        return SPEC.isLoaded() ? PHYSICS.get() / 100F : 1F;
    }

    /** 台本からの切り替え用 */
    static void vanillaMobs(boolean on) {
        VANILLA_MOBS.set(on);
    }

    static boolean vanillaMobs() {
        return !SPEC.isLoaded() || VANILLA_MOBS.get();
    }
}
