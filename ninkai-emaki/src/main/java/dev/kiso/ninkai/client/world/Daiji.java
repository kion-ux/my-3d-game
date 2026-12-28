package dev.kiso.ninkai.client.world;

import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.world.SettlementPayload;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** 集落へ入った時の題字。「焔ノ里」と、その下に短い紹介 */
final class Daiji {
    private static final long AGAIN = 90_000_000_000L;
    private static String last = "";
    private static long at;

    private Daiji() {}

    static void enter(SettlementPayload p) {
        if (!p.present()) {
            // 出た時刻から数える。門の前を行き来しても、何度も出ない
            if (!last.isEmpty()) at = System.nanoTime();
            return;
        }
        String key = p.id() + p.centre().toShortString();
        if (key.equals(last) && System.nanoTime() - at < AGAIN) return;
        last = key;
        at = System.nanoTime();
        String sub = p.nameKey() + ".sub", kind = "settlement.kind." + p.kind();
        Component under = I18n.exists(sub) ? Component.translatable(sub) : I18n.exists(kind) ? Component.translatable(kind) : null;
        NinkaiHud.areaTitle(Component.translatable(p.nameKey()), under, p.village().isEmpty() || p.village().equals("yamazato") ? null : p.village(), color(p.village()));
    }

    private static int color(String village) {
        return switch (village) {
            case "homura" -> 0xFFC8442A;
            case "mio" -> 0xFF2F6FA8;
            case "hayate" -> 0xFF3F9A86;
            case "ikazuchi" -> 0xFF5A6BC0;
            case "iwao" -> 0xFF9A6A34;
            case "yamazato" -> 0xFF5E7A3A;
            default -> 0xFF8A3A2A;
        };
    }
}
