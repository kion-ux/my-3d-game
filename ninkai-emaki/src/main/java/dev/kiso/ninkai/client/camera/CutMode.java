package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

/** 大技のカット割りを、どの等級まで出すか */
public enum CutMode implements TranslatableEnum {
    ALL, S_ONLY, OFF;

    public boolean allows(JutsuRank rank) {
        return this == ALL || this == S_ONLY && rank == JutsuRank.S;
    }

    @Override
    public Component getTranslatedName() {
        return Component.translatable("ninkai.configuration.move_client.cuts." + name().toLowerCase(java.util.Locale.ROOT));
    }
}
