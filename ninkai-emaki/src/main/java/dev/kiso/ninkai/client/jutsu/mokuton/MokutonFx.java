package dev.kiso.ninkai.client.jutsu.mokuton;

import net.neoforged.fml.ModLoadingContext;

/** 木遁の演出レシピ登録（クライアント専用） */
public final class MokutonFx {
    private MokutonFx() {}

    public static void init() {
        DaijukaiFx.register();
        JujishiFx.register();
        TsurushibariFx.register();
        JusouFx.register();
        ShushiFx.register();
        ChikurinFx.register();
        NemuFx.register();
        OukaFx.register();
        TouFx.register();
        GetaFx.register();
        KodamaFx.register();
        MokujinFx.register(ModLoadingContext.get().getActiveContainer().getEventBus());
    }
}
