package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.eiton.Hoshinomi;
import dev.kiso.ninkai.jutsu.pack.eiton.Hyakkiyakou;
import dev.kiso.ninkai.jutsu.pack.eiton.Hyakume;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagedokei;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagegui;
import dev.kiso.ninkai.jutsu.pack.eiton.Kageba;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagekiri;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagemogumi;
import dev.kiso.ninkai.jutsu.pack.eiton.Kageshuriken;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagewatari;
import dev.kiso.ninkai.jutsu.pack.eiton.Kageboushi;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagemusubi;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagenekomata;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagenui;
import dev.kiso.ninkai.jutsu.pack.eiton.Shoujikage;
import dev.kiso.ninkai.jutsu.pack.eiton.Tokoyami;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 影遁の術を登録する。 */
public final class EitonPack {
    private static final School S = School.EITON;

    public static final DeferredHolder<Jutsu, Hyakkiyakou> HYAKKIYAKOU = NkJutsu.register(S, "hyakkiyakou",
        () -> new Hyakkiyakou(Jutsu.props(S, JutsuRank.S, GASSHO, USHI, UMA, TORA, I, SARU, NE).chakra(95).cooldown(1200).pose("cast_scroll").ai(6, 36)));

    public static final DeferredHolder<Jutsu, Kagegui> KAGEGUI = NkJutsu.register(S, "kagegui",
        () -> new Kagegui(Jutsu.props(S, JutsuRank.A, INU, TORA, TATSU, USHI, NE).chakra(52).cooldown(320).charge(30).pose("cast_embrace").ai(4, 20)));

    public static final DeferredHolder<Jutsu, Tokoyami> TOKOYAMI = NkJutsu.register(S, "tokoyami",
        () -> new Tokoyami(Jutsu.props(S, JutsuRank.A, USHI, I, MI, U, NE).chakra(56).cooldown(460).pose("cast_clap").ai(0, 16)));

    public static final DeferredHolder<Jutsu, Kageba> KAGEBA = NkJutsu.register(S, "kageba",
        () -> new Kageba(Jutsu.props(S, JutsuRank.C, U, UMA, NE).chakra(26).cooldown(60).pose("cast_sweep").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Kagemogumi> KAGEMOGUMI = NkJutsu.register(S, "kagemogumi",
        () -> new Kagemogumi(Jutsu.props(S, JutsuRank.C, UMA, U, NE).chakra(18).cooldown(100).toggle(7).pose("cast_seal_hold").noAi()));

    public static final DeferredHolder<Jutsu, Kagewatari> KAGEWATARI = NkJutsu.register(S, "kagewatari",
        () -> new Kagewatari(Jutsu.props(S, JutsuRank.C, SARU, I, NE).chakra(22).cooldown(70).pose("cast_ground_one").ai(5, 20)));

    public static final DeferredHolder<Jutsu, Kageshuriken> KAGESHURIKEN = NkJutsu.register(S, "kageshuriken",
        () -> new Kageshuriken(Jutsu.props(S, JutsuRank.C, TORI, MI, NE).chakra(28).cooldown(110).pose("cast_throw_side").ai(5, 26)));

    public static final DeferredHolder<Jutsu, Kagenui> KAGENUI = NkJutsu.register(S, "kagenui",
        () -> new Kagenui(Jutsu.props(S, JutsuRank.B, TORI, TORA, TATSU, NE).chakra(36).cooldown(200).pose("cast_seal_hold").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Kageboushi> KAGEBOUSHI = NkJutsu.register(S, "kageboushi",
        () -> new Kageboushi(Jutsu.props(S, JutsuRank.B, INU, SARU, UMA, NE).chakra(42).cooldown(300).pose("cast_seal_cross").ai(3, 20)));

    public static final DeferredHolder<Jutsu, Kagenekomata> KAGENEKOMATA = NkJutsu.register(S, "kagenekomata",
        () -> new Kagenekomata(Jutsu.props(S, JutsuRank.B, USHI, TORI, SARU, NE).chakra(40).cooldown(260).pose("cast_ground").ai(5, 28)));

    public static final DeferredHolder<Jutsu, Hoshinomi> HOSHINOMI = NkJutsu.register(S, "hoshinomi",
        () -> new Hoshinomi(Jutsu.props(S, JutsuRank.S, GASSHO, MI, TATSU, TORI, HITSUJI, U, NE).chakra(96).cooldown(1300).pose("jutsu_hoshinomi").ai(6, 34)));

    public static final DeferredHolder<Jutsu, Hyakume> HYAKUME = NkJutsu.register(S, "hyakume",
        () -> new Hyakume(Jutsu.props(S, JutsuRank.A, USHI, HITSUJI, USHI, SARU, NE).chakra(56).cooldown(460).pose("jutsu_hyakume").ai(3, 22)));

    public static final DeferredHolder<Jutsu, Shoujikage> SHOUJIKAGE = NkJutsu.register(S, "shoujikage",
        () -> new Shoujikage(Jutsu.props(S, JutsuRank.B, TORI, TATSU, I, NE).chakra(40).cooldown(260).pose("jutsu_shoujikage").ai(3, 16)));

    public static final DeferredHolder<Jutsu, Kagekiri> KAGEKIRI = NkJutsu.register(S, "kagekiri",
        () -> new Kagekiri(Jutsu.props(S, JutsuRank.C, INU, TORA, NE).chakra(28).cooldown(160).pose("jutsu_kagekiri").ai(1, 12)));

    public static final DeferredHolder<Jutsu, Kagedokei> KAGEDOKEI = NkJutsu.register(S, "kagedokei",
        () -> new Kagedokei(Jutsu.props(S, JutsuRank.C, UMA, SARU, NE).chakra(28).cooldown(130).pose("jutsu_kagedokei").ai(0, 9)));

    public static final DeferredHolder<Jutsu, Kagemusubi> KAGEMUSUBI = NkJutsu.register(S, "kagemusubi",
        () -> new Kagemusubi(Jutsu.props(S, JutsuRank.D, INU, NE).chakra(15).cooldown(70).pose("jutsu_kagemusubi").ai(3, 18)));

    private EitonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
