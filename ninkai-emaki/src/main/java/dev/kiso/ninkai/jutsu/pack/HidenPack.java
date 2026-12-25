package dev.kiso.ninkai.jutsu.pack;

import static dev.kiso.ninkai.jutsu.HandSign.*;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.jutsu.hiden.sumi.EnsouBokuryuu;
import dev.kiso.ninkai.jutsu.hiden.sumi.SumiNoAme;
import dev.kiso.ninkai.jutsu.hiden.sumi.SumiTora;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 秘伝の術を登録する（150術の外）。流派は {@code .style(HidenStyle.…)} で付ける。中身は {@code jutsu.hiden.<流派>}。 */
public final class HidenPack {
    private static final School S = School.HIDEN;

    // 墨染流
    public static final DeferredHolder<Jutsu, SumiTora> SUMI_TORA = NkJutsu.register(S, "sumi_tora",
        () -> new SumiTora(Jutsu.props(S, JutsuRank.B, TORA, I, TORA).chakra(42).cooldown(220).pose("fude_tora").style(HidenStyle.SUMIZOME).ai(4, 24)));

    public static final DeferredHolder<Jutsu, EnsouBokuryuu> ENSOU_BOKURYUU = NkJutsu.register(S, "ensou_bokuryuu",
        () -> new EnsouBokuryuu(Jutsu.props(S, JutsuRank.A, TATSU, MI, TORA, TATSU).chakra(85).cooldown(620).pose("fude_ensou").style(HidenStyle.SUMIZOME).ai(6, 26)));
    public static final DeferredHolder<Jutsu, SumiNoAme> SUMI_NO_AME = NkJutsu.register(S, "sumi_no_ame",
        () -> new SumiNoAme(Jutsu.props(S, JutsuRank.C, NE, MI).chakra(30).cooldown(420).pose("fude_ame").style(HidenStyle.SUMIZOME).ai(2, 10)));

    private HidenPack() {}

    /** クラスを読み込ませて static フィールドの登録を走らせる */
    public static void init() {}
}
