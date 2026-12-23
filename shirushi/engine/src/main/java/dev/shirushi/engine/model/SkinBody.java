package dev.shirushi.engine.model;

import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.rig.HumanRig;
import dev.shirushi.engine.rig.Pose;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** スキン画像（64x64 展開、解像度は何倍でも可）を着た人体。肘・膝・腰が曲がり、手は指まで動かせる。 */
public final class SkinBody {
    public static final int HEAD = 1, BODY = 2, ARM_R = 4, ARM_L = 8, LEG_R = 16, LEG_L = 32, ALL = 63, ARMS = ARM_R | ARM_L;
    private static final float T = 64f;
    private final LimbBend bend = new LimbBend();
    /** 腕の細いスキン（Alex型）。 */
    public boolean slim;
    /** 指のある手を付ける。 */
    public boolean hands;
    /** 二枚目の層（上着・袖・帽子）。 */
    public boolean outer = true;

    public void emit(VertexSink out, Pose p, int parts, int argb, int light, int overlay) {
        if ((parts & HEAD) != 0) {
            Matrix4f m = p.world[HumanRig.HEAD];
            BentBox.emit(out, m, null, -4, 24, -4, 4, 32, 4, 0, BentBox.unwrap(0, 0, 8, 8, 8), T, T, Float.NaN, argb, light, overlay);
            if (outer) BentBox.emit(out, m, null, -4, 24, -4, 4, 32, 4, 0.5f, BentBox.unwrap(32, 0, 8, 8, 8), T, T, Float.NaN, argb, light, overlay);
        }
        if ((parts & BODY) != 0) {
            Matrix4f m = p.world[HumanRig.CHEST];
            // 胸を基準に、腰側を逆向きに曲げる
            bend.pivot.set(0, HumanRig.SPINE_Y, 0);
            bend.half = 3.2f;
            bend.rot.set(p.rot[HumanRig.CHEST]).conjugate();
            bend.prepare();
            BentBox.emit(out, m, bend, -4, 12, -2, 4, 24, 2, 0, BentBox.unwrap(16, 16, 8, 12, 4), T, T, Float.NaN, argb, light, overlay);
            if (outer) BentBox.emit(out, m, bend, -4, 12, -2, 4, 24, 2, 0.25f, BentBox.unwrap(16, 32, 8, 12, 4), T, T, Float.NaN, argb, light, overlay);
        }
        if ((parts & ARM_R) != 0) arm(out, p, true, argb, light, overlay);
        if ((parts & ARM_L) != 0) arm(out, p, false, argb, light, overlay);
        if ((parts & LEG_R) != 0) leg(out, p, true, argb, light, overlay);
        if ((parts & LEG_L) != 0) leg(out, p, false, argb, light, overlay);
    }

    private void arm(VertexSink out, Pose p, boolean right, int argb, int light, int overlay) {
        int up = right ? HumanRig.ARM_R : HumanRig.ARM_L, lo = right ? HumanRig.FOREARM_R : HumanRig.FOREARM_L;
        float w = slim ? 3 : 4, x0 = right ? -4 - w : 4, x1 = x0 + w;
        limb(p, lo, right ? -6 : 6, HumanRig.ELBOW_Y, 2.0f);
        float cut = hands ? HumanRig.WRIST_Y - 0.25f : Float.NaN;
        Matrix4f m = p.world[up];
        BentBox.emit(out, m, bend, x0, 12, -2, x1, 24, 2, 0, right ? BentBox.unwrap(40, 16, w, 12, 4) : BentBox.unwrap(32, 48, w, 12, 4), T, T, cut, argb, light, overlay);
        if (outer) BentBox.emit(out, m, bend, x0, 12, -2, x1, 24, 2, 0.25f, right ? BentBox.unwrap(40, 32, w, 12, 4) : BentBox.unwrap(48, 48, w, 12, 4), T, T, hands ? cut + 0.35f : cut, argb, light, overlay);
        if (hands) HandGeo.emit(out, p, right, slim, argb, light, overlay);
    }

    private void leg(VertexSink out, Pose p, boolean right, int argb, int light, int overlay) {
        int up = right ? HumanRig.LEG_R : HumanRig.LEG_L, lo = right ? HumanRig.SHIN_R : HumanRig.SHIN_L;
        float x0 = right ? -3.9f : -0.1f;
        limb(p, lo, right ? -1.9f : 1.9f, HumanRig.KNEE_Y, 2.0f);
        Matrix4f m = p.world[up];
        BentBox.emit(out, m, bend, x0, 0, -2, x0 + 4, 12, 2, 0, right ? BentBox.unwrap(0, 16, 4, 12, 4) : BentBox.unwrap(16, 48, 4, 12, 4), T, T, Float.NaN, argb, light, overlay);
        if (outer) BentBox.emit(out, m, bend, x0, 0, -2, x0 + 4, 12, 2, 0.25f, right ? BentBox.unwrap(0, 32, 4, 12, 4) : BentBox.unwrap(0, 48, 4, 12, 4), T, T, Float.NaN, argb, light, overlay);
    }

    private void limb(Pose p, int lower, float x, float y, float half) {
        bend.pivot.set(x, y, 0);
        bend.half = half;
        bend.rot.set(p.rot[lower]);
        bend.prepare();
    }

    /** ARGB の明るさだけを変える。 */
    static int shade(int argb, float k) {
        int a = argb >>> 24, r = (int) (((argb >> 16) & 255) * k), g = (int) (((argb >> 8) & 255) * k), b = (int) ((argb & 255) * k);
        return a << 24 | Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, b);
    }

    static Quaternionf q() { return new Quaternionf(); }

    static float clamp01(float v) { return MathX.sat(v); }
}
