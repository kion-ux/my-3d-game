package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.suiton.Suidan;
import dev.kiso.ninkai.jutsu.pack.suiton.Suijin;
import dev.kiso.ninkai.jutsu.pack.suiton.Suiroushu;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 水遁の10術を登録する。 */
public final class SuitonPack {
    private static final School S = School.SUITON;

    public static final DeferredHolder<Jutsu, Suidan> SUIDAN = NkJutsu.register(S, "suidan",
        () -> new Suidan(Jutsu.props(S, JutsuRank.E, TATSU).chakra(7).cooldown(12).pose("cast_breath").ai(3, 18)));
    public static final DeferredHolder<Jutsu, Suijin> SUIJIN = NkJutsu.register(S, "suijin",
        () -> new Suijin(Jutsu.props(S, JutsuRank.D, HITSUJI, TATSU).chakra(16).cooldown(40).pose("cast_sweep").ai(3, 20)));
    public static final DeferredHolder<Jutsu, Suiroushu> SUIROUSHU = NkJutsu.register(S, "suiroushu",
        () -> new Suiroushu(Jutsu.props(S, JutsuRank.C, I, NE, TATSU).chakra(24).cooldown(180).channel(100, 12).pose("cast_palm").ai(3, 14)));

    private SuitonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
