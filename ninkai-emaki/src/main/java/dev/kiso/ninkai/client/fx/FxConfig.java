package dev.kiso.ninkai.client.fx;

import net.neoforged.neoforge.common.ModConfigSpec;

/** {@code config/ninkai/fx-client.toml} */
public final class FxConfig {
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.EnumValue<FxQuality> QUALITY;
    static final ModConfigSpec.BooleanValue AUTO, BLOOM, DISTORTION, LIGHTS;
    static final ModConfigSpec.DoubleValue PARTICLES, SHAKE;
    static final ModConfigSpec.BooleanValue PHOTOSENSITIVE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        QUALITY = b.comment("演出の品質 / Effect quality").translation("config.ninkai.fx.quality").defineEnum("quality", FxQuality.HIGH);
        AUTO = b.comment("術で画面が重くなったら、演出を自動で軽くする / Lighten effects automatically when techniques slow the game down")
            .translation("config.ninkai.fx.auto").define("auto", true);
        BLOOM = b.comment("光のにじみ / Glow bloom").translation("config.ninkai.fx.bloom").define("bloom", true);
        DISTORTION = b.comment("陽炎と衝撃波の歪み / Heat and shockwave distortion").translation("config.ninkai.fx.distortion").define("distortion", true);
        LIGHTS = b.comment("術が周囲を照らす / Techniques light up their surroundings").translation("config.ninkai.fx.lights").define("lights", true);
        PARTICLES = b.comment("粒子の量 / Particle amount").translation("config.ninkai.fx.particles").defineInRange("particles", 1.0, 0.1, 1.0);
        SHAKE = b.comment("画面の揺れ / Screen shake").translation("config.ninkai.fx.shake").defineInRange("screenShake", 1.0, 0.0, 1.0);
        PHOTOSENSITIVE = b.comment("光過敏への配慮: 閃光・白黒反転・激しい明滅を弱める / Photosensitivity: soften flashes and impact frames")
            .translation("config.ninkai.fx.photosensitive").define("photosensitive", false);
        SPEC = b.build();
    }

    private FxConfig() {}

    static boolean loaded() {
        return SPEC.isLoaded();
    }

    public static boolean photosensitive() {
        return loaded() && PHOTOSENSITIVE.get();
    }

    static float shake() {
        return loaded() ? SHAKE.get().floatValue() : 1F;
    }
}
