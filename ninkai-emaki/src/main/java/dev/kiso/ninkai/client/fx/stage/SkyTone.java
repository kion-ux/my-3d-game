package dev.kiso.ninkai.client.fx.stage;

/**
 * 空の塗り。天頂 → 中 → 地平の色に、筆の筋・渦・雲・星を重ねて「その術だけの空」を作る。値は 0..1。
 *
 * <pre>
 * static final SkyTone ARASHI = SkyTone.of(0x0B0E22, 0x232B52, 0x7C8FD0).cloud(0.9F, 0x141833, 0x6F86D8).swirl(0.6F).land(0x8FA6E8, 0.55F, 0.25F);
 * </pre>
 */
public final class SkyTone {
    static final int N = 36;
    /** 0-2 天頂 3-5 中 6-8 地平 9-11 光の色 12-14 筋の色 15-17 雲の影 18-20 雲の縁 21-23 地面の光 / 24 光の強さ 25 筋 26 渦 27 雲 28 星 29 染める量 30 底上げ 31 霧の寄り 32 地面の沈み */
    final float[] v = new float[N];

    private SkyTone() {}

    public static SkyTone of(int zenith, int mid, int horizon) {
        SkyTone s = new SkyTone();
        s.rgb(0, zenith).rgb(3, mid).rgb(6, horizon).rgb(9, 0xFFFFFF).rgb(12, 0xFFFFFF).rgb(15, zenith).rgb(18, horizon).rgb(21, horizon);
        s.v[24] = 0.4F;
        s.v[29] = 0.45F;
        s.v[30] = 0.12F;
        return s;
    }

    private SkyTone rgb(int at, int c) {
        for (int k = 0; k < 3; k++) v[at + k] = (c >> 16 - k * 8 & 255) / 255F;
        return this;
    }

    /** 空の一点（{@link Sky#glowAt}）からにじむ光。逆光の主役 */
    public SkyTone glow(int rgb, float power) {
        v[24] = power;
        return rgb(9, rgb);
    }

    /** 光の点から放射状に走る太い筆の筋 */
    public SkyTone streak(int rgb, float amount) {
        v[25] = amount;
        return rgb(12, rgb);
    }

    /** 筋と雲を光の点のまわりに巻き込む */
    public SkyTone swirl(float amount) {
        v[26] = amount;
        return this;
    }

    /** 重なる墨の雲。rim=光の側の縁の色 */
    public SkyTone cloud(float amount, int shade, int rim) {
        v[27] = amount;
        return rgb(15, shade).rgb(18, rim);
    }

    public SkyTone stars(float amount) {
        v[28] = amount;
        return this;
    }

    /** 地面と生き物に当たる光。dye=染める量、fill=夜でも形が見える底上げ */
    public SkyTone land(int rgb, float dye, float fill) {
        v[29] = dye;
        v[30] = fill;
        return rgb(21, rgb);
    }

    /** 地面と生き物を暗く沈める量 0..1。嵐の昼を夜のように見せる */
    public SkyTone dim(float amount) {
        v[32] = amount;
        return this;
    }

    /** 遠くを地平の色に溶かす量。1 で見通しが 45 % まで縮む */
    public SkyTone haze(float amount) {
        v[31] = amount;
        return this;
    }
}
