package dev.kiso.ninkai.client.jutsu.raiton;

/** 雷遁の演出レシピ登録（クライアント専用） */
public final class RaitonFx {
    private RaitonFx() {}

    public static void init() {
        SeidenFx.register();
        RaishinFx.register();
        RaiyariFx.register();
        RensaraiFx.register();
        DenkouFx.register();
        RaisouFx.register();
        RaijuuFx.register();
        RaigaiFx.register();
        RairyuuFx.register();
        TenraiKannariFx.register();
        TengenFx.register();
        IkazuchiToriiFx.register();
        RaigasaFx.register();
        DendendaikoFx.register();
        InazumaGurumaFx.register();
        InabikariFx.register();
    }
}
