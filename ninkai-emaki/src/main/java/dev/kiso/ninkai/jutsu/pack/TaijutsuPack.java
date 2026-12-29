package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Hyakuretsushou;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Renga;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Shouryuukyaku;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Shunpo;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Tentsui;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Tetsuzan;
import dev.kiso.ninkai.jutsu.pack.teiban.Daidara;
import dev.kiso.ninkai.jutsu.pack.teiban.Itoguruma;
import dev.kiso.ninkai.jutsu.pack.teiban.Izunaotoshi;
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

    public static final DeferredHolder<Jutsu, Tetsuzan> TETSUZAN = NkJutsu.register(S, "tetsuzan",
        () -> new Tetsuzan(Jutsu.props(S, JutsuRank.B).chakra(30).cooldown(110).charge(24).pose("tai_tetsuzan").ai(0, 6)));
    public static final DeferredHolder<Jutsu, Hyakuretsushou> HYAKURETSUSHOU = NkJutsu.register(S, "hyakuretsushou",
        () -> new Hyakuretsushou(Jutsu.props(S, JutsuRank.B).chakra(20).cooldown(140).channel(50, 24).pose("tai_hyakuretsu").ai(0, 5)));
    public static final DeferredHolder<Jutsu, Tentsui> TENTSUI = NkJutsu.register(S, "tentsui",
        () -> new Tentsui(Jutsu.props(S, JutsuRank.A).chakra(44).cooldown(240).pose("tai_tentsui").ai(3, 16)));
    public static final DeferredHolder<Jutsu, Izunaotoshi> IZUNAOTOSHI = NkJutsu.register(S, "izunaotoshi",
        () -> new Izunaotoshi(Jutsu.props(S, JutsuRank.B).chakra(32).cooldown(110).pose("jutsu_izunaotoshi").ai(0, 6)));
    public static final DeferredHolder<Jutsu, Itoguruma> ITOGURUMA = NkJutsu.register(S, "itoguruma",
        () -> new Itoguruma(Jutsu.props(S, JutsuRank.B).chakra(26).cooldown(100).channel(60, 7).pose("tai_itoguruma").ai(0, 7)));
    public static final DeferredHolder<Jutsu, Daidara> DAIDARA = NkJutsu.register(S, "daidara",
        () -> new Daidara(Jutsu.props(S, JutsuRank.S).chakra(110).mode(3).cooldown(900).pose("jutsu_daidara").noAi()));

    private TaijutsuPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
