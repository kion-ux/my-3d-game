package dev.kiso.ninkai.client.anim.rig;

import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 2本骨の腕。肩・目標・望ましい肘から、肩のずれ・肘・伸び・上腕の向きを求める。プレイヤーと自作モデルが同じ計算を使う。
 * 座標系は呼ぶ側のまま（{@link #pole} と {@link #lean} は胸の向きに合わせて回してから渡す）。
 */
public final class ArmIk {
    // ---- 入力
    /** 腕の中心線の付け根 / 腕の先が届くべき点 / 前腕が望みの向きに沿った時の肘 */
    public final Vector3f shoulder = new Vector3f(), target = new Vector3f(), wish = new Vector3f();
    /** 何も望まない時に肘が逃げる向き / 届かない時に肩を出す向き */
    public final Vector3f pole = new Vector3f(), lean = new Vector3f();
    /** 上腕と前腕の長さ */
    public float upper, fore;
    /** 肘を {@link #wish} へ寄せる強さ 0..1 */
    public float aim;
    /** 上腕を伸ばしてよい上限の倍率、肩を出してよい上限(px) */
    public float maxStretch = 1.4F, maxShift = 2.5F;

    // ---- 結果
    /** 前へ出した後の肩 / 肘 / 前腕の向き（単位ベクトル） */
    public final Vector3f base = new Vector3f(), elbow = new Vector3f(), dir = new Vector3f();
    /** 上腕の向き（-Y=肘へ、+X=曲げ軸） */
    public final Quaternionf arm = new Quaternionf();
    /** 肘の曲げ(ラジアン)と、伸ばした後の長さ */
    public float bend, upperLen, foreLen;

    private final Vector3f to = new Vector3f(), v = new Vector3f(), side = new Vector3f(), x = new Vector3f(), y = new Vector3f(), z = new Vector3f();
    private final Matrix3f basis = new Matrix3f();

    public void solve() {
        base.set(shoulder);
        target.sub(base, to);
        float full = upper + fore, dist = Math.max(to.length(), 1.0e-3F);
        // 届かない分は肩を前・内へ出す
        float lack = Math.max(Mth.clamp(dist - full * 0.93F, 0F, maxShift), Mth.clamp(wish.distance(base) - upper * 1.1F, 0F, maxShift) * aim);
        if (lack > 0F) {
            to.div(dist, v);
            if (aim > 0F) v.lerp(wish.sub(base, side).normalize(), aim * 0.7F);
            base.add(v.lerp(lean, 0.45F).normalize(lack));
            target.sub(base, to);
            dist = Math.max(to.length(), 1.0e-3F);
        }
        float s = Mth.clamp(dist / (full * 0.985F), 1F, 1.25F);
        upperLen = Mth.lerp(aim, upper * s, Mth.clamp(wish.distance(base), upper * 0.85F, upper * maxStretch));
        foreLen = fore * s;
        to.div(dist);
        dist = Mth.clamp(dist, Math.abs(upperLen - foreLen) + 0.05F, (upperLen + foreLen) * 0.9995F);
        // 肘の張り出す向き。望みの肘があれば、そちら側へ
        side.set(pole).fma(-pole.dot(to), to).normalize();
        wish.sub(base, v).fma(-v.dot(to), to);
        if (aim > 0F && v.lengthSquared() > 1.0e-4F) side.lerp(v.normalize(), aim * 0.9F).normalize();
        float cos = Mth.clamp((upperLen * upperLen + dist * dist - foreLen * foreLen) / (2F * upperLen * dist), -1F, 1F), sin = Mth.sqrt(1F - cos * cos);
        to.mul(cos * upperLen, v).fma(sin * upperLen, side);     // 肩から見た肘
        base.add(v, elbow);
        dir.set(to).mul(dist).sub(v).normalize();
        // 上腕の軸: +Y=肩へ、+X=曲げ軸（前腕は局所の -Z 側へ折れる）
        v.normalize(y).negate();
        z.set(dir).fma(-dir.dot(y), y);
        if (z.lengthSquared() < 1.0e-5F) z.set(lean).fma(-lean.dot(y), y);
        z.normalize().negate();
        y.cross(z, x);
        basis.set(x, y, z).getNormalizedRotation(arm);
        bend = (float) Math.acos(Mth.clamp(-dir.dot(y), -1F, 1F));
    }
}
