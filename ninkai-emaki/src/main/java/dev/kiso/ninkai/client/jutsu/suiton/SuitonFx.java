package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.combat.entity.JutsuZone;

/** 水遁の演出レシピ登録（クライアント専用） */
public final class SuitonFx {
    private SuitonFx() {}

    public static void init() {
        FxRegistry.registerEntity("suiton/flood", (JutsuZone e) -> new FloodFx(e));
        SuidanFx.register();
        SuijinFx.register();
        SuiroushuFx.register();
        KirigakushiFx.register();
        NaminoriFx.register();
        MizukagamiFx.register();
        UzushioFx.register();
        SuiryuuShoutenFx.register();
        Suimen.init();
        DaikaishouFx.register();
        KaiouGunkoFx.register();
        UmiwariFx.register();
        ShiraitoFx.register();
        KurageFx.register();
        SuishaFx.register();
    }
}
