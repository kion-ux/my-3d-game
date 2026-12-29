package dev.kiso.ninkai.client.jutsu.yoton;

/** 熔遁の演出レシピ登録（クライアント専用） */
public final class YotonFx {
    private YotonFx() {}

    public static void init() {
        DaifunkaFx.register();
        JigokugamaFx.register();
        KyojinFx.register();
        YougandanFx.register();
    }
}
