package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.teiban.Bugudzukushi;
import dev.kiso.ninkai.jutsu.pack.teiban.Shouryouuma;
import net.neoforged.neoforge.registries.DeferredHolder;

import static dev.kiso.ninkai.jutsu.HandSign.*;

/** 口寄せの術を登録する。 */
public final class KuchiyosePack {
    private static final School S = School.KUCHIYOSE;

    public static final DeferredHolder<Jutsu, Shouryouuma> SHOURYOUUMA = NkJutsu.register(S, "shouryouuma",
        () -> new Shouryouuma(Jutsu.props(S, JutsuRank.A, TORI, INU, TORA, I, SARU).chakra(64).cooldown(240).pose("jutsu_shouryouuma").ai(4, 24)));
    public static final DeferredHolder<Jutsu, Bugudzukushi> BUGUDZUKUSHI = NkJutsu.register(S, "bugudzukushi",
        () -> new Bugudzukushi(Jutsu.props(S, JutsuRank.B, NE, USHI, MI, SARU).chakra(38).cooldown(130).pose("jutsu_bugu").ai(4, 20)));

    private KuchiyosePack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
