package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.teiban.Ajisai;
import dev.kiso.ninkai.jutsu.pack.teiban.Bakusajin;
import dev.kiso.ninkai.jutsu.pack.teiban.Senmaitsudzuri;
import net.neoforged.neoforge.registries.DeferredHolder;

import static dev.kiso.ninkai.jutsu.HandSign.*;

/** 封癒術の術を登録する。 */
public final class FuuinPack {
    private static final School S = School.FUUIN;

    public static final DeferredHolder<Jutsu, Senmaitsudzuri> SENMAITSUDZURI = NkJutsu.register(S, "senmaitsudzuri",
        () -> new Senmaitsudzuri(Jutsu.props(S, JutsuRank.A, TATSU, I, NE, I, INU).chakra(60).cooldown(220).pose("jutsu_senmaitsudzuri").ai(4, 22)));

    public static final DeferredHolder<Jutsu, Ajisai> AJISAI = NkJutsu.register(S, "ajisai",
        () -> new Ajisai(Jutsu.props(S, JutsuRank.C).chakra(26).cooldown(110).pose("jutsu_ajisai").ai(2, 14)));
    public static final DeferredHolder<Jutsu, Bakusajin> BAKUSAJIN = NkJutsu.register(S, "bakusajin",
        () -> new Bakusajin(Jutsu.props(S, JutsuRank.B, MI, USHI, NE, INU).chakra(40).cooldown(240).pose("jutsu_bakusa").ai(4, 20)));

    private FuuinPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
