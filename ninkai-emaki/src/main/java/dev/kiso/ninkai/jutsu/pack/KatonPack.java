package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.katon.EnjaBaku;
import dev.kiso.ninkai.jutsu.pack.katon.EnryuHoukou;
import dev.kiso.ninkai.jutsu.pack.katon.GurenOhdama;
import dev.kiso.ninkai.jutsu.pack.katon.Hibana;
import dev.kiso.ninkai.jutsu.pack.katon.Hitsubame;
import dev.kiso.ninkai.jutsu.pack.katon.Hinawa;
import dev.kiso.ninkai.jutsu.pack.katon.InseiOtoshi;
import dev.kiso.ninkai.jutsu.pack.katon.Kaijinbaku;
import dev.kiso.ninkai.jutsu.pack.katon.KagerouGiri;
import dev.kiso.ninkai.jutsu.pack.katon.Kiseru;
import dev.kiso.ninkai.jutsu.pack.katon.Mandoue;
import dev.kiso.ninkai.jutsu.pack.katon.Sanjakudama;
import dev.kiso.ninkai.jutsu.pack.katon.ShakunetsuIbuki;
import dev.kiso.ninkai.jutsu.pack.katon.Shiranui;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import dev.kiso.ninkai.jutsu.pack.katon.TsuriChouchin;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 火遁の術を登録する。 */
public final class KatonPack {
    private static final School S = School.KATON;

    public static final DeferredHolder<Jutsu, GurenOhdama> GUREN_OHDAMA = NkJutsu.register(S, "guren_ohdama",
        () -> new GurenOhdama(Jutsu.props(S, JutsuRank.C, NE, U, TORA).chakra(30).cooldown(80).charge(40).pose("cast_breath_big").ai(6, 24)));

    public static final DeferredHolder<Jutsu, Hibana> HIBANA = NkJutsu.register(S, "hibana",
        () -> new Hibana(Jutsu.props(S, JutsuRank.E, TORA).chakra(8).cooldown(16).pose("cast_point").ai(0, 7)));
    public static final DeferredHolder<Jutsu, Hitsubame> HITSUBAME = NkJutsu.register(S, "hitsubame",
        () -> new Hitsubame(Jutsu.props(S, JutsuRank.D, I, TORA).chakra(16).cooldown(40).pose("cast_breath").ai(5, 20)));
    public static final DeferredHolder<Jutsu, Shiranui> SHIRANUI = NkJutsu.register(S, "shiranui",
        () -> new Shiranui(Jutsu.props(S, JutsuRank.B, MI, HITSUJI, INU, TORA).chakra(40).cooldown(160).pose("cast_raise").ai(5, 22)));

    public static final DeferredHolder<Jutsu, Kaijinbaku> KAIJINBAKU = NkJutsu.register(S, "kaijinbaku",
        () -> new Kaijinbaku(Jutsu.props(S, JutsuRank.C, USHI, INU, TORA).chakra(28).cooldown(120).pose("cast_breath").ai(3, 14)));
    public static final DeferredHolder<Jutsu, ShakunetsuIbuki> SHAKUNETSU_IBUKI = NkJutsu.register(S, "shakunetsu_ibuki",
        () -> new ShakunetsuIbuki(Jutsu.props(S, JutsuRank.C, MI, TATSU, TORA).chakra(12).cooldown(100).channel(80, 18).pose("cast_breath_big").ai(0, 9)));
    public static final DeferredHolder<Jutsu, EnjaBaku> ENJA_BAKU = NkJutsu.register(S, "enja_baku",
        () -> new EnjaBaku(Jutsu.props(S, JutsuRank.C, USHI, TORI, TORA).chakra(26).cooldown(140).pose("cast_ground_one").ai(4, 18)));

    public static final DeferredHolder<Jutsu, EnryuHoukou> ENRYU_HOUKOU = NkJutsu.register(S, "enryu_houkou",
        () -> new EnryuHoukou(Jutsu.props(S, JutsuRank.A, TORI, U, UMA, U, TORA).chakra(40).cooldown(300).channel(60, 25).pose("cast_breath_big").ai(8, 28)));
    public static final DeferredHolder<Jutsu, Suzaku> SUZAKU = NkJutsu.register(S, "suzaku",
        () -> new Suzaku(Jutsu.props(S, JutsuRank.A, USHI, TORI, UMA, HITSUJI, TORA).chakra(55).cooldown(400).pose("cast_sky").ai(6, 26)));

    public static final DeferredHolder<Jutsu, InseiOtoshi> INSEI_OTOSHI = NkJutsu.register(S, "insei_otoshi",
        () -> new InseiOtoshi(Jutsu.props(S, JutsuRank.S, GASSHO, SARU, UMA, HITSUJI, TATSU, I, TORA).chakra(90).cooldown(900).pose("cast_sky").ai(10, 40)));

    // ---- 追加の術（設計は tools/data/plus_katon.py）

    public static final DeferredHolder<Jutsu, Sanjakudama> SANJAKUDAMA = NkJutsu.register(S, "sanjakudama",
        () -> new Sanjakudama(Jutsu.props(S, JutsuRank.S, GASSHO, SARU, NE, INU, I, UMA, TORA).chakra(95).cooldown(1200).pose("jutsu_sanjakudama").ai(6, 32)));

    public static final DeferredHolder<Jutsu, Mandoue> MANDOUE = NkJutsu.register(S, "mandoue",
        () -> new Mandoue(Jutsu.props(S, JutsuRank.A, UMA, MI, U, HITSUJI, TORA).chakra(54).cooldown(440).charge(40).pose("jutsu_mandoue").ai(0, 18)));

    public static final DeferredHolder<Jutsu, Kiseru> KISERU = NkJutsu.register(S, "kiseru",
        () -> new Kiseru(Jutsu.props(S, JutsuRank.B, USHI, TATSU, NE, TORA).chakra(36).cooldown(200).pose("jutsu_kiseru").ai(3, 18)));

    public static final DeferredHolder<Jutsu, KagerouGiri> KAGEROU_GIRI = NkJutsu.register(S, "kagerou_giri",
        () -> new KagerouGiri(Jutsu.props(S, JutsuRank.C, U, TATSU, TORA).chakra(28).cooldown(100).pose("jutsu_kagerou_giri").ai(2, 9)));

    public static final DeferredHolder<Jutsu, TsuriChouchin> TSURI_CHOUCHIN = NkJutsu.register(S, "tsuri_chouchin",
        () -> new TsuriChouchin(Jutsu.props(S, JutsuRank.C, I, U, TORA).chakra(22).cooldown(30).pose("jutsu_tsuri_chouchin").ai(4, 22)));

    public static final DeferredHolder<Jutsu, Hinawa> HINAWA = NkJutsu.register(S, "hinawa",
        () -> new Hinawa(Jutsu.props(S, JutsuRank.D, USHI, TORA).chakra(12).cooldown(40).channel(50, 10).pose("jutsu_hinawa").ai(0, 5)));

    private KatonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
