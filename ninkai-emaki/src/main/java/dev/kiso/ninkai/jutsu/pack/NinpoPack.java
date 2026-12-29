package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.teiban.Henge;
import dev.kiso.ninkai.jutsu.pack.teiban.Mijingakure;
import dev.kiso.ninkai.jutsu.pack.teiban.Nezumizan;
import dev.kiso.ninkai.jutsu.pack.teiban.Orizuru;
import dev.kiso.ninkai.jutsu.pack.teiban.SenshiTemari;
import dev.kiso.ninkai.jutsu.pack.teiban.Shukuchi;
import dev.kiso.ninkai.jutsu.pack.teiban.Tatamigaeshi;
import dev.kiso.ninkai.jutsu.pack.teiban.Teiban;
import net.neoforged.neoforge.registries.DeferredHolder;

import static dev.kiso.ninkai.jutsu.HandSign.*;

/** 忍法の術を登録する。 */
public final class NinpoPack {
    private static final School S = School.NINPO;

    public static final DeferredHolder<Jutsu, Henge> HENGE = NkJutsu.register(S, "henge",
        () -> new Henge(Jutsu.props(S, JutsuRank.C, HITSUJI, UMA, GASSHO).chakra(18).cooldown(40).toggle(2).pose("jutsu_henge").ai(0, 10)));

    public static final DeferredHolder<Jutsu, Nezumizan> NEZUMIZAN = NkJutsu.register(S, "nezumizan",
        () -> new Nezumizan(Jutsu.props(S, JutsuRank.A, UMA, NE, TATSU, I, GASSHO).chakra(62).cooldown(200).pose("jutsu_nezumizan").ai(4, 22)));

    public static final DeferredHolder<Jutsu, Tatamigaeshi> TATAMIGAESHI = NkJutsu.register(S, "tatamigaeshi",
        () -> new Tatamigaeshi(Jutsu.props(S, JutsuRank.C, MI, I, GASSHO).chakra(22).cooldown(70).pose("jutsu_tatamigaeshi").ai(0, 8)));

    public static final DeferredHolder<Jutsu, SenshiTemari> SENSHI_TEMARI = NkJutsu.register(S, "senshi_temari",
        () -> new SenshiTemari(Jutsu.props(S, JutsuRank.A, INU, TORI, HITSUJI, SARU, GASSHO).chakra(48).cooldown(200).charge(30).pose("jutsu_temari").ai(3, 22)));

    public static final DeferredHolder<Jutsu, Orizuru> ORIZURU = NkJutsu.register(S, "orizuru",
        () -> new Orizuru(Jutsu.props(S, JutsuRank.C, MI, TATSU, GASSHO).chakra(27).cooldown(130).pose("jutsu_orizuru").ai(3, 20)));

    public static final DeferredHolder<Jutsu, Shukuchi> SHUKUCHI_SHIRUBE = NkJutsu.register(S, "shukuchi_shirube",
        () -> new Shukuchi(Jutsu.props(S, JutsuRank.B, UMA, U, INU, GASSHO).chakra(30).cooldown(60).pose("cast_point").ai(0, 0)));

    public static final DeferredHolder<Jutsu, Mijingakure> MIJINGAKURE = NkJutsu.register(S, "mijingakure",
        () -> new Mijingakure(Jutsu.props(S, JutsuRank.B, INU, SARU, INU, GASSHO).chakra(34).cooldown(140).pose("cast_ground").ai(0, 6)));

    private NinpoPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {
        Teiban.init();
    }
}
