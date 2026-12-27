package dev.kiso.ninkai.client.jutsu.eiton;

/** 影遁の演出レシピ登録（クライアント専用） */
public final class EitonFx {
    private EitonFx() {}

    public static void init() {
        HyakkiyakouFx.register();
        KageguiFx.register();
        TokoyamiFx.register();
        KagebaFx.register();
        KagewatariFx.register();
        KagemogumiFx.register();
        KageshurikenFx.register();
        KagenuiFx.register();
        KageboushiFx.register();
        KagenekomataFx.register();
        HoshinomiFx.register();
        HyakumeFx.register();
        Kage.init();
    }
}
