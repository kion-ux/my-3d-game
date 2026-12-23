package dev.kiso.ninkai.client.hud;

import dev.kiso.ninkai.client.gui.kit.KeyLabels;
import dev.kiso.ninkai.jutsu.School;

/** 案内に出すキーの名前（{@code client.input.NinjaKeys} の登録名と一致させる） */
final class HudKeys {
    static final String PREV = "key.ninkai.prev", LIST = "key.ninkai.list", CANCEL = "key.ninkai.cancel", GUARD = "key.ninkai.guard",
        WEAVE = "key.ninkai.weave", DASH = "key.ninkai.dash", ATTACK = "key.attack", USE = "key.use";
    private static final String[] SCHOOL = new String[School.values().length];
    private static final String[] FALLBACK = new String[SCHOOL.length];

    static {
        for (School s : School.values()) {
            SCHOOL[s.ordinal()] = "key.ninkai.school_" + (s.ordinal() + 1);
            FALLBACK[s.ordinal()] = String.valueOf(s.defaultKey);
        }
    }

    private HudKeys() {}

    static String school(School s) {
        return KeyLabels.of(SCHOOL[s.ordinal()], FALLBACK[s.ordinal()]);
    }
}
