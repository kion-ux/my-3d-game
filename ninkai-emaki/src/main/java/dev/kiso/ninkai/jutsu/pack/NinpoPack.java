package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.teiban.Henge;
import dev.kiso.ninkai.jutsu.pack.teiban.Teiban;
import net.neoforged.neoforge.registries.DeferredHolder;

import static dev.kiso.ninkai.jutsu.HandSign.*;

/** 忍法の術を登録する。 */
public final class NinpoPack {
    private static final School S = School.NINPO;

    public static final DeferredHolder<Jutsu, Henge> HENGE = NkJutsu.register(S, "henge",
        () -> new Henge(Jutsu.props(S, JutsuRank.C, HITSUJI, UMA, GASSHO).chakra(18).cooldown(40).toggle(2).pose("jutsu_henge").ai(0, 10)));

    private NinpoPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {
        Teiban.init();
    }
}
