package dev.kiso.ninkai.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** nk_models の JSON を {@link NkModel} に焼き込む。間違いは「どのファイルの、どの骨の、何番目が、どう変か」まで言う。 */
final class NkModelParser {
    static final class ModelException extends RuntimeException {
        ModelException(String message) {
            super(message);
        }
    }

    /** 面1枚（焼き込み前） */
    static final class Quad {
        final Vector3f[] v = new Vector3f[4];
        final float[] uv = new float[8];
        final Vector3f[] n = new Vector3f[4];
        boolean smooth;
        boolean translucent;
        byte tint = -1;
        float size;
    }

    private final ResourceLocation id;
    private final List<String> tints = new ArrayList<>();
    private final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY), max = new Vector3f(Float.NEGATIVE_INFINITY);
    private float texW, texH;
    private int quadCount, cubeCount;
    private String where = "";

    NkModelParser(ResourceLocation id) {
        this.id = id;
    }

    static NkModel parse(ResourceLocation id, JsonObject o) {
        NkModelParser p = new NkModelParser(id);
        try {
            return p.model(o);
        } catch (ModelException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ModelException(p.where + ": " + e.getMessage());
        }
    }

    private ModelException fail(String message) {
        return new ModelException(where + ": " + message);
    }

    private NkModel model(JsonObject o) {
        where = "全体";
        float[] size = floats(o, "size", 2, null);
        texW = size[0];
        texH = size[1];
        if (texW <= 0 || texH <= 0) throw fail("size は画像の寸法(正の数)にする");
        String path = id.getPath();
        ResourceLocation texture = o.has("texture") ? resource(GsonHelper.getAsString(o, "texture")) : id.withPath("textures/nk/" + path + ".png");
        ResourceLocation glow = o.has("glow") ? resource(GsonHelper.getAsString(o, "glow")) : null;
        String glowMode = GsonHelper.getAsString(o, "glow_mode", "alpha");
        if (!glowMode.equals("alpha") && !glowMode.equals("add")) throw fail("glow_mode は alpha か add");
        String anims = GsonHelper.getAsString(o, "anims", path.substring(path.lastIndexOf('/') + 1));

        JsonArray array = GsonHelper.getAsJsonArray(o, "bones");
        if (array.isEmpty()) throw fail("bones が空");
        Map<String, JsonObject> byName = new LinkedHashMap<>();
        for (int i = 0; i < array.size(); i++) {
            where = "bones[" + i + "]";
            JsonObject b = array.get(i).getAsJsonObject();
            String name = GsonHelper.getAsString(b, "name");
            if (byName.put(name, b) != null) throw fail("骨の名前が重複: " + name);
        }
        List<String> order = sorted(byName);
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < order.size(); i++) index.put(order.get(i), i);

        // 面を先に集める（揺れ骨の先端の向きを決めるのに形が要る）
        List<List<Quad>> quads = new ArrayList<>();
        float[][] pivots = new float[order.size()][];
        for (String name : order) {
            float[] pivot = floats(byName.get(name), "pivot", 3, new float[3]);
            pivots[index.get(name)] = pivot;
            List<Quad> list = shape(name, byName.get(name), pivot);
            quads.add(list);
        }

        NkModel.Bone[] bones = new NkModel.Bone[order.size()];
        for (int i = 0; i < bones.length; i++) {
            String name = order.get(i);
            JsonObject b = byName.get(name);
            where = "骨 " + name;
            int parent = parentOf(b) == null ? -1 : index.get(parentOf(b));
            NkModel.Dyn dyn = b.has("dyn") ? dyn(GsonHelper.getAsJsonObject(b, "dyn")) : null;
            Vector3f tail = dyn == null ? new Vector3f() : tail(b, i, order, byName, index, pivots, quads.get(i));
            NkModel.Bone bone = new NkModel.Bone(name, i, parent, pivots[i], parent < 0 ? new float[3] : pivots[parent], floats(b, "rot", 3, new float[3]), dyn, tail);
            bone.solid = geos(quads.get(i), pivots[i], false);
            bone.translucent = geos(quads.get(i), pivots[i], true);
            bones[i] = bone;
        }

        Map<String, NkModel.Locator> locators = new LinkedHashMap<>();
        if (o.has("locators")) {
            for (Map.Entry<String, JsonElement> e : GsonHelper.getAsJsonObject(o, "locators").entrySet()) {
                where = "locators." + e.getKey();
                JsonObject l = e.getValue().getAsJsonObject();
                Integer bone = index.get(GsonHelper.getAsString(l, "bone"));
                if (bone == null) throw fail("骨がありません: " + GsonHelper.getAsString(l, "bone"));
                float[] p = floats(l, "pos", 3, pivots[bone]), r = floats(l, "rot", 3, new float[3]);
                Matrix4f m = new Matrix4f().translation(p[0] - pivots[bone][0], p[1] - pivots[bone][1], p[2] - pivots[bone][2])
                    .rotate(NkModel.euler(r[0], r[1], r[2], new Quaternionf()));
                locators.put(e.getKey(), new NkModel.Locator(e.getKey(), bone, m));
            }
        }
        List<NkModel.Collider> colliders = new ArrayList<>();
        if (o.has("colliders")) {
            JsonArray cs = GsonHelper.getAsJsonArray(o, "colliders");
            for (int i = 0; i < cs.size(); i++) {
                where = "colliders[" + i + "]";
                JsonObject c = cs.get(i).getAsJsonObject();
                Integer bone = index.get(GsonHelper.getAsString(c, "bone"));
                if (bone == null) throw fail("骨がありません: " + GsonHelper.getAsString(c, "bone"));
                float[] a = floats(c, "a", 3, pivots[bone]), b = floats(c, "b", 3, a), p = pivots[bone];
                colliders.add(new NkModel.Collider(bone, new Vector3f(a[0] - p[0], a[1] - p[1], a[2] - p[2]), new Vector3f(b[0] - p[0], b[1] - p[1], b[2] - p[2]),
                    GsonHelper.getAsFloat(c, "r")));
            }
        }
        if (!min.isFinite()) {
            min.zero();
            max.zero();
        }
        return new NkModel(id, texture, glow, glowMode.equals("add"), anims, bones, tints.toArray(String[]::new), Map.copyOf(locators), List.copyOf(colliders), min, max,
            quadCount, cubeCount);
    }

    /** 骨1本の cubes と mesh を面の束にする */
    List<Quad> shape(String name, JsonObject b, float[] pivot) {
        List<Quad> list = new ArrayList<>();
        for (String kind : new String[] {"cubes", "mesh"}) {
            if (!b.has(kind)) continue;
            JsonArray a = GsonHelper.getAsJsonArray(b, kind);
            for (int i = 0; i < a.size(); i++) {
                where = "骨 " + name + " の " + kind + "[" + i + "]";
                if (kind.equals("cubes")) cube(a.get(i).getAsJsonObject(), pivot, list);
                else mesh(a.get(i).getAsJsonObject(), pivot, list);
            }
        }
        return list;
    }

    /** 絵の寸法を後から決める部品用。uv は texel のまま残る */
    NkModelParser texels() {
        texW = texH = 1F;
        return this;
    }

    /** 親が必ず先に来る並び。未知の親と循環はここで弾く */
    List<String> sorted(Map<String, JsonObject> byName) {
        List<String> order = new ArrayList<>();
        Map<String, Integer> state = new HashMap<>();
        for (String start : byName.keySet()) {
            List<String> chain = new ArrayList<>();
            String cur = start;
            while (cur != null && !state.containsKey(cur)) {
                where = "骨 " + cur;
                if (chain.contains(cur)) throw fail("親子関係が循環している");
                chain.add(cur);
                String parent = parentOf(byName.get(cur));
                if (parent != null && !byName.containsKey(parent)) throw fail("親の骨がありません: " + parent);
                cur = parent;
            }
            for (int i = chain.size() - 1; i >= 0; i--) {
                state.put(chain.get(i), 1);
                order.add(chain.get(i));
            }
        }
        return order;
    }

    @Nullable
    static String parentOf(JsonObject bone) {
        return bone.has("parent") && !bone.get("parent").isJsonNull() && !bone.get("parent").getAsString().isEmpty() ? bone.get("parent").getAsString() : null;
    }

    NkModel.Dyn dyn(JsonObject d) {
        float[] limit = floats(d, "limit", 3, new float[] {60, 40, 60});
        return new NkModel.Dyn(GsonHelper.getAsFloat(d, "stiff", 0.25F), GsonHelper.getAsFloat(d, "damp", 0.8F), GsonHelper.getAsFloat(d, "grav", 0.4F),
            GsonHelper.getAsFloat(d, "drag", 0.5F), GsonHelper.getAsFloat(d, "wind", 1F), limit[0], limit[1], limit[2], GsonHelper.getAsBoolean(d, "collide", true), GsonHelper.getAsFloat(d, "air", 0F));
    }

    private Vector3f tail(JsonObject b, int self, List<String> order, Map<String, JsonObject> byName, Map<String, Integer> index, float[][] pivots, List<Quad> quads) {
        JsonObject d = b.getAsJsonObject("dyn");
        List<float[]> swinging = new ArrayList<>(), plain = new ArrayList<>();
        for (String child : order) {
            if (order.get(self).equals(parentOf(byName.get(child)))) (byName.get(child).has("dyn") ? swinging : plain).add(pivots[index.get(child)]);
        }
        return tail(pivots[self], d.has("tail") ? floats(d, "tail", 3, null) : null, swinging, plain, quads);
    }

    /** 揺れ骨の先端 = 指定 → 子の揺れ骨の支点 → 自分の形の重心の2倍 → 他の子の支点 */
    static Vector3f tail(float[] p, @Nullable float[] given, List<float[]> swinging, List<float[]> plain, List<Quad> quads) {
        if (given != null) return new Vector3f(given[0] - p[0], given[1] - p[1], given[2] - p[2]);
        Vector3f v = far(p, swinging);
        if (v != null) return v;
        Vector3f sum = new Vector3f();
        float weight = 0;
        for (Quad q : quads) {
            for (Vector3f c : q.v) sum.add(c.x * q.size, c.y * q.size, c.z * q.size);
            weight += 4 * q.size;
        }
        if (weight > 0) {
            sum.div(weight).sub(p[0], p[1], p[2]).mul(2F);
            if (sum.length() > 0.3F) return sum;
        }
        v = far(p, plain);
        return v != null ? v : new Vector3f(0, -1, 0);
    }

    @Nullable
    private static Vector3f far(float[] p, List<float[]> children) {
        for (float[] c : children) {
            Vector3f v = new Vector3f(c[0] - p[0], c[1] - p[1], c[2] - p[2]);
            if (v.length() >= 0.05F) return v;
        }
        return null;
    }

    // ---------------------------------------------------------------- 形

    private void cube(JsonObject c, float[] bonePivot, List<Quad> out) {
        float[] from = floats(c, "from", 3, null), to = floats(c, "to", 3, null);
        for (int i = 0; i < 3; i++) {
            if (from[i] > to[i]) throw fail("from が to より大きい(" + "xyz".charAt(i) + "): " + from[i] + " > " + to[i]);
        }
        cubeCount++;
        float[] dims = {to[0] - from[0], to[1] - from[1], to[2] - from[2]};
        float inflate = GsonHelper.getAsFloat(c, "inflate", 0F);
        float x0 = from[0] - inflate, y0 = from[1] - inflate, z0 = from[2] - inflate, x1 = to[0] + inflate, y1 = to[1] + inflate, z1 = to[2] + inflate;
        float[] centre = {(from[0] + to[0]) / 2, (from[1] + to[1]) / 2, (from[2] + to[2]) / 2};
        Matrix4f m = rotation(c, centre);
        float size = visualSize(dims[0] + 2 * inflate, dims[1] + 2 * inflate, dims[2] + 2 * inflate);
        JsonObject uv = GsonHelper.getAsJsonObject(c, "uv");
        for (Map.Entry<String, JsonElement> e : uv.entrySet()) {
            float[] t = array(e.getValue(), 4, "uv." + e.getKey());
            // 外から見た絵の 左上 → 左下 → 右下 → 右上（反時計回り）
            float[] v = switch (e.getKey()) {
                case "n" -> new float[] {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0};
                case "s" -> new float[] {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1};
                case "e" -> new float[] {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0};
                case "w" -> new float[] {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1};
                case "u" -> new float[] {x1, y1, z1, x1, y1, z0, x0, y1, z0, x0, y1, z1};
                case "d" -> new float[] {x1, y0, z0, x1, y0, z1, x0, y0, z1, x0, y0, z0};
                default -> throw fail("uv の面名は n s e w u d: " + e.getKey());
            };
            Quad q = new Quad();
            for (int i = 0; i < 4; i++) q.v[i] = m.transformPosition(v[i * 3], v[i * 3 + 1], v[i * 3 + 2], new Vector3f());
            uv(q, new float[] {t[0], t[1], t[0], t[3], t[2], t[3], t[2], t[1]});
            finish(q, c, size, out);
            if (GsonHelper.getAsBoolean(c, "two_sided", false)) finish(flipped(q), c, size, out);
        }
    }

    private void mesh(JsonObject mesh, float[] bonePivot, List<Quad> out) {
        JsonArray vs = GsonHelper.getAsJsonArray(mesh, "v"), fs = GsonHelper.getAsJsonArray(mesh, "f");
        boolean smooth = GsonHelper.getAsBoolean(mesh, "smooth", false), twoSided = GsonHelper.getAsBoolean(mesh, "two_sided", false);
        Vector3f lo = new Vector3f(Float.POSITIVE_INFINITY), hi = new Vector3f(Float.NEGATIVE_INFINITY), centre = new Vector3f();
        Vector3f[] v = new Vector3f[vs.size()];
        for (int i = 0; i < v.length; i++) {
            float[] p = array(vs.get(i), 3, "v[" + i + "]");
            v[i] = new Vector3f(p[0], p[1], p[2]);
            lo.min(v[i]);
            hi.max(v[i]);
        }
        if (v.length > 0) centre.set(lo).add(hi).mul(0.5F);
        Matrix4f m = rotation(mesh, new float[] {centre.x, centre.y, centre.z});
        for (Vector3f p : v) m.transformPosition(p);
        Vector3f[] vertexNormals = new Vector3f[v.length];
        for (int i = 0; i < v.length; i++) vertexNormals[i] = new Vector3f();
        float size = visualSize(hi.x - lo.x, hi.y - lo.y, hi.z - lo.z);
        cubeCount++;
        List<Quad> faces = new ArrayList<>();
        List<int[]> ids = new ArrayList<>();
        for (int f = 0; f < fs.size(); f++) {
            float[] a = array(fs.get(f), 12, "f[" + f + "]");
            int[] idx = new int[4];
            Quad q = new Quad();
            for (int i = 0; i < 4; i++) {
                idx[i] = (int) a[i];
                if (idx[i] < 0 || idx[i] >= v.length) throw fail("f[" + f + "] の頂点番号が範囲外: " + idx[i] + " (頂点は " + v.length + " 個)");
                q.v[i] = v[idx[i]];
            }
            uv(q, Arrays.copyOfRange(a, 4, 12));
            faces.add(q);
            ids.add(idx);
            Vector3f n = faceNormal(q, new Vector3f()); // 面積で重み付けされた向き
            int corners = idx[3] == idx[2] ? 3 : 4;
            for (int i = 0; i < corners; i++) vertexNormals[idx[i]].add(n);
        }
        for (int f = 0; f < faces.size(); f++) {
            Quad q = faces.get(f);
            if (smooth) {
                q.smooth = true;
                for (int i = 0; i < 4; i++) {
                    Vector3f n = new Vector3f(vertexNormals[ids.get(f)[i]]);
                    q.n[i] = n.lengthSquared() < 1e-12F ? faceNormal(q, n).normalize() : n.normalize();
                }
            }
            finish(q, mesh, size, out);
            if (twoSided) finish(flipped(q), mesh, size, out);
        }
    }

    /** 裏から見た面。並びを逆にして法線も返す（カリング有りの RenderType で両面を正しい陰影で描くため） */
    private static Quad flipped(Quad q) {
        Quad r = new Quad();
        r.smooth = q.smooth;
        boolean tri = q.v[2] == q.v[3];
        int[] order = tri ? new int[] {0, 2, 1, 1} : new int[] {0, 3, 2, 1};
        for (int i = 0; i < 4; i++) {
            r.v[i] = q.v[order[i]];
            r.uv[i * 2] = q.uv[order[i] * 2];
            r.uv[i * 2 + 1] = q.uv[order[i] * 2 + 1];
            r.n[i] = new Vector3f(q.n[order[i]] == null ? new Vector3f() : q.n[order[i]]).negate();
        }
        return r;
    }

    private void uv(Quad q, float[] texels) {
        for (int i = 0; i < 4; i++) {
            q.uv[i * 2] = texels[i * 2] / texW;
            q.uv[i * 2 + 1] = texels[i * 2 + 1] / texH;
        }
    }

    private void finish(Quad q, JsonObject o, float size, List<Quad> out) {
        if (!q.smooth) {
            Vector3f n = faceNormal(q, new Vector3f());
            if (n.lengthSquared() < 1e-12F) return; // 厚み0の箱の側面など、面積の無い面は捨てる
            n.normalize();
            Arrays.fill(q.n, n);
        }
        if (o.has("tint")) {
            String slot = GsonHelper.getAsString(o, "tint");
            int i = tints.indexOf(slot);
            if (i < 0) {
                i = tints.size();
                tints.add(slot);
            }
            q.tint = (byte) i;
        }
        q.translucent = GsonHelper.getAsBoolean(o, "translucent", false);
        q.size = size;
        for (Vector3f v : q.v) {
            min.min(v);
            max.max(v);
        }
        quadCount++;
        out.add(q);
    }

    private static Vector3f faceNormal(Quad q, Vector3f out) {
        Vector3f a = new Vector3f(q.v[2]).sub(q.v[0]), b = new Vector3f(q.v[3]).sub(q.v[1]);
        return a.cross(b, out);
    }

    private Matrix4f rotation(JsonObject o, float[] defaultPivot) {
        Matrix4f m = new Matrix4f();
        if (!o.has("rot")) return m;
        float[] r = floats(o, "rot", 3, null), p = floats(o, "pivot", 3, defaultPivot);
        return m.translation(p[0], p[1], p[2]).rotate(NkModel.euler(r[0], r[1], r[2], new Quaternionf())).translate(-p[0], -p[1], -p[2]);
    }

    /** 遠くで省いてよいかの物差し。紐や刃のように細長い物は残したいので、長辺と中辺の相乗平均をとる */
    private static float visualSize(float x, float y, float z) {
        float[] d = {Math.abs(x), Math.abs(y), Math.abs(z)};
        Arrays.sort(d);
        return (float) Math.sqrt(d[2] * Math.max(d[1], d[2] / 16F));
    }

    // ---------------------------------------------------------------- 焼き込み

    static NkModel.Geo[] geos(List<Quad> all, float[] pivot, boolean translucent) {
        List<NkModel.Geo> out = new ArrayList<>(2);
        for (boolean smooth : new boolean[] {false, true}) {
            List<Quad> list = new ArrayList<>();
            for (Quad q : all) if (q.translucent == translucent && q.smooth == smooth) list.add(q);
            if (!list.isEmpty()) out.add(geo(list, pivot, smooth));
        }
        return out.isEmpty() ? NkModel.NONE : out.toArray(NkModel.Geo[]::new);
    }

    private static NkModel.Geo geo(List<Quad> list, float[] pivot, boolean smooth) {
        list.sort((a, b) -> Float.compare(b.size, a.size)); // 安定ソートなので同じ箱の面は並んだまま
        int n = list.size();
        Map<Vector3f, Integer> unique = new HashMap<>();
        List<Vector3f> verts = new ArrayList<>();
        int[] index = new int[n * 4], needed = new int[n];
        float[] uv = new float[n * 8], normals = new float[smooth ? n * 12 : n * 3], size = new float[n];
        byte[] tint = new byte[n];
        short[] cell = new short[n * 8];
        for (int i = 0; i < n; i++) {
            Quad q = list.get(i);
            Vector3f face = q.n[0];
            float ax = Math.abs(face.x), ay = Math.abs(face.y), az = Math.abs(face.z);
            for (int k = 0; k < 4; k++) {
                Vector3f v = q.v[k];
                Integer id = unique.get(v);
                if (id == null) {
                    id = verts.size();
                    unique.put(new Vector3f(v), id);
                    verts.add(v);
                }
                index[i * 4 + k] = id;
                float cu = ax > ay && ax > az ? v.z + 37 : v.x, cv = ay > ax && ay >= az ? v.z + 91 : v.y;
                cell[i * 8 + k * 2] = clampShort(cu * 16);
                cell[i * 8 + k * 2 + 1] = clampShort(cv * 16);
                if (smooth) {
                    normals[i * 12 + k * 3] = q.n[k].x;
                    normals[i * 12 + k * 3 + 1] = q.n[k].y;
                    normals[i * 12 + k * 3 + 2] = q.n[k].z;
                }
            }
            if (!smooth) {
                normals[i * 3] = face.x;
                normals[i * 3 + 1] = face.y;
                normals[i * 3 + 2] = face.z;
            }
            System.arraycopy(q.uv, 0, uv, i * 8, 8);
            tint[i] = q.tint;
            size[i] = q.size;
            needed[i] = verts.size();
        }
        float[] flat = new float[verts.size() * 3];
        for (int i = 0; i < verts.size(); i++) {
            flat[i * 3] = verts.get(i).x - pivot[0];
            flat[i * 3 + 1] = verts.get(i).y - pivot[1];
            flat[i * 3 + 2] = verts.get(i).z - pivot[2];
        }
        return new NkModel.Geo(n, flat, index, uv, normals, smooth, tint, size, needed, cell);
    }

    private static short clampShort(float v) {
        return (short) Math.max(-32000, Math.min(32000, Math.round(v)));
    }

    // ---------------------------------------------------------------- JSON 補助

    private ResourceLocation resource(String s) {
        return NkId.of(s);
    }

    float[] floats(JsonObject o, String key, int n, @Nullable float[] fallback) {
        if (!o.has(key)) {
            if (fallback == null) throw fail(key + " がありません");
            return fallback;
        }
        return array(o.get(key), n, key);
    }

    private float[] array(JsonElement e, int n, String label) {
        if (!e.isJsonArray() || e.getAsJsonArray().size() != n) throw fail(label + " は数値 " + n + " 個の配列にする: " + e);
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            r[i] = e.getAsJsonArray().get(i).getAsFloat();
            if (!Float.isFinite(r[i])) throw fail(label + " に数でない値");
        }
        return r;
    }
}
