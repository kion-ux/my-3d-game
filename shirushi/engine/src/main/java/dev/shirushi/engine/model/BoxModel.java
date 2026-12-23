package dev.shirushi.engine.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.res.ResourceSource;
import dev.shirushi.engine.rig.Pose;
import dev.shirushi.engine.rig.Skeleton;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 骨つきの模型。geo/名前.json から読む。
 * <pre>
 * { "texture":[w,h],
 *   "bones":[ { "name","parent","pivot":[x,y,z],"rotation":[x,y,z],
 *       "quads":[ [ x,y,z,u,v,  x,y,z,u,v,  x,y,z,u,v,  x,y,z,u,v,  flags ], … ],
 *       "locators":{ "名前":[x,y,z] } } ] }
 * </pre>
 * 座標は模型の絶対座標[px]。uv はテクスチャの画素。頂点は表から見て反時計回り。
 * flags: 1=発光 2=両面 4=半透明  8=近景だけ 16=近景と中景 32=遠景だけ 64=中景と遠景（近い時は描かない）
 */
public final class BoxModel {
    public static final int GLOW = 1, DOUBLE = 2, TRANSLUCENT = 4, NEAR = 8, MID = 16, FAR = 32, LOW = 64;

    /** 細かさの段（0=16mまで 1=40mまで 2=それ以遠）で描かない面の印。 */
    public static int lodReject(int lod) { return lod <= 0 ? FAR | LOW : lod == 1 ? NEAR | FAR : NEAR | MID; }

    private static final class Part { float[] v; float[] n; int[] flags; int quads; }

    public record Locator(int bone, Vector3f pos) {}

    public final Skeleton skeleton;
    public final int texW, texH;
    private final Part[] parts;
    private final Map<String, Locator> locators = new HashMap<>();
    /** 骨ごとの表示切り替え。 */
    public final boolean[] hidden;
    /** 皮のように曲がる面（無ければ null）。 */
    public SkinMesh skins;

    private BoxModel(Skeleton sk, Part[] parts, int w, int h) { skeleton = sk; this.parts = parts; texW = w; texH = h; hidden = new boolean[sk.size()]; }

    public static BoxModel load(ResourceSource src, String path) { return parse(src.text(path)); }

    public static BoxModel parse(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        JsonArray t = o.getAsJsonArray("texture");
        int tw = t.get(0).getAsInt(), th = t.get(1).getAsInt();
        Skeleton.Builder sb = Skeleton.builder();
        List<Part> parts = new ArrayList<>();
        Map<String, Vector3f> loc = new HashMap<>();
        Map<String, Integer> locBone = new HashMap<>();
        int bi = 0;
        for (JsonElement e : o.getAsJsonArray("bones")) {
            JsonObject b = e.getAsJsonObject();
            float[] pv = floats(b.getAsJsonArray("pivot"));
            Quaternionf q = new Quaternionf();
            if (b.has("rotation")) { float[] r = floats(b.getAsJsonArray("rotation")); q.rotationZYX(r[2] * MathX.DEG, r[1] * MathX.DEG, r[0] * MathX.DEG); }
            String parent = b.has("parent") && !b.get("parent").isJsonNull() ? b.get("parent").getAsString() : null;
            sb.bone(b.get("name").getAsString(), parent, pv[0], pv[1], pv[2], q);
            Part p = new Part();
            JsonArray qs = b.has("quads") ? b.getAsJsonArray("quads") : new JsonArray();
            p.quads = qs.size();
            p.v = new float[p.quads * 20]; p.n = new float[p.quads * 3]; p.flags = new int[p.quads];
            for (int i = 0; i < p.quads; i++) {
                float[] f = floats(qs.get(i).getAsJsonArray());
                for (int k = 0; k < 4; k++) {
                    int s = k * 5, d = i * 20 + k * 5;
                    p.v[d] = f[s]; p.v[d + 1] = f[s + 1]; p.v[d + 2] = f[s + 2];
                    p.v[d + 3] = f[s + 3] / tw; p.v[d + 4] = f[s + 4] / th;
                }
                p.flags[i] = f.length > 20 ? (int) f[20] : 0;
                // 対角線の外積なら、三角に潰れた面でも法線が出る
                Vector3f a = new Vector3f(f[10] - f[0], f[11] - f[1], f[12] - f[2]), c = new Vector3f(f[15] - f[5], f[16] - f[6], f[17] - f[7]);
                a.cross(c);
                if (a.lengthSquared() > 0) a.normalize(); else a.set(0, 1, 0);
                p.n[i * 3] = a.x; p.n[i * 3 + 1] = a.y; p.n[i * 3 + 2] = a.z;
            }
            parts.add(p);
            if (b.has("locators")) for (var l : b.getAsJsonObject("locators").entrySet()) {
                float[] f = floats(l.getValue().getAsJsonArray());
                loc.put(l.getKey(), new Vector3f(f[0], f[1], f[2]));
                locBone.put(l.getKey(), bi);
            }
            bi++;
        }
        BoxModel m = new BoxModel(sb.build(), parts.toArray(Part[]::new), tw, th);
        loc.forEach((k, v) -> m.locators.put(k, new Locator(locBone.get(k), v)));
        if (o.has("skins")) m.skins = SkinMesh.parse(o.getAsJsonArray("skins"), m.skeleton, tw, th);
        return m;
    }

