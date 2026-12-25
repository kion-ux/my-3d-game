package dev.kiso.ninkai.entity.look;

import java.util.Locale;

/**
 * 人ごとに決まる色の枠。部品の絵は「この枠の、この明るさ」で描いてあり、人を組む時に色が入る。
 * 並びと既定の色は tools/nk/content/people.py の SLOTS と同じ（番号 = 並び順 + 1）。
 */
public enum Slot {
    SKIN(0xEBB78F), HAIR(0x2A2228), EYE(0x6B4A2C),
    /** 主な衣 */ CLOTH(0x24386A), /** 袴・下に着る物・頭巾 */ CLOTH2(0x2C2B35), /** 襟と縁 */ TRIM(0xE4D8BE), OBI(0x74202A), /** 襦袢・足袋 */ INNER(0xEDE6D6),
    /** 紐 */ CORD(0xC23A2C), /** 首巻き・鉢巻き・差し色 */ ACCENT(0xC23A2C), METAL(0x5C636E), /** 漆 */ LACQUER(0x26242C), /** 包帯 */ WRAP(0xD6CDB6), LEATHER(0x6E4527), FUR(0x6B5138),
    /** 羽織・外套 */ HAORI(0x3A3A46), STRAW(0xB79C66), SOLE(0x3A2C26), /** 顔の塗り */ PAINT(0xB02A22), /** 金具 */ FITTING(0xA67C36), BLADE(0x8E98A6), WOOD(0x7A5233), BEARD(0x2A2228),
    /** 鎧の鉄板 */ PLATE(0x5C636E);

    static final Slot[] ALL = values();
    /** 柄を入れられる枠（並びは同期の形式に使う） */
    static final Slot[] PATTERNED = {CLOTH, CLOTH2, OBI, INNER, ACCENT, HAORI};

    public final int fallback;

    Slot(int fallback) {
        this.fallback = fallback;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return 無ければ null */
    @javax.annotation.Nullable
    public static Slot of(String key) {
        for (Slot s : ALL) if (s.key().equals(key)) return s;
        return null;
    }
}
