package dev.shirushi.core;

/** 六つの印。企画書【03】。順番と番号は通信と保存に使うので変えない。 */
public enum Seal {
    /** 滴：人差し指を寄せ、下向きの雫を作る */ SHIZUKU("滴", "しずく"),
    /** 環：親指と人差し指で輪を作り重ねる */ WA("環", "わ"),
    /** 灯：左の掌を皿に、右手を炎の形に立てる */ TOMOSHI("灯", "ともし"),
    /** 牙：二本の指を斜めに交差し、肘を開く */ KIBA("牙", "きば"),
    /** 羽：手首を合わせ、指先を外へ開く */ HANE("羽", "はね"),
    /** 巌：片拳をもう一方の掌で包み込む */ IWAO("巌", "いわお");

    public static final int COUNT = 6;
    private static final Seal[] ALL = values();

    /** 印の一字。 */
    public final String kanji;
    public final String reading;

    Seal(String kanji, String reading) { this.kanji = kanji; this.reading = reading; }

    /** 素材の名前（手形・音・画像の共通キー）。 */
    public String key() { return name().toLowerCase(java.util.Locale.ROOT); }

    public static Seal of(int i) { return i >= 0 && i < COUNT ? ALL[i] : null; }

    public static Seal of(char kanji) {
        for (Seal s : ALL) if (s.kanji.charAt(0) == kanji) return s;
        throw new IllegalArgumentException("印ではない文字: " + kanji);
    }
}
