package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.clip.HandShape;
import dev.kiso.ninkai.client.anim.clip.SignPose;
import dev.kiso.ninkai.client.anim.clip.Track;
import dev.kiso.ninkai.jutsu.HandSign;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 人型モデルの両手。クリップの ik/hands と印（signs.json）を、2本骨のIKで腕に反映する。胸に付いた「印アンカー」座標は FORMATS §2 のとおり。
 * 指の骨は {@code index_1_r} … {@code pinky_3_l} {@code thumb_1_r} の名前なら動く（無ければ手首まで）。
 */
public final class NkHumanoidPose {
    /** 片手の状態。side: +1=右 / -1=左 */
    private static final class Arm {
        final int arm, forearm, hand;
        final float side;
        final int[] fingers = new int[15];
        final boolean hasFingers;
        final Vector3f pos = new Vector3f();
        final Quaternionf rot = new Quaternionf();
        float weight;
        final float[] shape = HandShape.RELAXED.v.clone();
        float shapeWeight;

        Arm(NkModel m, String suffix, float side) {
            this.arm = m.boneIndex("arm" + suffix);
            this.forearm = m.boneIndex("forearm" + suffix);
            this.hand = m.boneIndex("hand" + suffix);
            this.side = side;
            boolean any = false;
            for (int f = 0; f < 5; f++) {
                for (int j = 0; j < 3; j++) {
                    fingers[f * 3 + j] = m.boneIndex(HandShape.FINGERS[f] + "_" + (j + 1) + suffix);
                    any |= fingers[f * 3 + j] >= 0;
                }
            }
            this.hasFingers = any;
        }
    }

    private static final float ANCHOR_Y = 18.5F, ANCHOR_Z = -8F;

    private final Arm right, left;
    private final int chest;
    private final Vector3f v = new Vector3f(), anchor = new Vector3f(), target = new Vector3f(), shoulder = new Vector3f(), elbow = new Vector3f(), dir = new Vector3f(),
        pole = new Vector3f(), up = new Vector3f(), fore = new Vector3f(), axisX = new Vector3f(), axisZ = new Vector3f();
    private final Quaternionf q = new Quaternionf(), chestQ = new Quaternionf(), parentQ = new Quaternionf(), armQ = new Quaternionf();
    private final Matrix3f basis = new Matrix3f();

    // 印
    @Nullable private HandSign sign;
    private float signWeight, signBlend = 1F, signTicks = 2.5F;
    private final Vector3f[] signPos = {new Vector3f(), new Vector3f()}, fromPos = {new Vector3f(), new Vector3f()};
    private final Quaternionf[] signRot = {new Quaternionf(), new Quaternionf()}, fromRot = {new Quaternionf(), new Quaternionf()};
    private final float[][] signShape = {HandShape.RELAXED.v.clone(), HandShape.RELAXED.v.clone()}, fromShape = {HandShape.RELAXED.v.clone(), HandShape.RELAXED.v.clone()};

    private NkHumanoidPose(NkModel m, Arm right, Arm left, int chest) {
        this.right = right;
        this.left = left;
        this.chest = chest;
    }

    @Nullable
    static NkHumanoidPose create(NkModel m, @Nullable NkHumanoidPose old) {
        Arm r = new Arm(m, "_r", 1F), l = new Arm(m, "_l", -1F);
        int chest = m.boneIndex("chest");
        if (chest < 0 || r.hand < 0 || r.forearm < 0 || r.arm < 0 || l.hand < 0 || l.forearm < 0 || l.arm < 0) return null;
        NkHumanoidPose h = new NkHumanoidPose(m, r, l, chest);
        if (old != null) h.sign(old.sign);
        return h;
    }

    /** 印を結ぶ（null=解く）。次の印へは指をほどきながら滑らかに移る */
    public void sign(@Nullable HandSign next) {
        sign(next, 2.5F);
    }

    /** @param ticks 前の印から移るのにかける時間 */
    public void sign(@Nullable HandSign next, float ticks) {
        if (next == sign) return;
        SignPose p = next == null ? null : ClipLibrary.sign(next);
        sign = p == null ? null : next;
        if (p == null) return;
        signTicks = Math.max(ticks, 0.1F);
        for (int s = 0; s < 2; s++) {
            Vector3f pos = s == 0 ? p.posRight() : p.posLeft(), rot = s == 0 ? p.rotRight() : p.rotLeft();
            Quaternionf goal = NkModel.euler(rot.x, rot.y, rot.z, new Quaternionf());
            float[] shape = ClipLibrary.shape(s == 0 ? p.shapeRight() : p.shapeLeft()).v;
            boolean fresh = signWeight < 0.01F;
            fromPos[s].set(fresh ? pos : signPos[s]);
            fromRot[s].set(fresh ? goal : signRot[s]);
            System.arraycopy(fresh ? shape : signShape[s], 0, fromShape[s], 0, 20);
            goalPos[s].set(pos);
            goalRot[s].set(goal);
            goalShape[s] = shape;
        }
        signBlend = signWeight < 0.01F ? 1F : 0F;
    }

