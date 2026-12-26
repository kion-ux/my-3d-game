package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.mokuton.Daijukai;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 木遁の10術を登録する。 */
public final class MokutonPack {
    private static final School S = School.MOKUTON;

    public static final DeferredHolder<Jutsu, Daijukai> DAIJUKAI = NkJutsu.register(S, "daijukai",
        () -> new Daijukai(Jutsu.props(S, JutsuRank.S, GASSHO, TORA, TORI, USHI, NE, I, MI).chakra(96).cooldown(1100).charge(40).pose("cast_clap").ai(4, 36)));

    private MokutonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
