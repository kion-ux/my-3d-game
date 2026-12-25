package dev.kiso.ninkai.combat.clash;

import java.util.List;

/**
 * 腕前。弾く割合・強い弾きまでの回数・息継ぎの長さ・攻めの型。
 *
 * @param deflect   攻められた時に弾く割合
 * @param block     弾けなかった時に受ける割合
 * @param strongMin 強い弾きが来るまでの、弾いた回数（少ない方）
 * @param restMin   攻めと攻めの間（tick）
 * @param pace      間隔への倍率（小さいほど速い）
 */
public record Rank(String name, float deflect, float block, int strongMin, int strongMax, int restMin, int restMax, float pace, List<Pattern> patterns) {
    /** 下忍: たまに弾く。攻めは短く、間が広い */
    public static final Rank GENIN = new Rank("genin", 0.28F, 0.25F, 3, 4, 26, 44, 1.25F, List.of(Pattern.FUTATSU, Pattern.SANDAN));
    /** 中忍: よく弾く */
    public static final Rank CHUUNIN = new Rank("chuunin", 0.58F, 0.45F, 2, 4, 18, 32, 1F, List.of(Pattern.SANDAN, Pattern.SAMIDARE, Pattern.YURI, Pattern.HITOTSUKI));
    /** 上忍: 続けて弾く */
    public static final Rank JOUNIN = new Rank("jounin", 0.82F, 0.7F, 2, 3, 10, 22, 0.95F, List.of(Pattern.SAMIDARE, Pattern.HAYAGANE, Pattern.YURI, Pattern.HITOTSUKI, Pattern.KARI, Pattern.KARAME));
    /** ボスの土台。攻めの型は {@link #with} で自分の物に差し替える */
    public static final Rank BOSS = new Rank("boss", 0.88F, 0.9F, 2, 3, 8, 16, 0.9F, JOUNIN.patterns);

    /** 続けて何発までまともに食らうか。その次の一打は、体勢を立て直して弾く */
    public int endure() {
        return deflect >= 0.8F ? 2 : deflect >= 0.5F ? 3 : 5;
    }

    public Rank with(Pattern... own) {
        return new Rank(name, deflect, block, strongMin, strongMax, restMin, restMax, pace, List.of(own));
    }

    public Rank pace(float k) {
        return new Rank(name, deflect, block, strongMin, strongMax, restMin, restMax, k, patterns);
    }
}
