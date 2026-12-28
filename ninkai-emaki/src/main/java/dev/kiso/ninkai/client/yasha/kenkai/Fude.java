package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.kenkai.Unpitsu;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 大きな筆の一画。にじみ・紙の白・割れた毛先・厚みのある濡れた芯を重ねて、墨の塊として引く。地にも宙にも置ける */
final class Fude {
    /** 画の形。t=0..1 で o に 芯 xyz（at からの向きと長さ）・面の法線 xyz・半幅 を入れる */
    @FunctionalInterface
    interface Kata {
        void at(float t, float[] o);
    }

    /** 画の種ごとの、進み → 半幅（一字を 1 として） */
    private static final float[] H = {0, 0.070F, 0.10F, 0.110F, 0.5F, 0.078F, 0.86F, 0.104F, 1, 0.095F}, V = {0, 0.100F, 0.08F, 0.120F, 0.5F, 0.090F, 0.9F, 0.112F, 1, 0.095F}, N = {0, 0.100F, 0.08F, 0.120F, 0.5F, 0.095F, 0.82F, 0.075F, 1, 0.008F},
        L = {0, 0.095F, 0.2F, 0.112F, 0.7F, 0.076F, 1, 0.006F}, RR = {0, 0.035F, 0.45F, 0.092F, 0.80F, 0.155F, 1, 0.010F}, D = {0, 0.02F, 0.4F, 0.10F, 0.8F, 0.13F, 1, 0.04F};
    private static final float[] o = new float[7], o2 = new float[7], side = new float[3];

    private Fude() {}

    static float width(float[] w, float t) {
        for (int i = 2; i < w.length; i += 2) if (t <= w[i]) {
            float q = (t - w[i - 2]) / (w[i] - w[i - 2]);
            return Mth.lerp(q * q * (3 - 2 * q), w[i - 1], w[i + 1]);
        }
        return w[w.length - 1];
    }

    private static float[] haba(char kind) {
        return switch (kind) {
            case 'h' -> H;
            case 'v' -> V;
            case 'n', 'k' -> N;
            case 'l' -> L;
            case 'r' -> RR;
            default -> D;
        };
    }

    /** 払い・抜きで終わる画か */
    static boolean harau(char kind) {
        return kind == 'l' || kind == 'r' || kind == 'n' || kind == 'k';
    }

    /** 地に書く画。center=字の中心 up=字の上の向き size=一辺 */
    static Kata chi(Unpitsu.Kaku k, Vec3 center, Vec3 up, float size, float lift) {
        float[] w = haba(k.kind());
        return (t, q) -> {
            float[] p = k.at(t);
            Vec3 a = Unpitsu.on(Vec3.ZERO, up, size, p[0], p[1]);
            q[0] = (float) a.x;
            q[1] = lift;
            q[2] = (float) a.z;
            q[3] = 0;
            q[4] = 1;
            q[5] = 0;
            q[6] = width(w, t) * size;
        };
    }

    /** 宙に立てて書く画。to=読む者の向き */
    static Kata tate(Unpitsu.Kaku k, Vec3 to, float size) {
        float[] w = haba(k.kind());
        Vec3 n = to.multiply(1, 0, 1).normalize();
        return (t, q) -> {
            float[] p = k.at(t);
            double x = (p[0] - 50) / 100 * size, y = (50 - p[1]) / 100 * size;
            q[0] = (float) (n.z * x);
            q[1] = (float) y;
            q[2] = (float) (-n.x * x);
            q[3] = (float) n.x;
            q[4] = 0;
            q[5] = (float) n.z;
            q[6] = width(w, t) * size;
        };
    }

    /** 二点を結ぶ、反りのある一画。横一文字などに */
    static Kata suji(Vec3 a, Vec3 b, double sori, Vec3 normal, float... w) {
        return (t, q) -> {
            Vec3 p = a.lerp(b, t).add(0, sori * 4 * t * (1 - t), 0);
            q[0] = (float) p.x;
            q[1] = (float) p.y;
            q[2] = (float) p.z;
            q[3] = (float) normal.x;
            q[4] = (float) normal.y;
            q[5] = (float) normal.z;
            q[6] = width(w, t);
        };
    }

