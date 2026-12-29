package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.kuchiyose.Ohgama;
import dev.kiso.ninkai.jutsu.pack.teiban.Bugudzukushi;
import dev.kiso.ninkai.jutsu.pack.teiban.Shouryouuma;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.registries.DeferredHolder;

import static dev.kiso.ninkai.jutsu.HandSign.*;

/** 口寄せの術を登録する。 */
public final class KuchiyosePack {
    private static final School S = School.KUCHIYOSE;

    public static final DeferredHolder<Jutsu, Shouryouuma> SHOURYOUUMA = NkJutsu.register(S, "shouryouuma",
        () -> new Shouryouuma(Jutsu.props(S, JutsuRank.A, TORI, INU, TORA, I, SARU).chakra(64).cooldown(240).pose("jutsu_shouryouuma").ai(4, 24)));
    public static final DeferredHolder<Jutsu, Bugudzukushi> BUGUDZUKUSHI = NkJutsu.register(S, "bugudzukushi",
        () -> new Bugudzukushi(Jutsu.props(S, JutsuRank.B, NE, USHI, MI, SARU).chakra(38).cooldown(130).pose("jutsu_bugu").ai(4, 20)));
    public static final DeferredHolder<Jutsu, Ohgama> OHGAMA = NkJutsu.register(S, "ohgama",
        () -> new Ohgama(Jutsu.props(S, JutsuRank.A, U, I, TATSU, TORI, SARU).chakra(60).cooldown(700).pose("cast_summon").ai(3, 22)));

    private KuchiyosePack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {
        Ohgama.register(ModLoadingContext.get().getActiveContainer().getEventBus());
    }
}
