package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Renga;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Shouryuukyaku;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Shunpo;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 体術の10術を登録する。 */
public final class TaijutsuPack {
    private static final School S = School.TAIJUTSU;

    public static final DeferredHolder<Jutsu, Renga> RENGA = NkJutsu.register(S, "renga",
        () -> new Renga(Jutsu.props(S, JutsuRank.D).chakra(10).cooldown(30).pose("tai_renga").ai(0, 5)));
    public static final DeferredHolder<Jutsu, Shunpo> SHUNPO = NkJutsu.register(S, "shunpo",
        () -> new Shunpo(Jutsu.props(S, JutsuRank.D).chakra(12).cooldown(30).pose("tai_shunpo").ai(4, 14)));
    public static final DeferredHolder<Jutsu, Shouryuukyaku> SHOURYUUKYAKU = NkJutsu.register(S, "shouryuukyaku",
        () -> new Shouryuukyaku(Jutsu.props(S, JutsuRank.C).chakra(18).cooldown(70).pose("tai_shouryuu").ai(0, 5)));

    private TaijutsuPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
