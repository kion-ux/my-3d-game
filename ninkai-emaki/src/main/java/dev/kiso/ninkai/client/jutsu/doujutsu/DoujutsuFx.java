package dev.kiso.ninkai.client.jutsu.doujutsu;

import dev.kiso.ninkai.client.jutsu.teiban.AoandonFx;
import dev.kiso.ninkai.client.jutsu.teiban.KochouNoYumeFx;
import dev.kiso.ninkai.client.jutsu.teiban.MakuragaeshiFx;
import dev.kiso.ninkai.client.jutsu.teiban.SakasaidoFx;
import dev.kiso.ninkai.client.jutsu.teiban.NemurinekoFx;
import dev.kiso.ninkai.client.jutsu.teiban.SoumatouFx;

/** 瞳術の演出レシピ登録（クライアント専用） */
public final class DoujutsuFx {
    private DoujutsuFx() {}

    public static void init() {
        NemurinekoFx.register();
        SoumatouFx.register();
        MakuragaeshiFx.register();
        SakasaidoFx.register();
        AoandonFx.register();
        KochouNoYumeFx.register();
    }
}
