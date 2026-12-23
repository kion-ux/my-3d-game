package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.doton.Iwayari;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 土遁の10術を登録する。 */
public final class DotonPack {
    private static final School S = School.DOTON;

    public static final DeferredHolder<Jutsu, Iwayari> IWAYARI = NkJutsu.register(S, "iwayari",
        () -> new Iwayari(Jutsu.props(S, JutsuRank.C, TATSU, INU, I).chakra(28).cooldown(100).pose("cast_ground").ai(3, 16)));

    private DotonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
