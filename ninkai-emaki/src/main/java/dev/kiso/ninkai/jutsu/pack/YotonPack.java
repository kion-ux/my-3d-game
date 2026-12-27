package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.yoton.Daifunka;
import dev.kiso.ninkai.jutsu.pack.yoton.Jigokugama;
import dev.kiso.ninkai.jutsu.pack.yoton.YouganKyojin;
import dev.kiso.ninkai.jutsu.pack.yoton.Yougandan;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 熔遁の術。登録だけを置く。 */
public final class YotonPack {
    private static final School S = School.YOTON;

    public static final DeferredHolder<Jutsu, Daifunka> DAIFUNKA = NkJutsu.register(S, "daifunka",
        () -> new Daifunka(Jutsu.props(S, JutsuRank.S, GASSHO, NE, I, MI, TORA, NE, UMA).chakra(96).cooldown(1300).charge(50).pose("cast_ground").ai(8, 40)));

    public static final DeferredHolder<Jutsu, YouganKyojin> YOUGAN_KYOJIN = NkJutsu.register(S, "yougan_kyojin",
        () -> new YouganKyojin(Jutsu.props(S, JutsuRank.A, TORA, HITSUJI, TATSU, USHI, UMA).chakra(60).cooldown(800).pose("cast_ground").ai(3, 22)));

    public static final DeferredHolder<Jutsu, Yougandan> YOUGANDAN = NkJutsu.register(S, "yougandan",
        () -> new Yougandan(Jutsu.props(S, JutsuRank.C, TORA, HITSUJI, UMA).chakra(26).cooldown(60).pose("jutsu_yougandan").ai(5, 20)));

    public static final DeferredHolder<Jutsu, Jigokugama> JIGOKUGAMA = NkJutsu.register(S, "jigokugama",
        () -> new Jigokugama(Jutsu.props(S, JutsuRank.A, MI, USHI, MI, I, UMA).chakra(56).cooldown(420).pose("jutsu_jigokugama").ai(4, 20)));

    private YotonPack() {}

    public static void init() {}
}
