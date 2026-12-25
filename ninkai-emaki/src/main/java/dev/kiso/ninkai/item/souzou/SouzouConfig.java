package dev.kiso.ninkai.item.souzou;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 創造専用の秘具の決まり {@code serverconfig/ninkai/souzou-server.toml} */
public final class SouzouConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue SURVIVAL;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        SURVIVAL = b.comment("創造専用の秘具を、サバイバルでも誰にでも使わせる / Let everyone use the creative-only secret tools in survival")
            .translation("ninkai.configuration.souzou_in_survival").define("souzou_in_survival", false);
        SPEC = b.build();
    }

    private SouzouConfig() {}

    public static boolean survival() {
        return SPEC.isLoaded() && SURVIVAL.get();
    }
}
