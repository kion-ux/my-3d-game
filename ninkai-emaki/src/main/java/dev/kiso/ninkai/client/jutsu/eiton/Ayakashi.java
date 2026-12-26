package dev.kiso.ninkai.client.jutsu.eiton;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkModel;
import dev.kiso.ninkai.client.model.NkModelInstance;
import java.util.Arrays;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 固有の色を持つ模型を、錦絵のように描く影遁の道具。陰は三段に刷り分け（明・藍がかった中・濃い藍）、裏を向いた面をふくらませて墨の輪郭にする。
 * 月の側の輪郭だけは朱に光る。{@link #atsumi} を 0 に近づけると、奥行きの無い一枚の絵になる（紙に描かれた姿 → 厚みを得て立つ）。
 *
 * <pre>{@code
 * Ayakashi a = new Ayakashi("jutsu/hyakki_kozou").play("hyakki_kozou/ayumu");
 * c.draw(60, (d, t, age) -> a.draw(d.at(pos).face(dir), 2.2F));   // 正面は dir、原点は足元
 * }</pre>
 */
final class Ayakashi implements VertexConsumer {
    /** 刷りの三段と、輪郭の墨 */
    private static final int AKARU = 0xFFF4E6, NAKA = 0xCCBCE0, KURAI = 0x8676B8, SUMI = 0x0B0810;
    private static final int WAKU = 48 * 24;
    private static final Vector3f TMP = new Vector3f();

    final NkModelInstance body;
    /** 奥行き。1=立体 0.02=一枚の絵 */
    float atsumi = 1;
    /** 墨の輪郭の太さ（0 で描かない） */
    float sen = 1;
    /** 0=錦絵の色 1=墨一色の影絵 */
    float sumi;
    /** 絵の暗い所から破れて消える 0..1 */
    float kake;
    /** 中から灯る（提灯）。陰を付けない */
    float akari;
    /** 全体に掛ける明るさ */
    float me = 1;
    /** 月の向き（ここからの光で縁が朱になる）。null なら縁も墨 */
    Vec3 tsuki;
    int fuchi = 0xFF6A3C;
    private final Matrix4f local = new Matrix4f(), world = new Matrix4f(), out = new Matrix4f();
    private float[] v = new float[32 * 512];
    private int n = -8;
    private final float[][] group = {new float[WAKU], new float[WAKU], new float[WAKU], new float[WAKU], new float[WAKU]};
    private final int[] used = new int[5];

    Ayakashi(String path) {
        body = new NkModelInstance(path);
    }

    Ayakashi play(String clip) {
        body.animator.play(clip);
        return this;
    }

    Ayakashi play(String clip, float speed) {
        body.animator.play(clip, speed);
        return this;
    }

    /** 骨や locator の今の場所。描いたあとに読む */
    Vec3 at(String bone) {
        return body.worldPos(bone);
    }

    /** 画面に入りうるか。@param r 大きさ（半径） */
    static boolean mieru(Vec3 p, double r) {
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 q = p.subtract(cam.getPosition());
        Vector3f l = cam.getLookVector();
        double z = q.x * l.x + q.y * l.y + q.z * l.z, len = q.length();
        return len < r * 1.6 || z > -r && z > (len - r * 1.3) * 0.34;
    }

    /** d の +Z を正面、原点を模型の原点として描く。size は 16px を何ブロックにするか */
    void draw(FxDraw d, float size) {
        NkModel model = body.model();
        if (model == null || kake >= 1) return;
        local.rotationY(Mth.PI).scale(size / 16F);
        d.matrix().mul(local, world).setTranslation(0F, 0F, 0F);
        body.update(NkClock.now(), d.toWorld(0F, 0F, 0F), world, 0.35F);
        n = -8;
        NkDraw.shape(body, local, this);
        int size8 = (n + 8) / 32 * 32;
        out.set(d.matrix());
        Arrays.fill(used, 0);
        // 光は見る人の左上の肩から当たる。どのカットでも形が読める
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f look = cam.getLookVector(), left = cam.getLeftVector();
        float kx = left.x * 0.55F - look.x * 0.45F, ky = 0.80F, kz = left.z * 0.55F - look.z * 0.45F, kl = Mth.invSqrt(kx * kx + ky * ky + kz * kz);
        kx *= kl;
        ky *= kl;
        kz *= kl;
        float rx = 0, ry = 1, rz = 0;
        if (tsuki != null) {
            Vec3 r = tsuki.normalize().add(0, 0.55, 0).normalize();
            rx = (float) r.x;
            ry = (float) r.y;
            rz = (float) r.z;
        }
        float dist = out.getTranslation(TMP).length(), w = Mth.clamp(dist * 0.0032F, 0.012F, 0.30F) * sen, th = Math.max(atsumi, 0.02F), inv = 1 / th;
        boolean flat = th < 0.5F;
        for (int i = 0; i < size8; i += 32) {
            // 面の向き
            float nx = 0, ny = 0, nz = 0, cx = 0, cy = 0, cz = 0;
            for (int k = i; k < i + 32; k += 8) {
                nx += v[k + 5];
                ny += v[k + 6];
                nz += v[k + 7];
                cx += v[k];
                cy += v[k + 1];
                cz += v[k + 2];
            }
            out.transformDirection(TMP.set(nx, ny, nz * inv)).normalize();
            nx = TMP.x;
            ny = TMP.y;
            nz = TMP.z;
            out.transformPosition(TMP.set(cx / 4, cy / 4, cz / 4 * th));
            boolean ura = nx * TMP.x + ny * TMP.y + nz * TMP.z > 0;
            int g;
            float grow = 0;
            if (ura) {
                if (sen <= 0) continue;
                grow = w;
                g = tsuki != null && nx * rx + ny * ry + nz * rz > 0.42F ? 4 : 3;
            } else if (akari > 0 || flat) {
                g = 0;
            } else {
                float s = nx * kx + ny * ky + nz * kz;
                g = s > 0.30F ? 0 : s > -0.22F ? 1 : 2;
            }
            float[] a = group[g];
            int o = used[g];
            if (o + 24 > a.length) a = group[g] = Arrays.copyOf(a, a.length * 2);
            for (int k = i; k < i + 32; k += 8, o += 6) {
                out.transformPosition(TMP.set(v[k] + v[k + 5] * grow, v[k + 1] + v[k + 6] * grow, (v[k + 2] + v[k + 7] * grow) * th));
                a[o] = TMP.x;
                a[o + 1] = TMP.y;
                a[o + 2] = TMP.z;
                a[o + 3] = v[k + 3];
                a[o + 4] = v[k + 4];
                a[o + 5] = me;
            }
            used[g] = o;
        }
        FxStyle st = FxStyle.texture(body.texture != null ? body.texture : model.texture).solid(true).soft(0).lit(0).glow(0).bloom(0).erode(kake);
        d.push();
        d.matrix().identity();
        hari(d, 0, st.tint(kasane(AKARU)).glow(0.10F * akari).bloom(0.55F * akari));
        st.glow(0).bloom(0);
        hari(d, 1, st.tint(kasane(NAKA)));
        hari(d, 2, st.tint(kasane(KURAI)));
        hari(d, 3, st.tint(SUMI));
        // 朱の縁は、絵の色に左右されないよう光で足す
        hari(d, 4, st.tint(fuchi).glow(0.35F).bloom(0.35F));
        d.pop();
    }

    private int kasane(int rgb) {
        if (sumi <= 0) return rgb;
        float k = Mth.clamp(sumi, 0, 1);
        return (int) Mth.lerp(k, rgb >> 16 & 255, 0x16) << 16 | (int) Mth.lerp(k, rgb >> 8 & 255, 0x12) << 8 | (int) Mth.lerp(k, rgb & 255, 0x1E);
    }

    /** 余った枠は潰れた面で埋める（配列を毎フレーム作り直さない） */
    private void hari(FxDraw d, int g, FxStyle s) {
        int u = used[g];
        if (u == 0) return;
        int want = Math.min(group[g].length, (u + WAKU - 1) / WAKU * WAKU);
        float[] a = group[g];
        if (a.length != want) {
            if (a.length > want * 2 || a.length % WAKU != 0) a = group[g] = Arrays.copyOf(a, want);
            else want = a.length;
        }
        Arrays.fill(a, u, a.length, 0F);
        d.mesh(s, a);
    }

    // ------------------------------------------------------------ 形を採る

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        n += 8;
        if (n + 8 > v.length) v = Arrays.copyOf(v, v.length * 2);
        v[n] = x;
        v[n + 1] = y;
        v[n + 2] = z;
        return this;
    }

    @Override
    public VertexConsumer setUv(float a, float b) {
        v[n + 3] = a;
        v[n + 4] = b;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        v[n + 5] = x;
        v[n + 6] = y;
        v[n + 7] = z;
        return this;
    }

    @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
    @Override public VertexConsumer setUv1(int a, int b) { return this; }
    @Override public VertexConsumer setUv2(int a, int b) { return this; }
}
