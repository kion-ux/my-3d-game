package dev.kiso.ninkai.mise;

import net.neoforged.neoforge.common.ModConfigSpec;

/** config/ninkai/mise-common.toml */
final class MiseConfig {
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.BooleanValue PEDDLERS, PURSE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        PEDDLERS = b.comment("旅の行商人が現れる", "Travelling peddlers appear on roads").define("peddlers", true);
        PURSE = b.comment("拾った銭が財布へ直接入る（しゃがむと物として拾う）", "Picked up coins go straight into the purse (sneak to pick them up as items)").define("coinsIntoPurse", true);
        SPEC = b.build();
    }

    private MiseConfig() {}
}
