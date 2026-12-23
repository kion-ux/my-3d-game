package dev.shirushi.engine.rig;

import dev.shirushi.engine.math.MathX;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 二本の骨（上腕と前腕、腿と脛）を目標へ届かせる。 */
public final class Ik {
    private Ik() {}

    /**
     * upper と lower の回転を書き換え、lower の先端 endLocal（休めの姿勢の絶対座標）を target（世界）へ運ぶ。
     * @param pole 肘や膝を向けたい方向の点（世界）
     * @param weight 0..1
     */
    public static void solve(Pose p, Matrix4f base, int upper, int lower, Vector3f endLocal, Vector3f target, Vector3f pole, float weight) {
        if (weight <= 0) return;
        Skeleton sk = p.sk;
        Vector3f a = p.joint(upper, new Vector3f()), b = p.joint(lower, new Vector3f());
        Vector3f c = p.world[lower].transformPosition(new Vector3f(endLocal));
        float l1 = a.distance(b), l2 = b.distance(c);
        Vector3f at = new Vector3f(target).sub(a);
        float d = MathX.clamp(at.length(), Math.abs(l1 - l2) + 1e-3f, (l1 + l2) * 0.9995f);
        if (at.lengthSquared() < 1e-8f) return;
        at.normalize();
        // 肘の位置：余弦定理 + 極方向
        float cosA = MathX.clamp((l1 * l1 + d * d - l2 * l2) / (2 * l1 * d), -1, 1);
        float h = l1 * (float) Math.sqrt(Math.max(0, 1 - cosA * cosA));
        Vector3f side = new Vector3f(pole).sub(a);
        side.sub(new Vector3f(at).mul(side.dot(at)));
        if (side.lengthSquared() < 1e-8f) side.set(0, 0, -1).sub(new Vector3f(at).mul(-at.z));
        side.normalize();
        Vector3f elbow = new Vector3f(a).fma(l1 * cosA, at).fma(h, side);
        Vector3f goal = new Vector3f(a).fma(d, at);

        Quaternionf q0 = new Quaternionf(p.rot[upper]), q1 = new Quaternionf(p.rot[lower]);
        aim(p, base, upper, new Vector3f(b).sub(a), new Vector3f(elbow).sub(a));
        p.joint(lower, b);
        c.set(endLocal);
        p.world[lower].transformPosition(c);
        aim(p, base, lower, new Vector3f(c).sub(b), new Vector3f(goal).sub(b));
        if (weight < 1) {
            Quaternionf t0 = new Quaternionf(p.rot[upper]), t1 = new Quaternionf(p.rot[lower]);
            p.rot[upper].set(q0).slerp(t0, weight);
            p.rot[lower].set(q1).slerp(t1, weight);
            p.recompute(upper, base);
        }
    }

    /** 骨の現在の向き from を to へ最短で回す（世界の向きで指定）。 */
    public static void aim(Pose p, Matrix4f base, int bone, Vector3f from, Vector3f to) {
        if (from.lengthSquared() < 1e-10f || to.lengthSquared() < 1e-10f) return;
        Quaternionf delta = new Quaternionf().rotationTo(from.normalize(), to.normalize());
        applyWorld(p, base, bone, delta);
    }

    /** 世界座標系での回転 delta を骨に加える。 */
    public static void applyWorld(Pose p, Matrix4f base, int bone, Quaternionf delta) {
        int par = p.sk.parent[bone];
        Quaternionf pw = (par < 0 ? base : p.world[par]).getNormalizedRotation(new Quaternionf());
        Quaternionf frame = new Quaternionf(pw).mul(p.sk.bind[bone]);
        // local' = frame⁻¹ · delta · frame · local
        Quaternionf inv = new Quaternionf(frame).conjugate();
        p.rot[bone].set(inv.mul(delta).mul(frame).mul(p.rot[bone])).normalize();
        p.recompute(bone, base);
    }

    /** 骨の世界での回転を直接指定する。 */
    public static void setWorldRotation(Pose p, Matrix4f base, int bone, Quaternionf world) {
        int par = p.sk.parent[bone];
        Quaternionf pw = (par < 0 ? base : p.world[par]).getNormalizedRotation(new Quaternionf());
        p.rot[bone].set(new Quaternionf(pw).mul(p.sk.bind[bone]).conjugate().mul(world)).normalize();
        p.recompute(bone, base);
    }
}
