package dev.kiso.ninkai.client.item.soubi;

import dev.kiso.ninkai.client.cloth.ClothOutfit;
import dev.kiso.ninkai.client.cloth.ClothSheet;

/** 三度笠の縁から垂れる、旅で裂けた布。真後ろから左右のこめかみまでを二枚で囲む。絵は tools/items/soubi_nuno.py */
final class KasaTare {
    /** 笠の縁の半径と、頭の骨から見た高さ(px) */
    private static final float R = 12.0F, Y = 6.3F, OPEN = 118F;
    static final ClothOutfit OUTFIT = ClothOutfit.plain("kasa_tare", "nk/wear/soubi/kasa_tare", half(1), half(-1)).seam(2);

    private KasaTare() {}

    private static ClothSheet half(int side) {
        float[][] pins = new float[5][];
        for (int i = 0; i < 5; i++) {
            double a = Math.toRadians(OPEN * i / 4F);
            pins[i] = new float[] {side * R * (float) Math.sin(a), Y, R * (float) Math.cos(a)};
        }
        return ClothSheet.of("head", pins, 5, 9F).lengths(9.4F, 9F, 8.2F, 7F, 5.6F).flare(6.3F, 5.9F, 1.1F, 2.4F).fine(13)
            .uv(0.5F, 0F, 0.5F + 0.5F * side, 0.5F, 0.5F, 0.5F, 0.5F + 0.5F * side, 1F).thick(0.2F, 0.2F).weight(0.95F).phase(side > 0 ? 1.1F : 3.7F);
    }
}
