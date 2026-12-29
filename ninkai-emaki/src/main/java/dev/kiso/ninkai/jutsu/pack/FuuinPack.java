package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.teiban.Ajisai;
import dev.kiso.ninkai.jutsu.pack.teiban.Bakusajin;
import dev.kiso.ninkai.jutsu.pack.teiban.Kotodama;
import dev.kiso.ninkai.jutsu.pack.teiban.Keiraku;
import dev.kiso.ninkai.jutsu.pack.teiban.MakimonoOsame;
import dev.kiso.ninkai.jutsu.pack.teiban.Senmaitsudzuri;
import dev.kiso.ninkai.jutsu.pack.teiban.ShihouKekkai;
import net.neoforged.neoforge.registries.DeferredHolder;

import static dev.kiso.ninkai.jutsu.HandSign.*;

/** 封癒術の術を登録する。 */
public final class FuuinPack {
    private static final School S = School.FUUIN;

    public static final DeferredHolder<Jutsu, Senmaitsudzuri> SENMAITSUDZURI = NkJutsu.register(S, "senmaitsudzuri",
        () -> new Senmaitsudzuri(Jutsu.props(S, JutsuRank.A, TATSU, I, NE, I, INU).chakra(60).cooldown(220).pose("jutsu_senmaitsudzuri").ai(4, 22)));

    public static final DeferredHolder<Jutsu, Ajisai> AJISAI = NkJutsu.register(S, "ajisai",
        () -> new Ajisai(Jutsu.props(S, JutsuRank.C).chakra(26).cooldown(110).pose("jutsu_ajisai").ai(2, 14)));
    public static final DeferredHolder<Jutsu, Bakusajin> BAKUSAJIN = NkJutsu.register(S, "bakusajin",
        () -> new Bakusajin(Jutsu.props(S, JutsuRank.B, MI, USHI, NE, INU).chakra(40).cooldown(240).pose("jutsu_bakusa").ai(4, 20)));

    public static final DeferredHolder<Jutsu, ShihouKekkai> SHIHOU_KEKKAI = NkJutsu.register(S, "shihou_kekkai",
        () -> new ShihouKekkai(Jutsu.props(S, JutsuRank.B, SARU, TORA, UMA, INU).chakra(42).cooldown(420).pose("cast_clap").ai(0, 12)));

    public static final DeferredHolder<Jutsu, Kotodama> KOTODAMA_SHI = NkJutsu.register(S, "kotodama_shi",
        () -> new Kotodama(Jutsu.props(S, JutsuRank.A, TORI, NE, TATSU, SARU, INU).chakra(60).cooldown(500).pose("cast_word").ai(2, 13)));

    public static final DeferredHolder<Jutsu, MakimonoOsame> MAKIMONOOSAME = NkJutsu.register(S, "makimonoosame",
        () -> new MakimonoOsame(Jutsu.props(S, JutsuRank.B, NE, TATSU, U, INU).chakra(30).cooldown(120).pose("cast_raise").ai(0, 14)));

    public static final DeferredHolder<Jutsu, Keiraku> KEIRAKU = NkJutsu.register(S, "keiraku",
        () -> new Keiraku(Jutsu.props(S, JutsuRank.B, U, USHI, TORI, INU).chakra(32).cooldown(120).pose("cast_palm").ai(0, 4)));

    private FuuinPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
