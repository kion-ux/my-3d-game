package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.teiban.Nemurineko;
import net.neoforged.neoforge.registries.DeferredHolder;

import static dev.kiso.ninkai.jutsu.HandSign.*;

/** 瞳術の術を登録する。 */
public final class DoujutsuPack {
    private static final School S = School.DOUJUTSU;

    public static final DeferredHolder<Jutsu, Nemurineko> NEMURINEKO = NkJutsu.register(S, "nemurineko",
        () -> new Nemurineko(Jutsu.props(S, JutsuRank.C, TORI, HITSUJI).chakra(22).cooldown(120).pose("jutsu_nemurineko").ai(0, 14)));

    private DoujutsuPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
