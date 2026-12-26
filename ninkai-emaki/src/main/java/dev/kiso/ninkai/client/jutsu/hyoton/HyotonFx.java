package dev.kiso.ninkai.client.jutsu.hyoton;

/** 氷遁の演出レシピ登録（クライアント専用） */
public final class HyotonFx {
    private HyotonFx() {}

    public static void init() {
        HyougarouFx.register();
        HyouzoushinFx.register();
        FubukiFx.register();
        HyoujintouFx.register();
        HyoubakuFx.register();
        HakuginSekaiFx.register();
    }
}
