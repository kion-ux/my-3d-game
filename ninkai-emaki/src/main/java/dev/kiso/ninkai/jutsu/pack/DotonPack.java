package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.doton.Ganken;
import dev.kiso.ninkai.jutsu.pack.doton.Ishitsubute;
import dev.kiso.ninkai.jutsu.pack.doton.Iwayari;
import dev.kiso.ninkai.jutsu.pack.doton.Tsuchikabe;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 土遁の10術を登録する。 */
public final class DotonPack {
    private static final School S = School.DOTON;

    public static final DeferredHolder<Jutsu, Iwayari> IWAYARI = NkJutsu.register(S, "iwayari",
        () -> new Iwayari(Jutsu.props(S, JutsuRank.C, TATSU, INU, I).chakra(28).cooldown(100).pose("cast_ground").ai(3, 16)));

    public static final DeferredHolder<Jutsu, Ishitsubute> ISHITSUBUTE = NkJutsu.register(S, "ishitsubute",
        () -> new Ishitsubute(Jutsu.props(S, JutsuRank.E, I).chakra(7).cooldown(14).pose("cast_palm").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Tsuchikabe> TSUCHIKABE = NkJutsu.register(S, "tsuchikabe",
        () -> new Tsuchikabe(Jutsu.props(S, JutsuRank.D, SARU, I).chakra(18).cooldown(100).pose("cast_ground").ai(2, 12)));
    public static final DeferredHolder<Jutsu, Ganken> GANKEN = NkJutsu.register(S, "ganken",
        () -> new Ganken(Jutsu.props(S, JutsuRank.D, TATSU, I).chakra(17).cooldown(44).pose("cast_fist").ai(0, 6)));

    private DotonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
