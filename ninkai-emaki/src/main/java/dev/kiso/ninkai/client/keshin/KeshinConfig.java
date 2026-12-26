package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.keshin.KeshinLogic;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/** 化身の個人設定（{@code config/ninkai/keshin-client.toml}） */
public final class KeshinConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<Hiraki> OPENING;
    public static final ModConfigSpec.BooleanValue HIGH, GAUGE;
    private static final String T = "ninkai.configuration.keshin_client.";

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        OPENING = b.comment("面を着ける見せ場の長さ: FULL=すべて（約5秒） SHORT=短く（約2秒） OFF=すぐ動ける").translation(T + "opening").defineEnum("opening", Hiraki.FULL);
        HIGH = b.comment("まとっている間、視点を化身に合わせて高く・遠くする。酔いやすい人は false").translation(T + "highView").define("highView", true);
        GAUGE = b.comment("化身の気を表す小さな面を出す").translation(T + "gauge").define("gauge", true);
        SPEC = b.build();
    }

    private KeshinConfig() {}

    public enum Hiraki implements TranslatableEnum {
        FULL(KeshinLogic.OPEN_FULL), SHORT(KeshinLogic.OPEN_SHORT), OFF(KeshinLogic.OPEN_QUICK);

        public final int ticks;

        Hiraki(int ticks) {
            this.ticks = ticks;
        }

        @Override
        public Component getTranslatedName() {
            return Component.translatable(T + "opening." + name().toLowerCase(Locale.ROOT));
        }
    }
}
