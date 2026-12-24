package dev.kiso.ninkai.client.anim.human;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * バニラの箱を途中の関節で本当に曲げる。箱の側面を関節の周りで輪切りにし、2次ベジエの中心線に沿って滑らかに並べるので隙間が出ない。
 * 袖・上着・ズボン・防具は {@link ModelPart#copyFrom} でこの値ごと写るため、同じ形に曲がる。
 */
public final class PartBend {
    /** 部品の座標(px, +Y下)での関節の位置。y0 から関節までは upper 倍、関節より下は lower 倍に伸びる */
    public float jx, jy, y0, upper = 1F, lower = 1F;
    /** 関節より上の端をこの長さ(px)だけ上へ引き伸ばす。一人称で、画面の端に腕の切れ目を見せないため */
    public float lift;
    /** 関節より上下それぞれの、曲がる区間の長さ */
    public float above = 1.5F, below = 1.5F;
    /** 0より大きい間は光の重ね塗り: 腕の先ほど濃く、この値(テクセル)だけ模様をずらして描く */
    public float glow;
    /** 関節より下の部分の回転（バニラの軸） */
    public final Quaternionf q = new Quaternionf();
    /** 端の関節（足首・腰の縁）。ey より下が eq だけ、すねや腹からさらに曲がる。NaN なら無し */
    public float ey = Float.NaN, eAbove = 1.6F, eBelow = 1.2F;
    public final Quaternionf eq = new Quaternionf();
    /** 0より大きければ、付け根の断面を tq だけ体の側へ残し、この長さ(px)で自分の向きへ移る（股の隙間を閉じる） */
    public float top;
    public final Quaternionf tq = new Quaternionf();
    private final Quaternionf tmp = new Quaternionf(), end = new Quaternionf();

    /** 輪切りにした箱。1頂点 = x,y,z,u,v,nx,ny,nz */
    public static final class Mesh {
        final float jy, above, below, ey, top;
        final int cubes;
        final float[] v;

        Mesh(float jy, float above, float below, float ey, float top, int cubes, float[] v) {
            this.ey = ey;
            this.top = top;
            this.jy = jy;
            this.above = above;
            this.below = below;
            this.cubes = cubes;
            this.v = v;
        }
    }

    private static final int STEPS = 5;

    public PartBend set(float jx, float jy, float above, float below) {
        this.jx = jx;
        this.jy = jy;
        this.above = above;
        this.below = below;
        this.upper = this.lower = 1F;
        this.y0 = this.lift = this.top = 0F;
        this.ey = Float.NaN;
        return this;
    }

    /** 部品の局所点(px)を曲げた後の位置へ動かし、そこでの向きを rot に返す */
    public void apply(Vector3f p, Quaternionf rot) {
        float at = p.y;
        if (at > ey - eAbove) { // NaN なら常に偽
            joint(p, ey, eAbove, eBelow, eq, end);
            q.transform(p.set(p.x - jx, (p.y - jy) * lower, p.z)).add(jx, y0 + (jy - y0) * upper, 0F);
            q.mul(end, rot);
            return;
        }
        if (at < top) {
            float x = p.x, z = p.z, t = 1F - Mth.clamp(at / top, 0F, 1F);
            rot.identity().slerp(tq, t * t * (3F - 2F * t));
            rot.transform(p.set(x, 0F, z)).add(0F, Math.max(at, 0F) * upper, 0F);
            if (at < 0F) p.add(rot.transform(new Vector3f(0F, at, 0F)));
            return;
        }
        main(p, rot);
    }

    /** 1つの関節で曲げる（伸び無し） */
    private void joint(Vector3f p, float j, float above, float below, Quaternionf q, Quaternionf rot) {
        float x = p.x - jx, y = p.y, z = p.z;
        if (y >= j + below) {
            rot.set(q);
            q.transform(p.set(x, y - j, z)).add(jx, j, 0F);
            return;
        }
        float t = Mth.clamp((y - j + above) / (above + below), 0F, 1F), s = 1F - t;
        rot.identity().slerp(q, t * t * (3F - 2F * t));
        rot.transform(p.set(x, 0F, z));
        float a = below <= 0F ? -above * s : s * s * -above, b = t * t * below;
        p.add(jx + b * 2F * (q.x * q.y - q.w * q.z), j + a + b * (1F - 2F * (q.x * q.x + q.z * q.z)), b * 2F * (q.y * q.z + q.w * q.x));
    }

    private void main(Vector3f p, Quaternionf rot) {
        float y = p.y, j = y0 + (jy - y0) * upper;
        if (y > jy) y = j + (y - jy) * lower;
        else if (y > y0) y = y0 + (y - y0) * upper;
        if (lift > 0F && y < jy) y -= (jy - y) * lift * 0.5F;
        float x = p.x - jx, z = p.z;
        if (y <= j - above) {
            rot.identity();
            p.y = y;
            return;
        }
        if (y >= j + below) {
            rot.set(q);
            q.transform(p.set(x, y - j, z)).add(jx, j, 0);
            return;
        }
        float t = (y - j + above) / (above + below), s = 1F - t;
        rot.identity().slerp(q, Mth.clamp(t * t * (3F - 2F * t), 0F, 1F));
        rot.transform(p.set(x, 0, z));
        // 中心線: 上端(0,-above) → 関節 → 下端 q*(0,below)
        float a = s * s * -above, b = t * t * below;
        p.add(jx + b * 2F * (q.x * q.y - q.w * q.z), j + a + b * (1F - 2F * (q.x * q.x + q.z * q.z)), b * 2F * (q.y * q.z + q.w * q.x));
    }

    /** 骨の子（手に持つ物・刺さった矢）を追従させる */
    public void apply(PoseStack pose, float px, float py, float pz) {
        Vector3f p = new Vector3f(px, py, pz);
        Quaternionf r = new Quaternionf();
        apply(p, r);
        pose.translate(p.x / 16F, p.y / 16F, p.z / 16F);
        pose.mulPose(r);
        pose.translate(-px / 16F, -py / 16F, -pz / 16F);
    }

    public void draw(ModelPart part, List<ModelPart.Cube> cubes, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
        Bendable b = (Bendable) (Object) part;
        int slot = lift > 0F ? 1 : 0; // 一人称と三人称で切る位置が違う。同じ模型を交互に描いても作り直さない
        Mesh m = b.ninkai$mesh(slot);
        if (m == null || m.jy != jy || m.above != above || m.below != below || m.top != top || Float.compare(m.ey, ey) != 0 || m.cubes != cubes.size()) b.ninkai$mesh(slot, m = slice(cubes));
        Matrix4f mat = pose.pose();
        Vector3f p = new Vector3f(), n = new Vector3f();
        float[] v = m.v;
        for (int i = 0; i < v.length; i += 8) {
            apply(p.set(v[i], v[i + 1], v[i + 2]), tmp);
            tmp.transform(n.set(v[i + 5], v[i + 6], v[i + 7]));
            pose.transformNormal(n, n);
            mat.transformPosition(p.div(16F));
            if (glow > 0F) {
                float k = Mth.clamp((v[i + 1] - 0.5F) / 9.5F, 0F, 1F);
                out.addVertex(p.x, p.y, p.z, FastColor.ARGB32.multiply(color, 0xFF000000 | (int) (k * k * 255F) * 0x010101), v[i + 3], v[i + 4] - glow / 64F, overlay, light, n.x, n.y, n.z);
                continue;
            }
            out.addVertex(p.x, p.y, p.z, color, v[i + 3], v[i + 4], overlay, light, n.x, n.y, n.z);
        }
    }

    // ------------------------------------------------------------ 輪切り

    /** 箱を1度だけ素の姿勢で描かせて頂点を集める */
    private static final class Capture implements VertexConsumer {
        final List<float[]> verts = new ArrayList<>();
        float[] cur;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            verts.add(cur = new float[] {x * 16F, y * 16F, z * 16F, 0, 0, 0, 0, 0});
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            cur[3] = u;
            cur[4] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            cur[5] = x;
            cur[6] = y;
            cur[7] = z;
            return this;
        }
    }

    private Mesh slice(List<ModelPart.Cube> cubes) {
        Capture c = new Capture();
        PoseStack.Pose id = new PoseStack().last();
        for (ModelPart.Cube cube : cubes) cube.compile(id, c, 0, 0, -1);
        List<float[]> out = new ArrayList<>();
        boolean e = !Float.isNaN(ey);
        float[] cuts = new float[(STEPS + 1) * (1 + (e ? 1 : 0) + (top > 0F ? 1 : 0))];
        int c0 = 0;
        for (int k = 0; k <= STEPS; k++) cuts[c0++] = jy - above + (above + below) * k / STEPS;
        for (int k = 0; e && k <= STEPS; k++) cuts[c0++] = ey - eAbove + (eAbove + eBelow) * k / STEPS;
        for (int k = 0; top > 0F && k <= STEPS; k++) cuts[c0++] = top * k / STEPS;
        java.util.Arrays.sort(cuts);
        for (int i = 0; i + 3 < c.verts.size(); i += 4) {
            float[][] f = {c.verts.get(i), c.verts.get(i + 1), c.verts.get(i + 2), c.verts.get(i + 3)};
            float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            for (float[] v : f) {
                lo = Math.min(lo, v[1]);
                hi = Math.max(hi, v[1]);
            }
            if (hi - lo < 1.0e-3F) {
                out.addAll(List.of(f)); // 上下の蓋
                continue;
            }
            float from = lo, end = hi;
            for (int k = 0; k <= cuts.length && from < end - 1.0e-4F; k++) {
                float to = k == cuts.length ? end : Math.min(end, cuts[k]);
                if (to <= from + 1.0e-4F) continue;
                for (int v = 0; v < 4; v++) {
                    float[] me = f[v], next = f[(v + 1) % 4], prev = f[(v + 3) % 4];
                    // 同じ縦の辺にいる相手
                    float[] mate = Math.abs(next[1] - me[1]) > Math.abs(prev[1] - me[1]) ? next : prev;
                    boolean low = me[1] < mate[1];
                    float y = low ? from : to, t = (y - me[1]) / (mate[1] - me[1]);
                    float[] r = me.clone();
                    for (int a = 0; a < 5; a++) r[a] = me[a] + (mate[a] - me[a]) * t;
                    out.add(r);
                }
                from = to;
            }
        }
        float[] v = new float[out.size() * 8];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, v, i * 8, 8);
        return new Mesh(jy, above, below, ey, top, cubes.size(), v);
    }
}
