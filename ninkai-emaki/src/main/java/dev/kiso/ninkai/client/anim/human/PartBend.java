package dev.kiso.ninkai.client.anim.human;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * バニラの箱を途中の関節で本当に曲げる。箱の側面を関節の周りで輪切りにし、2次ベジエの中心線に沿って滑らかに並べるので隙間が出ない。
 * 袖・上着・ズボン・防具は {@link ModelPart#copyFrom} でこの値ごと写るため、同じ形に曲がる。
 */
public final class PartBend {
    /** 部品の座標(px, +Y下)での関節の位置。y0 より下は stretch 倍に伸びる。cut より下は描かない（手の模型に置き換わる） */
    public float jx, jy, y0, stretch = 1F, cut = Float.MAX_VALUE;
    /** 関節より上下それぞれの、曲がる区間の長さ */
    public float above = 1.5F, below = 1.5F;
    /** 関節より下の部分の回転（バニラの軸） */
    public final Quaternionf q = new Quaternionf();
    private final Quaternionf tmp = new Quaternionf();

    /** 輪切りにした箱。1頂点 = x,y,z,u,v,nx,ny,nz */
    public static final class Mesh {
        final float jy, above, below, cut;
        final int cubes;
        final float[] v;

        Mesh(float jy, float above, float below, float cut, int cubes, float[] v) {
            this.jy = jy;
            this.above = above;
            this.below = below;
            this.cut = cut;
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
        this.stretch = 1F;
        this.y0 = 0F;
        this.cut = Float.MAX_VALUE;
        return this;
    }

    /** 部品の局所点(px)を曲げた後の位置へ動かし、そこでの向きを rot に返す */
    public void apply(Vector3f p, Quaternionf rot) {
        float y = p.y;
        if (stretch != 1F && y > y0) y += (y - y0) * (stretch - 1F);
        float j = jy + (jy - y0) * (stretch - 1F);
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
        Mesh m = b.ninkai$mesh();
        if (m == null || m.jy != jy || m.above != above || m.below != below || m.cut != cut || m.cubes != cubes.size()) b.ninkai$mesh(m = slice(cubes));
        Matrix4f mat = pose.pose();
        Vector3f p = new Vector3f(), n = new Vector3f();
        float[] v = m.v;
        for (int i = 0; i < v.length; i += 8) {
            apply(p.set(v[i], v[i + 1], v[i + 2]), tmp);
            tmp.transform(n.set(v[i + 5], v[i + 6], v[i + 7]));
            pose.transformNormal(n, n);
            mat.transformPosition(p.div(16F));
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
        float[] cuts = new float[STEPS + 1];
        for (int k = 0; k <= STEPS; k++) cuts[k] = jy - above + (above + below) * k / STEPS;
        for (int i = 0; i + 3 < c.verts.size(); i += 4) {
            float[][] f = {c.verts.get(i), c.verts.get(i + 1), c.verts.get(i + 2), c.verts.get(i + 3)};
            float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            for (float[] v : f) {
                lo = Math.min(lo, v[1]);
                hi = Math.max(hi, v[1]);
            }
            if (hi - lo < 1.0e-3F) {
                if (lo <= cut) out.addAll(List.of(f)); // 上下の蓋。切り口より下の蓋は手の模型が塞ぐ
                continue;
            }
            float from = lo, end = Math.min(hi, cut);
            for (int k = 0; k <= STEPS + 1 && from < end - 1.0e-4F; k++) {
                float to = k > STEPS ? end : Math.min(end, cuts[k]);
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
        return new Mesh(jy, above, below, cut, cubes.size(), v);
    }
}
