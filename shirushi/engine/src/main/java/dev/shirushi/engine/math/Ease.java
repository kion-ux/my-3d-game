package dev.shirushi.engine.math;

import java.util.Locale;

/** 緩急曲線。アニメーションJSONでは小文字（"out_back" など）で書く。 */
public enum Ease {
    LINEAR, STEP, SMOOTH,
    IN_QUAD, OUT_QUAD, IN_OUT_QUAD,
    IN_CUBIC, OUT_CUBIC, IN_OUT_CUBIC,
    IN_QUART, OUT_QUART, IN_OUT_QUART,
    IN_QUINT, OUT_QUINT,
    IN_SINE, OUT_SINE, IN_OUT_SINE,
    IN_EXPO, OUT_EXPO, IN_OUT_EXPO,
    IN_CIRC, OUT_CIRC,
    IN_BACK, OUT_BACK, IN_OUT_BACK,
    OUT_ELASTIC, OUT_BOUNCE;

    public float apply(float t) {
        t = MathX.sat(t);
        return switch (this) {
            case LINEAR -> t;
            case STEP -> t >= 1f ? 1f : 0f;
            case SMOOTH -> t * t * (3f - 2f * t);
            case IN_QUAD -> t * t;
            case OUT_QUAD -> 1f - (1f - t) * (1f - t);
            case IN_OUT_QUAD -> t < 0.5f ? 2f * t * t : 1f - sq(-2f * t + 2f) / 2f;
            case IN_CUBIC -> t * t * t;
            case OUT_CUBIC -> 1f - cube(1f - t);
            case IN_OUT_CUBIC -> t < 0.5f ? 4f * t * t * t : 1f - cube(-2f * t + 2f) / 2f;
            case IN_QUART -> sq(t * t);
            case OUT_QUART -> 1f - sq((1f - t) * (1f - t));
            case IN_OUT_QUART -> t < 0.5f ? 8f * sq(t * t) : 1f - sq(sq(-2f * t + 2f)) / 2f;
            case IN_QUINT -> t * sq(t * t);
            case OUT_QUINT -> 1f - (1f - t) * sq((1f - t) * (1f - t));
            case IN_SINE -> 1f - (float) Math.cos(t * Math.PI / 2);
            case OUT_SINE -> (float) Math.sin(t * Math.PI / 2);
            case IN_OUT_SINE -> -((float) Math.cos(Math.PI * t) - 1f) / 2f;
            case IN_EXPO -> t <= 0f ? 0f : (float) Math.pow(2, 10 * t - 10);
            case OUT_EXPO -> t >= 1f ? 1f : 1f - (float) Math.pow(2, -10 * t);
            case IN_OUT_EXPO -> t <= 0f ? 0f : t >= 1f ? 1f
                    : t < 0.5f ? (float) Math.pow(2, 20 * t - 10) / 2f : (2f - (float) Math.pow(2, -20 * t + 10)) / 2f;
            case IN_CIRC -> 1f - (float) Math.sqrt(1f - t * t);
            case OUT_CIRC -> (float) Math.sqrt(1f - sq(t - 1f));
            case IN_BACK -> 2.70158f * t * t * t - 1.70158f * t * t;
            case OUT_BACK -> 1f + 2.70158f * cube(t - 1f) + 1.70158f * sq(t - 1f);
            case IN_OUT_BACK -> {
                float c = 1.70158f * 1.525f;
                yield t < 0.5f ? sq(2f * t) * ((c + 1f) * 2f * t - c) / 2f
                        : (sq(2f * t - 2f) * ((c + 1f) * (t * 2f - 2f) + c) + 2f) / 2f;
            }
            case OUT_ELASTIC -> t <= 0f ? 0f : t >= 1f ? 1f
                    : (float) (Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * (2 * Math.PI / 3)) + 1);
            case OUT_BOUNCE -> bounce(t);
        };
    }

    private static float bounce(float t) {
        final float n = 7.5625f, d = 2.75f;
        if (t < 1f / d) return n * t * t;
        if (t < 2f / d) { t -= 1.5f / d; return n * t * t + 0.75f; }
        if (t < 2.5f / d) { t -= 2.25f / d; return n * t * t + 0.9375f; }
        t -= 2.625f / d;
        return n * t * t + 0.984375f;
    }

    private static float sq(float v) { return v * v; }

    private static float cube(float v) { return v * v * v; }

    public static Ease byName(String name) {
        return name == null ? LINEAR : valueOf(name.toUpperCase(Locale.ROOT));
    }
}
