package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.futon.Kamaitachi;
import dev.kiso.ninkai.jutsu.pack.futon.Kazenori;
import dev.kiso.ninkai.jutsu.pack.futon.Kuudan;
import dev.kiso.ninkai.jutsu.pack.futon.Senpuujin;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 風遁の10術を登録する。 */
public final class FutonPack {
    private static final School S = School.FUTON;

    public static final DeferredHolder<Jutsu, Senpuujin> SENPUUJIN = NkJutsu.register(S, "senpuujin",
        () -> new Senpuujin(Jutsu.props(S, JutsuRank.C, MI, NE, TORI).chakra(28).cooldown(120).pose("cast_spin").ai(4, 20)));
    public static final DeferredHolder<Jutsu, Kuudan> KUUDAN = NkJutsu.register(S, "kuudan",
        () -> new Kuudan(Jutsu.props(S, JutsuRank.E, TORI).chakra(7).cooldown(12).pose("cast_palm").ai(0, 16)));
    public static final DeferredHolder<Jutsu, Kamaitachi> KAMAITACHI = NkJutsu.register(S, "kamaitachi",
        () -> new Kamaitachi(Jutsu.props(S, JutsuRank.D, TATSU, TORI).chakra(15).cooldown(36).pose("cast_sweep").ai(3, 18)));
    public static final DeferredHolder<Jutsu, Kazenori> KAZENORI = NkJutsu.register(S, "kazenori",
        () -> new Kazenori(Jutsu.props(S, JutsuRank.D, HITSUJI, TORI).chakra(10).cooldown(60).toggle(8).pose("cast_raise").noAi()));

    private FutonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
