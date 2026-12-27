package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.pack.mokuton.Chikurinsou;
import dev.kiso.ninkai.jutsu.pack.mokuton.Daijukai;
import dev.kiso.ninkai.jutsu.pack.mokuton.Gojuunotou;
import dev.kiso.ninkai.jutsu.pack.mokuton.JujishiAoarashi;
import dev.kiso.ninkai.jutsu.pack.mokuton.Jusou;
import dev.kiso.ninkai.jutsu.pack.mokuton.Kodama;
import dev.kiso.ninkai.jutsu.pack.mokuton.Mokujin;
import dev.kiso.ninkai.jutsu.pack.mokuton.NemuTobari;
import dev.kiso.ninkai.jutsu.pack.mokuton.OukaKekkai;
import dev.kiso.ninkai.jutsu.pack.mokuton.ShushiBakudan;
import dev.kiso.ninkai.jutsu.pack.mokuton.Takageta;
import dev.kiso.ninkai.jutsu.pack.mokuton.TakeSao;
import dev.kiso.ninkai.jutsu.pack.mokuton.Tsurushibari;
import net.neoforged.bus.api.IEventBus;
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

    public static final DeferredHolder<Jutsu, Chikurinsou> CHIKURINSOU = NkJutsu.register(S, "chikurinsou",
        () -> new Chikurinsou(Jutsu.props(S, JutsuRank.C, U, TORI, MI).chakra(28).cooldown(120).pose("cast_raise").ai(3, 18)));

    public static final DeferredHolder<Jutsu, Kodama> KODAMA = NkJutsu.register(S, "kodama",
        () -> new Kodama(Jutsu.props(S, JutsuRank.C, SARU, TORI, MI).chakra(30).cooldown(260).pose("cast_clap").ai(0, 12)));

    public static final DeferredHolder<Jutsu, Mokujin> MOKUJIN = NkJutsu.register(S, "mokujin",
        () -> new Mokujin(Jutsu.props(S, JutsuRank.B, NE, SARU, NE, MI).chakra(38).cooldown(300).pose("cast_seal_hold").ai(2, 16)));

    public static final DeferredHolder<Jutsu, NemuTobari> NEMU_TOBARI = NkJutsu.register(S, "nemu_tobari",
        () -> new NemuTobari(Jutsu.props(S, JutsuRank.B, USHI, TORA, NE, MI).chakra(36).cooldown(260).pose("cast_raise").ai(4, 20)));

    public static final DeferredHolder<Jutsu, OukaKekkai> OUKA_KEKKAI = NkJutsu.register(S, "ouka_kekkai",
        () -> new OukaKekkai(Jutsu.props(S, JutsuRank.B, HITSUJI, NE, USHI, MI).chakra(44).cooldown(400).pose("cast_ground").ai(0, 14)));

    public static final DeferredHolder<Jutsu, Daijukai> DAIJUKAI = NkJutsu.register(S, "daijukai",
        () -> new Daijukai(Jutsu.props(S, JutsuRank.S, GASSHO, TORA, TORI, USHI, NE, I, MI).chakra(96).cooldown(1100).charge(40).pose("cast_clap").ai(4, 36)));

    public static final DeferredHolder<Jutsu, JujishiAoarashi> JUJISHI_AOARASHI = NkJutsu.register(S, "jujishi_aoarashi",
        () -> new JujishiAoarashi(Jutsu.props(S, JutsuRank.A, U, INU, U, TORI, MI).chakra(56).cooldown(360).pose("cast_ground").ai(5, 26)));

    public static final DeferredHolder<Jutsu, Gojuunotou> GOJUUNOTOU = NkJutsu.register(S, "gojuunotou",
        () -> new Gojuunotou(Jutsu.props(S, JutsuRank.A, UMA, USHI, UMA, TATSU, MI).chakra(58).cooldown(480).pose("cast_seal_hold").ai(5, 26)));

    public static final DeferredHolder<Jutsu, Takageta> TAKAGETA = NkJutsu.register(S, "takageta",
        () -> new Takageta(Jutsu.props(S, JutsuRank.D, UMA, MI).chakra(12).toggle(5).cooldown(40).pose("cast_raise").ai(0, 6)));

    private MokutonPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {
        IEventBus bus = ModLoadingContext.get().getActiveContainer().getEventBus();
        Mokujin.register(bus);
        TakeSao.register(bus);
    }
}
