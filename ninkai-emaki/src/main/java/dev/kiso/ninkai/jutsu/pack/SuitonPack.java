package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.suiton.Suidan;
import dev.kiso.ninkai.jutsu.pack.suiton.Suijin;
import dev.kiso.ninkai.jutsu.pack.suiton.Suiroushu;
import dev.kiso.ninkai.jutsu.pack.suiton.Kirigakushi;
import dev.kiso.ninkai.jutsu.pack.suiton.Mizukagami;
import dev.kiso.ninkai.jutsu.pack.suiton.Naminori;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 水遁の10術を登録する。 */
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

    private SuitonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
