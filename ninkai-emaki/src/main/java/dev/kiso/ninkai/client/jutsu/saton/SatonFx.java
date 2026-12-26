package dev.kiso.ninkai.client.jutsu.saton;

/** 砂遁の演出レシピ登録（クライアント専用） */
public final class SatonFx {
    private SatonFx() {}

    public static void init() {
        SunaTsunamiFx.register();
        KuroganeFx.register();
    }
}
