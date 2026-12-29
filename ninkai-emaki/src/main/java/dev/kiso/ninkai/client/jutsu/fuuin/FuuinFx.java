package dev.kiso.ninkai.client.jutsu.fuuin;

import dev.kiso.ninkai.client.jutsu.teiban.AjisaiFx;
import dev.kiso.ninkai.client.jutsu.teiban.BakusajinFx;
import dev.kiso.ninkai.client.jutsu.teiban.KotodamaFx;
import dev.kiso.ninkai.client.jutsu.teiban.KeirakuFx;
import dev.kiso.ninkai.client.jutsu.teiban.MakimonoOsameFx;
import dev.kiso.ninkai.client.jutsu.teiban.SenmaitsudzuriFx;
import dev.kiso.ninkai.client.jutsu.teiban.ShihouKekkaiFx;

/** 封癒術の演出レシピ登録（クライアント専用） */
public final class FuuinFx {
    private FuuinFx() {}

    public static void init() {
        SenmaitsudzuriFx.register();
        AjisaiFx.register();
        BakusajinFx.register();
        ShihouKekkaiFx.register();
        KotodamaFx.register();
        KeirakuFx.register();
        MakimonoOsameFx.register();
    }
}
