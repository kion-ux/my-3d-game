package dev.kiso.ninkai.mobility.wire;

import javax.annotation.Nullable;

/** 糸を離す時の三つの姿 */
public enum WireStyle {
    /** 前宙 */
    FLIP("wire_flip"),
    /** ひねり */
    TWIST("wire_twist"),
    /** 大の字 */
    SPREAD("wire_spread");

    public final String clip;

    WireStyle(String clip) {
        this.clip = clip;
    }

    @Nullable
    public static WireStyle of(int i) {
        return i < 0 || i >= values().length ? null : values()[i];
    }
}
