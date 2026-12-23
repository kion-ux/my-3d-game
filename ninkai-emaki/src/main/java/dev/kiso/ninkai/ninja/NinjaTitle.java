package dev.kiso.ninkai.ninja;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** 忍レベルで決まる称号。 */
public enum NinjaTitle {
    MINARAI("minarai", 1),
    GENIN("genin", 5),
    CHUUNIN("chuunin", 18),
    JOUNIN("jounin", 35),
    SHINOBIGASHIRA("shinobigashira", 60),
    NINSEI("ninsei", 90);

    public final String id;
    public final int level;

    NinjaTitle(String id, int level) {
        this.id = id;
        this.level = level;
    }

    public static NinjaTitle of(int level) {
        NinjaTitle found = MINARAI;
        for (NinjaTitle t : values()) {
            if (level >= t.level) found = t;
        }
        return found;
    }

    /** 言語キー {@code title.ninkai.<id>} */
    public MutableComponent displayName() {
        return Component.translatable("title.ninkai." + id);
    }
}
