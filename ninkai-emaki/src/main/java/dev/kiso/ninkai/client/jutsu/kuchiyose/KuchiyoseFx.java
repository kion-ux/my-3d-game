package dev.kiso.ninkai.client.jutsu.kuchiyose;

import dev.kiso.ninkai.client.jutsu.teiban.BugudzukushiFx;
import dev.kiso.ninkai.client.jutsu.teiban.ShouryouumaFx;

/** 口寄せの演出レシピ登録（クライアント専用） */
public final class KuchiyoseFx {
    private KuchiyoseFx() {}

    public static void init() {
        ShouryouumaFx.register();
        BugudzukushiFx.register();
    }
}
