package dev.shirushi.engine.model;

import dev.shirushi.engine.math.MathX;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 腕や脚の箱を関節で滑らかに曲げる変形。上半分は動かず、下半分が rot だけ回る。
 * 肘・膝・腰すべてに使う。Minecraftの ModelPart にも同じ式を当てる。
 */
public final class LimbBend {
    public final Vector3f pivot = new Vector3f();
    public final Quaternionf rot = new Quaternionf();
    /** 曲がる帯の半分の長さ[px]。太さの半分が目安。 */
    public float half = 2f;
    private final Quaternionf q = new Quaternionf();
    private static final Quaternionf ID = new Quaternionf();
    private float stretch = 1f;
    private final Vector3f axis = new Vector3f(1, 0, 0);

    /** rot を設定したら一度呼ぶ。 */
    public LimbBend prepare() {
        float s = (float) Math.sqrt(rot.x * rot.x + rot.y * rot.y + rot.z * rot.z);
        float ang = 2f * (float) Math.atan2(s, Math.abs(rot.w));
        if (s > 1e-5f) axis.set(rot.x, rot.y, rot.z).div(s); else axis.set(1, 0, 0);
        // 折れ目の断面を太らせて、曲げても細くならないようにする
        stretch = 1f / Math.max(0.62f, MathX.cos(Math.min(ang, 2.2f) * 0.5f));
        return this;
    }

    public boolean straight() { return Math.abs(rot.w) > 0.99995f; }

    /** 分割すべき高さ。上から下へ。 */
    public float[] rings() { return new float[]{pivot.y + half, pivot.y + half * 0.5f, pivot.y, pivot.y - half * 0.5f, pivot.y - half}; }

    /** p（模型座標）を変形する。n があれば法線も回す。 */
    public void apply(Vector3f p, Vector3f n) {
        float w = MathX.sat((pivot.y + half - p.y) / (2 * half));
        if (w <= 0) return;
        ID.slerp(rot, w, q);
        p.sub(pivot);
        if (w < 1) {
            float k = 1f + (stretch - 1f) * (1f - Math.abs(w * 2f - 1f));
            // 曲げ軸に垂直で、骨の軸(y)にも垂直な向きだけを伸ばす
            float py = p.y, a = p.x * axis.x + p.z * axis.z;
            float ax = axis.x * a, az = axis.z * a;
            p.set(ax + (p.x - ax) * k, py, az + (p.z - az) * k);
        }
        q.transform(p).add(pivot);
        if (n != null) q.transform(n);
    }
}
