package dev.kiso.ninkai.client.jutsu.mokuton;

/** 木遁の演出レシピ登録（クライアント専用） */
public final class MokutonFx {
    private MokutonFx() {}

    public static void init() {
        DaijukaiFx.register();
        JujishiFx.register();
        TsurushibariFx.register();
        JusouFx.register();
        ShushiFx.register();
    }
}
