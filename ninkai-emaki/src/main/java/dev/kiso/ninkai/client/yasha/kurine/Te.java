package dev.kiso.ninkai.client.yasha.kurine;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.yasha.Yasha;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 天から下りる一対の大きな手。古い木彫りで、節は珠、付け根には赤い糸。手の甲の糸巻きから、繰音自身の手足へ糸が下りている。
 * <p>動きは手ごとの鍵の並び。鍵は「いつ・手首の場所・向き・指の握り」を持ち、その間を滑らかにつなぐ。
 * 突く時は、その指の先がちょうど床に届くように手首の場所を逆算する。
 */
final class Te {
    /** 模型の 16px を何ブロックにするか */
    static final float OOKISA = 2F;
    private static final float PX = OOKISA / 16F;
    /** 伸ばした指の先(px)。右手。tools/nk/content/fx_yasha_kuri.py の束縛姿勢と同じ */
    private static final float[][] SAKI = {{41.1F, -44.2F, -8.7F}, {14.6F, -80.5F, -0.4F}, {4.9F, -86.5F, -0.2F}, {-4.8F, -82.6F, -0.2F}, {-13.8F, -70.9F, -0.4F}};
    /** 十本の順。右手と左手が代わる代わるに、人差し指から */
    private static final int[] JUN = {1, 2, 3, 4, 0};
    static final int NAME = 0, HAYAKU = 1, YUKKURI = 2;

    /** m = 指ごとの握り 0..1 が五つ、指ごとの開き(度)が五つ、指の蠢き */
    private record Kagi(double t, Vec3 at, Quaternionf q, float[] m, int ease) {}

    private static final float[] TARERU = {0.30F, 0.26F, 0.20F, 0.26F, 0.34F, 0, 6, 1, -5, -11, 1}, HIRA = {0.05F, 0.02F, 0, 0.02F, 0.04F, -20, 1, 0, 0, 1, 0}, HIRAKU = {-0.10F, 0.12F, 0.10F, 0.12F, 0.14F, 14, 13, 3, -9, -21, 0.3F},
        NIGIRI = {0.92F, 0.90F, 0.92F, 0.92F, 0.90F, -6, 2, 0, -2, -4, 0};

    private final FxModel[] te = {new FxModel("yasha/te_r").wind(0), new FxModel("yasha/te_l").wind(0)};
    @SuppressWarnings("unchecked") private final List<Kagi>[] kagi = new List[] {new ArrayList<Kagi>(), new ArrayList<Kagi>()};
    private final float[][] ima = new float[2][11];
    private final Vec3[] at = new Vec3[2];
    private final Quaternionf[] muki = {new Quaternionf(), new Quaternionf()};
    private final KuriButai b;
    private final long since;
    final Vec3 home, f, r;
    /** 消えていく 0..1 と、その始まり */
    private double kieru = -1;
    private boolean ayatsuru = true;
    private FxNode node;

    Te(KuriButai b, Vec3 home, Vec3 front) {
        this.b = b;
        this.home = home;
        f = front;
        r = new Vec3(-f.z, 0, f.x);
        since = b.who.level().getGameTime();
        for (int i = 0; i < 2; i++) {
            float[] v = ima[i];
            int s = i == 0 ? 1 : -1;
            te[i].body.animator.add((m, motion, time, dt) -> nigiru(m, v, s, (float) time));
        }
    }

    double now(float partial) {
        return b.who.level().getGameTime() - since + partial;
    }

    void begin(FxContext c) {
        node = c.draw(-1, (d, t, a) -> draw(d));
    }

    void end() {
        if (node != null) node.kill();
        node = null;
    }

    boolean alive() {
        return node != null && (kieru < 0 || now(0) < kieru + 24);
    }

    // ------------------------------------------------------------ 動かす

    /** f の向きから、yaw=右回り pitch=掌を上げる roll=傾ける（度） */
    private Quaternionf muku(double yaw, double pitch, double roll) {
        return new Quaternionf().rotationY((float) (Mth.atan2(f.x, f.z) - yaw * Mth.DEG_TO_RAD)).rotateX((float) (-pitch * Mth.DEG_TO_RAD)).rotateZ((float) (roll * Mth.DEG_TO_RAD));
    }

