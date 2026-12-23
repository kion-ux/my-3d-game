package dev.shirushi.engine.hand;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.rig.HumanRig;
import dev.shirushi.engine.rig.Ik;
import dev.shirushi.engine.rig.Pose;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 印の手形。anims/mudra.json から読む。
 * <pre>
 * { "poses": { "rin": {
 *     "R": { "pos":[x,y,z], "rot":[x,y,z], "thumb":[曲1,曲2,曲3,対立,捻り], "index":[曲1,曲2,曲3,開き], … },
 *     "L": "mirror" または R と同じ形 } } }
 * </pre>
 * pos は「両手の合う点」から見た手首の位置[px]。x は体の左が +、y は上、z は前。
 * rot が 0 のとき合掌の向き（指先が上、掌が内、親指が胸側）。
 * 曲は掌側へ正、開きは親指側へ正。
 */
public final class Mudra {
    public static final class Hand {
        public final Vector3f pos = new Vector3f();
        public final Quaternionf rot = new Quaternionf();
        /** [親指,人差,中,薬,小][5値] */
        public final float[][] f = new float[5][5];

        public Hand set(Hand o) { pos.set(o.pos); rot.set(o.rot); for (int i = 0; i < 5; i++) System.arraycopy(o.f[i], 0, f[i], 0, 5); return this; }

        public Hand lerp(Hand o, float t) {
            pos.lerp(o.pos, t); rot.slerp(o.rot, t);
            for (int i = 0; i < 5; i++) for (int j = 0; j < 5; j++) f[i][j] = MathX.lerp(f[i][j], o.f[i][j], t);
            return this;
        }
    }

    public final Hand r = new Hand(), l = new Hand();

    public Mudra set(Mudra o) { r.set(o.r); l.set(o.l); return this; }

    public Mudra lerp(Mudra o, float t) { r.lerp(o.r, t); l.lerp(o.l, t); return this; }

    public static Map<String, Mudra> parse(String json) {
        Map<String, Mudra> out = new LinkedHashMap<>();
        for (var e : JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("poses").entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            Mudra m = new Mudra();
            read(o.getAsJsonObject("R"), m.r);
            JsonElement left = o.get("L");
            if (left == null || left.isJsonPrimitive()) mirror(m.r, m.l); else read(left.getAsJsonObject(), m.l);
            out.put(e.getKey(), m);
        }
        return out;
    }

    private static void read(JsonObject o, Hand h) {
        JsonArray p = o.getAsJsonArray("pos"), q = o.getAsJsonArray("rot");
        h.pos.set(p.get(0).getAsFloat(), p.get(1).getAsFloat(), p.get(2).getAsFloat());
        h.rot.rotationZYX(q.get(2).getAsFloat() * MathX.DEG, q.get(1).getAsFloat() * MathX.DEG, q.get(0).getAsFloat() * MathX.DEG);
        String[] n = {"thumb", "index", "middle", "ring", "pinky"};
        for (int i = 0; i < 5; i++) {
            JsonArray a = o.getAsJsonArray(n[i]);
            if (a == null) continue;
            for (int j = 0; j < Math.min(5, a.size()); j++) h.f[i][j] = a.get(j).getAsFloat();
        }
    }

    private static void mirror(Hand r, Hand l) {
        l.set(r);
        l.pos.x = -r.pos.x;
        l.rot.set(r.rot.x, -r.rot.y, -r.rot.z, r.rot.w);
    }

    /** 指だけをリグへ書く。weight は 0..1。 */
    public static void applyFingers(Hand h, Pose p, boolean right, float weight) {
        String s = right ? "_r" : "_l";
        float k = right ? 1 : -1;
        Quaternionf q = new Quaternionf();
        for (int j = 0; j < 3; j++) {
            float curl = h.f[0][j] * MathX.DEG;
            if (j == 0) q.rotationZYX(k * h.f[0][3] * MathX.DEG, k * h.f[0][4] * MathX.DEG, curl); else q.rotationX(curl);
            p.rot[p.sk.bone("thumb" + (j + 1) + s)].slerp(q, weight);
        }
        for (int f = 0; f < 4; f++)
            for (int j = 0; j < 3; j++) {
                float curl = k * h.f[f + 1][j] * MathX.DEG;
                if (j == 0) q.rotationXYZ(-h.f[f + 1][3] * MathX.DEG, 0, curl); else q.rotationZ(curl);
                p.rot[p.sk.bone(HumanRig.FINGERS[f] + (j + 1) + s)].slerp(q, weight);
            }
    }

    /**
     * 両腕をIKで動かし、印を center（胸の座標系、px）で結ばせる。
     * p は compute(base) 済みであること。終わると p.world も更新されている。
     */
    public void apply(Pose p, Matrix4f base, Vector3f center, float scale, float weight) {
        if (weight <= 0) return;
        one(p, base, r, true, center, scale, weight);
        one(p, base, l, false, center, scale, weight);
    }

    private static void one(Pose p, Matrix4f base, Hand h, boolean right, Vector3f center, float scale, float weight) {
        Matrix4f chest = p.world[HumanRig.CHEST];
        int up = right ? HumanRig.ARM_R : HumanRig.ARM_L, lo = right ? HumanRig.FOREARM_R : HumanRig.FOREARM_L, hand = right ? HumanRig.HAND_R : HumanRig.HAND_L;
        float k = right ? -1 : 1;
        Vector3f target = chest.transformPosition(new Vector3f(h.pos).mul(scale).add(center));
        Vector3f pole = chest.transformPosition(new Vector3f(15 * k, 6, -5));
        Vector3f wrist = new Vector3f(6 * k, HumanRig.WRIST_Y, 0);
        Ik.solve(p, base, up, lo, wrist, target, pole, weight);
        // 手の向き：合掌（X軸180度）を基準に
        Quaternionf q = chest.getNormalizedRotation(new Quaternionf()).mul(h.rot).rotateX(MathX.PI);
        if (weight < 1) q = p.world[hand].getNormalizedRotation(new Quaternionf()).slerp(q, weight);
        // 前腕を手の捻りへ半分だけ沿わせ、手首のねじ切れを防ぐ
        Quaternionf fw = p.world[lo].getNormalizedRotation(new Quaternionf());
        Quaternionf d = new Quaternionf(fw).conjugate().mul(q);
        float tw = 2f * (float) Math.atan2(d.y, d.w);
        tw = MathX.wrapRad(tw);
        p.rot[lo].rotateY(tw * 0.5f * weight);
        p.recompute(lo, base);
        Ik.setWorldRotation(p, base, hand, q);
        applyFingers(h, p, right, weight);
        p.recompute(hand, base);
    }
}
