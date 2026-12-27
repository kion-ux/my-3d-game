package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.raiton.Dendendaiko;
import dev.kiso.ninkai.jutsu.pack.raiton.Denkou;
import dev.kiso.ninkai.jutsu.pack.raiton.IkazuchiTorii;
import dev.kiso.ninkai.jutsu.pack.raiton.Inabikari;
import dev.kiso.ninkai.jutsu.pack.raiton.InazumaGuruma;
import dev.kiso.ninkai.jutsu.pack.raiton.Raigai;
import dev.kiso.ninkai.jutsu.pack.raiton.Raigasa;
import dev.kiso.ninkai.jutsu.pack.raiton.Raijuu;
import dev.kiso.ninkai.jutsu.pack.raiton.Rairyuu;
import dev.kiso.ninkai.jutsu.pack.raiton.Raishin;
import dev.kiso.ninkai.jutsu.pack.raiton.Raisou;
import dev.kiso.ninkai.jutsu.pack.raiton.Raiyari;
import dev.kiso.ninkai.jutsu.pack.raiton.Rensarai;
import dev.kiso.ninkai.jutsu.pack.raiton.Seiden;
import dev.kiso.ninkai.jutsu.pack.raiton.Tengen;
import dev.kiso.ninkai.jutsu.pack.raiton.TenraiKannari;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 雷遁の術を登録する。前の10術のあとに、追加の術が続く。 */
public final class RaitonPack {
    private static final School S = School.RAITON;

    public static final DeferredHolder<Jutsu, Seiden> SEIDEN = NkJutsu.register(S, "seiden",
        () -> new Seiden(Jutsu.props(S, JutsuRank.E, USHI).chakra(7).cooldown(14).pose("cast_palm").ai(0, 5)));

    public static final DeferredHolder<Jutsu, Raishin> RAISHIN = NkJutsu.register(S, "raishin",
        () -> new Raishin(Jutsu.props(S, JutsuRank.D, TORA, USHI).chakra(15).cooldown(36).pose("cast_throw_side").ai(4, 20)));

    public static final DeferredHolder<Jutsu, Raiyari> RAIYARI = NkJutsu.register(S, "raiyari",
        () -> new Raiyari(Jutsu.props(S, JutsuRank.C, I, UMA, USHI).chakra(28).cooldown(80).charge(30).pose("cast_throw").ai(6, 30)));

    public static final DeferredHolder<Jutsu, Rensarai> RENSARAI = NkJutsu.register(S, "rensarai",
        () -> new Rensarai(Jutsu.props(S, JutsuRank.C, TORA, UMA, USHI).chakra(26).cooldown(90).pose("cast_point").ai(3, 16)));

    public static final DeferredHolder<Jutsu, Denkou> DENKOU = NkJutsu.register(S, "denkou",
        () -> new Denkou(Jutsu.props(S, JutsuRank.C, NE, TORA, USHI).chakra(24).cooldown(80).pose("cast_dash_claw").ai(3, 14)));

    public static final DeferredHolder<Jutsu, Raisou> RAISOU = NkJutsu.register(S, "raisou",
        () -> new Raisou(Jutsu.props(S, JutsuRank.B, TORA, MI, NE, USHI).chakra(38).cooldown(140).charge(30).pose("cast_dash_claw").ai(3, 16)));

    public static final DeferredHolder<Jutsu, Raijuu> RAIJUU = NkJutsu.register(S, "raijuu",
        () -> new Raijuu(Jutsu.props(S, JutsuRank.B, U, HITSUJI, TORA, USHI).chakra(40).cooldown(200).pose("cast_ground").ai(5, 26)));

    public static final DeferredHolder<Jutsu, Raigai> RAIGAI = NkJutsu.register(S, "raigai",
        () -> new Raigai(Jutsu.props(S, JutsuRank.B, NE, I, SARU, USHI).chakra(30).cooldown(120).toggle(14).pose("cast_aura").ai(0, 10)));

    public static final DeferredHolder<Jutsu, Rairyuu> RAIRYUU = NkJutsu.register(S, "rairyuu",
        () -> new Rairyuu(Jutsu.props(S, JutsuRank.A, MI, NE, TORA, TATSU, USHI).chakra(34).cooldown(260).channel(70, 26).pose("cast_ground").ai(0, 10)));

    public static final DeferredHolder<Jutsu, TenraiKannari> TENRAI_KANNARI = NkJutsu.register(S, "tenrai_kannari",
        () -> new TenraiKannari(Jutsu.props(S, JutsuRank.S, GASSHO, INU, U, INU, HITSUJI, NE, USHI).chakra(95).cooldown(1000).charge(60).pose("cast_sky_receive").ai(8, 40)));

    public static final DeferredHolder<Jutsu, IkazuchiTorii> IKAZUCHI_TORII = NkJutsu.register(S, "ikazuchi_torii",
        () -> new IkazuchiTorii(Jutsu.props(S, JutsuRank.A, UMA, SARU, NE, TORI, USHI).chakra(56).cooldown(460).pose("jutsu_ikazuchi_torii").ai(10, 48)));

    public static final DeferredHolder<Jutsu, Tengen> TENGEN = NkJutsu.register(S, "tengen",
        () -> new Tengen(Jutsu.props(S, JutsuRank.S, GASSHO, TATSU, MI, NE, TORI, U, USHI).chakra(95).cooldown(1300).pose("jutsu_tengen").ai(4, 26)));

    public static final DeferredHolder<Jutsu, Raigasa> RAIGASA = NkJutsu.register(S, "raigasa",
        () -> new Raigasa(Jutsu.props(S, JutsuRank.B, NE, SARU, NE, USHI).chakra(32).cooldown(180).channel(80, 14).pose("jutsu_raigasa").ai(0, 10)));

    public static final DeferredHolder<Jutsu, InazumaGuruma> INAZUMA_GURUMA = NkJutsu.register(S, "inazuma_guruma",
        () -> new InazumaGuruma(Jutsu.props(S, JutsuRank.C, UMA, TATSU, USHI).chakra(28).cooldown(90).pose("jutsu_inazuma_guruma").ai(2, 12)));

    public static final DeferredHolder<Jutsu, Dendendaiko> DENDENDAIKO = NkJutsu.register(S, "dendendaiko",
        () -> new Dendendaiko(Jutsu.props(S, JutsuRank.D, INU, USHI).chakra(12).cooldown(40).channel(50, 10).pose("jutsu_dendendaiko").ai(1, 8)));

    public static final DeferredHolder<Jutsu, Inabikari> INABIKARI = NkJutsu.register(S, "inabikari",
        () -> new Inabikari(Jutsu.props(S, JutsuRank.C, TATSU, HITSUJI, USHI).chakra(26).cooldown(140).pose("jutsu_inabikari").ai(0, 14)));

    private RaitonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