    private static float[] floats(JsonArray a) {
        float[] f = new float[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
        return f;
    }

    /** 名札の世界座標（武器の握り・口・目など）。pose は計算済みであること。 */
    public Vector3f locate(Pose pose, String name, Vector3f out) {
        Locator l = locators.get(name);
        if (l == null) throw new IllegalArgumentException("名札がありません: " + name + " / " + locators.keySet());
        return pose.world[l.bone].transformPosition(out.set(l.pos));
    }

    public boolean hasLocator(String name) { return locators.containsKey(name); }

    /**
     * 頂点を流し込む。pose は compute() 済みであること。
     * @param require この印がある面だけ @param reject この印がある面は除く
     */
    public void emit(VertexSink out, Pose pose, int argb, int light, int overlay, int require, int reject) {
        if (skins != null) skins.emit(out, pose, null, false, argb, light, overlay, require, reject);
        Vector3f p = new Vector3f(), n = new Vector3f();
        for (int b = 0; b < parts.length; b++) {
            Part q = parts[b];
            if (q.quads == 0 || isHidden(b)) continue;
            Matrix4f m = pose.world[b];
            for (int i = 0; i < q.quads; i++) {
                int fl = q.flags[i];
                if ((fl & require) != require || (fl & reject) != 0) continue;
                m.transformDirection(n.set(q.n[i * 3], q.n[i * 3 + 1], q.n[i * 3 + 2])).normalize();
                for (int k = 0; k < 4; k++) {
                    int o = i * 20 + k * 5;
                    m.transformPosition(p.set(q.v[o], q.v[o + 1], q.v[o + 2]));
                    out.vertex(p.x, p.y, p.z, q.v[o + 3], q.v[o + 4], argb, light, overlay, n.x, n.y, n.z);
                }
                if ((fl & DOUBLE) != 0) for (int k = 3; k >= 0; k--) {
                    int o = i * 20 + k * 5;
                    m.transformPosition(p.set(q.v[o], q.v[o + 1], q.v[o + 2]));
                    out.vertex(p.x, p.y, p.z, q.v[o + 3], q.v[o + 4], argb, light, overlay, -n.x, -n.y, -n.z);
                }
            }
        }
    }

    public void emit(VertexSink out, Pose pose, int argb, int light, int overlay) { emit(out, pose, argb, light, overlay, 0, 0); }

    private boolean isHidden(int b) {
        for (int i = b; i >= 0; i = skeleton.parent[i]) if (hidden[i]) return true;
        return false;
    }
}