    /**
     * p=引いた所まで gone=消え 0..1。koi=芯の色（墨なら {@link Ji#KOI}） hikari=芯の光り方（0=濡れた墨 1=金泥）
     */
    static void hiku(FxDraw d, Vec3 at, Kata k, int seed, boolean harai, float p, float gone, FxRamp koi, float hikari, int cols) {
        if (p <= 0 || gone >= 1) return;
        boolean kin = hikari > 0;
        FxRamp usu = kin ? koi : Ji.USU, shiro = kin ? koi : Ji.KAMI;
        FxStyle wash = brush(usu, 0.9F, 0.16F).uvA(1.6F, 0.5F).alpha(kin ? 0.22F : 0.32F).glow(0.6F * hikari);
        FxStyle kami = brush(shiro, 0.9F, 0.04F).uvA(1.4F, 0.6F).lit(0.40F).alpha(kin ? 0.20F : 0.46F).glow(0.4F * hikari);
        FxStyle hair = brush(koi, 0.8F, 0.03F).uvA(1.8F, 0.8F).glow(0.5F * hikari);
        FxStyle core = FxStyle.tile("fude", "noise").ramp(koi).heat(kin ? 1.15F : koi == Ji.KAMI ? 1.9F : 1.5F).glow(0.55F * hikari).bloom(0.55F * hikari).lit(kin ? 0 : 0.35F).calm(0.62F).edge(0, 0).edgeSoft(0.06F).soft(0).uvA(1.0F, 1.0F);
        sheet(d, cols, wash, at, k, seed, harai, p, 1.62F, -0.4F, gone + 0.32F, 0.2F);
        sheet(d, cols, kami, at, k, seed, harai, p, 1.15F, -0.2F, gone + 0.22F, 0.35F);
        sheet(d, cols, hair, at, k, seed, harai, p, 1.20F, -0.1F, gone + 0.15F + 0.3F * gone, 0.5F);
        ring(d, cols, core, at, k, seed, harai, p, gone, kin ? 0.58F : koi == Ji.KAMI ? 0.30F : 0.22F);
        // 飛白: 墨の切れた所に、毛の筋の間から紙の白が覗く
        FxStyle suji = brush(shiro, 0.8F, 0.10F).uvA(2.0F, 0.8F).lit(0.45F).alpha(kin ? 0.35F : 0.55F).bias(0.02F);
        sheet(d, cols, suji, at, k, seed, harai, p, 0.86F, 0.44F, gone + 1F, harai ? -0.46F : -0.30F);
    }

    /** 透けた手本。薄い面だけで、これから引かれる画を見せる */
    static void usu(FxDraw d, Vec3 at, Kata k, float p, float gone, FxRamp ramp, float alpha, int cols) {
        if (p <= 0 || gone >= 1) return;
        sheet(d, cols, brush(ramp, 1.0F, 0.10F).glow(0.15F).alpha(alpha).uvA(1.4F, 0.6F), at, k, 3, false, p, 0.92F, 0, 0.12F + 0.88F * gone, 0);
    }

    private static FxStyle brush(FxRamp ramp, float heat, float edge) {
        return FxStyle.tile("fude", "noise").ramp(ramp).heat(heat).glow(0).bloom(0).lit(0.2F).calm(0.35F).edge(0.02F, edge).edgeSoft(0.08F).soft(0);
    }

    /** 画の上の点（世界）。飛沫や穂先の置き場に */
    static Vec3 at(Vec3 at, Kata k, float t) {
        k.at(t, o);
        return at.add(o[0], o[1], o[2]);
    }

    private static float hash(int i) {
        return Mth.frac(Mth.sin(i * 12.9898F + 4.1F) * 43758.547F);
    }

    private static float wob(float x, int seed) {
        int i = Mth.floor(x);
        float t = x - i;
        t = t * t * (3 - 2 * t);
        return Mth.lerp(t, hash(seed + i), hash(seed + i + 1)) * 2 - 1;
    }

