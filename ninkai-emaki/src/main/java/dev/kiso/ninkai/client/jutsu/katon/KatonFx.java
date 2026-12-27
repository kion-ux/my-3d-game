package dev.kiso.ninkai.client.jutsu.katon;

/** 火遁の演出レシピ登録（クライアント専用） */
public final class KatonFx {
    private KatonFx() {}

    public static void init() {
        GurenOhdamaFx.register();
        HibanaFx.register();
        ShiranuiFx.register();
        HitsubameFx.register();
        KaijinbakuFx.register();
        ShakunetsuIbukiFx.register();
        EnjaBakuFx.register();
        EnryuHoukouFx.register();
        SuzakuFx.register();
        InseiOtoshiFx.register();
        SanjakudamaFx.register();
        MandoueFx.register();
        KiseruFx.register();
        KagerouGiriFx.register();
        TsuriChouchinFx.register();
        HinawaFx.register();
    }
}
