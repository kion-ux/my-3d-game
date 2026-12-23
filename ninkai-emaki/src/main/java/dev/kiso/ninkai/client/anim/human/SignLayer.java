package dev.kiso.ninkai.client.anim.human;

import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.clip.HandShape;
import dev.kiso.ninkai.client.anim.clip.SignPose;
import dev.kiso.ninkai.jutsu.HandSign;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 印を結ぶ両手。印が替わると、いまの手の形から次の印へ「少し離れて→合わさって→わずかに弾む」。座標は印アンカー基準で、一人称・三人称が同じ値を使う。
 */
public final class SignLayer {
    /** [右,左] いまの手首の位置・向き・指 */
    public final Vector3f[] pos = {new Vector3f(3, 0, 0), new Vector3f(-3, 0, 0)};
    public final Quaternionf[] rot = {new Quaternionf(), new Quaternionf()};
    public final float[][] shape = {HandShape.RELAXED.v.clone(), HandShape.RELAXED.v.clone()};
    /** 印を結んでいる度合い 0..1 */
    public float weight;
    /** 手が合わさった瞬間に1、すぐ0へ。発光や揺れに使う */
    public float impact;

    private final Vector3f[] fromPos = {new Vector3f(), new Vector3f()}, goalPos = {new Vector3f(), new Vector3f()};
    private final Quaternionf[] fromRot = {new Quaternionf(), new Quaternionf()}, goalRot = {new Quaternionf(), new Quaternionf()};
    private final float[][] fromShape = {new float[20], new float[20]}, goalShape = {new float[20], new float[20]};
    @Nullable private HandSign sign;
    private long key = Long.MIN_VALUE;
    private double start, since, released = Double.NEGATIVE_INFINITY;
    private float duration = 2F;
    private boolean on;

    @Nullable
    public HandSign sign() {
        return on ? sign : null;
    }

    public boolean on() {
        return on;
    }

    /** @param key 詠唱番号と印の番号から作った値。同じ印が続いても、変われば結び直す */
    public void show(HandSign next, long key, float ticksPerSign, boolean mirror, double now) {
        if (on && key == this.key) return;
        SignPose p = ClipLibrary.sign(next);
        if (p == null) return;
        update(now);
        boolean fresh = weight < 0.05F;
        if (!on) since = now - weight * fadeIn();
        on = true;
        this.key = key;
        sign = next;
        start = now;
        duration = Mth.clamp(ticksPerSign * 0.45F, 0.6F, 2.2F);
        for (int h = 0; h < 2; h++) {
            int src = mirror ? 1 - h : h;
            Vector3f e = src == 0 ? p.rotRight() : p.rotLeft();
            goalPos[h].set(src == 0 ? p.posRight() : p.posLeft());
            euler(e, goalRot[h]);
            if (mirror) {
                goalPos[h].x *= -1F;
                mirror(goalRot[h]);
            }
            System.arraycopy(ClipLibrary.shape(src == 0 ? p.shapeRight() : p.shapeLeft()).v, 0, goalShape[h], 0, 20);
            if (fresh) {
                // 初めの印: 開いた手を下・外から持ってきて合わせる
                float side = h == 0 ? 1F : -1F;
                fromPos[h].set(goalPos[h]).add(side * 1.8F, -1.6F, 0.8F);
                fromRot[h].set(goalRot[h]).rotateZ(side * -0.35F);
                HandShape.RELAXED.copy(fromShape[h]);
            } else {
                fromPos[h].set(pos[h]);
                fromRot[h].set(rot[h]);
                System.arraycopy(shape[h], 0, fromShape[h], 0, 20);
            }
        }
    }

    public void release(double now) {
        if (!on) return;
        update(now);
        released = now - (1F - weight) * 4F;
        on = false;
    }

    private float fadeIn() {
        return Math.min(2.4F, duration + 0.6F);
    }

    public void update(double now) {
        weight = on ? smooth((float) (now - since) / fadeIn()) : smooth(1F - (float) (now - released) / 4F);
        if (weight <= 0F) {
            impact = 0F;
            return;
        }
        float x = Math.max(0F, (float) (now - start)), u = Mth.clamp(x / duration, 0F, 1F);
        float inv = 1F - u, e = 1F - inv * inv * inv, arc = Mth.sin(u * Mth.PI) * (1F - u * 0.4F);
        // 合わさった後の弾み
        float after = Math.max(0F, x - duration), ring = u < 1F ? 0F : (float) Math.exp(-after * 0.95F) * Mth.sin(after * 1.9F);
        impact = u < 1F ? 0F : (float) Math.exp(-after * 0.75F);
        for (int h = 0; h < 2; h++) {
            float side = h == 0 ? 1F : -1F;
            pos[h].set(fromPos[h]).lerp(goalPos[h], e).add(side * (arc * 0.75F + ring * 0.10F), arc * 0.25F + ring * 0.28F, -ring * 0.22F);
            rot[h].set(fromRot[h]).slerp(goalRot[h], e);
            for (int i = 0; i < 20; i++) shape[h][i] = Mth.lerp(e, fromShape[h][i], goalShape[h][i]) * (1F - arc * 0.18F);
        }
    }

    static float smooth(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    public static Quaternionf euler(Vector3f deg, Quaternionf out) {
        return out.rotationZYX(deg.z * Mth.DEG_TO_RAD, deg.y * Mth.DEG_TO_RAD, deg.x * Mth.DEG_TO_RAD);
    }

    public static Quaternionf mirror(Quaternionf q) {
        return q.set(q.x, -q.y, -q.z, q.w);
    }
}
