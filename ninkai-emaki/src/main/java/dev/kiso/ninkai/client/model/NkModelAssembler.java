package dev.kiso.ninkai.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.kiso.ninkai.client.model.NkModelParser.Quad;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 部品ごとに書かれた nk モデルを、人型の骨組みへ着せ付けて1体の {@link NkModel} にする。体つきに合わせて部品を伸び縮みさせ、絵は1枚の大きな絵の中へずらす。
 * どのスレッドでも使える（出来た物は不変）。人の見た目（client.entity.look）が使う。
 */
public final class NkModelAssembler {
    /** 読み込んだ部品。何人ぶんでも使い回す */
    public static final class Part {
        final Map<String, PartBone> bones = new LinkedHashMap<>();
        final Map<String, Mark> marks = new HashMap<>();
        public final int faces;

        private Part(int faces) {
            this.faces = faces;
        }
    }

    private record PartBone(String name, @Nullable String parent, float[] pivot, float[] rot, @Nullable NkModel.Dyn dyn, @Nullable float[] tail, List<Quad> quads) {}

    private record Mark(String bone, float[] pos) {}

    /** @param u 貼り合わせた絵の中の、部品の絵の左上(texel) / drop 着けない骨（笠の下の髪など） */
    public record Placed(Part part, float u, float v, Predicate<String> drop) {}

    /** 体の一部の伸び縮み。右側の値で書く。(cx, y0, cz) を中心に s 倍し、横へ dx ずらす */
    public record Warp(float cx, float y0, float cz, float sx, float sy, float sz, float dx) {
        public static Warp of(float cx, float cz, float sx, float sz, float dx) {
            return new Warp(cx, 0F, cz, sx, 1F, sz, dx);
        }

        void point(Vector3f p, int side) {
            p.set((p.x - side * cx) * sx + side * (cx + dx), (p.y - y0) * sy + y0, (p.z - cz) * sz + cz);
        }

        void normal(Vector3f n) {
            n.set(n.x / sx, n.y / sy, n.z / sz).normalize();
        }
    }

    /** 体のめり込み止め。骨・両端・太さ(px)、右側だけ書けば左にも付く */
    public record Capsule(String bone, float ax, float ay, float az, float bx, float by, float bz, float radius) {}

    /** 人型の骨組み（docs/FORMATS.md §2 と足首）。名前・親・支点 */
    private static final Map<String, PartBone> BODY = new LinkedHashMap<>();
    private static final Map<String, String> REGION = new HashMap<>();
    private static final Set<String> SHARED = Set.of("face_normal", "face_blink", "face_angry", "face_hurt");

    static {
        body("root", null, 0, 0, 0, "");
        body("hips", "root", 0, 12, 0, "torso");
        body("torso", "hips", 0, 12, 0, "torso");
        body("chest", "torso", 0, 18, 0, "chest");
        body("head", "chest", 0, 24, 0, "head");
        for (int s = 1; s >= -1; s -= 2) {
            String e = s > 0 ? "_r" : "_l";
            body("arm" + e, "chest", s * 5, 22, 0, "arm");
            body("forearm" + e, "arm" + e, s * 6, 18, 0, "arm");
            body("hand" + e, "forearm" + e, s * 6, 15, 0, "arm");
            body("item" + e, "hand" + e, s * 6, 13.2F, 0, "item");
            body("leg" + e, "hips", s * 1.9F, 12, 0, "leg");
            body("shin" + e, "leg" + e, s * 1.9F, 6, 0, "leg");
            body("foot" + e, "shin" + e, s * 1.95F, 1.3F, 0.3F, "leg");
        }
    }

    private static void body(String name, @Nullable String parent, float x, float y, float z, String region) {
        BODY.put(name, new PartBone(name, parent, new float[] {x, y, z}, new float[3], null, null, List.of()));
        REGION.put(name, region);
    }

    private NkModelAssembler() {}

