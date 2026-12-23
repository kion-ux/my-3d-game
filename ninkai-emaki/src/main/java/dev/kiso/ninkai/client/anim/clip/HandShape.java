package dev.kiso.ninkai.client.anim.clip;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * 指の形（{@code nk_anims/hands.json}）。指ごとに [付け根の曲げ, 第2関節の曲げ, 第3関節の曲げ, 開き] を度で持つ。
 * 曲げは正で握る方向、開きは正で親指側へ。親指は [付け根の曲げ, 先の曲げ, 0, 掌の前への回り込み]。
 */
public final class HandShape {
    public static final String[] FINGERS = {"thumb", "index", "middle", "ring", "pinky"};
    public static final HandShape RELAXED = new HandShape(new float[] {10, 15, 0, 10, 12, 18, 10, 2, 16, 22, 12, 0, 20, 24, 12, -1, 24, 26, 12, -3});

    /** 5指×4値 */
    public final float[] v;

    public HandShape(float[] v) {
        this.v = v;
    }

    public static HandShape parse(JsonObject o) {
        float[] v = new float[20];
        for (int f = 0; f < 5; f++) {
            JsonArray a = o.getAsJsonArray(FINGERS[f]);
            for (int i = 0; i < 4; i++) v[f * 4 + i] = i < a.size() ? a.get(i).getAsFloat() : 0F;
        }
        return new HandShape(v);
    }

    public void copy(float[] out) {
        System.arraycopy(v, 0, out, 0, 20);
    }

    public static HandShape lerp(HandShape a, HandShape b, float t) {
        if (t <= 0F || a == b) return a;
        if (t >= 1F) return b;
        float[] r = new float[20];
        for (int i = 0; i < 20; i++) r[i] = a.v[i] + (b.v[i] - a.v[i]) * t;
        return new HandShape(r);
    }
}
