package dev.kiso.ninkai.ninja;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** 熟練度の段階。段階ごとに消費-5%・印の速さ+8%・威力+4%。皆伝では見た目も一段豪華にする。 */
public enum Mastery {
    SHODEN("shoden", 0),
    CHUUDEN("chuuden", 150),
    OKUDEN("okuden", 400),
    KAIDEN("kaiden", 800);

    public static final int MAX = 1000;

    public final String id;
    /** この段階に入る熟練度 */
    public final int from;

    Mastery(String id, int from) {
        this.id = id;
        this.from = from;
    }

    public static Mastery of(int value) {
        return value >= KAIDEN.from ? KAIDEN : value >= OKUDEN.from ? OKUDEN : value >= CHUUDEN.from ? CHUUDEN : SHODEN;
    }

    /** 次の段階に入る熟練度。皆伝なら上限 */
    public int next() {
        return this == KAIDEN ? MAX : values()[ordinal() + 1].from;
    }

    /** 言語キー {@code mastery.ninkai.<id>} */
    public MutableComponent displayName() {
        return Component.translatable("mastery.ninkai." + id);
    }
}
