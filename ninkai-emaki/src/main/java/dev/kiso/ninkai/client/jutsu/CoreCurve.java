package dev.kiso.ninkai.client.jutsu;

/** 演出でよく使う緩急。引数は 0..1 に丸める */
public final class CoreCurve {
    private CoreCurve() {}

    public static float clamp(float t) {
        return Math.max(0, Math.min(1, t));
    }

    public static float smooth(float t) {
        t = clamp(t);
        return t * t * (3 - 2 * t);
    }

    /** 速く出て、ゆっくり止まる */
    public static float out(float t) {
        t = 1 - clamp(t);
        return 1 - t * t * t;
    }

    public static float in(float t) {
        t = clamp(t);
        return t * t * t;
    }

    /** 行き過ぎてから戻る（花が開く、槍が突き出る） */
    public static float back(float t) {
        t = clamp(t) - 1;
        return 1 + 2.1F * t * t * t + 1.1F * t * t;
    }
}
