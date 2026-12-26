package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.keshin.Kata.Ch;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 化身の骨組み。中に誰もいない衣を、どう吊るかだけを決める。座標は足元からの相対（向きは世界のまま）、x=左 y=上 z=前 を yaw で回した物 */
final class Hone {
    /** 腕の節の長さ */
    private static final float UPPER = 1.62F, FORE = 1.62F;
    float yaw;
    /** 肩幅の割合 */
    float girth = 1;
    final Quaternionf base = new Quaternionf(), hips = new Quaternionf(), chest = new Quaternionf(), head = new Quaternionf();
    final Vector3f pelvis = new Vector3f(), waist = new Vector3f(), ribs = new Vector3f(), neck = new Vector3f(), mask = new Vector3f();
    /** 0=右 1=左 */
    final Vector3f[] shoulder = {new Vector3f(), new Vector3f()}, elbow = {new Vector3f(), new Vector3f()}, hand = {new Vector3f(), new Vector3f()};
    final Quaternionf[] prop = {new Quaternionf(), new Quaternionf()};
    final float[] open = new float[2];
    float flare, fire;

    /** @param yaw 体の向き（度、バニラの yaw） */
    void set(float[] c, float yaw) {
        this.yaw = yaw + -c[Ch.YAW.ordinal()];
        float lean = g(c, Ch.LEAN) * Mth.DEG_TO_RAD, sway = g(c, Ch.SWAY) * Mth.DEG_TO_RAD, twist = g(c, Ch.TWIST) * Mth.DEG_TO_RAD, cr = g(c, Ch.CR);
        base.rotationY(-this.yaw * Mth.DEG_TO_RAD);
        hips.set(base).rotateX(lean * 0.35F).rotateZ(-sway * 0.45F).rotateY(twist * 0.30F);
        chest.set(base).rotateX(lean).rotateZ(-sway).rotateY(twist);
        // 腰を落とすと、少し後ろへ引く
        pelvis.set(0, 4.35F - cr, -0.12F * cr - lean * 0.55F).rotate(base);
        waist.set(0, 0.55F, 0).rotate(hips).add(pelvis);
        ribs.set(0, 1.30F, 0).rotate(chest).add(waist);
        neck.set(0, 2.55F, 0).rotate(chest).add(waist);
        head.set(base).rotateX(lean * 0.45F).rotateZ(-sway * 0.6F).rotateY(twist * 0.35F).rotateY(g(c, Ch.MY) * Mth.DEG_TO_RAD).rotateX(g(c, Ch.MP) * Mth.DEG_TO_RAD).rotateZ(g(c, Ch.MR) * Mth.DEG_TO_RAD);
        // 面は、空の襟の前の宙に浮く。間には何もない
        mask.set(0, 0.98F + g(c, Ch.MH), 0.62F + g(c, Ch.MZ)).rotate(chest).add(neck).add(new Vector3f(0, 0.42F, 0.12F).rotate(head));
        for (int s = 0; s < 2; s++) {
            int o = (s == 0 ? Ch.RX : Ch.LX).ordinal();
            shoulder[s].set((s == 0 ? -1.18F : 1.18F) * (0.4F + 0.6F * girth), 2.02F, -0.02F).rotate(chest).add(waist);
            hand[s].set(c[o], c[o + 1], c[o + 2]).rotate(base);
            reach(s);
            prop[s].set(base).rotateY(c[o + 3] * Mth.DEG_TO_RAD).rotateX(c[o + 4] * Mth.DEG_TO_RAD).rotateZ(c[o + 5] * Mth.DEG_TO_RAD).rotateY(c[o + 6] * Mth.DEG_TO_RAD);
            open[s] = c[o + 7];
        }
        flare = g(c, Ch.FL);
        fire = Math.max(0, g(c, Ch.FI));
    }

    private static float g(float[] c, Ch k) {
        return c[k.ordinal()];
    }

    /** 肩と袖口から肘を決める。届かない所なら袖口を引き戻す */
    private void reach(int s) {
        Vector3f a = shoulder[s], h = hand[s], d = new Vector3f(h).sub(a);
        float l = d.length(), most = (UPPER + FORE) * 0.985F;
        if (l > most) {
            h.set(d).mul(most / l).add(a);
            d.set(h).sub(a);
            l = most;
        }
        d.div(Math.max(1.0E-4F, l));
        Vector3f pole = new Vector3f(s == 0 ? -0.75F : 0.75F, -0.55F, -0.45F).rotate(base);
        pole.fma(-pole.dot(d), d).normalize();
        float x = Mth.clamp((l * l + UPPER * UPPER - FORE * FORE) / (2 * Math.max(0.2F, l)), -UPPER, UPPER), y = Mth.sqrt(Math.max(0, UPPER * UPPER - x * x));
        elbow[s].set(a).fma(x, d).fma(y, pole);
    }

    /** 肩 0 → 袖口 1 の、袖の上の折り目の線 */
    Vector3f arm(int s, float t, Vector3f out) {
        Vector3f a = shoulder[s], e = elbow[s], h = hand[s];
        // 肘で折れずに曲がる線（2次の曲線）。肘の近くを通す
        float q = 1 - t;
        out.set(a).mul(q * q).fma(2 * q * t, e).fma(t * t, h);
        float lift = 4 * q * t * 0.18F;
        return out.add((e.x - (a.x + h.x) / 2) * lift, (e.y - (a.y + h.y) / 2) * lift, (e.z - (a.z + h.z) / 2) * lift);
    }

    /** 面の行列（面の座標 → 足元からの相対） */
    Matrix4f maskMatrix(float size, Matrix4f out) {
        return out.identity().translate(mask).rotate(head).scale(size);
    }

    Matrix4f propMatrix(int s, Matrix4f out) {
        return out.identity().translate(hand[s]).rotate(prop[s]);
    }

    /** 向きだけ: 化身の座標 → 世界 */
    Vector3f dir(float x, float y, float z, Vector3f out) {
        return out.set(x, y, z).rotate(base);
    }
}
