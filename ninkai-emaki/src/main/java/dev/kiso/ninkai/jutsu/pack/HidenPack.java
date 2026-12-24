package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.School;

/** 秘伝の術を登録する（150術の外）。流派は {@code .style(HidenStyle.…)} で付ける。中身は {@code jutsu.hiden.<流派>}。 */
public final class HidenPack {
    private static final School S = School.HIDEN;

    private HidenPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
