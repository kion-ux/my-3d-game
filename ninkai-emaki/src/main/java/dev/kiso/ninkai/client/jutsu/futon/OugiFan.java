package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.jutsu.pack.futon.Ohougi;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 大扇の模型。骨は要を軸に回り、地紙は隣り合う骨のあいだで本当に折り畳まれる。
 * 開く時は右の親骨から波が伝わるように一折りずつ弾け、行き過ぎてから戻る。
 * 向きは体から見た (右, 上, 前) で書く。up=要から扇の先へ、face=朱の表が向く方。
 */
final class OugiFan {
    static final int N = 12;
    private static final float STEP = 12.4F, SHUT = 0.5F, FOLD = 7.4F * Mth.DEG_TO_RAD;
    /** 薙風・裂嵐・颪 で開く折りの数 */
    private static final float[] OPEN = {4.6F, 8.6F, N + 1.5F};

    private record Key(float t, Quaternionf q) {}

    private static Key k(float t, float ux, float uy, float uz, float fx, float fy, float fz) {
        return new Key(t, basis(new Vector3f(ux, uy, uz), new Vector3f(fx, fy, fz)));
    }

    /** 局所 +Y=up +Z=face。体から見た座標は 右手系にするため x=左 で持つ */
    private static Quaternionf basis(Vector3f up, Vector3f face) {
        up.x = -up.x;
        face.x = -face.x;
        up.normalize();
        face.sub(new Vector3f(up).mul(face.dot(up))).normalize();
        Vector3f x = new Vector3f(up).cross(face);
        return new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, up, face));
    }

    /** 横一文字に薙ぐ途中の向き。deg=正面から右へ測った角度 */
    private static Key swing(float t, float deg, float rise) {
        float a = deg * Mth.DEG_TO_RAD;
        return k(t, Mth.sin(a), rise, Mth.cos(a), Mth.cos(a), 0.12F, -Mth.sin(a));
    }

    /** 担いだ形。朱の表は後ろへ見せ、夜空の裏を敵へ向ける */
    private static final Key REST = k(0, 0.42F, 0.90F, -0.26F, -0.16F, -0.10F, -1);

    private static Key rest(float t) { return new Key(t, REST.q); }

    private static final Key[][] TP = {
        {REST},
        {REST, swing(2.2F, -128, 0.10F), swing(2.9F, -74, 0.05F), swing(3.6F, 0, 0), swing(4.4F, 78, 0.05F), swing(7.5F, 112, 0.24F), rest(15)},
        {REST, swing(2.2F, 122, 0.16F), swing(2.9F, 70, 0.08F), swing(3.6F, 0, 0), swing(4.4F, -76, 0.05F), swing(7.5F, -108, 0.22F), rest(15)},
        {REST, k(2.2F, 0.9F, 0.45F, 0.5F, 0, 1, -0.4F), k(3.2F, 0, 0.45F, 1, 0, 1, -0.4F), k(4.1F, -1, 0.45F, 0, 0.4F, 1, 0), k(5.0F, 0, 0.45F, -1, 0, 1, 0.4F), k(5.9F, 1, 0.3F, -0.4F, -0.4F, 0.9F, 0.4F), k(6.6F, 0.7F, 0.1F, -0.7F, 0.6F, 0.4F, 0.7F), k(8, 0, 0.05F, 1, 1, 0.25F, 0), k(15, 0, 0.14F, 1, 1, 0.3F, 0), rest(23)},
        {REST, k(2.2F, 0.4F, -0.25F, -0.9F, 0.2F, 0.9F, -0.2F), k(5, 0.1F, 0.95F, -0.35F, 0, 0.35F, 0.95F), k(14.6F, 0, 0.72F, -0.72F, 0, 0.72F, 0.72F), k(16, 0, 0.95F, 0.35F, 0, -0.35F, 0.95F), k(17.2F, 0, 0.02F, 1, 0, -1, 0.02F), k(27, 0, 0.10F, 1, 0, -1, 0.10F), rest(36)},
        {REST, k(2.5F, 0.02F, 1, 0.16F, 0, -0.16F, 1)},
        {REST, swing(2.2F, 118, 0.5F), k(3.2F, 0.4F, 0.3F, 0.9F, -0.4F, -0.9F, 0.4F), k(4.4F, -0.5F, -0.55F, 0.6F, 0, -0.75F, -0.65F), k(7.5F, -0.8F, -0.35F, -0.2F, -0.2F, -0.9F, -0.4F), rest(15)}
    };
    /** 一人称。手元の層は狭いので、振らない間は画面の右端に立て、朱の表を自分へ見せる */
    private static final Key FP_REST = k(0, 0.62F, 0.78F, 0.10F, -0.34F, 0.10F, -1);
    private static final Key[][] FP = new Key[TP.length][];

    static {
        for (int i = 0; i < TP.length; i++) {
            FP[i] = TP[i].clone();
            for (int j = 0; j < FP[i].length; j++) if (FP[i][j].q == REST.q) FP[i][j] = new Key(FP[i][j].t, FP_REST.q);
        }
        // 盾は的が見えるよう、画面の下に低く構える
        FP[Ohougi.TATE][1] = k(2.5F, 0, 1, 0.55F, 0, -0.55F, 1);
    }

    final FxModel model = new FxModel("jutsu/ougi").wind(0.5F);
    final FxStyle skin = model.plain().lit(1);
    private final float[] p = new float[N], po = new float[N], v = new float[N], deg = new float[N + 1];
    private final int[] rib = new int[N + 1], fa = new int[N], fb = new int[N];
    private boolean found;
    private float wave;
    /** 今の開き具合 0..1（音や光の強さにも使う） */
    float spread;

    OugiFan() {
        skin.solid(true).soft(0);
        model.body.animator.add((m, motion, time, dt) -> fold(m));
    }

    /** 1tick進める。open=開きたい折りの数。閉じる時は一斉に、開く時は波で */
    void tick(float want) {
        wave += Mth.clamp(want - wave, -5F, 3.6F);
        spread = 0;
        for (int i = 0; i < N; i++) {
            float to = Mth.clamp(wave - i, 0, 1);
            po[i] = p[i];
            v[i] = v[i] * 0.60F + (to - p[i]) * 0.46F;
            p[i] = Mth.clamp(p[i] + v[i], 0, 1.16F);
            spread += p[i] / N;
        }
    }

    static float want(int action, int slot, float t) {
        return switch (action) {
            case Ohougi.NAGI_R, Ohougi.NAGI_L -> t < 13 ? 9.5F : OPEN[slot];
            case Ohougi.REN -> t < 5.6F ? 3.2F : t < 20 ? OPEN[1] + 1.2F : OPEN[slot];
            case Ohougi.OROSHI -> t < 4.5F ? 0 : N + 1.5F;
            case Ohougi.TATE, Ohougi.AORI -> N + 1.5F;
            default -> OPEN[slot];
        };
    }

    /** 体から見た向き。from は前の動きの終わりの向きで、始めの 2tick で繋ぐ */
    static Quaternionf aim(int action, float t, boolean fp, Quaternionf from, Quaternionf out) {
        Key[] ks = (fp ? FP : TP)[action];
        int i = 0;
        while (i < ks.length - 1 && ks[i + 1].t <= t) i++;
        if (i == ks.length - 1) out.set(ks[i].q);
        else {
            float q = CoreCurve.clamp((t - ks[i].t) / (ks[i + 1].t - ks[i].t));
            out.set(ks[i].q).slerp(ks[i + 1].q, i == 0 ? CoreCurve.out(q) : ks[i + 1].t - ks[i].t > 3 ? CoreCurve.smooth(q) : q);
        }
        return t < 2 ? out.set(new Quaternionf(from).slerp(out, CoreCurve.smooth(t / 2))) : out;
    }

    private float partial, flutter;

    /** 骨の角度と、地紙の折れ角を決める */
    private void fold(NkModelInstance m) {
        if (!found) {
            for (int i = 0; i <= N; i++) rib[i] = m.bone(String.format("rib_%02d", i));
            for (int i = 0; i < N; i++) {
                fa[i] = m.bone(String.format("fa_%02d", i));
                fb[i] = m.bone(String.format("fb_%02d", i));
            }
            found = true;
        }
        deg[0] = 0;
        for (int i = 0; i < N; i++) deg[i + 1] = deg[i] + SHUT + (STEP - SHUT) * Math.min(1.17F, Mth.lerp(partial, po[i], p[i]));
        float mid = deg[N] / 2;
        double tan = Math.tan(FOLD);
        for (int i = 0; i <= N; i++) {
            m.setRotation(rib[i], flutter * Mth.sin((float) NkClock.now() * 1.3F + i * 0.8F) * i / N, 0, mid - deg[i], 1);
            m.offset(rib[i], 0, 0, (i - N / 2F) * 0.05F);
        }
        for (int i = 0; i < N; i++) {
            float phi = (float) Math.acos(Math.min(1, Math.tan((deg[i + 1] - deg[i]) / 2 * Mth.DEG_TO_RAD) / tan)) * Mth.RAD_TO_DEG;
            m.setRotation(fa[i], 0, phi, 0, 1);
            m.setRotation(fb[i], 0, -phi, 0, 1);
        }
    }

    /** d は要の位置と向きに合わせてあること（+Y=扇の先 +Z=表） */
    void draw(FxDraw d, float size, float partial, float flutter, FxStyle... more) {
        this.partial = partial;
        this.flutter = flutter;
        model.draw(d, size, more.length == 0 ? new FxStyle[] {skin} : more);
    }
}
