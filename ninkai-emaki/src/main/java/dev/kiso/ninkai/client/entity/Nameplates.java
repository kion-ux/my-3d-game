package dev.kiso.ninkai.client.entity;

import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.entity.Shinobi;
import net.minecraft.network.chat.Component;

/** 狙った忍の名札: 名・忍レベル・得意の系統・どこの者か */
final class Nameplates {
    private Nameplates() {}

    static void register() {
        NinkaiHud.nameplate(e -> e instanceof Shinobi s
            ? new NinkaiHud.Nameplate(s.personalName(), s.shinobiLevel(), s.school(), Component.translatable("people.ninkai.plate." + s.faction(), s.getType().getDescription()))
            : null);
    }
}
