package dev.kiso.ninkai.client.cloth;

import dev.kiso.ninkai.client.anim.rig.Rig;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 布が見る「体」。骨に付いた箱の当たり、体の動きから来る風、地面。座標は足元原点・ワールド軸(ブロック) */
public final class ClothBody {
    /** 体の骨の行列(px → この座標)を渡すもの */
    @FunctionalInterface
    public interface Bones {
        boolean bone(String name, Matrix4f out);
    }

    /** 当たりの箱。lo/hi は骨の支点から見た範囲(px)、cost は左右・上下・前後へ押し出す時の嫌がり(px。大きいほど選ばれない) */
    private record Box(int bone, float x0, float y0, float z0, float x1, float y1, float z1, float up, float front) {}

    private static final Box[] BOXES = {
        new Box(Rig.HEAD, -4, 0.5F, -4, 4, 8, 4, 0, 6),
        new Box(Rig.CHEST, -4, -1, -2, 4, 6.2F, 2, 9, 9),
        new Box(Rig.TORSO, -4, -1, -2, 4, 6.5F, 2, 9, 9),
        new Box(Rig.ARM_R, -2, -4.5F, -2, 2, 2, 2, 5, 3), new Box(Rig.FOREARM_R, -2, -6, -2, 2, 0, 2, 5, 3),
        new Box(Rig.ARM_L, -2, -4.5F, -2, 2, 2, 2, 5, 3), new Box(Rig.FOREARM_L, -2, -6, -2, 2, 0, 2, 5, 3),
        new Box(Rig.LEG_R, -2, -6.5F, -2, 2, 0, 2, 9, 6), new Box(Rig.SHIN_R, -2, -6, -2, 2, 0, 2, 9, 6),
        new Box(Rig.LEG_L, -2, -6.5F, -2, 2, 0, 2, 9, 6), new Box(Rig.SHIN_L, -2, -6, -2, 2, 0, 2, 9, 6)};

    private static final int F = 21;
    /** 箱ごとに: 向き3本(単位ベクトル)・中心・半分の大きさ・押し出す費用6面分 */
    private final float[] box = new float[BOXES.length * F];
    private int boxes;

    /** 布から見た風(ブロック/秒)と、体が急に動いた時に後ろへ引かれる力 */
    float airX, airY, airZ, pushX, pushY, pushZ;
    float ground = Float.NEGATIVE_INFINITY;
    /** 当たりの余白(px)。襞と鎧の厚み */
    float margin = 1.1F;
    /** px → ブロックの大きさ */
    float unit = 1F / 16F;

    /** 腰の位置(x, z)と、背の向き(水平)、その確かさ 0..1（宙返りの途中では 0） */
    private float hipX, hipZ, backX, backZ, sure;

    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f();

    /** 今のこまの骨から当たりを作る */
    void shapes(Bones bones, Matrix4f root, float squeeze) {
        boxes = 0;
        sure = 0F;
        for (Box b : BOXES) {
            if (!bones.bone(Rig.NAMES[b.bone], m)) continue;
            root.mul(m, m);
            int i = boxes * F;
            float s = 0F;
            for (int k = 0; k < 3; k++) {
                m.getColumn(k, COL);
                float l = (float) Math.sqrt(COL.x * COL.x + COL.y * COL.y + COL.z * COL.z);
                if (l < 1e-5F) l = 1e-5F;
                box[i + k * 3] = COL.x / l;
                box[i + k * 3 + 1] = COL.y / l;
                box[i + k * 3 + 2] = COL.z / l;
                s = Math.max(s, l);
            }
            m.transformPosition((b.x0 + b.x1) / 2, (b.y0 + b.y1) / 2, (b.z0 + b.z1) / 2, v);
            box[i + 9] = v.x;
            box[i + 10] = v.y;
            box[i + 11] = v.z;
            float g = margin * squeeze;
            box[i + 12] = ((b.x1 - b.x0) / 2 + g) * s;
            box[i + 13] = ((b.y1 - b.y0) / 2 + g * 0.6F) * s;
            box[i + 14] = ((b.z1 - b.z0) / 2 + g) * s;
            box[i + 15] = 0.8F * s;                       // 左右へ
            box[i + 16] = b.up * s;                       // 上下へ
            box[i + 17] = b.front * s;                    // 前へ（背へは 0）
            box[i + 18] = (float) Math.sqrt(box[i + 12] * box[i + 12] + box[i + 13] * box[i + 13] + box[i + 14] * box[i + 14]);
            unit = s;
            if (b.bone == Rig.TORSO) {
                float hx = box[i + 6], hz = box[i + 8], l = (float) Math.sqrt(hx * hx + hz * hz);
                sure = Mth.clamp((l - 0.35F) / 0.35F, 0F, 1F) * Mth.clamp(box[i + 4] * 4F + 1F, 0F, 1F);
                if (l > 1e-3F) {
                    backX = hx / l;
                    backZ = hz / l;
                }
                hipX = box[i + 9] - box[i + 3] * box[i + 13];
                hipZ = box[i + 11] - box[i + 5] * box[i + 13];
            }
            boxes++;
        }
    }

