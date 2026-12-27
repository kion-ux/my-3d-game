package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.futon.Daitoppuu;
import dev.kiso.ninkai.jutsu.pack.futon.Hanafubuki;
import dev.kiso.ninkai.jutsu.pack.futon.Kamaitachi;
import dev.kiso.ninkai.jutsu.pack.futon.Kazenori;
import dev.kiso.ninkai.jutsu.pack.futon.Fuurin;
import dev.kiso.ninkai.jutsu.pack.futon.Kazamari;
import dev.kiso.ninkai.jutsu.pack.futon.Koinobori;
import dev.kiso.ninkai.jutsu.pack.futon.Kuudan;
import dev.kiso.ninkai.jutsu.pack.futon.MienuRikishi;
import dev.kiso.ninkai.jutsu.pack.futon.Nagi;
import dev.kiso.ninkai.jutsu.pack.futon.Ohougi;
import dev.kiso.ninkai.jutsu.pack.futon.RasenKazaguruma;
import dev.kiso.ninkai.jutsu.pack.futon.Senpuujin;
import dev.kiso.ninkai.jutsu.pack.futon.Shinkuuken;
import dev.kiso.ninkai.jutsu.pack.futon.Shirasagi;
import dev.kiso.ninkai.jutsu.pack.futon.TenshouTatsumaki;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 風遁の術を登録する。 */
public final class FutonPack {
    private static final School S = School.FUTON;

    public static final DeferredHolder<Jutsu, Senpuujin> SENPUUJIN = NkJutsu.register(S, "senpuujin",
        () -> new Senpuujin(Jutsu.props(S, JutsuRank.C, MI, NE, TORI).chakra(28).cooldown(120).pose("cast_spin").ai(4, 20)));
    public static final DeferredHolder<Jutsu, Kuudan> KUUDAN = NkJutsu.register(S, "kuudan",
        () -> new Kuudan(Jutsu.props(S, JutsuRank.E, TORI).chakra(7).cooldown(12).pose("cast_palm").ai(0, 16)));
    public static final DeferredHolder<Jutsu, Kamaitachi> KAMAITACHI = NkJutsu.register(S, "kamaitachi",
        () -> new Kamaitachi(Jutsu.props(S, JutsuRank.D, TATSU, TORI).chakra(15).cooldown(36).pose("cast_sweep").ai(3, 18)));
    public static final DeferredHolder<Jutsu, Kazenori> KAZENORI = NkJutsu.register(S, "kazenori",
        () -> new Kazenori(Jutsu.props(S, JutsuRank.D, HITSUJI, TORI).chakra(10).cooldown(60).toggle(8).pose("cast_raise").noAi()));

    public static final DeferredHolder<Jutsu, Hanafubuki> HANAFUBUKI = NkJutsu.register(S, "hanafubuki",
        () -> new Hanafubuki(Jutsu.props(S, JutsuRank.C, HITSUJI, UMA, TORI).chakra(27).cooldown(140).pose("cast_spin").ai(0, 12)));

    public static final DeferredHolder<Jutsu, Daitoppuu> DAITOPPUU = NkJutsu.register(S, "daitoppuu",
        () -> new Daitoppuu(Jutsu.props(S, JutsuRank.C, SARU, TORA, TORI).chakra(16).cooldown(130).channel(50, 20).pose("cast_breath_big").ai(0, 14)));

    public static final DeferredHolder<Jutsu, Ohougi> OHOUGI = NkJutsu.register(S, "ohougi",
        () -> new Ohougi(Jutsu.props(S, JutsuRank.B, HITSUJI, MI, USHI, TORI).chakra(35).cooldown(200).mode(3).pose("cast_scroll").ai(2, 14)));

    public static final DeferredHolder<Jutsu, Shinkuuken> SHINKUUKEN = NkJutsu.register(S, "shinkuuken",
        () -> new Shinkuuken(Jutsu.props(S, JutsuRank.A, USHI, UMA, I, NE, TORI).chakra(48).cooldown(260).charge(30).pose("cast_embrace").ai(4, 20)));

    public static final DeferredHolder<Jutsu, RasenKazaguruma> RASEN_KAZAGURUMA = NkJutsu.register(S, "rasen_kazaguruma",
        () -> new RasenKazaguruma(Jutsu.props(S, JutsuRank.S, GASSHO, TATSU, NE, TORA, UMA, TORA, TORI).chakra(85).cooldown(700).charge(50).pose("cast_orb_raise").ai(10, 36)));
    public static final DeferredHolder<Jutsu, TenshouTatsumaki> TENSHOU_TATSUMAKI = NkJutsu.register(S, "tenshou_tatsumaki",
        () -> new TenshouTatsumaki(Jutsu.props(S, JutsuRank.S, GASSHO, SARU, I, TORA, INU, TATSU, TORI).chakra(90).cooldown(900).pose("cast_sky").ai(8, 40)));

    public static final DeferredHolder<Jutsu, Nagi> NAGI = NkJutsu.register(S, "nagi",
        () -> new Nagi(Jutsu.props(S, JutsuRank.S, GASSHO, HITSUJI, USHI, HITSUJI, MI, USHI, TORI).chakra(95).cooldown(1200).charge(50).pose("nagi").ai(4, 30)));

    public static final DeferredHolder<Jutsu, Shirasagi> SHIRASAGI = NkJutsu.register(S, "shirasagi",
        () -> new Shirasagi(Jutsu.props(S, JutsuRank.A, USHI, U, UMA, U, TORI).chakra(54).cooldown(440).pose("shirasagi").ai(4, 28)));

    public static final DeferredHolder<Jutsu, MienuRikishi> MIENU_RIKISHI = NkJutsu.register(S, "mienu_rikishi",
        () -> new MienuRikishi(Jutsu.props(S, JutsuRank.B, NE, HITSUJI, TATSU, TORI).chakra(40).cooldown(260).pose("mienu_rikishi").ai(2, 16)));

    public static final DeferredHolder<Jutsu, Koinobori> KOINOBORI = NkJutsu.register(S, "koinobori",
        () -> new Koinobori(Jutsu.props(S, JutsuRank.C, USHI, HITSUJI, TORI).chakra(26).cooldown(110).pose("koinobori").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Kazamari> KAZAMARI = NkJutsu.register(S, "kazamari",
        () -> new Kazamari(Jutsu.props(S, JutsuRank.C, UMA, TATSU, TORI).chakra(26).cooldown(90).pose("kazamari").ai(2, 18)));

    public static final DeferredHolder<Jutsu, Fuurin> FUURIN = NkJutsu.register(S, "fuurin",
        () -> new Fuurin(Jutsu.props(S, JutsuRank.D, TORA, TORI).chakra(14).cooldown(60).pose("fuurin").ai(0, 16)));

    private FutonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
