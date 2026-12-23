package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.raiton.TenraiKannari;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 雷遁の10術を登録する。 */
public final class RaitonPack {
    private static final School S = School.RAITON;

    public static final DeferredHolder<Jutsu, TenraiKannari> TENRAI_KANNARI = NkJutsu.register(S, "tenrai_kannari",
        () -> new TenraiKannari(Jutsu.props(S, JutsuRank.S, GASSHO, INU, U, INU, HITSUJI, NE, USHI).chakra(95).cooldown(1000).charge(60).pose("cast_sky_receive").ai(8, 40)));

    private RaitonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
