package dev.kiso.ninkai.mise;

import java.util.Locale;

/** 商人の台詞の種類。文は lang の {@code mise.say.<商い>.<種類>.<番号>}、無ければ {@code mise.say.any.…} */
public enum Say {
    GREET, AGAIN, BUY, RARE, SHORT, FULL, GONE, SELL, BROKE, SAD, BYE, WIN, MISS, SCARED, BACK, GRUDGE, TOGI, RUMOUR, IDLE, NIGHT;

    public final String id = name().toLowerCase(Locale.ROOT);
    private static final Say[] ALL = values();

    public static Say at(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }
}
