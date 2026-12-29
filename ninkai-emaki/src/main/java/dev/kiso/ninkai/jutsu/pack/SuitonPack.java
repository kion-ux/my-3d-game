package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.suiton.Daikaishou;
import dev.kiso.ninkai.jutsu.pack.suiton.KaiouGunko;
import dev.kiso.ninkai.jutsu.pack.suiton.Suidan;
import dev.kiso.ninkai.jutsu.pack.suiton.Shiraito;
import dev.kiso.ninkai.jutsu.pack.suiton.Suijin;
import dev.kiso.ninkai.jutsu.pack.suiton.Suiroushu;
import dev.kiso.ninkai.jutsu.pack.suiton.Kirigakushi;
import dev.kiso.ninkai.jutsu.pack.suiton.Kurage;
import dev.kiso.ninkai.jutsu.pack.suiton.Mizukagami;
import dev.kiso.ninkai.jutsu.pack.suiton.Naminori;
import dev.kiso.ninkai.jutsu.pack.suiton.SuiryuuShouten;
import dev.kiso.ninkai.jutsu.pack.suiton.Suisha;
import dev.kiso.ninkai.jutsu.pack.suiton.Umiwari;
import dev.kiso.ninkai.jutsu.pack.suiton.Uzushio;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 水遁の術を登録する。 */
public final class SuitonPack {
    private static final School S = School.SUITON;

    public static final DeferredHolder<Jutsu, Suidan> SUIDAN = NkJutsu.register(S, "suidan",
        () -> new Suidan(Jutsu.props(S, JutsuRank.E, TATSU).chakra(7).cooldown(12).pose("cast_breath").ai(3, 18)));
    public static final DeferredHolder<Jutsu, Suijin> SUIJIN = NkJutsu.register(S, "suijin",
        () -> new Suijin(Jutsu.props(S, JutsuRank.D, HITSUJI, TATSU).chakra(16).cooldown(40).pose("cast_sweep").ai(3, 20)));
    public static final DeferredHolder<Jutsu, Kirigakushi> KIRIGAKUSHI = NkJutsu.register(S, "kirigakushi",
        () -> new Kirigakushi(Jutsu.props(S, JutsuRank.D, TORA, TATSU).chakra(20).cooldown(200).pose("cast_seal_hold").ai(0, 16)));
    public static final DeferredHolder<Jutsu, Naminori> NAMINORI = NkJutsu.register(S, "naminori",
        () -> new Naminori(Jutsu.props(S, JutsuRank.D, U, TATSU).chakra(12).cooldown(60).toggle(9).pose("cast_raise").noAi()));
    public static final DeferredHolder<Jutsu, Suiroushu> SUIROUSHU = NkJutsu.register(S, "suiroushu",
        () -> new Suiroushu(Jutsu.props(S, JutsuRank.C, I, NE, TATSU).chakra(24).cooldown(180).channel(100, 12).pose("cast_palm").ai(3, 14)));

    public static final DeferredHolder<Jutsu, Mizukagami> MIZUKAGAMI = NkJutsu.register(S, "mizukagami",
        () -> new Mizukagami(Jutsu.props(S, JutsuRank.C, MI, HITSUJI, TATSU).chakra(26).cooldown(160).pose("cast_double_palm").ai(2, 14)));

    public static final DeferredHolder<Jutsu, Uzushio> UZUSHIO = NkJutsu.register(S, "uzushio",
        () -> new Uzushio(Jutsu.props(S, JutsuRank.B, USHI, TORA, NE, TATSU).chakra(40).cooldown(220).pose("cast_ground").ai(4, 20)));
    public static final DeferredHolder<Jutsu, SuiryuuShouten> SUIRYUU_SHOUTEN = NkJutsu.register(S, "suiryuu_shouten",
        () -> new SuiryuuShouten(Jutsu.props(S, JutsuRank.A, NE, HITSUJI, SARU, INU, TATSU).chakra(54).cooldown(340).pose("cast_raise").ai(6, 28)));
    public static final DeferredHolder<Jutsu, Daikaishou> DAIKAISHOU = NkJutsu.register(S, "daikaishou",
        () -> new Daikaishou(Jutsu.props(S, JutsuRank.A, UMA, NE, UMA, SARU, TATSU).chakra(46).cooldown(400).channel(60, 28).pose("cast_breath_big").ai(4, 24)));
    public static final DeferredHolder<Jutsu, KaiouGunko> KAIOU_GUNKO = NkJutsu.register(S, "kaiou_gunko",
        () -> new KaiouGunko(Jutsu.props(S, JutsuRank.S, GASSHO, U, HITSUJI, SARU, USHI, TORA, TATSU).chakra(92).cooldown(1000).pose("cast_clap").ai(0, 30)));

    // ---- 追加の二十（tools/data/plus_suiton.py）
    public static final DeferredHolder<Jutsu, Umiwari> UMIWARI = NkJutsu.register(S, "umiwari",
        () -> new Umiwari(Jutsu.props(S, JutsuRank.S, GASSHO, SARU, TORI, TORA, U, NE, TATSU).chakra(96).cooldown(1300).pose("jutsu_umiwari").ai(5, 34)));

    public static final DeferredHolder<Jutsu, Shiraito> SHIRAITO = NkJutsu.register(S, "shiraito",
        () -> new Shiraito(Jutsu.props(S, JutsuRank.A, INU, HITSUJI, INU, TORA, TATSU).chakra(56).cooldown(460).pose("jutsu_shiraito").ai(4, 24)));

    public static final DeferredHolder<Jutsu, Kurage> KURAGE = NkJutsu.register(S, "kurage",
        () -> new Kurage(Jutsu.props(S, JutsuRank.B, TORI, U, INU, TATSU).chakra(30).cooldown(160).toggle(12).pose("jutsu_kurage").ai(0, 6)));

    public static final DeferredHolder<Jutsu, Suisha> SUISHA = NkJutsu.register(S, "suisha",
        () -> new Suisha(Jutsu.props(S, JutsuRank.C, I, UMA, TATSU).chakra(28).cooldown(130).pose("cast_sweep").ai(3, 20)));

    private SuitonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
