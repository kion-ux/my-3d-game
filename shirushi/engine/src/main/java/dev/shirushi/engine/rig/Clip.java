package dev.shirushi.engine.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shirushi.engine.math.Ease;
import dev.shirushi.engine.math.MathX;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一つの動き。anims/*.json から読む。
 * <pre>
 * { "clips": { "名前": { "length":0.5, "loop":"once|loop|hold",
 *     "bones": { "arm_r": { "rot":[[t,x,y,z,"out_cubic"],…], "pos":[…], "scl":[…] } },
 *     "events": [[0.2,"slash"],…] } } }
 * </pre>
 * 緩急は「その鍵へ向かう区間」に掛かる。"spline" は前後の鍵を滑らかに通る。
 */
public final class Clip {
    public enum Loop { ONCE, LOOP, HOLD }

    public record Event(float time, String name) {}

    private static final class Track {
        float[] t; float[] v; Ease[] e; boolean[] spline;

        void eval(float time, boolean loop, float length, Vector3f out) {
            int n = t.length;
            if (n == 1 || time <= t[0]) { get(0, out); return; }
            if (time >= t[n - 1]) { get(n - 1, out); return; }
            int k = 1;
            while (t[k] < time) k++;
            float w = t[k] - t[k - 1], f = w <= 0 ? 1 : (time - t[k - 1]) / w;
            int a = (k - 1) * 3, b = k * 3;
            if (spline[k]) {
                int p = k - 2 >= 0 ? (k - 2) * 3 : (loop && n > 2 ? (n - 2) * 3 : a), q = k + 1 < n ? (k + 1) * 3 : (loop && n > 2 ? 3 : b);
                out.set(cr(v[p], v[a], v[b], v[q], f), cr(v[p + 1], v[a + 1], v[b + 1], v[q + 1], f), cr(v[p + 2], v[a + 2], v[b + 2], v[q + 2], f));
            } else {
                f = e[k].apply(f);
                out.set(MathX.lerp(v[a], v[b], f), MathX.lerp(v[a + 1], v[b + 1], f), MathX.lerp(v[a + 2], v[b + 2], f));
            }
        }

        void get(int i, Vector3f out) { out.set(v[i * 3], v[i * 3 + 1], v[i * 3 + 2]); }

        static float cr(float a, float b, float c, float d, float t) {
            return 0.5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
        }
    }

    private static final class BoneTracks { String bone; Track rot, pos, scl; }

    public final String name;
    public final float length;
    public final Loop loop;
    public final List<Event> events = new ArrayList<>();
    private final List<BoneTracks> tracks = new ArrayList<>();

    private Clip(String name, float length, Loop loop) { this.name = name; this.length = length; this.loop = loop; }

    public static Map<String, Clip> parse(String json) {
        Map<String, Clip> out = new LinkedHashMap<>();
        JsonObject clips = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("clips");
        for (var c : clips.entrySet()) {
            JsonObject o = c.getValue().getAsJsonObject();
            Loop loop = o.has("loop") ? Loop.valueOf(o.get("loop").getAsString().toUpperCase(java.util.Locale.ROOT)) : Loop.ONCE;
            Clip clip = new Clip(c.getKey(), o.get("length").getAsFloat(), loop);
            for (var b : o.getAsJsonObject("bones").entrySet()) {
                BoneTracks bt = new BoneTracks();
                bt.bone = b.getKey();
                JsonObject ch = b.getValue().getAsJsonObject();
                bt.rot = track(ch.getAsJsonArray("rot"), c.getKey(), bt.bone);
                bt.pos = track(ch.getAsJsonArray("pos"), c.getKey(), bt.bone);
                bt.scl = track(ch.getAsJsonArray("scl"), c.getKey(), bt.bone);
                clip.tracks.add(bt);
            }
            if (o.has("events")) for (JsonElement e : o.getAsJsonArray("events")) {
                JsonArray a = e.getAsJsonArray();
                clip.events.add(new Event(a.get(0).getAsFloat(), a.get(1).getAsString()));
            }
            out.put(c.getKey(), clip);
        }
        return out;
    }

    private static Track track(JsonArray a, String clip, String bone) {
        if (a == null || a.isEmpty()) return null;
        Track t = new Track();
        int n = a.size();
        t.t = new float[n]; t.v = new float[n * 3]; t.e = new Ease[n]; t.spline = new boolean[n];
        for (int i = 0; i < n; i++) {
            JsonArray k = a.get(i).getAsJsonArray();
            t.t[i] = k.get(0).getAsFloat();
            for (int j = 0; j < 3; j++) t.v[i * 3 + j] = k.get(1 + j).getAsFloat();
            String e = k.size() > 4 ? k.get(4).getAsString() : "linear";
            t.spline[i] = e.equals("spline");
            t.e[i] = t.spline[i] ? Ease.LINEAR : Ease.byName(e);
            if (i > 0 && t.t[i] < t.t[i - 1]) throw new IllegalStateException(clip + "/" + bone + ": 鍵の時刻が逆順");
        }
        return t;
    }

    /** 再生時刻を 0..length に収める。 */
    public float wrap(float time) {
        if (loop == Loop.LOOP) { float m = time % length; return m < 0 ? m + length : m; }
        return MathX.clamp(time, 0, length);
    }

    public boolean ended(float time) { return loop == Loop.ONCE && time >= length; }

    /** この動きが触る骨だけ out を書き換える。touched には触った骨の印を付ける。 */
    public void sample(float time, Pose out, boolean[] touched) {
        float t = wrap(time);
        boolean lp = loop == Loop.LOOP;
        Vector3f v = new Vector3f();
        for (BoneTracks b : tracks) {
            int i = out.sk.find(b.bone);
            if (i < 0) continue;
            if (touched != null) touched[i] = true;
            if (b.rot != null) { b.rot.eval(t, lp, length, v); out.rot[i].rotationZYX(v.z * MathX.DEG, v.y * MathX.DEG, v.x * MathX.DEG); }
            if (b.pos != null) b.pos.eval(t, lp, length, out.pos[i]);
            if (b.scl != null) b.scl.eval(t, lp, length, out.scl[i]);
        }
    }

    public List<String> bones() { return tracks.stream().map(b -> b.bone).toList(); }
}
