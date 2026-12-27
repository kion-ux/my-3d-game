package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.saton.HariNoHana;
import dev.kiso.ninkai.jutsu.pack.saton.HariNoHara;
import dev.kiso.ninkai.jutsu.pack.saton.Jikai;
import dev.kiso.ninkai.jutsu.pack.saton.KuroganeMakibishi;
import dev.kiso.ninkai.jutsu.pack.saton.KuroganeOotachi;
import dev.kiso.ninkai.jutsu.pack.saton.Ryuusa;
import dev.kiso.ninkai.jutsu.pack.saton.Sarekidan;
import dev.kiso.ninkai.jutsu.pack.saton.SunaByoubu;
import dev.kiso.ninkai.jutsu.pack.saton.SunaKashiwade;
import dev.kiso.ninkai.jutsu.pack.saton.SunaTokage;
import dev.kiso.ninkai.jutsu.pack.saton.Sunadaki;
import dev.kiso.ninkai.jutsu.pack.saton.Sunae;
import dev.kiso.ninkai.jutsu.pack.saton.Sunanoshiro;
import dev.kiso.ninkai.jutsu.pack.saton.Sunaho;
import dev.kiso.ninkai.jutsu.pack.saton.SunaKyojin;
import dev.kiso.ninkai.jutsu.pack.saton.SunaTsunami;
import dev.kiso.ninkai.jutsu.pack.saton.Tsurigane;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 砂遁の術を登録する。1術1行。 */
public final class SatonPack {
    private static final School S = School.SATON;

    public static final DeferredHolder<Jutsu, Sarekidan> SAREKIDAN = NkJutsu.register(S, "sarekidan",
        () -> new Sarekidan(Jutsu.props(S, JutsuRank.D, NE, HITSUJI).chakra(14).cooldown(34).pose("cast_palm").ai(3, 18)));

    public static final DeferredHolder<Jutsu, SunaKashiwade> SUNAKASHIWADE = NkJutsu.register(S, "sunakashiwade",
        () -> new SunaKashiwade(Jutsu.props(S, JutsuRank.C, TATSU, MI, HITSUJI).chakra(28).cooldown(140).pose("cast_clap").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Ryuusa> RYUUSA = NkJutsu.register(S, "ryuusa",
        () -> new Ryuusa(Jutsu.props(S, JutsuRank.C, NE, SARU, HITSUJI).chakra(27).cooldown(160).pose("cast_ground_one").ai(4, 20)));

    public static final DeferredHolder<Jutsu, SunaByoubu> SUNABYOUBU = NkJutsu.register(S, "sunabyoubu",
        () -> new SunaByoubu(Jutsu.props(S, JutsuRank.C, TATSU, SARU, HITSUJI).chakra(20).toggle(7).cooldown(80).pose("cast_aura").ai(0, 10)));

    public static final DeferredHolder<Jutsu, Sunaho> SUNAHO = NkJutsu.register(S, "sunaho",
        () -> new Sunaho(Jutsu.props(S, JutsuRank.C, USHI, NE, HITSUJI).chakra(24).mode(5).cooldown(100).pose("cast_raise").noAi()));

    public static final DeferredHolder<Jutsu, Jikai> JIKAI = NkJutsu.register(S, "jikai",
        () -> new Jikai(Jutsu.props(S, JutsuRank.B, INU, U, TORA, HITSUJI).chakra(26).cooldown(200).channel(80, 16).pose("cast_double_palm").ai(2, 14)));

    public static final DeferredHolder<Jutsu, KuroganeMakibishi> KUROGANE_MAKIBISHI = NkJutsu.register(S, "kurogane_makibishi",
        () -> new KuroganeMakibishi(Jutsu.props(S, JutsuRank.B, USHI, NE, UMA, HITSUJI).chakra(42).cooldown(240).pose("cast_sweep_down").ai(5, 26)));

    public static final DeferredHolder<Jutsu, SunaTsunami> SUNATSUNAMI = NkJutsu.register(S, "sunatsunami",
        () -> new SunaTsunami(Jutsu.props(S, JutsuRank.S, GASSHO, U, MI, USHI, SARU, NE, HITSUJI).chakra(94).cooldown(1100).charge(40).pose("cast_clap").ai(6, 40)));

    public static final DeferredHolder<Jutsu, KuroganeOotachi> KUROGANE_OOTACHI = NkJutsu.register(S, "kurogane_ootachi",
        () -> new KuroganeOotachi(Jutsu.props(S, JutsuRank.A, TATSU, TORA, NE, TORI, HITSUJI).chakra(54).cooldown(340).charge(30).pose("cast_slash_big").ai(3, 16)));

    public static final DeferredHolder<Jutsu, SunaKyojin> SUNA_KYOJIN = NkJutsu.register(S, "suna_kyojin",
        () -> new SunaKyojin(Jutsu.props(S, JutsuRank.A, UMA, TORA, INU, SARU, HITSUJI).chakra(58).cooldown(700).pose("cast_ground").ai(3, 20)));

    public static final DeferredHolder<Jutsu, HariNoHara> HARI_NO_HARA = NkJutsu.register(S, "hari_no_hara",
        () -> new HariNoHara(Jutsu.props(S, JutsuRank.S, GASSHO, UMA, TORI, I, UMA, MI, HITSUJI).chakra(96).cooldown(1300).pose("jutsu_hari_no_hara").ai(5, 32)));

    public static final DeferredHolder<Jutsu, Tsurigane> TSURIGANE = NkJutsu.register(S, "tsurigane",
        () -> new Tsurigane(Jutsu.props(S, JutsuRank.A, SARU, INU, UMA, TORI, HITSUJI).chakra(56).cooldown(460).pose("jutsu_tsurigane").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Sunae> SUNAE = NkJutsu.register(S, "sunae",
        () -> new Sunae(Jutsu.props(S, JutsuRank.B, TORI, U, UMA, HITSUJI).chakra(38).cooldown(220).pose("jutsu_sunae").ai(2, 16)));

    public static final DeferredHolder<Jutsu, Sunadaki> SUNADAKI = NkJutsu.register(S, "sunadaki",
        () -> new Sunadaki(Jutsu.props(S, JutsuRank.C, NE, TORI, HITSUJI).chakra(26).cooldown(120).pose("jutsu_sunadaki").ai(3, 20)));

    public static final DeferredHolder<Jutsu, Sunanoshiro> SUNANOSHIRO = NkJutsu.register(S, "sunanoshiro",
        () -> new Sunanoshiro(Jutsu.props(S, JutsuRank.C, USHI, TORI, HITSUJI).chakra(26).cooldown(180).pose("jutsu_sunanoshiro").ai(0, 18)));

    public static final DeferredHolder<Jutsu, SunaTokage> SUNA_TOKAGE = NkJutsu.register(S, "suna_tokage",
        () -> new SunaTokage(Jutsu.props(S, JutsuRank.D, UMA, HITSUJI).chakra(14).cooldown(70).pose("jutsu_suna_tokage").ai(0, 10)));

    private SatonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {
        SunaKyojin.register(ModLoadingContext.get().getActiveContainer().getEventBus());
        HariNoHana.register(ModLoadingContext.get().getActiveContainer().getEventBus());
    }
}
