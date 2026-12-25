package dev.kiso.ninkai.client.anim.rig;

import net.minecraft.util.Mth;
import org.joml.Matrix3f;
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
    /** 腿とすねの伸び（1=そのまま） */
    public final float[] thigh = {1F, 1F}, shin = {1F, 1F};
    /** 視線。頭の向きは「骨の回転 × 視線」 */
    public final Quaternionf look = new Quaternionf();
    /** 手の得物を、握りから先の側へ送る長さ(px)。{@link dev.kiso.ninkai.client.anim.human.Wield#slide} */
    public float slide;
    /** 手の得物の見かけの大きさ（握りを中心に）。1=そのまま */
    public float swell = 1F;
    public net.minecraft.world.entity.HumanoidArm lead = net.minecraft.world.entity.HumanoidArm.RIGHT;
    public boolean slim;
    /** 足首で曲がらない（すねと足がひと続きの模型） */
    public boolean stiffFeet;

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
        slide = 0F;
        swell = 1F;
        for (int i = 0; i < Rig.COUNT; i++) {
            rot[i].identity();
            pos[i].zero();
            scl[i].set(1);
        }
        for (int h = 0; h < 2; h++) {
            ikWeight[h] = ikAim[h] = 0F;
            upper[h] = lower[h] = thigh[h] = shin[h] = 1F;
        }
        look.identity();
    }

    public void copy(Pose o) {
        slide = o.slide;
        swell = o.swell;
        lead = o.lead;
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
            thigh[h] = o.thigh[h];
            shin[h] = o.shin[h];
        }
        look.set(o.look);
        slim = o.slim;
        stiffFeet = o.stiffFeet;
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

    /** 腰と脚だけを合成する（クリップの足の位置を知るため） */
    public void solveLegs() {
        fk(Rig.ROOT);
        fk(Rig.HIPS);
        for (int i = Rig.LEG_R; i < Rig.COUNT; i++) fk(i);
    }

    private final Vector3f n = new Vector3f(), f = new Vector3f(), t = new Vector3f();
    private final Matrix3f m = new Matrix3f();

    /**
     * 脚を2本骨IKで解く。{@link #solve} の後に呼ぶ。膝の向きは今の腿の向きから取る。
     *
     * @param ankle 足首の目標（モデル空間）
     * @param foot  足の向き（モデル空間）。すねから limit 度より離れない
     */
    public void leg(int h, Vector3f ankle, Quaternionf foot, float limit) {
        int a = h == 0 ? Rig.LEG_R : Rig.LEG_L, s = a + 1, k = Rig.FOOT_R + h;
        if (stiffFeet) foot.transform(t.set(0F, -Rig.SOLE, 0F)).add(ankle, ankle); // 足首の無い模型: 足の裏までを1本のすねとして解く
        float shinLen = stiffFeet ? Rig.SHIN + Rig.SOLE : Rig.SHIN;
        ankle.sub(wpos[a], n);
        float d = n.length(), reach = (Rig.THIGH + shinLen) * 0.9995F;
        if (d < 1.0e-3F) return;
        n.div(d);
        float stretch = Mth.clamp(d / reach, 1F, 1.1F), up = Rig.THIGH * stretch, lo = shinLen * stretch;
        d = Mth.clamp(d, 2.4F, up + lo - 1.0e-3F);
        // 膝の向き: 腿の前。真上へ蹴り上げた時など、脚と重なる時は足の甲の側から取る
        wrot[a].transform(f.set(0F, 0F, -1F));
        if (Math.abs(f.dot(n)) > 0.98F) wrot[a].transform(f.set(0F, 1F, 0F));
        f.fma(-f.dot(n), n).normalize();
        float cos = Mth.clamp((up * up + d * d - lo * lo) / (2F * up * d), -1F, 1F), sin = Mth.sqrt(1F - cos * cos);
        // 腿: 下向き = n*cos + f*sin
        basis(n, f, cos, sin, wrot[a]);
        wrot[a].transform(wpos[s].set(0F, -up, 0F)).add(wpos[a]);
        ankle.sub(wpos[s], t).normalize();
        float c2 = Mth.clamp(t.dot(n), -1F, 1F), s2 = t.dot(f);
        float len = Mth.sqrt(c2 * c2 + s2 * s2);
        basis(n, f, c2 / len, s2 / len, wrot[s]);
        wrot[s].transform(wpos[k].set(0F, -lo, 0F)).add(wpos[s]);
        // 足首
        wrot[s].conjugate(q).mul(foot, rot[k]);
        clamp(rot[k], stiffFeet ? 0F : limit);
        wrot[s].mul(rot[k], wrot[k]);
        wrot[Rig.HIPS].conjugate(q).mul(wrot[a], rot[a]);
        wrot[a].conjugate(q).mul(wrot[s], rot[s]);
        thigh[h] = shin[h] = stretch;
    }

    /** 下向きが n*cos+f*sin、前向きがその垂直になる回転 */
    private void basis(Vector3f n, Vector3f f, float cos, float sin, Quaternionf out) {
        float yx = -(n.x * cos + f.x * sin), yy = -(n.y * cos + f.y * sin), yz = -(n.z * cos + f.z * sin);
        float zx = -(f.x * cos - n.x * sin), zy = -(f.y * cos - n.y * sin), zz = -(f.z * cos - n.z * sin);
        m.set(yy * zz - yz * zy, yz * zx - yx * zz, yx * zy - yy * zx, yx, yy, yz, zx, zy, zz);
        out.setFromNormalized(m);
    }

    /** 回転の大きさを limit 度までに抑える */
    public static void clamp(Quaternionf r, float limit) {
        if (r.w < 0F) r.set(-r.x, -r.y, -r.z, -r.w);
        float half = (float) Math.acos(Math.min(1F, r.w)), max = limit * Mth.DEG_TO_RAD * 0.5F;
        if (half > max) r.slerp(IDENTITY, 1F - max / half);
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
