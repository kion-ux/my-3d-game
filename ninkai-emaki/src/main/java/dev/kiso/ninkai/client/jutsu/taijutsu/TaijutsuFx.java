package dev.kiso.ninkai.client.jutsu.taijutsu;

import dev.kiso.ninkai.client.jutsu.teiban.DaidaraFx;
import dev.kiso.ninkai.client.jutsu.teiban.ItogurumaFx;
import dev.kiso.ninkai.client.jutsu.teiban.IzunaotoshiFx;

/** 体術の演出レシピ登録（クライアント専用） */
public final class TaijutsuFx {
    private TaijutsuFx() {}

    public static void init() {
        RengaFx.register();
        ShunpoFx.register();
        ShouryuukyakuFx.register();
        TetsuzanFx.register();
        HyakuretsushouFx.register();
        TentsuiFx.register();
        IzunaotoshiFx.register();
        DaidaraFx.register();
        ItogurumaFx.register();
    }
}
