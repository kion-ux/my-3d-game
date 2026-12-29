package dev.kiso.ninkai.client.jutsu.doton;

/** 土遁の演出レシピ登録（クライアント専用） */
public final class DotonFx {
    private DotonFx() {}

    public static void init() {
        IwayariFx.register();
        IshitsubuteFx.register();
        TsuchikabeFx.register();
        GankenFx.register();
        MoguriFx.register();
        DoronumaFx.register();
        IwayoroiFx.register();
        JiwareFx.register();
        FugangunFx.register();
        YamakuzushiFx.register();
        KunibikiFx.register();
        ShougidaoshiFx.register();
        DohyouFx.register();
        ShishiodoshiFx.register();
        KochuuFx.register();
    }
}
