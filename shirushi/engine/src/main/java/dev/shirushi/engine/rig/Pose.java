package dev.shirushi.engine.rig;

import dev.shirushi.engine.math.MathX;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** ある瞬間の全骨の姿勢。rot/pos/scl は休めの姿勢からの差。compute() で世界行列になる。 */
public final class Pose {
    public final Skeleton sk;
    public final Quaternionf[] rot;
    public final Vector3f[] pos, scl;
    public final Matrix4f[] world;

    public Pose(Skeleton sk) {
        this.sk = sk;
        int n = sk.size();
        rot = new Quaternionf[n]; pos = new Vector3f[n]; scl = new Vector3f[n]; world = new Matrix4f[n];
        for (int i = 0; i < n; i++) { rot[i] = new Quaternionf(); pos[i] = new Vector3f(); scl[i] = new Vector3f(1); world[i] = new Matrix4f(); }
    }

    public Pose reset() {
        for (int i = 0; i < rot.length; i++) { rot[i].identity(); pos[i].zero(); scl[i].set(1); }
        return this;
    }

    public Pose set(Pose o) {
        for (int i = 0; i < rot.length; i++) { rot[i].set(o.rot[i]); pos[i].set(o.pos[i]); scl[i].set(o.scl[i]); }
        return this;
    }

    /** this を o へ weight だけ寄せる。mask は骨ごとの重み（null なら全身）。 */
    public Pose blend(Pose o, float weight, float[] mask) {
        for (int i = 0; i < rot.length; i++) {
            float w = weight * (mask == null ? 1f : mask[i]);
            if (w <= 0) continue;
            if (w >= 1) { rot[i].set(o.rot[i]); pos[i].set(o.pos[i]); scl[i].set(o.scl[i]); continue; }
            rot[i].slerp(o.rot[i], w); pos[i].lerp(o.pos[i], w); scl[i].lerp(o.scl[i], w);
        }
        return this;
    }

    /** o を上乗せする（呼吸・被弾の仰け反りなど）。 */
    public Pose add(Pose o, float weight, float[] mask) {
        Quaternionf q = new Quaternionf();
        for (int i = 0; i < rot.length; i++) {
            float w = weight * (mask == null ? 1f : mask[i]);
            if (w <= 0) continue;
            rot[i].mul(q.identity().slerp(o.rot[i], w));
            pos[i].fma(w, o.pos[i]);
            scl[i].mul(MathX.lerp(1, o.scl[i].x, w), MathX.lerp(1, o.scl[i].y, w), MathX.lerp(1, o.scl[i].z, w));
        }
        return this;
    }

    /** 度で指定。順序は Z→Y→X（Minecraft・Blockbench と同じ）。 */
    public Pose rotate(String bone, float xDeg, float yDeg, float zDeg) {
        rot[sk.bone(bone)].rotationZYX(zDeg * MathX.DEG, yDeg * MathX.DEG, xDeg * MathX.DEG);
        return this;
    }

    public Pose move(String bone, float x, float y, float z) { pos[sk.bone(bone)].set(x, y, z); return this; }

    /** 世界行列を計算する。base は模型全体の行列（px 単位の座標系へ掛かる）。 */
    public Pose compute(Matrix4f base) {
        for (int i = 0; i < rot.length; i++) computeBone(i, base);
        return this;
    }

    private void computeBone(int i, Matrix4f base) {
        int p = sk.parent[i];
        Vector3f v = sk.pivot[i];
        Matrix4f m = world[i].set(p < 0 ? base : world[p]);
        m.translate(v.x + pos[i].x, v.y + pos[i].y, v.z + pos[i].z).rotate(sk.bind[i]).rotate(rot[i]);
        if (scl[i].x != 1 || scl[i].y != 1 || scl[i].z != 1) m.scale(scl[i]);
        m.translate(-v.x, -v.y, -v.z);
    }

    /** bone とその子孫だけ計算し直す（IKで一部を書き換えた後）。 */
    public void recompute(int bone, Matrix4f base) {
        boolean[] dirty = new boolean[rot.length];
        dirty[bone] = true;
        for (int i = bone; i < rot.length; i++) {
            if (i != bone && (sk.parent[i] < 0 || !dirty[sk.parent[i]])) continue;
            dirty[i] = true;
            computeBone(i, base);
        }
    }

    /** 骨の付け根の世界座標。 */
    public Vector3f joint(int bone, Vector3f out) { return world[bone].transformPosition(out.set(sk.pivot[bone])); }
}