    /** 模型の点(px) の、手首からの場所 */
    private static Vec3 ten(int h, float x, float y, float z, Quaternionf q) {
        Vector3f v = q.transform(new Vector3f(-(h == 0 ? x : -x) * PX, y * PX, -z * PX));
        return new Vec3(v.x, v.y, v.z);
    }

    /** これより先の鍵を捨てて、今の姿から動き直す */
    private void naosu(int h, double t) {
        List<Kagi> l = kagi[h];
        Kagi k = l.isEmpty() ? null : toru(h, t);
        l.removeIf(x -> x.t > t);
        if (k != null) l.add(k);
        while (l.size() > 6) l.remove(0);
    }

    private void utsu(int h, double t, Vec3 p, Quaternionf q, float[] m, int ease) {
        kagi[h].add(new Kagi(t, p, q, m, ease));
    }

    /** 待っている所。舞台の上で、指だけがゆっくり動いている */
    private Vec3 taiki(int h) {
        return home.add(r.scale(h == 0 ? 6.2 : -6.2)).add(f.scale(-5.5)).add(0, 17.5, 0);
    }

    private Quaternionf taikiMuki(int h) {
        return muku(h == 0 ? -14 : 14, 10, h == 0 ? 7 : -7);
    }

    /** 天井の上から下りてくる。dur tick */
    void oriru(int dur) {
        double t = now(0);
        for (int h = 0; h < 2; h++) {
            kagi[h].clear();
            Vec3 w = taiki(h);
            utsu(h, t, w.add(0, 30, 0), muku(0, 0, 0), NIGIRI, NAME);
            utsu(h, t + dur * 0.62 + 3 * h, w.add(0, 2.5, 0), taikiMuki(h), TARERU, YUKKURI);
            utsu(h, t + dur * 0.80 + 3 * h, w.add(0, 0.6, 0), muku(h == 0 ? -20 : 20, 20, 0), HIRAKU, NAME);
            utsu(h, t + dur + 3 * h, w, taikiMuki(h), TARERU, NAME);
        }
    }

    /** i 番目の指で、due tick 後に p を突く。migi=右手だけを使う（左手は赤い糸を垂らしている） */
    void tsuku(Vec3 p, int due, int i, boolean migi) {
        int h = migi ? 0 : i % 2, y = JUN[migi ? i % 5 : i / 2 % 5];
        double t = now(0);
        naosu(h, t + 1);
        int s = h == 0 ? 1 : -1;
        float[] m = {0.55F, 0.62F, 0.62F, 0.62F, 0.62F, 0, 4, 0, -3, -8, 0.12F};
        m[y] = 0;
        m[5 + y] = 0;
        // 親指は、手ごと傾けて真下へ向ける
        double roll = y == 0 ? 38.8 * s : 0, yaw = (p.subtract(home).dot(r) - s * 3) * -1.2;
        Quaternionf hover = muku(yaw, 16, roll), sasu = muku(yaw, -5, roll);
        float[] k = SAKI[y];
        Vec3 up = p.subtract(ten(h, k[0], k[1], k[2], hover)), down = p.subtract(ten(h, k[0], k[1], k[2], sasu));
        utsu(h, t + due - 9, up.add(0, 3.4, 0), hover, m, NAME);
        utsu(h, t + due - 4, up.add(0, 4.6, 0).add(f.scale(-0.4)), hover, m, NAME);
        utsu(h, t + due, down.add(0, -0.45, 0), sasu, m, HAYAKU);
        utsu(h, t + due + 2, down.add(0, -0.18, 0), sasu, m, NAME);
        utsu(h, t + due + 7, down.add(0, -0.22, 0), sasu, m, NAME);
        utsu(h, t + due + 15, up.add(0, 5.6, 0), hover, m, NAME);
        utsu(h, t + due + 34, taiki(h), taikiMuki(h), TARERU, NAME);
    }

