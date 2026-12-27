package dev.kiso.ninkai.client.jutsu.ninpo;

import dev.kiso.ninkai.client.jutsu.teiban.HengeFx;

/** 忍法の演出レシピ登録（クライアント専用） */
public final class NinpoFx {
    private NinpoFx() {}

    public static void init() {
        HengeFx.register();
    }
}
