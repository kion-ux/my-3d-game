package dev.kiso.ninkai.client.model;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 設定 {@code config/ninkai/model-client.toml} */
public final class ModelConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue SPRINGS;
    private static final ModConfigSpec.IntValue SPRING_DISTANCE;
    private static final ModConfigSpec.DoubleValue LOD;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        SPRINGS = b.comment("髪・布・尾などの揺れを計算する / Simulate hair, cloth and tails").translation("ninkai.config.model.springs").define("springs", true);
        SPRING_DISTANCE = b.comment("揺れを計算する距離(ブロック) / Distance for spring simulation").translation("ninkai.config.model.spring_distance")
            .defineInRange("springDistance", 40, 8, 128);
        LOD = b.comment("画面上でこの画素数に満たない小さな部品を省く。0で省かない / Skip parts smaller than this many pixels").translation("ninkai.config.model.lod_pixels")
            .defineInRange("lodPixels", 1.0, 0.0, 8.0);
        SPEC = b.build();
    }

    private ModelConfig() {}

    static boolean springs(double distanceSqr) {
        if (!SPEC.isLoaded()) return true;
        double d = SPRING_DISTANCE.get();
        return SPRINGS.get() && distanceSqr < d * d;
    }

    static float lodPixels() {
        return SPEC.isLoaded() ? LOD.get().floatValue() : 1F;
    }
}
