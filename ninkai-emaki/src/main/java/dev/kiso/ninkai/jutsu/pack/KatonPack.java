package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.katon.GurenOhdama;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 火遁の10術を登録する。 */
public final class KatonPack {
    private static final School S = School.KATON;

    public static final DeferredHolder<Jutsu, GurenOhdama> GUREN_OHDAMA = NkJutsu.register(S, "guren_ohdama",
        () -> new GurenOhdama(Jutsu.props(S, JutsuRank.C, NE, U, TORA).chakra(30).cooldown(80).charge(40).pose("cast_breath_big").ai(6, 24)));

    private KatonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
