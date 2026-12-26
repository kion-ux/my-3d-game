package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.eiton.Hyakkiyakou;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagegui;
import dev.kiso.ninkai.jutsu.pack.eiton.Tokoyami;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 影遁の10術を登録する。 */
public final class EitonPack {
    private static final School S = School.EITON;

    public static final DeferredHolder<Jutsu, Hyakkiyakou> HYAKKIYAKOU = NkJutsu.register(S, "hyakkiyakou",
        () -> new Hyakkiyakou(Jutsu.props(S, JutsuRank.S, GASSHO, USHI, UMA, TORA, I, SARU, NE).chakra(95).cooldown(1200).pose("cast_scroll").ai(6, 36)));

    public static final DeferredHolder<Jutsu, Kagegui> KAGEGUI = NkJutsu.register(S, "kagegui",
        () -> new Kagegui(Jutsu.props(S, JutsuRank.A, INU, TORA, TATSU, USHI, NE).chakra(52).cooldown(320).charge(30).pose("cast_embrace").ai(4, 20)));

    public static final DeferredHolder<Jutsu, Tokoyami> TOKOYAMI = NkJutsu.register(S, "tokoyami",
        () -> new Tokoyami(Jutsu.props(S, JutsuRank.A, USHI, I, MI, U, NE).chakra(56).cooldown(460).pose("cast_clap").ai(0, 16)));

    private EitonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
