package dev.kiso.ninkai.dev;

import dev.kiso.ninkai.client.core.CastControl;

/** 武器の撮影用。#mode true|false で忍モードを決まった側へ切り替える */
public final class WeaponDebug {
    private WeaponDebug() {}

    public static void mode(String[] a) {
        CastControl.setNinjaMode(Boolean.parseBoolean(a[0]));
    }
}