    /** 両手を p の上で打ち鳴らす */
    void utsu(Vec3 p, int due) {
        double t = now(0);
        for (int h = 0; h < 2; h++) {
            naosu(h, t + 1);
            int s = h == 0 ? 1 : -1;
            // 掌を向け合い、指先は相手の頭の上
            Quaternionf q = muku(-90 * s, 0, 0), open = muku(-62 * s, 12, 14 * s);
            Vec3 c = p.add(0, 14.6, 0);
            utsu(h, t + due * 0.55, c.add(r.scale(9.5 * s)).add(0, 1.4, 0), open, HIRAKU, NAME);
            utsu(h, t + due * 0.72, c.add(r.scale(10.2 * s)).add(0, 1.6, 0), open, HIRAKU, NAME);
            utsu(h, t + due, c.add(r.scale(0.92 * s)), q, HIRA, HAYAKU);
            utsu(h, t + due + 2, c.add(r.scale(1.25 * s)), q, HIRA, NAME);
            utsu(h, t + due + 9, c.add(r.scale(1.15 * s)), q, HIRA, NAME);
            utsu(h, t + due + 28, taiki(h), taikiMuki(h), TARERU, NAME);
        }
    }

    /** 左手の小指を at の上へ。そこから赤い糸を垂らす */
    void tarasu(Vec3 p) {
        double t = now(0);
        naosu(1, t + 1);
        float[] m = {0.42F, 0.5F, 0.46F, 0.30F, 0, 0, 3, 0, -3, -12, 0.25F}, k = SAKI[4];
        Quaternionf q = muku(12, 6, -6);
        Vec3 w = p.add(0, 7.4, 0).subtract(ten(1, k[0], k[1], k[2], q));
        utsu(1, t + 16, w, q, m, NAME);
        utsu(1, t + 400, w, q, m, NAME);
    }

    /** 掌で覆って、握り込む。due で閉じる */
    void tsukamu(Vec3 p, int due) {
        double t = now(0);
        naosu(0, t + 1);
        naosu(1, t + 1);
        utsu(1, t + 20, taiki(1).add(0, 3, 0), taikiMuki(1), HIRAKU, NAME);
        // 掌を下に。真ん中が p の真上へ来る
        float[] kago = {0.10F, 0.34F, 0.32F, 0.34F, 0.36F, 26, 15, 4, -9, -22, 0};
        Quaternionf q = muku(0, -86, 0);
        Vec3 naka = ten(0, 0, -34, -4, q);
        utsu(0, t + due * 0.45, p.add(0, 9.5, 0).subtract(naka), q, HIRAKU, NAME);
        utsu(0, t + due * 0.78, p.add(0, 5.9, 0).subtract(naka), q, kago, NAME);
        utsu(0, t + due, p.add(0, 4.7, 0).subtract(naka), q, NIGIRI, HAYAKU);
        utsu(0, t + due + 5, p.add(0, 4.9, 0).subtract(naka), q, NIGIRI, NAME);
        utsu(0, t + due + 24, p.add(0, 11, 0).subtract(naka), q, NIGIRI, NAME);
    }

    /** 糸が解けた。力が抜けて垂れ、上へ引かれて消える */
    void hodokeru() {
        double t = now(0);
        ayatsuru = false;
        for (int h = 0; h < 2; h++) {
            naosu(h, t);
            Kagi k = toru(h, t);
            int s = h == 0 ? 1 : -1;
            float[] daran = {0.16F, 0.14F, 0.18F, 0.14F, 0.12F, 4, 7, 2, -6, -13, 0};
            utsu(h, t + 4, k.at.add(0, 0.8, 0), new Quaternionf(k.q), HIRAKU, HAYAKU);
            utsu(h, t + 16 + 3 * h, k.at.add(0, -2.2, 0), muku(10 * s, 22, 16 * s), daran, NAME);
            utsu(h, t + 60, k.at.add(0, 16, 0), muku(24 * s, 34, 24 * s), daran, HAYAKU);
        }
        kieru = t + 26;
    }

