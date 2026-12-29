package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.doton.Dohyou;
import dev.kiso.ninkai.jutsu.pack.doton.Doronuma;
import dev.kiso.ninkai.jutsu.pack.doton.Ganken;
import dev.kiso.ninkai.jutsu.pack.doton.Ishitsubute;
import dev.kiso.ninkai.jutsu.pack.doton.Iwayari;
import dev.kiso.ninkai.jutsu.pack.doton.Iwayoroi;
import dev.kiso.ninkai.jutsu.pack.doton.Fugangun;
import dev.kiso.ninkai.jutsu.pack.doton.Jiware;
import dev.kiso.ninkai.jutsu.pack.doton.Kochuu;
import dev.kiso.ninkai.jutsu.pack.doton.Kunibiki;
import dev.kiso.ninkai.jutsu.pack.doton.Shishiodoshi;
import dev.kiso.ninkai.jutsu.pack.doton.Shougidaoshi;
import dev.kiso.ninkai.jutsu.pack.doton.Moguri;
import dev.kiso.ninkai.jutsu.pack.doton.Yamakuzushi;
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

    public static final DeferredHolder<Jutsu, Moguri> MOGURI = NkJutsu.register(S, "moguri",
        () -> new Moguri(Jutsu.props(S, JutsuRank.C, USHI, HITSUJI, I).chakra(20).channel(80, 10).cooldown(120).pose("cast_dive").ai(0, 10)));

    public static final DeferredHolder<Jutsu, Doronuma> DORONUMA = NkJutsu.register(S, "doronuma",
        () -> new Doronuma(Jutsu.props(S, JutsuRank.C, U, TORA, I).chakra(26).cooldown(160).pose("cast_ground_one").ai(4, 20)));

    public static final DeferredHolder<Jutsu, Iwayoroi> IWAYOROI = NkJutsu.register(S, "iwayoroi",
        () -> new Iwayoroi(Jutsu.props(S, JutsuRank.C, INU, MI, I).chakra(22).toggle(8).cooldown(80).pose("cast_aura").ai(0, 6)));

    public static final DeferredHolder<Jutsu, Jiware> JIWARE = NkJutsu.register(S, "jiware",
        () -> new Jiware(Jutsu.props(S, JutsuRank.B, TORI, UMA, NE, I).chakra(42).cooldown(220).pose("cast_ground").ai(4, 20)));

    public static final DeferredHolder<Jutsu, Fugangun> FUGANGUN = NkJutsu.register(S, "fugangun",
        () -> new Fugangun(Jutsu.props(S, JutsuRank.B, USHI, MI, U, I).chakra(36).cooldown(180).mode(3).pose("cast_raise").ai(4, 22)));

    public static final DeferredHolder<Jutsu, Yamakuzushi> YAMAKUZUSHI = NkJutsu.register(S, "yamakuzushi",
        () -> new Yamakuzushi(Jutsu.props(S, JutsuRank.S, GASSHO, HITSUJI, INU, U, HITSUJI, TORI, I).charge(50).chakra(88).cooldown(900).pose("cast_lift").ai(8, 36)));

    // ---- 追加の術
    public static final DeferredHolder<Jutsu, Kunibiki> KUNIBIKI = NkJutsu.register(S, "kunibiki",
        () -> new Kunibiki(Jutsu.props(S, JutsuRank.S, GASSHO, SARU, INU, NE, MI, U, I).chakra(96).channel(100, 14).cooldown(1300).pose("jutsu_kunibiki").ai(10, 44)));

    public static final DeferredHolder<Jutsu, Shougidaoshi> SHOUGIDAOSHI = NkJutsu.register(S, "shougidaoshi",
        () -> new Shougidaoshi(Jutsu.props(S, JutsuRank.A, INU, HITSUJI, U, MI, I).chakra(56).cooldown(460).pose("jutsu_shougidaoshi").ai(6, 32)));

    public static final DeferredHolder<Jutsu, Dohyou> DOHYOU = NkJutsu.register(S, "dohyou",
        () -> new Dohyou(Jutsu.props(S, JutsuRank.B, UMA, MI, HITSUJI, I).chakra(38).cooldown(240).pose("jutsu_dohyou").ai(0, 8)));

    public static final DeferredHolder<Jutsu, Shishiodoshi> SHISHIODOSHI = NkJutsu.register(S, "shishiodoshi",
        () -> new Shishiodoshi(Jutsu.props(S, JutsuRank.C, USHI, TORA, I).chakra(26).cooldown(130).pose("cast_sweep_down").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Kochuu> KOCHUU = NkJutsu.register(S, "kochuu",
        () -> new Kochuu(Jutsu.props(S, JutsuRank.C, TORI, MI, I).chakra(28).cooldown(150).pose("jutsu_kochuu").ai(2, 9)));

    private DotonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
