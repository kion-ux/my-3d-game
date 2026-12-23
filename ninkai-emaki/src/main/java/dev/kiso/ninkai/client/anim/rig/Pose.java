package dev.kiso.ninkai.client.anim.rig;

import dev.kiso.ninkai.client.anim.clip.HandShape;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 人型1体分の姿勢。局所値（親から見た回転と、支点からのずれ）を編集し、{@link #solve} でモデル空間の値になる。
 * プレイヤーにも自作モデルのNPCにも使う。毎フレーム使い回すので new は最初だけ。
 */
public final class Pose {
    public final Quaternionf[] rot = new Quaternionf[Rig.COUNT];
    public final Vector3f[] pos = new Vector3f[Rig.COUNT];
    public final Vector3f[] scl = new Vector3f[Rig.COUNT];
    /** モデル空間での向きと、支点の位置 */
    public final Quaternionf[] wrot = new Quaternionf[Rig.COUNT];
    public final Vector3f[] wpos = new Vector3f[Rig.COUNT];
    /** [右,左] の指。並びは {@link HandShape#v} */
    public final float[][] fingers = {HandShape.RELAXED.v.clone(), HandShape.RELAXED.v.clone()};
    /** 手首の目標（印アンカー座標）と効き */
    public final Vector3f[] ikPos = {new Vector3f(), new Vector3f()};
    public final Quaternionf[] ikRot = {new Quaternionf(), new Quaternionf()};
    public final float[] ikWeight = new float[2];
    /** 腕の伸び（1=そのまま） */
    public final float[] stretch = {1F, 1F};
    /** 視線。頭の向きは「骨の回転 × 視線」 */
    public final Quaternionf look = new Quaternionf();
    public boolean slim;

    private final Quaternionf q = new Quaternionf();
    private final Vector3f v = new Vector3f(), target = new Vector3f(), shoulder = new Vector3f(), dir = new Vector3f(), pole = new Vector3f(), elbow = new Vector3f(), axis = new Vector3f(), up = new Vector3f(), fwd = new Vector3f();
    private final org.joml.Matrix3f m3 = new org.joml.Matrix3f();

    public Pose() {
        for (int i = 0; i < Rig.COUNT; i++) {
            rot[i] = new Quaternionf();
            pos[i] = new Vector3f();
            scl[i] = new Vector3f(1);
            wrot[i] = new Quaternionf();
            wpos[i] = new Vector3f();
        }
    }

    public void reset() {
        for (int i = 0; i < Rig.COUNT; i++) {
            rot[i].identity();
            pos[i].zero();
            scl[i].set(1);
        }
        for (int h = 0; h < 2; h++) {
            System.arraycopy(HandShape.RELAXED.v, 0, fingers[h], 0, 20);
            ikWeight[h] = 0F;
            stretch[h] = 1F;
        }
        look.identity();
    }

    public void copy(Pose o) {
        for (int i = 0; i < Rig.COUNT; i++) {
            rot[i].set(o.rot[i]);
            pos[i].set(o.pos[i]);
            scl[i].set(o.scl[i]);
            wrot[i].set(o.wrot[i]);
            wpos[i].set(o.wpos[i]);
        }
        for (int h = 0; h < 2; h++) {
            System.arraycopy(o.fingers[h], 0, fingers[h], 0, 20);
            ikPos[h].set(o.ikPos[h]);
            ikRot[h].set(o.ikRot[h]);
            ikWeight[h] = o.ikWeight[h];
            stretch[h] = o.stretch[h];
        }
        look.set(o.look);
        slim = o.slim;
    }

    /** モデル空間の値(wrot,wpos)から局所値を逆算する。バニラの姿勢を土台として取り込む時に使う */
    public void localsFromWorld() {
        for (int i = 0; i < Rig.COUNT; i++) {
            int p = Rig.PARENT[i];
            float[] a = Rig.pivot(i, slim);
            if (p < 0) {
                rot[i].set(wrot[i]);
                pos[i].set(wpos[i]).sub(a[0], a[1], a[2]);
                continue;
            }
            float[] b = Rig.pivot(p, slim);
            wrot[p].conjugate(q);
            q.mul(wrot[i], rot[i]);
            wpos[i].sub(wpos[p], pos[i]);
            q.transform(pos[i]).sub(a[0] - b[0], a[1] - b[1], a[2] - b[2]);
        }
    }

    private void fk(int i) {
        int p = Rig.PARENT[i];
        float[] a = Rig.pivot(i, slim);
        if (p < 0) {
            wrot[i].set(rot[i]);
            wpos[i].set(a[0], a[1], a[2]).add(pos[i]);
            return;
        }
        float[] b = Rig.pivot(p, slim);
        wrot[p].mul(rot[i], wrot[i]);
        wpos[i].set(a[0] - b[0], a[1] - b[1], a[2] - b[2]).add(pos[i]);
        wrot[p].transform(wpos[i]).add(wpos[p]);
    }

    /** 親から順に合成し、IK を解き、視線を頭に足す */
    public void solve() {
        for (int i = 0; i < Rig.COUNT; i++) fk(i);
        for (int h = 0; h < 2; h++) if (ikWeight[h] > 0.001F) arm(h);
        wrot[Rig.HEAD].mul(look);
    }

    /** 骨の局所(原点=支点) → モデル空間 */
    public Matrix4f matrix(int bone, Matrix4f out) {
        return out.translationRotate(wpos[bone].x, wpos[bone].y, wpos[bone].z, wrot[bone]);
    }

    // ------------------------------------------------------------ 2本骨IK

    /** 三人称の印アンカー（胸の骨の支点から見た位置）。FORMATS の (0,18.5,-8) */
    public static final float ANCHOR_Y = 18.5F, ANCHOR_Z = -8F;

    /** アンカー座標 → モデル空間 */
    public Vector3f anchor(Vector3f p, Vector3f out) {
        out.set(p.x, p.y + ANCHOR_Y - 18F, p.z + ANCHOR_Z);
        return wrot[Rig.CHEST].transform(out).add(wpos[Rig.CHEST]);
    }

    private void arm(int h) {
        float side = h == 0 ? 1F : -1F, w = Mth.clamp(ikWeight[h], 0F, 1F);
        int a = h == 0 ? Rig.ARM_R : Rig.ARM_L, f = a + 1, hand = a + 2, item = a + 3;
        Quaternionf chest = wrot[Rig.CHEST];
        float cx = slim ? 5.5F : 6F, pivotY = Rig.pivot(a, slim)[1];
        anchor(ikPos[h], target);
        // 肩（腕の中心線の付け根）
        shoulder.set(side * cx, 22F - 18F, 0F);
        chest.transform(shoulder).add(wpos[Rig.CHEST]);
        target.sub(shoulder, dir);
        float full = Rig.UPPER + Rig.LOWER, dist = dir.length();
        // 届かない分は肩を前・内へ出す
        float lack = Mth.clamp(dist - full * 0.93F, 0F, 2.5F);
        if (lack > 0F) {
            fwd.set(-side * 0.55F, 0.05F, -0.83F);
            chest.transform(fwd);
            dir.normalize(v).lerp(fwd, 0.45F).normalize(lack);
            shoulder.add(v);
            target.sub(shoulder, dir);
            dist = dir.length();
        }
        float s = Mth.clamp(dist / (full * 0.985F), 1F, 1.25F);
        float u = Rig.UPPER * s, l = Rig.LOWER * s;
        dist = Mth.clamp(dist, Math.abs(u - l) + 0.05F, (u + l) * 0.9995F);
        dir.normalize();
        // 肘は下・外・やや後ろへ
        pole.set(side * 0.75F, -1F, 0.25F);
        chest.transform(pole);
        pole.fma(-pole.dot(dir), dir).normalize();
        float cos = Mth.clamp((u * u + dist * dist - l * l) / (2F * u * dist), -1F, 1F), sin = Mth.sqrt(1F - cos * cos);
        elbow.set(dir).mul(cos * u).fma(sin * u, pole);           // 肩から見た肘
        dir.mul(dist).sub(elbow, v);                              // 前腕
        // 上腕の軸: +Y=肩へ向かう方向、+X=曲げ軸（前腕が -Z 側へ折れる）
        elbow.normalize(up).negate();
        v.normalize();
        fwd.set(v).fma(-v.dot(up), up);
        if (fwd.lengthSquared() < 1.0e-5F) chest.transform(fwd.set(0, 0, -1)).fma(-fwd.dot(up), up);
        fwd.normalize();                                          // = 局所の -Z
        up.cross(fwd.negate(axis), axis);                         // X = Y × Z
        m3.set(axis.x, axis.y, axis.z, up.x, up.y, up.z, -fwd.x, -fwd.y, -fwd.z);
        Quaternionf arm = m3.getNormalizedRotation(q);
        float bend = (float) Math.acos(Mth.clamp(-v.dot(up), -1F, 1F));

        // 局所値へ戻して、元の腕の動きと混ぜる
        Quaternionf local = chest.conjugate(new Quaternionf()).mul(arm);
        rot[a].slerp(local, w);
        // 腕は中心線の付け根を軸に回す（支点は1px内側にある）
        float off = (slim ? 0.5F : 1F) * side;
        v.set(-off, pivotY - 22F, 0F);
        arm.transform(v).add(shoulder).sub(wpos[Rig.CHEST]);
        chest.transformInverse(v).sub(side * 5F, pivotY - 18F, 0F);
        pos[a].lerp(v, w);
        rot[f].slerp(new Quaternionf().rotationX(bend), w);
        stretch[h] = 1F + (s - 1F) * w;
        fk(a);
        // 肘と手首は伸びに合わせて動く
        v.set(off, (18F - pivotY) - (22F - 18F) * (stretch[h] - 1F), 0F);
        wrot[a].transform(v, wpos[f]).add(wpos[a]);
        wrot[a].mul(rot[f], wrot[f]);
        wrot[f].transform(v.set(0, -Rig.LOWER * stretch[h], 0), wpos[hand]).add(wpos[f]);
        // 手首の向きは目標そのもの（胸に付いた向き）
        chest.mul(ikRot[h], q);
        wrot[f].conjugate(local).mul(q);
        rot[hand].slerp(local, w);
        wrot[f].mul(rot[hand], wrot[hand]);
        fk(item);
    }
}
