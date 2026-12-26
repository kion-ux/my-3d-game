package dev.kiso.ninkai.mise;

import net.minecraft.util.Mth;

/** 値切りの算盤。珠が桁を往き来し、朱の間に入った時に一度だけ弾く。画面とサーバーが同じ式で見る */
public final class Haggle {
    /** 始まってすぐは弾けない / これを過ぎたら時間切れ (ms) */
    public static final int FIRST = 350, LAST = 9000;
    /** 客が一日に掛け合える数 */
    public static final int TRIES = 3;
    /** 負けてもらえる割合 */
    public static final float CUT = 0.10F;

    private Haggle() {}

    private static float rnd(int seed, int n) {
        return Mth.frac(Mth.sin(seed * 12.9898F + n * 78.233F) * 43758.547F);
    }

    /** 珠の場所 0..1 */
    public static float at(int seed, float ms, float hard) {
        float period = 1750F - 620F * hard - 180F * rnd(seed, 1), t = ms / period * Mth.TWO_PI;
        return 0.5F - 0.5F * Mth.cos(t + 0.55F * Mth.sin(t * 0.5F + rnd(seed, 2) * Mth.TWO_PI));
    }

    /** 朱の間の真ん中 */
    public static float mid(int seed) {
        return 0.28F + 0.44F * rnd(seed, 3);
    }

    /** 朱の間の半幅 */
    public static float half(float hard) {
        return 0.105F - 0.04F * hard;
    }

    /** 高い品ほど渋い 0..1 */
    public static float hard(int price) {
        return Mth.clamp((Mth.log2(Math.max(16, price)) - 4F) / 7F, 0F, 1F);
    }

    public static boolean hit(int seed, float ms, float hard) {
        return ms >= FIRST && ms <= LAST && Math.abs(at(seed, ms, hard) - mid(seed)) <= half(hard);
    }
}
