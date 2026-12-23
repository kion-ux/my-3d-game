package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.client.anim.clip.Ease;

/** 寿命 0..1 に沿って変わる値。粒子では64段に焼き込んで使う。 */
@FunctionalInterface
public interface Curve {
    float at(float t);

    Curve ONE = t -> 1F;
    /** 直線で消える */
    Curve FADE = t -> 1F - t;
    /** 最後だけ消える */
    Curve HOLD_FADE = t -> t < 0.6F ? 1F : 1F - (t - 0.6F) / 0.4F;
    /** ふっと現れ、ゆっくり消える */
    Curve PUFF = t -> t < 0.12F ? t / 0.12F : 1F - (t - 0.12F) / 0.88F;
    /** 山なり */
    Curve BELL = t -> (float) Math.sin(Math.PI * t);
    /** 一気に膨らんで緩やかに広がり続ける（爆風・煙） */
    Curve POP = t -> 1F - (float) Math.pow(1F - t, 4);
    Curve SHRINK = t -> (1F - t) * (1F - t * 0.3F);

    static Curve constant(float v) {
        return t -> v;
    }

    /** 折れ線: {@code Curve.of(0,0, 0.2F,1, 1,0)} */
    static Curve of(float... tv) {
        return t -> {
            int n = tv.length / 2;
            if (t <= tv[0]) return tv[1];
            for (int i = 1; i < n; i++) {
                if (t <= tv[i * 2]) {
                    float a = tv[i * 2 - 2], b = tv[i * 2];
                    return tv[i * 2 - 1] + (tv[i * 2 + 1] - tv[i * 2 - 1]) * (t - a) / Math.max(1e-5F, b - a);
                }
            }
            return tv[n * 2 - 1];
        };
    }

    static Curve ease(Ease e, float from, float to) {
        return t -> from + (to - from) * e.apply(t);
    }

    default Curve times(float k) {
        return t -> at(t) * k;
    }

    default float[] bake() {
        float[] out = new float[65];
        for (int i = 0; i < 65; i++) out[i] = at(i / 64F);
        return out;
    }

    static float sample(float[] lut, float t) {
        float f = Math.max(0, Math.min(1, t)) * 64F;
        int i = Math.min(63, (int) f);
        return lut[i] + (lut[i + 1] - lut[i]) * (f - i);
    }
}