    private static final org.joml.Vector4f COL = new org.joml.Vector4f();

    void collide(float[] p, float[] o, int i) {
        for (int k = 0, e = boxes * F; k < e; k += F) {
            float x = p[i] - box[k + 9], y = p[i + 1] - box[k + 10], z = p[i + 2] - box[k + 11], r = box[k + 18];
            if (x * x + y * y + z * z > r * r) continue;
            float a = x * box[k] + y * box[k + 1] + z * box[k + 2], b = x * box[k + 3] + y * box[k + 4] + z * box[k + 5], c = x * box[k + 6] + y * box[k + 7] + z * box[k + 8];
            float da = box[k + 12] - Math.abs(a), db = box[k + 13] - Math.abs(b), dc = box[k + 14] - Math.abs(c);
            if (da <= 0 || db <= 0 || dc <= 0) continue;
            // 背の側へ抜けるのが一番安い（骨の +Z が背）
            float back = box[k + 14] - c, front = box[k + 14] + c + box[k + 17], sideways = da + box[k + 15], upward = db + box[k + 16];
            float best = Math.min(Math.min(back, front), Math.min(sideways, upward));
            int axis;
            float d;
            if (best == back) {
                axis = 6;
                d = back;
            } else if (best == sideways) {
                axis = 0;
                d = a < 0 ? -da : da;
            } else if (best == upward) {
                axis = 3;
                d = b < 0 ? -db : db;
            } else {
                axis = 6;
                d = -(box[k + 14] + c);
            }
            for (int q = 0; q < 3; q++) {
                p[i + q] += box[k + axis + q] * d;
                o[i + q] += (p[i + q] - o[i + q]) * 0.22F; // 体に擦れて止まる
            }
        }
        if (p[i + 1] < ground) {
            p[i + 1] = ground;
            o[i] += (p[i] - o[i]) * 0.30F;
            o[i + 2] += (p[i + 2] - o[i + 2]) * 0.30F;
        }
    }

    /** 背に掛けた布が、股の間や脇を抜けて体の前へ回らないようにする。@param least 腰からどれだけ後ろに居るか(px) @param k 強さ 0..1 */
    void behind(float[] p, float[] o, int i, float least, float k) {
        float d = (p[i] - hipX) * backX + (p[i + 2] - hipZ) * backZ - least * unit;
        if (d >= 0F || sure <= 0F) return;
        float x = -d * backX * k * sure, z = -d * backZ * k * sure;
        p[i] += x;
        p[i + 2] += z;
        o[i] += x * 0.75F; // 押し返した勢いで跳ねないように
        o[i + 2] += z * 0.75F;
    }

    /**
     * 体の速さと加速を、布から見た風と力に直す。
     *
     * @param v 体の速さ(ブロック/秒) @param a 体の加速 @param w 吹いている風
     */
    void motion(float vx, float vy, float vz, float ax, float ay, float az, float wx, float wy, float wz) {
        float s = (float) Math.sqrt(vx * vx + vy * vy + vz * vz), k = s < 9F ? 1F : (9F + (s - 9F) * 0.38F) / s;
        // 走りの速さでも布が水平に近く流れるよう、向かい風だけ少し強く見積もる
        k *= 1F + 0.42F * Mth.clamp((s - 2.5F) / 3F, 0F, 1F) * Mth.clamp((13F - s) / 5F, 0F, 1F);
        airX = wx - vx * k;
        airY = wy - vy * k;
        airZ = wz - vz * k;
        float g = (float) Math.sqrt(ax * ax + ay * ay + az * az), j = 0.34F * Math.min(1F, 110F / Math.max(g, 1e-3F));
        pushX = -ax * j;
        pushY = Mth.clamp(-ay * j, -30F, 26F);
        pushZ = -az * j;
    }
}
