package dev.kiso.ninkai.item.gaitou;

import net.minecraft.util.StringRepresentable;

/** 宵闇の外套の五つの染め。並びは通信に使うので、足す時は末尾へ */
public enum GaitouColor implements StringRepresentable {
    /** 宵闇（染めない時の色） */ YOIYAMI("yoiyami", 0x2A3056),
    /** 緋 */ HI("hi", 0x8E2A2A),
    /** 常磐 */ TOKIWA("tokiwa", 0x2C5140),
    /** 枯茶 */ KARECHA("karecha", 0x6B4A30),
    /** 白練 */ SHIRONERI("shironeri", 0xD8D2C4);

    public final String id;
    /** 羽ばたきの布くずなど、小さな演出の色 */
    public final int rgb;

    GaitouColor(String id, int rgb) {
        this.id = id;
        this.rgb = rgb;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public static GaitouColor at(int i) {
        GaitouColor[] v = values();
        return i >= 0 && i < v.length ? v[i] : YOIYAMI;
    }
}
