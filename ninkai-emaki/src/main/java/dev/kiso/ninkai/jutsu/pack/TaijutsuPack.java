package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Renga;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 体術の10術を登録する。 */
public final class TaijutsuPack {
    private static final School S = School.TAIJUTSU;

    public static final DeferredHolder<Jutsu, Renga> RENGA = NkJutsu.register(S, "renga",
        () -> new Renga(Jutsu.props(S, JutsuRank.D).chakra(10).cooldown(30).pose("tai_renga").ai(0, 5)));

    private TaijutsuPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