    private final Vector3f[] goalPos = {new Vector3f(), new Vector3f()};
    private final Quaternionf[] goalRot = {new Quaternionf(), new Quaternionf()};
    private final float[][] goalShape = {HandShape.RELAXED.v, HandShape.RELAXED.v};

    void advance(float dt) {
        signWeight = Mth.clamp(signWeight + (sign != null ? dt / 2F : -dt / 5F), 0F, 1F);
        if (signWeight <= 0F) return;
        signBlend = Math.min(1F, signBlend + dt / signTicks);
        float t = signBlend * signBlend * (3F - 2F * signBlend), open = Mth.sin(signBlend * Mth.PI);
        for (int s = 0; s < 2; s++) {
            fromPos[s].lerp(goalPos[s], t, signPos[s]);
            signPos[s].x += (s == 0 ? 1F : -1F) * open * 0.9F; // 途中で手を少し離し、指がすり抜けて見えないようにする
            fromRot[s].slerp(goalRot[s], t, signRot[s]);
            for (int i = 0; i < 20; i++) signShape[s][i] = Mth.lerp(t, fromShape[s][i], goalShape[s][i]);
        }
    }

    /** 再生中のクリップの ik / hands を集める */
    void applyClips(NkModelInstance model, List<NkAnimator.Playing> actions) {
        for (Arm a : new Arm[] {right, left}) {
            a.weight = 0F;
            a.shapeWeight = 0F;
        }
        for (NkAnimator.Playing p : actions) {
            float w = Mth.clamp(p.weight, 0F, 1F);
            if (w <= 0F) continue;
            float t = p.clip.localTime(p.time);
            clip(right, p.clip.handRight, p.clip.fingersRight, t, w);
            clip(left, p.clip.handLeft, p.clip.fingersLeft, t, w);
        }
        if (signWeight > 0F) {
            float w = signWeight * signWeight * (3F - 2F * signWeight);
            for (int s = 0; s < 2; s++) {
                Arm a = s == 0 ? right : left;
                float k = a.weight < 0.01F ? 1F : w;
                a.pos.lerp(signPos[s], k);
                a.rot.slerp(signRot[s], k);
                a.weight = Mth.lerp(w, a.weight, 1F);
                float ks = a.shapeWeight < 0.01F ? 1F : w;
                for (int i = 0; i < 20; i++) a.shape[i] = Mth.lerp(ks, a.shape[i], signShape[s][i]);
                a.shapeWeight = Mth.lerp(w, a.shapeWeight, 1F);
            }
        }
    }

    private void clip(Arm a, @Nullable Clip.Hand hand, @Nullable Clip.Fingers fingers, float t, float w) {
        if (hand != null) {
            float goal = sample(hand.weight(), t, 1F);
            float k = a.weight < 0.01F ? 1F : w;
            if (hand.pos() != null) a.pos.lerp(hand.pos().sample(t, v), k);
            if (hand.rot() != null) {
                hand.rot().sample(t, v);
                a.rot.slerp(NkModel.euler(v.x, v.y, v.z, q), k);
            }
            a.weight = Mth.lerp(w, a.weight, goal);
        }
        if (fingers != null && a.hasFingers) {
            float k = a.shapeWeight < 0.01F ? 1F : w;
            int hi = 0;
            while (hi < fingers.times().length - 1 && fingers.times()[hi] < t) hi++;
            int lo = Math.max(0, hi - 1);
            float span = fingers.times()[hi] - fingers.times()[lo], x = span <= 0F ? 1F : fingers.eases()[hi].apply((t - fingers.times()[lo]) / span);
            float[] from = ClipLibrary.shape(fingers.poses()[lo]).v, to = ClipLibrary.shape(fingers.poses()[hi]).v;
            for (int i = 0; i < 20; i++) a.shape[i] = Mth.lerp(k, a.shape[i], Mth.lerp(x, from[i], to[i]));
            a.shapeWeight = Mth.lerp(w, a.shapeWeight, 1F);
        }
    }

    private float sample(@Nullable Track track, float t, float fallback) {
        return track == null ? fallback : track.sample(t, v).x;
    }

    void applyHands(NkModelInstance model) {
        if (right.weight > 0.01F || left.weight > 0.01F) {
            model.computeGlobals();
            model.globalRotation(chest, chestQ);
            NkModel.Bone c = model.model().bones[chest];
            model.globalPoint(chest, -c.px, ANCHOR_Y - c.py, ANCHOR_Z - c.pz, anchor);
            solve(model, right);
            solve(model, left);
        }
        fingers(model, right);
        fingers(model, left);
    }

