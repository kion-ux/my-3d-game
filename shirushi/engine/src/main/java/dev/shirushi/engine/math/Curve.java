package dev.shirushi.engine.math;

/** 時刻と値の折れ線。区間ごとに緩急を持てる。粒子の寿命曲線などに使う。 */
public final class Curve {
    private final float[] t, v;
    private final Ease ease;

    private Curve(float[] t, float[] v, Ease ease) { this.t = t; this.v = v; this.ease = ease; }

    /** of(0,0, 0.2f,1, 1,0) のように 時刻,値 を並べる。 */
    public static Curve of(float... tv) { return of(Ease.SMOOTH, tv); }

    public static Curve of(Ease ease, float... tv) {
        if (tv.length < 2 || (tv.length & 1) != 0) throw new IllegalArgumentException("時刻と値の対が必要");
        float[] t = new float[tv.length / 2], v = new float[tv.length / 2];
        for (int i = 0; i < t.length; i++) {
            t[i] = tv[i * 2]; v[i] = tv[i * 2 + 1];
            if (i > 0 && t[i] < t[i - 1]) throw new IllegalArgumentException("時刻は昇順");
        }
        return new Curve(t, v, ease);
    }

    public static Curve constant(float value) { return of(0, value); }

    public float at(float x) {
        if (x <= t[0]) return v[0];
        int n = t.length;
        if (x >= t[n - 1]) return v[n - 1];
        int i = 1;
        while (t[i] < x) i++;
        float w = t[i] - t[i - 1];
        return MathX.lerp(v[i - 1], v[i], w <= 0 ? 1f : ease.apply((x - t[i - 1]) / w));
    }
}
