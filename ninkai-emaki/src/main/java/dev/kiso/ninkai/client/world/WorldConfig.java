package dev.kiso.ninkai.client.world;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 世界づくりの個人設定（{@code config/ninkai/world-client.toml}） */
final class WorldConfig {
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.BooleanValue PRESELECT;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        PRESELECT = b.comment("新しい世界を作る画面で、はじめから「忍びの国」を選んでおく（すでにある世界には関わらない）").translation("ninkai.configuration.world_client.preselect").define("preselect", true);
        SPEC = b.build();
    }

    private WorldConfig() {}
}