    /** 手首を目標へ届かせる。肘は外側の下へ逃がし、足りない分は肩を出し、最後に腕を伸ばす */
    private void solve(NkModelInstance m, Arm a) {
        float w = a.weight;
        if (w <= 0.01F) return;
        NkModel.Bone arm = m.model().bones[a.arm], forearm = m.model().bones[a.forearm], hand = m.model().bones[a.hand];
        float upper = Math.abs(forearm.oy), lower = Math.abs(hand.oy), reach = upper + lower;
        chestQ.transform(a.pos, target).add(anchor);
        m.globalPoint(a.arm, 0, 0, 0, shoulder);
        m.globalRotation(arm.parent, parentQ);
        m.globalRotation(a.arm, armQ);
        armQ.transform(axisX.set(1, 0, 0));

        // 腕の中心線は支点から横にずれている。ずれは腕の向きで変わるので数回で合わせる
        float stretch = 1F;
        up.set(shoulder);
        Vector3f base = fore; // 作業用に借りる
        float shift = 0F;
        for (int pass = 0; pass < 4; pass++) {
            base.set(up).fma(forearm.ox, axisX);
            dir.set(target).sub(base);
            float d = dir.length();
            if (d < 1e-3F) return;
            if (pass == 1 && d > reach) { // 肩を出す
                shift = Math.min(2.5F, d - reach);
                up.fma(shift / d, dir);
                base.set(up).fma(forearm.ox, axisX);
                dir.set(target).sub(base);
                d = dir.length();
            }
            dir.div(d);
            stretch = d > reach ? Math.min(1.25F, d / reach) : 1F;
            float la = upper * stretch, lb = lower * stretch, len = Math.min(d, (la + lb) * 0.9999F);
            float cos = Mth.clamp((la * la + len * len - lb * lb) / (2F * la * len), -1F, 1F), sin = (float) Math.sqrt(1F - cos * cos);
            chestQ.transform(pole.set(a.side * 0.75F, -1F, 0.35F));
            pole.fma(-pole.dot(dir), dir);
            if (pole.lengthSquared() < 1e-6F) pole.set(axisX);
            pole.normalize();
            elbow.set(base).fma(cos * la, dir).fma(sin * la, pole);
            // 腕の局所: -Y=肘へ、+Z=肘の張り出し側（前腕は +X 回りに -Z 側へ曲がる）
            axisZ.set(pole);
            Vector3f y = v.set(base).sub(elbow).normalize();
            axisZ.fma(-axisZ.dot(y), y).normalize();
            y.cross(axisZ, axisX).normalize();
            basis.set(axisX, y, axisZ);
        }
        basis.getNormalizedRotation(armQ);
        parentQ.conjugate(q).mul(armQ);
        m.rot[a.arm].slerp(q, w);
        if (shift > 0F) {
            up.sub(shoulder);
            parentQ.conjugate(q).transform(up);
            m.pos[a.arm].fma(w, up);
        }
        // 肘の角度
        dir.set(target).sub(elbow).normalize();
        armQ.conjugate(q).transform(dir);
        float bend = (float) Math.atan2(-dir.z, -dir.y);
        q.rotationX(Math.max(0F, bend));
        m.rot[a.forearm].slerp(q, w);
        if (stretch > 1F) {
            float s = Mth.lerp(w, 1F, stretch);
            m.scl[a.arm].y *= s;
            m.scl[a.hand].y /= s;
        }
        // 手首の向き
        m.globalRotation(a.forearm, armQ);
        chestQ.mul(a.rot, parentQ);
        armQ.conjugate(q).mul(parentQ);
        m.rot[a.hand].slerp(q, w);
    }

    private void fingers(NkModelInstance m, Arm a) {
        if (!a.hasFingers || a.shapeWeight <= 0.01F) return;
        for (int f = 0; f < 5; f++) {
            for (int j = 0; j < 3; j++) {
                int i = a.fingers[f * 3 + j];
                if (i < 0) continue;
                NkModel.Bone b = m.model().bones[i];
                float curl = a.shape[f * 4 + j], extra = j == 0 ? a.shape[f * 4 + 3] : 0F;
                // 手の局所: 指は -Y、親指側は -Z、掌は右手 -X / 左手 +X
                if (f == 0) NkModel.euler(b.rx + (j == 2 ? 0F : curl) * -0.35F, b.ry + a.side * extra, b.rz - a.side * (j == 2 ? 0F : curl), q);
                else NkModel.euler(b.rx + extra, b.ry, b.rz - a.side * curl, q);
                m.rot[i].slerp(q, a.shapeWeight);
            }
        }
    }
}
