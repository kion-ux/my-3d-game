package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.hyoton.HakuginSekai;
import dev.kiso.ninkai.jutsu.pack.hyoton.Fubuki;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyoubaku;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyougarou;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyoujintou;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyoukajun;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyoushin;
import dev.kiso.ninkai.jutsu.pack.hyoton.Rikka;
import dev.kiso.ninkai.jutsu.pack.hyoton.Setsugetsuka;
import dev.kiso.ninkai.jutsu.pack.hyoton.Shimobashiri;
import dev.kiso.ninkai.jutsu.pack.hyoton.TsuraraOtoshi;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyouzoushin;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 氷遁の術を登録する。 */
public final class HyotonPack {
    private static final School S = School.HYOTON;

    public static final DeferredHolder<Jutsu, Hyoushin> HYOUSHIN = NkJutsu.register(S, "hyoushin",
        () -> new Hyoushin(Jutsu.props(S, JutsuRank.D, TORA, U).chakra(15).cooldown(36).pose("cast_throw_side").ai(4, 20)));

    public static final DeferredHolder<Jutsu, Shimobashiri> SHIMOBASHIRI = NkJutsu.register(S, "shimobashiri",
        () -> new Shimobashiri(Jutsu.props(S, JutsuRank.C, SARU, I, U).chakra(24).cooldown(80).pose("cast_ground_one").ai(3, 18)));

    public static final DeferredHolder<Jutsu, TsuraraOtoshi> TSURARA_OTOSHI = NkJutsu.register(S, "tsurara_otoshi",
        () -> new TsuraraOtoshi(Jutsu.props(S, JutsuRank.C, INU, TORA, U).chakra(27).cooldown(100).pose("cast_sweep_down").ai(5, 24)));

    public static final DeferredHolder<Jutsu, Hyoukajun> HYOUKAJUN = NkJutsu.register(S, "hyoukajun",
        () -> new Hyoukajun(Jutsu.props(S, JutsuRank.C, INU, MI, U).chakra(26).cooldown(160).pose("cast_double_palm").ai(1, 12)));

    public static final DeferredHolder<Jutsu, Hyoujintou> HYOUJINTOU = NkJutsu.register(S, "hyoujintou",
        () -> new Hyoujintou(Jutsu.props(S, JutsuRank.C, HITSUJI, TORA, U).chakra(24).cooldown(120).mode(4).pose("cast_draw").ai(0, 6)));

    public static final DeferredHolder<Jutsu, Hyouzoushin> HYOUZOUSHIN = NkJutsu.register(S, "hyouzoushin",
        () -> new Hyouzoushin(Jutsu.props(S, JutsuRank.B, MI, TATSU, I, U).chakra(36).cooldown(240).pose("cast_seal_hold").ai(0, 14)));

    public static final DeferredHolder<Jutsu, Fubuki> FUBUKI = NkJutsu.register(S, "fubuki",
        () -> new Fubuki(Jutsu.props(S, JutsuRank.B, MI, USHI, INU, U).chakra(24).cooldown(240).channel(90, 18).pose("cast_double_palm").ai(0, 14)));

    public static final DeferredHolder<Jutsu, Hyougarou> HYOUGAROU = NkJutsu.register(S, "hyougarou",
        () -> new Hyougarou(Jutsu.props(S, JutsuRank.B, TATSU, NE, HITSUJI, U).chakra(40).cooldown(260).pose("cast_ground").ai(5, 26)));

    public static final DeferredHolder<Jutsu, Hyoubaku> HYOUBAKU = NkJutsu.register(S, "hyoubaku",
        () -> new Hyoubaku(Jutsu.props(S, JutsuRank.A, NE, MI, SARU, TORA, U).chakra(54).cooldown(360).pose("cast_raise").ai(4, 24)));

    public static final DeferredHolder<Jutsu, HakuginSekai> HAKUGIN_SEKAI = NkJutsu.register(S, "hakugin_sekai",
        () -> new HakuginSekai(Jutsu.props(S, JutsuRank.S, GASSHO, I, USHI, I, HITSUJI, USHI, U).chakra(92).cooldown(1100).pose("cast_clap").ai(0, 24)));

    public static final DeferredHolder<Jutsu, Rikka> RIKKA = NkJutsu.register(S, "rikka",
        () -> new Rikka(Jutsu.props(S, JutsuRank.S, GASSHO, TORA, TATSU, TORA, NE, MI, U).chakra(96).cooldown(1300).charge(60).pose("jutsu_rikka").ai(6, 38)));

    public static final DeferredHolder<Jutsu, Setsugetsuka> SETSUGETSUKA = NkJutsu.register(S, "setsugetsuka",
        () -> new Setsugetsuka(Jutsu.props(S, JutsuRank.A, SARU, UMA, HITSUJI, INU, U).chakra(58).cooldown(460).pose("jutsu_setsugetsuka").ai(2, 14)));

    private HyotonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
