package dev.kiso.ninkai.client.anim.human;

import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.clip.SignPose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.jutsu.HandSign;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 印を結ぶ両腕。印が替わるたびに「腕を解く → 捻りながら次の組み方へ → 打ち合わせる → 弾んで止まる」。
 * 座標は印アンカー基準で、一人称・三人称・NPC が同じ値を使う。
 */
public final class SignLayer {
    /** [右,左] いまの手首の位置と、腕の向き（-Y が腕の先） */
    public final Vector3f[] pos = {new Vector3f(3, 0, 0), new Vector3f(-3, 0, 0)};
    public final Quaternionf[] rot = {new Quaternionf(), new Quaternionf()};
    /** 印を結んでいる度合い 0..1 */
    public float weight;
    /** 両腕が合わさった瞬間に1、すぐ0へ。発光や揺れに使う */
    public float impact;
    /** 印ごとの体の切り返し -1..1（右の腕が主の印で +） */
    public float sway;
    /** 解いて動いている度合い 0..1。残像の濃さに使う */
    public float speed;

    private final Vector3f[] fromPos = {new Vector3f(), new Vector3f()}, goalPos = {new Vector3f(), new Vector3f()};
    private final Quaternionf[] fromRot = {new Quaternionf(), new Quaternionf()}, goalRot = {new Quaternionf(), new Quaternionf()};
    /** 解く向き。横だけでなく、上下に重ねる印は上下へ離れる */
    private final Vector3f[] part = {new Vector3f(1, 0, 0), new Vector3f(-1, 0, 0)};
    @Nullable private HandSign sign;
    private long key = Long.MIN_VALUE;
    private double start, since, released = Double.NEGATIVE_INFINITY;
    private float duration = 2F, open = 2F, fromSway, goalSway, turn = 1F;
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
        duration = Mth.clamp(ticksPerSign * 0.52F, 0.8F, 2.4F);
        open = Mth.lerp((duration - 0.8F) / 1.6F, 1.5F, 2.8F);
        turn = -turn;
        for (int h = 0; h < 2; h++) {
            SignPose.Arm a = (h == 0) != mirror ? p.right() : p.left();
            goalPos[h].set(a.pos());
            goalRot[h].set(a.rot());
            if (mirror) {
                goalPos[h].x *= -1F;
                mirror(goalRot[h]);
            }
        }
        Vector3f r = tip(0, new Vector3f()), l = tip(1, new Vector3f());
        float rise = Mth.clamp((r.y - l.y) / 3F, -1F, 1F);
        fromSway = fresh ? 0F : sway;
        goalSway = Math.abs(rise) > 0.2F ? rise : turn * 0.4F;
        for (int h = 0; h < 2; h++) {
            float side = h == 0 ? 1F : -1F;
            part[h].set(side, side * rise * 0.9F, 0.25F).normalize();
            if (fresh) {
                // 初めの印: 下・外に垂らした腕を振り上げて打ち合わせる
                fromPos[h].set(goalPos[h]).add(side * 4.5F, -6F, 2.5F);
                fromRot[h].set(goalRot[h]).rotateX(-0.6F).rotateZ(side * -0.45F);
            } else {
                fromPos[h].set(pos[h]);
                fromRot[h].set(rot[h]);
            }
        }
    }

    private Vector3f tip(int h, Vector3f out) {
        return goalRot[h].transform(out.set(0F, -Rig.HAND, 0F)).add(goalPos[h]);
    }

    public void release(double now) {
        if (!on) return;
        update(now);
        released = now - (1F - weight) * 4F;
        on = false;
    }

    private float fadeIn() {
        return Math.min(1.6F, duration);
    }

    public void update(double now) {
        weight = on ? smooth((float) (now - since) / fadeIn()) : smooth(1F - (float) (now - released) / 4F);
        if (weight <= 0F) {
            impact = speed = 0F;
            return;
        }
        float x = Math.max(0F, (float) (now - start)), u = Mth.clamp(x / duration, 0F, 1F);
        // 位置は先に着き、開いた分が最後に一気に閉じる（u=1 で当たる）
        float inv = 1F - u, e = 1F - inv * inv * (1F - u * 0.4F), arc = Mth.sin(u * Mth.PI) * (0.8F + 0.2F * u);
        float after = Math.max(0F, x - duration), ring = u < 1F ? 0F : (float) Math.exp(-after * 0.8F) * Mth.sin(after * 2.1F);
        impact = u < 1F ? 0F : (float) Math.exp(-after * 0.7F);
        speed = arc;
        sway = Mth.lerp(e, fromSway, goalSway);
        // 組んだ後も息づく
        float idle = Mth.sin((float) ((now * 0.35) % (Math.PI * 2))) * 0.10F * Math.min(1F, after * 0.25F);
        for (int h = 0; h < 2; h++) {
            pos[h].set(fromPos[h]).lerp(goalPos[h], e).fma(arc * open + ring * 0.45F, part[h]).add(0F, arc * 0.5F + ring * 0.25F + idle, -impact * 0.35F);
            rot[h].set(fromRot[h]).slerp(goalRot[h], e).rotateY(arc * turn * (h == 0 ? 0.55F : -0.55F));
        }
    }

    /** 手首の位置。組み方は幅4pxの腕で書いてあるので、幅3pxの腕は内へ寄せて隙間を閉じる */
    public Vector3f wrist(int h, boolean slim, Vector3f out) {
        return out.set(pos[h]).add(slim ? h == 0 ? -0.5F : 0.5F : 0F, 0F, 0F);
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