    /** そのまま天へ帰る */
    void kaeru() {
        double t = now(0);
        ayatsuru = false;
        for (int h = 0; h < 2; h++) {
            naosu(h, t);
            utsu(h, t + 40, taiki(h).add(0, 26, 0), muku(0, 0, 0), NIGIRI, HAYAKU);
        }
        kieru = t + 18;
    }

    // ------------------------------------------------------------ 今の姿

    private Kagi toru(int h, double t) {
        List<Kagi> l = kagi[h];
        Kagi a = l.get(0), z = null;
        for (Kagi k : l) {
            if (k.t <= t) a = k;
            else {
                z = k;
                break;
            }
        }
        if (z == null) return new Kagi(t, a.at, a.q, a.m, NAME);
        float u = CoreCurve.clamp((float) ((t - a.t) / Math.max(0.001, z.t - a.t)));
        u = z.ease == HAYAKU ? u * u * u : z.ease == YUKKURI ? CoreCurve.out(u) : u * u * (3 - 2 * u);
        float[] m = new float[11];
        for (int i = 0; i < 11; i++) m[i] = Mth.lerp(u, a.m[i], z.m[i]);
        return new Kagi(t, a.at.lerp(z.at, u), new Quaternionf(a.q).slerp(z.q, u), m, NAME);
    }

    /** 指の骨を曲げる。k=握り 0..1 */
    private static void nigiru(NkModelInstance m, float[] v, int s, float time) {
        for (int i = 0; i < 5; i++) {
            float k = v[i] + v[10] * 0.055F * Mth.sin(time * (0.11F + 0.013F * i) + i * 2.1F + s), h = v[5 + i] * s;
            if (i == 0) {
                m.setRotation(m.bone("f0a"), 30 * k, -34 * k * s, h - 10 * k * s, 1);
                m.setRotation(m.bone("f0b"), 34 * k, 0, -38 * k * s, 1);
                m.setRotation(m.bone("f0c"), 20 * k, 0, -44 * k * s, 1);
            } else {
                m.setRotation(m.bone("f" + i + "a"), 76 * k, 0, h * (1 - 0.6F * Math.max(0, k)), 1);
                m.setRotation(m.bone("f" + i + "b"), 92 * k, 0, 0, 1);
                m.setRotation(m.bone("f" + i + "c"), 58 * k, 0, 0, 1);
            }
        }
    }

    /** 模型の点(px) の、今の場所。糸を出す所に使う */
    @Nullable
    Vec3 tokoro(int h, float x, float y, float z) {
        return at[h] == null ? null : at[h].add(ten(h, x, y, z, muki[h]));
    }

    /** 小指の先 */
    @Nullable
    Vec3 koyubi() {
        return te[1].at("saki4");
    }

    private void draw(FxDraw d) {
        double t = now(d.partial());
        float gone = kieru < 0 ? 0 : CoreCurve.clamp((float) (t - kieru) / 22F);
        if (gone >= 1) return;
        for (int h = 0; h < 2; h++) {
            if (kagi[h].isEmpty()) continue;
            Kagi k = toru(h, t);
            at[h] = k.at;
            muki[h].set(k.q);
            System.arraycopy(k.m, 0, ima[h], 0, 11);
            d.at(k.at);
            d.matrix().rotate(k.q);
            te[h].draw(d, OOKISA, te[h].plain().lit(0.35F).glow(0.16F).fresnel(0.20F, 0.35F).erode(gone));
        }
        if (ayatsuru && b.scene() == Yasha.Scene.FIGHT) ayatsuri(d);
    }

    /** 手の甲の糸巻きから、繰音の手足へ */
    private void ayatsuri(FxDraw d) {
        String[][] to = {{"hand_r", "atama"}, {"hand_l", "seaka"}};
        FxStyle s = Ito.HOSO.alpha(0.75F);
        for (int h = 0; h < 2; h++) {
            Vec3 a = tokoro(h, 0, -20, 12);
            if (a == null) continue;
            for (String n : to[h]) Ito.haru(d, s, a, Ito.hone(b.who, n, d.partial()), 0, 0.02, 0.012F);
        }
    }
}