    /** 部品の JSON を読む（nk_models と同じ形式。tint・glow は使えない） */
    public static Part part(ResourceLocation id, JsonObject o) {
        NkModelParser p = new NkModelParser(id).texels();
        JsonArray array = GsonHelper.getAsJsonArray(o, "bones");
        Map<String, JsonObject> byName = new LinkedHashMap<>();
        for (JsonElement e : array) byName.put(GsonHelper.getAsString(e.getAsJsonObject(), "name"), e.getAsJsonObject());
        List<PartBone> bones = new ArrayList<>();
        int faces = 0;
        for (Map.Entry<String, JsonObject> e : byName.entrySet()) {
            JsonObject b = e.getValue(), dyn = b.has("dyn") ? b.getAsJsonObject("dyn") : null;
            float[] pivot = p.floats(b, "pivot", 3, new float[3]);
            List<Quad> quads = p.shape(e.getKey(), b, pivot);
            faces += quads.size();
            bones.add(new PartBone(e.getKey(), NkModelParser.parentOf(b), pivot, p.floats(b, "rot", 3, new float[3]), dyn == null ? null : p.dyn(dyn),
                dyn != null && dyn.has("tail") ? p.floats(dyn, "tail", 3, null) : null, quads));
        }
        Part part = new Part(faces);
        for (PartBone b : bones) part.bones.put(b.name, b);
        if (o.has("locators")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("locators").entrySet()) {
                JsonObject l = e.getValue().getAsJsonObject();
                part.marks.put(e.getKey(), new Mark(GsonHelper.getAsString(l, "bone"), p.floats(l, "pos", 3, new float[3])));
            }
        }
        return part;
    }

    private static final class Joint {
        final String name;
        final PartBone from;
        @Nullable final Joint parent;
        final String region;
        final int side, index;
        final float[] pivot;
        final List<Quad> quads = new ArrayList<>();
        final List<Joint> children = new ArrayList<>();

        Joint(String name, PartBone from, @Nullable Joint parent, int index, Map<String, Warp> warps) {
            this.name = name;
            this.from = from;
            this.parent = parent;
            this.index = index;
            String own = REGION.get(name);
            this.region = own != null ? own : parent == null ? "" : parent.region;
            this.side = own != null ? (name.endsWith("_l") ? -1 : 1) : parent == null ? 1 : parent.side;
            Vector3f p = new Vector3f(from.pivot[0], from.pivot[1], from.pivot[2]);
            Warp w = warps.get(region);
            if (w != null) w.point(p, side);
            this.pivot = new float[] {p.x, p.y, p.z};
            if (parent != null) parent.children.add(this);
        }
    }

    /**
     * @param texture  貼り合わせた絵
     * @param texW     その絵の寸法(texel)
     * @param warps    部位（head chest torso arm item leg）→ 伸び縮み
     */
    public static NkModel assemble(ResourceLocation id, ResourceLocation texture, float texW, float texH, List<Placed> parts, Map<String, Warp> warps, List<Capsule> capsules) {
        Map<String, Joint> joints = new LinkedHashMap<>();
        for (PartBone b : BODY.values()) joints.put(b.name, new Joint(b.name, b, b.parent == null ? null : joints.get(b.parent), joints.size(), warps));
        Map<String, NkModel.Locator> locators = new HashMap<>();
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY), max = new Vector3f(Float.NEGATIVE_INFINITY);
        int quads = 0;
        for (Placed placed : parts) {
            Map<String, Joint> here = new HashMap<>();
            for (String name : placed.part.bones.keySet()) quads += attach(placed, name, here, joints, warps, texW, texH, min, max);
            placed.part.marks.forEach((name, m) -> {
                Joint j = here.containsKey(m.bone) ? here.get(m.bone) : joints.get(m.bone);
                if (j == null) return;
                Vector3f p = new Vector3f(m.pos[0], m.pos[1], m.pos[2]);
                Warp w = warps.get(j.region);
                if (w != null) w.point(p, j.side);
                locators.putIfAbsent(name, new NkModel.Locator(name, j.index, new Matrix4f().translation(p.x - j.pivot[0], p.y - j.pivot[1], p.z - j.pivot[2])));
            });
        }
        if (!min.isFinite()) {
            min.zero();
            max.zero();
        }
        NkModel.Bone[] bones = new NkModel.Bone[joints.size()];
        for (Joint j : joints.values()) {
            Vector3f tail = new Vector3f();
            if (j.from.dyn != null) {
                List<float[]> swinging = new ArrayList<>(), plain = new ArrayList<>();
                for (Joint c : j.children) (c.from.dyn != null ? swinging : plain).add(c.pivot);
                tail = NkModelParser.tail(j.pivot, j.from.tail, swinging, plain, j.quads);
            }
            NkModel.Bone b = new NkModel.Bone(j.name, j.index, j.parent == null ? -1 : j.parent.index, j.pivot, j.parent == null ? new float[3] : j.parent.pivot, j.from.rot, j.from.dyn, tail);
            b.solid = NkModelParser.geos(j.quads, j.pivot, false);
            bones[j.index] = b;
        }
        List<NkModel.Collider> colliders = new ArrayList<>();
        for (Capsule c : capsules) {
            for (int s = 1; s >= (c.bone.endsWith("_r") ? -1 : 1); s -= 2) {
                Joint j = joints.get(s > 0 ? c.bone : c.bone.substring(0, c.bone.length() - 2) + "_l");
                Vector3f a = new Vector3f(s * c.ax, c.ay, c.az), b = new Vector3f(s * c.bx, c.by, c.bz);
                Warp w = warps.get(j.region);
                float r = c.radius;
                if (w != null) {
                    w.point(a, s);
                    w.point(b, s);
                    r *= w.sz;
                }
                colliders.add(new NkModel.Collider(j.index, a.sub(j.pivot[0], j.pivot[1], j.pivot[2]), b.sub(j.pivot[0], j.pivot[1], j.pivot[2]), r));
            }
        }
        return new NkModel(id, texture, null, false, "player", bones, new String[0], Map.copyOf(locators), List.copyOf(colliders), min, max, quads, parts.size());
    }

    /** 部品の骨1本を骨組みに足す。体の骨なら面だけを足し、髪や帯の骨なら新しい骨にする（別の部品と名前が重なれば番号を付ける） */
    private static int attach(Placed placed, String name, Map<String, Joint> here, Map<String, Joint> joints, Map<String, Warp> warps, float texW, float texH, Vector3f min, Vector3f max) {
        if (here.containsKey(name)) return 0;
        PartBone b = placed.part.bones.get(name);
        if (b == null || placed.drop.test(name)) {
            here.put(name, null);
            return 0;
        }
        int count = 0;
        Joint j = BODY.containsKey(name) ? joints.get(name) : null;
        if (j == null) {
            Joint parent = null;
            if (b.parent != null) {
                if (placed.part.bones.containsKey(b.parent)) {
                    count += attach(placed, b.parent, here, joints, warps, texW, texH, min, max);
                    parent = here.get(b.parent);
                } else parent = joints.get(b.parent);
            }
            if (parent == null) { // 親ごと外された
                here.put(name, null);
                return count;
            }
            String unique = name;
            for (int i = 2; joints.containsKey(unique) && !SHARED.contains(name); i++) unique = name + "~" + i;
            j = new Joint(unique, b, parent, joints.size(), warps);
            joints.put(unique, j);
        }
        here.put(name, j);
        Warp w = warps.get(j.region);
        for (Quad q : b.quads) {
            Quad r = new Quad();
            r.smooth = q.smooth;
            r.size = q.size;
            r.translucent = false;
            for (int i = 0; i < 4; i++) {
                r.v[i] = new Vector3f(q.v[i]);
                r.n[i] = new Vector3f(q.n[i]);
                if (w != null) {
                    w.point(r.v[i], j.side);
                    w.normal(r.n[i]);
                }
                min.min(r.v[i]);
                max.max(r.v[i]);
                r.uv[i * 2] = (q.uv[i * 2] + placed.u) / texW;
                r.uv[i * 2 + 1] = (q.uv[i * 2 + 1] + placed.v) / texH;
            }
            j.quads.add(r);
            count++;
        }
        return count;
    }
}
