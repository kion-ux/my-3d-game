package dev.kiso.ninkai.client.entity;

import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.sato.Satobito;
import net.minecraft.network.chat.Component;

/** 狙った忍の名札: 名・忍レベル・得意の系統・どこの者か。里人は名と役 */
final class Nameplates {
    private Nameplates() {}

    static void register() {
        NinkaiHud.nameplate(e -> e instanceof Shinobi s
            ? new NinkaiHud.Nameplate(s.personalName(), s.shinobiLevel(), s.school(), Component.translatable("people.ninkai.plate." + s.faction(), s.getType().getDescription()))
            : e instanceof Satobito s && !s.away()
            ? new NinkaiHud.Nameplate(s.getDisplayName(), 0, null, s.village().isEmpty() ? s.yaku().label() : Component.translatable("sato.plate", Component.translatable("settlement.ninkai." + s.village()), s.yaku().label(s.village())))
            : null);
    }
}
