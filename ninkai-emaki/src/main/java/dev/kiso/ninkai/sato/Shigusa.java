package dev.kiso.ninkai.sato;

import javax.annotation.Nullable;

/** 続けている仕草。描く側は同じ名の輪のクリップを流す */
public enum Shigusa {
    /** ふだんの立ち姿 */
    NASHI(null, false, false),
    /** 客や話しかけた人に向き合う */
    MUKAU("mise_tatsu", false, false),
    HAKU("sato_haku", true, false),
    TAGAYASU("sato_tagayasu", true, false),
    KAKU("sato_kaku", true, false),
    HANASU("sato_hanasu", false, false),
    KIKU("sato_kiku", false, false),
    UDEGUMI("sato_udegumi", false, false),
    SHIKO("sato_shikodachi", false, false),
    SEIZA("sato_seiza", false, true),
    KOSHIKAKE("sato_koshikake", false, true),
    AGURA("sato_agura", false, true),
    /** 夜、家で眠る */
    NEMURU("teki_neru", false, true);

    private static final Shigusa[] ALL = values();
    @Nullable public final String clip;
    /** 手道具（箒・鍬・帳面）を見せるか */
    public final boolean tool;
    public final boolean seated;

    Shigusa(@Nullable String clip, boolean tool, boolean seated) {
        this.clip = clip;
        this.tool = tool;
        this.seated = seated;
    }

    static Shigusa at(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }
}
