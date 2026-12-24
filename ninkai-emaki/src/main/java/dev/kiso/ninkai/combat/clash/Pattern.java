package dev.kiso.ninkai.combat.clash;

import static dev.kiso.ninkai.combat.clash.Quarter.*;

import java.util.List;

/**
 * 打ちの間（ま）。一続きの攻めを、当たりの間隔で書いたもの。覚えれば続けて弾ける。
 * 人型の一打の名は {@code tools/nk/content/clips_hajiki.py} の {@code uchi_*}。
 */
public record Pattern(String name, List<Beat> beats) {
    public static Pattern of(String name, Beat... beats) {
        return new Pattern(name, List.of(beats));
    }

    // 受ける側から見て: 相手の袈裟(右上から)は自分の左上へ、逆袈裟は右上へ来る
    private static Beat kesa(int gap, double p) { return Beat.of("uchi_kesa", gap, LEFT_UP, p); }
    private static Beat gyaku(int gap, double p) { return Beat.of("uchi_gyaku", gap, RIGHT_UP, p); }
    private static Beat nagi(int gap, double p) { return Beat.of("uchi_nagi", gap, LEFT_DOWN, p); }
    private static Beat ura(int gap, double p) { return Beat.of("uchi_ura", gap, RIGHT_DOWN, p); }
    private static Beat tame(int gap, double p) { return Beat.of("uchi_tame", gap, RIGHT_UP, p); }
    private static Beat tsuki(int gap, double p) { return Beat.of("uchi_tsuki", gap, LEFT_UP, p, Beat.Kind.THRUST); }
    private static Beat ashi(int gap, double p) { return Beat.of("uchi_ashi", gap, LEFT_DOWN, p, Beat.Kind.SWEEP); }
    private static Beat tsukami(int gap, double p) { return Beat.of("uchi_tsukami", gap, LEFT_UP, p, Beat.Kind.GRAB); }

    /** 三段: ゆっくり三つ。最後だけ溜める */
    public static final Pattern SANDAN = of("sandan", kesa(11, .45), gyaku(7, .45), tame(11, .8));
    /** 二つ重ね */
    public static final Pattern FUTATSU = of("futatsu", kesa(10, .5), gyaku(6, .5));
    /** 五月雨: 四つ続けて、半拍おいて真っ向 */
    public static final Pattern SAMIDARE = of("samidare", kesa(10, .34), gyaku(5, .34), nagi(5, .34), ura(4, .34), tame(10, .8));
    /** 早鐘: 息もつかせぬ六つ */
    public static final Pattern HAYAGANE = of("hayagane", gyaku(9, .28), kesa(4, .28), ura(4, .28), nagi(4, .28), gyaku(4, .28), kesa(4, .28), tame(10, .9));
    /** 揺り: 早い二つ、遅い一つ、早い二つ */
    public static final Pattern YURI = of("yuri", kesa(10, .36), ura(4, .36), nagi(7, .36), gyaku(4, .36), tame(11, .8));
    /** 一の突き */
    public static final Pattern HITOTSUKI = of("hitotsuki", kesa(10, .4), gyaku(5, .4), tsuki(15, 1.1));
    /** 刈り */
    public static final Pattern KARI = of("kari", gyaku(10, .4), kesa(6, .4), ashi(15, .9));
    /** 絡め */
    public static final Pattern KARAME = of("karame", nagi(10, .4), ura(5, .4), tsukami(16, 1.0));
}
