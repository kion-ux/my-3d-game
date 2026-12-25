package dev.kiso.ninkai.client.fx;

import net.minecraft.util.Mth;

/** 筆で書いた漢字（印・系統・封など）。{@code tools/fx/glyphs.py} が描いた1枚の絵から引く。 */
public final class FxGlyph {
    /** 絵の並び。glyphs.py の GLYPHS と揃える */
    public static final String ORDER = "子丑寅卯辰巳午未申酉戌亥合封解爆忍止無火風雷土水木影氷砂疑見";

    private FxGlyph() {}

    public static boolean has(char kanji) {
        return ORDER.indexOf(kanji) >= 0;
    }

    /** 1文字の素材。無い字なら「忍」 */
    public static FxStyle style(char kanji, FxRamp ramp) {
        int i = ORDER.indexOf(kanji);
        return FxStyle.sprite("glyph").frame(i < 0 ? ORDER.indexOf('忍') : i).ramp(ramp);
    }

    /** 筆順どおりに現す。t=0 白紙、1 書き終わり */
    public static FxStyle write(FxStyle s, float t) {
        return s.erode(1F - Mth.clamp(t, 0, 1));
    }
}
