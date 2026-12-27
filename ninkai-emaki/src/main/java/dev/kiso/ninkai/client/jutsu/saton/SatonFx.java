package dev.kiso.ninkai.client.jutsu.saton;

import net.neoforged.fml.ModLoadingContext;

/** 砂遁の演出レシピ登録（クライアント専用） */
public final class SatonFx {
    private SatonFx() {}

    public static void init() {
        SarekidanFx.register();
        SunaKashiwadeFx.register();
        RyuusaFx.register();
        SunaByoubuFx.register();
        SunahoFx.register();
        JikaiFx.register();
        KuroganeMakibishiFx.register();
        SunaTsunamiFx.register();
        KuroganeFx.register();
        HariNoHaraFx.register();
        TsuriganeFx.register();
        SunaeFx.register();
        SunadakiFx.register();
        SunanoshiroFx.register();
        SunaTokageFx.register();
        SunaKyojinFx.register(ModLoadingContext.get().getActiveContainer().getEventBus());
    }
}
