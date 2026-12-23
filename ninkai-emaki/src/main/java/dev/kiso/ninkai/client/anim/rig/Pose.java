package dev.kiso.ninkai.client.anim.rig;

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
    /** 手首の目標（印アンカー座標）と効き */
    public final Vector3f[] ikPos = {new Vector3f(), new Vector3f()};
    public final Quaternionf[] ikRot = {new Quaternionf(), new Quaternionf()};
    public final float[] ikWeight = new float[2];
    /** 0=手首の位置だけを合わせる（肘は下へ逃げる）。1=前腕を目標の向きに沿わせ、腕の先の面をぴたりと合わせる（印） */
    public final float[] ikAim = new float[2];
    /** 上腕と前腕の伸び（1=そのまま） */
    public final float[] upper = {1F, 1F}, lower = {1F, 1F};
    /** 視線。頭の向きは「骨の回転 × 視線」 */
    public final Quaternionf look = new Quaternionf();
    public boolean slim;

    private static final Quaternionf IDENTITY = new Quaternionf();
    private final ArmIk ik = new ArmIk();
    private final Quaternionf q = new Quaternionf(), local = new Quaternionf();
    private final Vector3f v = new Vector3f();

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
            ikWeight[h] = ikAim[h] = 0F;
            upper[h] = lower[h] = 1F;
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
            ikPos[h].set(o.ikPos[h]);
            ikRot[h].set(o.ikRot[h]);
            ikWeight[h] = o.ikWeight[h];
            ikAim[h] = o.ikAim[h];
            upper[h] = o.upper[h];
            lower[h] = o.lower[h];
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
        float side = h == 0 ? 1F : -1F, w = Mth.clamp(ikWeight[h], 0F, 1F), aim = Mth.clamp(ikAim[h], 0F, 1F);
        int a = h == 0 ? Rig.ARM_R : Rig.ARM_L, f = a + 1, hand = a + 2, item = a + 3;
        Quaternionf chest = wrot[Rig.CHEST];
        float pivotY = Rig.pivot(a, slim)[1];
        ik.upper = Rig.UPPER;
        ik.fore = Rig.LOWER + Rig.HAND * aim;
        ik.aim = aim;
        ikRot[h].transform(v.set(0F, -Rig.HAND * aim, 0F)).add(ikPos[h]);
        anchor(v, ik.target);
        ikRot[h].transform(ik.wish.set(0F, ik.fore, 0F));
        chest.transform(ik.wish).add(ik.target);
        chest.transform(ik.shoulder.set(side * (slim ? 5.5F : 6F), 22F - 18F, 0F)).add(wpos[Rig.CHEST]);
        chest.transform(ik.pole.set(side * 0.75F, -1F, 0.25F));
        chest.transform(ik.lean.set(-side * 0.55F, 0.05F, -0.83F));
        ik.solve();

        // 局所値へ戻して、元の腕の動きと混ぜる
        chest.conjugate(q).mul(ik.arm);
        rot[a].slerp(q, w);
        // 腕は中心線の付け根を軸に回す（支点は1px内側にある）
        float off = (slim ? 0.5F : 1F) * side;
        ik.arm.transform(v.set(-off, pivotY - 22F, 0F)).add(ik.base).sub(wpos[Rig.CHEST]);
        chest.transformInverse(v).sub(side * 5F, pivotY - 18F, 0F);
        pos[a].lerp(v, w);
        rot[f].slerp(q.rotationX(ik.bend), w);
        upper[h] = Mth.lerp(w, 1F, ik.upperLen / ik.upper);
        lower[h] = Mth.lerp(w, 1F, ik.foreLen / ik.fore);
        fk(a);
        // 肘と手首は伸びに合わせて動く
        v.set(off, (18F - pivotY) - Rig.UPPER * (upper[h] - 1F), 0F);
        wrot[a].transform(v, wpos[f]).add(wpos[a]);
        wrot[a].mul(rot[f], wrot[f]);
        wrot[f].transform(v.set(0, -Rig.LOWER * lower[h], 0), wpos[hand]).add(wpos[f]);
        // 持ち物の向き: 目標そのもの（胸に付いた向き）。印では腕とまっすぐ
        chest.mul(ikRot[h], q);
        wrot[f].conjugate(local).mul(q).slerp(IDENTITY, aim);
        rot[hand].slerp(local, w);
        wrot[f].mul(rot[hand], wrot[hand]);
        fk(item);
    }

    /** 腕の先の面の中心（モデル空間）。バニラの腕は手首で曲がらないので、前腕の延長にある */
    public Vector3f tip(int h, Vector3f out) {
        int f = h == 0 ? Rig.FOREARM_R : Rig.FOREARM_L;
        return wrot[f].transform(out.set(0F, -Rig.HAND * lower[h], 0F)).add(wpos[f + 1]);
    }
}
