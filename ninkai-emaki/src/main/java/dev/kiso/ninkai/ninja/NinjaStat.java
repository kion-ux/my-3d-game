package dev.kiso.ninkai.ninja;

/** 修練点を振り分ける能力値。 */
public enum NinjaStat {
    /** 忍: 忍術の威力 */
    NIN("nin", "忍"),
    /** 体: 体術と武器の威力・体力 */
    TAI("tai", "体"),
    /** 幻: 幻術の効果時間と抵抗力 */
    GEN("gen", "幻"),
    /** 印: 結印の速さ */
    IN("in", "印"),
    /** 気: チャクラ量と回復 */
    KI("ki", "気"),
    /** 速: 機動力とスタミナ */
    HAYA("haya", "速");

    public final String id;
    public final String kanji;

    NinjaStat(String id, String kanji) {
        this.id = id;
        this.kanji = kanji;
    }
}
