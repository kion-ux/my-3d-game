package dev.kiso.ninkai.dev;

import dev.kiso.ninkai.client.core.CastControl;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;

/** 武器の撮影用。#mode true|false で忍モード、#hand left|right で利き手を決まった側へ */
public final class WeaponDebug {
    private WeaponDebug() {}

    public static void mode(String[] a) {
        CastControl.setNinjaMode(Boolean.parseBoolean(a[0]));
    }

    public static void hand(String[] a) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.mainHand().set(a[0].equals("left") ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
        mc.options.broadcastOptions();
    }
}
