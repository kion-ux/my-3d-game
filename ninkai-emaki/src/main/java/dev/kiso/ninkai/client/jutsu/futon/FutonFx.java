package dev.kiso.ninkai.client.jutsu.futon;

/** 風遁の演出レシピ登録（クライアント専用） */
public final class FutonFx {
    private FutonFx() {}

    public static void init() {
        SenpuujinFx.register();
        KuudanFx.register();
        KamaitachiFx.register();
        KazenoriFx.register();
        HanafubukiFx.register();
        DaitoppuuFx.register();
        OhougiFx.register();
        RasenKazagurumaFx.register();
        TenshouTatsumakiFx.register();
        ShinkuukenFx.register();
        NagiFx.register();
        ShirasagiFx.register();
        MienuRikishiFx.register();
        KoinoboriFx.register();
        KazamariFx.register();
        FuurinFx.register();
    }
}
