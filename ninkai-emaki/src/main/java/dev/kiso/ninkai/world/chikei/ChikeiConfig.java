package dev.kiso.ninkai.world.chikei;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 地形の設定（{@code config/ninkai/world-common.toml}）。変えた後に作られるチャンクから効く */
public final class ChikeiConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue HITORI;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        HITORI = b.comment("ふつうの世界の山や針葉樹の森に、まれに一本杉と立岩を置く。切ると、これから作られる土地は元のまま（忍びの国には関わらない）")
            .translation("ninkai.configuration.world_common.landmarks").define("landmarks", true);
        SPEC = b.build();
    }

    private ChikeiConfig() {}

    static boolean hitori() {
        return SPEC.isLoaded() ? HITORI.get() : HITORI.getDefault();
    }
}
