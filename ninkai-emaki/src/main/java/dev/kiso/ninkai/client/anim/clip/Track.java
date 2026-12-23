package dev.kiso.ninkai.client.anim.clip;

import com.google.gson.JsonArray;
import org.joml.Vector3f;

/** 3成分のキーフレーム列。JSON は {@code [[t, x, y, z, "ease"], ...]}（t は tick、昇順）。 */
public final class Track {
    private final float[] times;
    private final float[] values;
    private final Ease[] eases;
    private final boolean loop;

    private Track(float[] times, float[] values, Ease[] eases, boolean loop) {
        this.times = times;
        this.values = values;
        this.eases = eases;
        this.loop = loop;
    }

    /** 要素が [t, v, "ease"] の1成分トラックも読める（y,z は x と同じ値になる） */
    public static Track parse(JsonArray keys, boolean loop) {
        int n = keys.size();
        float[] times = new float[n], values = new float[n * 3];
        Ease[] eases = new Ease[n];
        for (int i = 0; i < n; i++) {
            JsonArray k = keys.get(i).getAsJsonArray();
            times[i] = k.get(0).getAsFloat();
            int last = k.size() - 1;
            boolean named = k.get(last).getAsJsonPrimitive().isString();
            eases[i] = named ? Ease.of(k.get(last).getAsString()) : Ease.LINEAR;
            int comps = named ? last - 1 : last;
            for (int c = 0; c < 3; c++) values[i * 3 + c] = k.get(1 + Math.min(c, comps - 1)).getAsFloat();
            if (i > 0 && times[i] < times[i - 1]) throw new IllegalArgumentException("キーの時刻が昇順でない: t=" + times[i]);
        }
        if (n == 0) throw new IllegalArgumentException("空のトラック");
        return new Track(times, values, eases, loop);
    }

    public Vector3f sample(float t, Vector3f out) {
        int n = times.length;
        if (n == 1 || t <= times[0]) return get(0, out);
        if (t >= times[n - 1]) return get(n - 1, out);
        int hi = 1;
        while (times[hi] <= t) hi++;
        int lo = hi - 1;
        float span = times[hi] - times[lo];
        float a = span <= 0F ? 1F : (t - times[lo]) / span;
        Ease e = eases[hi];
        if (e == Ease.SMOOTH) {
            int p0 = lo > 0 ? lo - 1 : loop && n > 2 ? n - 2 : lo;
            int p3 = hi < n - 1 ? hi + 1 : loop && n > 2 ? 1 : hi;
            for (int c = 0; c < 3; c++) out.setComponent(c, catmull(values[p0 * 3 + c], values[lo * 3 + c], values[hi * 3 + c], values[p3 * 3 + c], a));
            return out;
        }
        float w = e.apply(a);
        for (int c = 0; c < 3; c++) out.setComponent(c, values[lo * 3 + c] + (values[hi * 3 + c] - values[lo * 3 + c]) * w);
        return out;
    }

    private Vector3f get(int i, Vector3f out) {
        return out.set(values[i * 3], values[i * 3 + 1], values[i * 3 + 2]);
    }

    private static float catmull(float p0, float p1, float p2, float p3, float t) {
        return 0.5F * (2F * p1 + (p2 - p0) * t + (2F * p0 - 5F * p1 + 4F * p2 - p3) * t * t + (3F * p1 - p0 - 3F * p2 + p3) * t * t * t);
    }
}