    /** 芯と法線から、幅の向きを求める */
    private static void frame(Kata k, float t) {
        float e = 0.025F;
        k.at(Math.min(1, t + e), o2);
        float ax = o2[0], ay = o2[1], az = o2[2];
        k.at(Math.max(0, t - e), o2);
        ax -= o2[0];
        ay -= o2[1];
        az -= o2[2];
        k.at(t, o);
        float sx = ay * o[5] - az * o[4], sy = az * o[3] - ax * o[5], sz = ax * o[4] - ay * o[3], q = Mth.invSqrt(sx * sx + sy * sy + sz * sz + 1e-9F);
        side[0] = sx * q;
        side[1] = sy * q;
        side[2] = sz * q;
    }

    /** 入りと終わりの丸み */
    private static float caps(float t, float p) {
        float in = Mth.clamp((t + 0.012F) / 0.07F, 0, 1), out = Mth.clamp((p - t + 0.008F) / (p < 1 ? 0.10F : 0.06F), 0, 1);
        in = Mth.sqrt(in * (2 - in));
        return Mth.sqrt(in) * (p < 1 ? Mth.sqrt(out * (2 - out)) : Mth.sqrt(Mth.sqrt(out * (2 - out))));
    }

    /** 一枚の墨の面。back=面の裏（負）表（正）へずらす量（半幅に対して） */
    private static void sheet(FxDraw d, int cols, FxStyle st, Vec3 at, Kata k, int seed, boolean harai, float p, float wide, float back, float erode, float tail) {
        d.at(at).cloth(st, cols, 4, (u, v, c) -> {
            float len = u * p;
            frame(k, len);
            float e = v * 2 - 1, w = o[6] * wide * caps(len, p) * (1 + 0.09F * wob(len * 13, seed + (v < 0.5F ? 0 : 50))), b = o[6] * back;
            if (o[4] > 0.9F) b = Math.max(b, -0.035F); // 地に書く大きな画の、にじみが地に潜らないように
            c.set(o[0] + side[0] * e * w + o[3] * b, o[1] + side[1] * e * w + o[4] * b, o[2] + side[2] * e * w + o[5] * b);
            c.erode = Mth.clamp(erode + tail * (back < 0 ? CoreCurve.smooth((len - 0.62F) / 0.38F) : harai ? CoreCurve.smooth((len - 0.40F) / 0.45F) : Mth.sin(Mth.clamp((len - 0.22F) / 0.62F, 0, 1) * Mth.PI)), 0, 1);
        });
    }

    /** 厚みのある芯。上の肩が濡れて光る */
    private static void ring(FxDraw d, int cols, FxStyle st, Vec3 at, Kata k, int seed, boolean harai, float p, float gone, float moto) {
        d.at(at).cloth(st, cols, 10, (u, v, c) -> {
            float t = u * p;
            frame(k, t);
            float an = v * Mth.TWO_PI, cs = Mth.cos(an), sn = Mth.sin(an), cap = caps(t, p);
            float w = o[6] * (1 + 0.05F * wob(t * 9, seed + (cs > 0 ? 50 : 0))) * cap, h = Math.min(o[6] * 0.40F, 0.10F + o[6] * 0.14F) * cap * (1 - 0.7F * gone);
            c.set(o[0] + side[0] * cs * w + o[3] * sn * h, o[1] + side[1] * cs * w + o[4] * sn * h, o[2] + side[2] * cs * w + o[5] * sn * h);
            float up = side[1] * cs * 0.75F + o[4] * sn + Math.max(0, sn) * 0.45F, sheen = (float) Math.pow(Mth.clamp(up, 0, 1), 7);
            c.heat = moto + (moto > 0.5F ? 0.6F : 1.1F) * sheen;
            c.erode = Mth.clamp(gone * 1.15F + (harai ? 0.62F * CoreCurve.smooth((t - 0.66F) / 0.34F) * (0.35F + 0.65F * Math.abs(cs)) : 0), 0, 1);
        });
    }
}
