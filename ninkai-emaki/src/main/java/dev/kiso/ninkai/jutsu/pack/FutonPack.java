package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.futon.Senpuujin;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 風遁の10術を登録する。 */
public final class FutonPack {
    private static final School S = School.FUTON;

    public static final DeferredHolder<Jutsu, Senpuujin> SENPUUJIN = NkJutsu.register(S, "senpuujin",
        () -> new Senpuujin(Jutsu.props(S, JutsuRank.C, MI, NE, TORI).chakra(28).cooldown(120).pose("cast_spin").ai(4, 20)));

    private FutonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
