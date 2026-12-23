package dev.kiso.ninkai.client.anim.clip;

import java.util.Locale;

/** 直前のキーから「このキー」へ向かう補間。JSON では小文字名（"out_cubic" など）。省略時は linear。 */
public enum Ease {
    LINEAR, STEP,
    /** 前後のキーも使う Catmull-Rom 曲線（{@link Track} が特別扱いする） */
    SMOOTH,
    IN_SINE, OUT_SINE, INOUT_SINE,
    IN_QUAD, OUT_QUAD, INOUT_QUAD,
    IN_CUBIC, OUT_CUBIC, INOUT_CUBIC,
    IN_QUART, OUT_QUART, INOUT_QUART,
    IN_EXPO, OUT_EXPO, INOUT_EXPO,
    IN_BACK, OUT_BACK, INOUT_BACK,
    OUT_ELASTIC, OUT_BOUNCE;

    public static Ease of(String name) {
        return valueOf(name.toUpperCase(Locale.ROOT));
    }

    public float apply(float x) {
        if (x <= 0F) return 0F;
        if (x >= 1F) return 1F;
        double t = x, u = 1 - x;
        return (float) switch (this) {
            case LINEAR, SMOOTH -> t;
            case STEP -> 0;
            case IN_SINE -> 1 - Math.cos(t * Math.PI / 2);
            case OUT_SINE -> Math.sin(t * Math.PI / 2);
            case INOUT_SINE -> 0.5 - 0.5 * Math.cos(t * Math.PI);
            case IN_QUAD -> t * t;
            case OUT_QUAD -> 1 - u * u;
            case INOUT_QUAD -> t < 0.5 ? 2 * t * t : 1 - 2 * u * u;
            case IN_CUBIC -> t * t * t;
            case OUT_CUBIC -> 1 - u * u * u;
            case INOUT_CUBIC -> t < 0.5 ? 4 * t * t * t : 1 - 4 * u * u * u;
            case IN_QUART -> t * t * t * t;
            case OUT_QUART -> 1 - u * u * u * u;
            case INOUT_QUART -> t < 0.5 ? 8 * t * t * t * t : 1 - 8 * u * u * u * u;
            case IN_EXPO -> Math.pow(2, 10 * t - 10);
            case OUT_EXPO -> 1 - Math.pow(2, -10 * t);
            case INOUT_EXPO -> t < 0.5 ? Math.pow(2, 20 * t - 10) / 2 : (2 - Math.pow(2, -20 * t + 10)) / 2;
            case IN_BACK -> 2.70158 * t * t * t - 1.70158 * t * t;
            case OUT_BACK -> 1 - 2.70158 * u * u * u + 1.70158 * u * u;
            case INOUT_BACK -> {
                double c = 2.5949095;
                yield t < 0.5 ? 4 * t * t * ((c + 1) * 2 * t - c) / 2 : (4 * u * u * ((c + 1) * -2 * u + c) + 2) / 2;
            }
            case OUT_ELASTIC -> Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * (2 * Math.PI / 3)) + 1;
            case OUT_BOUNCE -> {
                double n = 7.5625, d = 2.75;
                if (t < 1 / d) yield n * t * t;
                if (t < 2 / d) yield n * (t -= 1.5 / d) * t + 0.75;
                if (t < 2.5 / d) yield n * (t -= 2.25 / d) * t + 0.9375;
                yield n * (t -= 2.625 / d) * t + 0.984375;
            }
        };
    }
}
