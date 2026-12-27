package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.mokuton.Daijukai;
import dev.kiso.ninkai.jutsu.pack.mokuton.JujishiAoarashi;
import dev.kiso.ninkai.jutsu.pack.mokuton.Jusou;
import dev.kiso.ninkai.jutsu.pack.mokuton.Kodama;
import dev.kiso.ninkai.jutsu.pack.mokuton.Mokujin;
import dev.kiso.ninkai.jutsu.pack.mokuton.ShushiBakudan;
import dev.kiso.ninkai.jutsu.pack.mokuton.Tsurushibari;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 木遁の10術を登録する。 */
public final class MokutonPack {
    private static final School S = School.MOKUTON;

    public static final DeferredHolder<Jutsu, Tsurushibari> TSURUSHIBARI = NkJutsu.register(S, "tsurushibari",
        () -> new Tsurushibari(Jutsu.props(S, JutsuRank.D, HITSUJI, MI).chakra(15).cooldown(70).pose("cast_ground_one").ai(3, 18)));

    public static final DeferredHolder<Jutsu, ShushiBakudan> SHUSHI_BAKUDAN = NkJutsu.register(S, "shushi_bakudan",
        () -> new ShushiBakudan(Jutsu.props(S, JutsuRank.D, TORI, MI).chakra(16).cooldown(50).pose("cast_throw").ai(4, 18)));

    public static final DeferredHolder<Jutsu, Jusou> JUSOU = NkJutsu.register(S, "jusou",
        () -> new Jusou(Jutsu.props(S, JutsuRank.C, TATSU, TORI, MI).chakra(27).cooldown(100).pose("cast_double_palm").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Kodama> KODAMA = NkJutsu.register(S, "kodama",
        () -> new Kodama(Jutsu.props(S, JutsuRank.C, SARU, TORI, MI).chakra(30).cooldown(260).pose("cast_clap").ai(0, 12)));

    public static final DeferredHolder<Jutsu, Mokujin> MOKUJIN = NkJutsu.register(S, "mokujin",
        () -> new Mokujin(Jutsu.props(S, JutsuRank.B, NE, SARU, NE, MI).chakra(38).cooldown(300).pose("cast_seal_hold").ai(2, 16)));

    public static final DeferredHolder<Jutsu, Daijukai> DAIJUKAI = NkJutsu.register(S, "daijukai",
        () -> new Daijukai(Jutsu.props(S, JutsuRank.S, GASSHO, TORA, TORI, USHI, NE, I, MI).chakra(96).cooldown(1100).charge(40).pose("cast_clap").ai(4, 36)));

    public static final DeferredHolder<Jutsu, JujishiAoarashi> JUJISHI_AOARASHI = NkJutsu.register(S, "jujishi_aoarashi",
        () -> new JujishiAoarashi(Jutsu.props(S, JutsuRank.A, U, INU, U, TORI, MI).chakra(56).cooldown(360).pose("cast_ground").ai(5, 26)));

    private MokutonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {
        Mokujin.register(ModLoadingContext.get().getActiveContainer().getEventBus());
    }
}
