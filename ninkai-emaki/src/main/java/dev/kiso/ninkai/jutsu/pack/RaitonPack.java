package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.raiton.Raishin;
import dev.kiso.ninkai.jutsu.pack.raiton.Seiden;
import dev.kiso.ninkai.jutsu.pack.raiton.TenraiKannari;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 雷遁の10術を登録する。 */
public final class RaitonPack {
    private static final School S = School.RAITON;

    public static final DeferredHolder<Jutsu, Seiden> SEIDEN = NkJutsu.register(S, "seiden",
        () -> new Seiden(Jutsu.props(S, JutsuRank.E, USHI).chakra(7).cooldown(14).pose("cast_palm").ai(0, 5)));

    public static final DeferredHolder<Jutsu, Raishin> RAISHIN = NkJutsu.register(S, "raishin",
        () -> new Raishin(Jutsu.props(S, JutsuRank.D, TORA, USHI).chakra(15).cooldown(36).pose("cast_throw_side").ai(4, 20)));

    public static final DeferredHolder<Jutsu, TenraiKannari> TENRAI_KANNARI = NkJutsu.register(S, "tenrai_kannari",
        () -> new TenraiKannari(Jutsu.props(S, JutsuRank.S, GASSHO, INU, U, INU, HITSUJI, NE, USHI).chakra(95).cooldown(1000).charge(60).pose("cast_sky_receive").ai(8, 40)));

    private RaitonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
