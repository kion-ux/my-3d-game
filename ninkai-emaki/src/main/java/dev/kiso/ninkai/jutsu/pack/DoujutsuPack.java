package dev.kiso.ninkai.jutsu.pack;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.teiban.Aoandon;
import dev.kiso.ninkai.jutsu.pack.teiban.KochouNoYume;
import dev.kiso.ninkai.jutsu.pack.teiban.Makuragaeshi;
import dev.kiso.ninkai.jutsu.pack.teiban.Nemurineko;
import dev.kiso.ninkai.jutsu.pack.teiban.Sakasaido;
import dev.kiso.ninkai.jutsu.pack.teiban.Soumatou;
import net.neoforged.neoforge.registries.DeferredHolder;

import static dev.kiso.ninkai.jutsu.HandSign.*;

/** 瞳術の術を登録する。 */
public final class DoujutsuPack {
    private static final School S = School.DOUJUTSU;

    public static final DeferredHolder<Jutsu, Nemurineko> NEMURINEKO = NkJutsu.register(S, "nemurineko",
        () -> new Nemurineko(Jutsu.props(S, JutsuRank.C, TORI, HITSUJI).chakra(22).cooldown(120).pose("jutsu_nemurineko").ai(0, 14)));
    public static final DeferredHolder<Jutsu, Soumatou> SOUMATOU = NkJutsu.register(S, "soumatou",
        () -> new Soumatou(Jutsu.props(S, JutsuRank.A, MI, U, HITSUJI).chakra(56).cooldown(400).pose("cast_raise").ai(0, 20)));
    public static final DeferredHolder<Jutsu, Makuragaeshi> MAKURAGAESHI = NkJutsu.register(S, "makuragaeshi",
        () -> new Makuragaeshi(Jutsu.props(S, JutsuRank.B, INU, HITSUJI).chakra(40).cooldown(280).pose("cast_eye").ai(3, 18)));
    public static final DeferredHolder<Jutsu, Aoandon> AOANDON = NkJutsu.register(S, "aoandon",
        () -> new Aoandon(Jutsu.props(S, JutsuRank.A, UMA, U, HITSUJI).chakra(58).cooldown(460).pose("cast_eye").ai(4, 26)));
    public static final DeferredHolder<Jutsu, Sakasaido> SAKASAIDO = NkJutsu.register(S, "sakasaido",
        () -> new Sakasaido(Jutsu.props(S, JutsuRank.A, U, NE, HITSUJI).chakra(44).cooldown(420).channel(60, 26).pose("jutsu_ido").ai(3, 22)));
    public static final DeferredHolder<Jutsu, KochouNoYume> KOCHOU_NO_YUME = NkJutsu.register(S, "kochou_no_yume",
        () -> new KochouNoYume(Jutsu.props(S, JutsuRank.A, SARU, TATSU, HITSUJI).chakra(52).cooldown(420).pose("cast_eye").ai(3, 20)));

    private DoujutsuPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
