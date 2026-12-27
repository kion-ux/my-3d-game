package dev.kiso.ninkai.client.jutsu.hyoton;

/** 氷遁の演出レシピ登録（クライアント専用） */
public final class HyotonFx {
    private HyotonFx() {}

    public static void init() {
        HyoushinFx.register();
        ShimobashiriFx.register();
        TsuraraOtoshiFx.register();
        HyoukajunFx.register();
        HyougarouFx.register();
        HyouzoushinFx.register();
        FubukiFx.register();
        HyoujintouFx.register();
        HyoubakuFx.register();
        HakuginSekaiFx.register();
        RikkaFx.register();
        SetsugetsukaFx.register();
    }
}
