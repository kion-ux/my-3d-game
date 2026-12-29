package dev.kiso.ninkai.keshin;

import dev.kiso.ninkai.jutsu.School;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** 化身。面と衣だけで舞う、中に誰もいない大きな踊り手。中身はその系統の力そのもの */
public enum Keshin {
    HIOUGI("hiougi", School.KATON, "緋扇", "ひおうぎ"),
    MIO("mio", School.SUITON, "澪", "みお"),
    CHIHAYA("chihaya", School.FUTON, "千早", "ちはや"),
    TOONARI("toonari", School.RAITON, "遠鳴", "とおなり"),
    IWATO("iwato", School.DOTON, "磐戸", "いわと"),
    /** 夜そのもの。どの系統でもない（{@link #school} は null）。破軍・名無の化身で、白面を着けた者にだけ来る */
    HOKUSHIN("hokushin", null, "北辰", "ほくしん");

    private static final Keshin[] ALL = values();
    public final String id, kanji, yomi;
    @Nullable public final School school;

    Keshin(String id, @Nullable School school, String kanji, String yomi) {
        this.id = id;
        this.school = school;
        this.kanji = kanji;
        this.yomi = yomi;
    }

    /** 作り終えて、遊びに出してよい物か */
    public boolean ready() {
        return true;
    }

    @Nullable
    public static Keshin at(int i) {
        return i < 0 || i >= ALL.length ? null : ALL[i];
    }

    @Nullable
    public static Keshin of(@Nullable School s) {
        if (s == null) return null;
        for (Keshin k : ALL) if (k.school == s && k.ready()) return k;
        return null;
    }

    @Nullable
    public static Keshin byId(String id) {
        for (Keshin k : ALL) if (k.id.equals(id)) return k;
        return null;
    }

    public MutableComponent display() {
        return Component.translatable("keshin.ninkai." + id);
    }

    int bit() {
        return 1 << ordinal();
    }
}
