package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.Random;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 火遁の術で使い回す「炎の筆づかい」。芯のある火柱、縁で巻く火の舌、線香花火の松葉 */
final class Homura {
    /** 火の粉・松葉: 焦げた赤 → 橙 → 金 → 白 */
    static final FxRamp SPARKS = FxRamp.stops(0F, 0x6E1206, 0.28F, 0xE0480F, 0.55F, 0xFF8F26, 0.80F, 0xFFD06A, 1F, 0xFFF9DC);
    static final FxRamp SOOT = FxRamp.stops(0F, 0x0B0706, 0.45F, 0x1E1512, 0.8F, 0x4A3A33, 1F, 0x7A675C);

    private Homura() {}

    /** 塗りの炎。模様は +v（根元→先）へ流れる */
    static FxStyle fire(FxRamp ramp, float u, float v, float speed) {
        return FxStyle.tile("flame", "noise").uvA(u, v).scrollA(0.004F, speed).uvB(u + 1, v * 1.4F).scrollB(-0.006F, speed * 1.5F).warp(0.45F).calm(0.5F).ramp(ramp).glow(0.1F).bloom(0.35F).edgeSoft(0.10F);
    }

    /** 蝋燭の炎の輪郭。v=0..1 の太さ（腹で1） */
    static float candle(float v) {
        float w = v < 0.34F ? Mth.lerp(CoreCurve.smooth(v / 0.34F), 0.60F, 1F) : (float) Math.pow(1 - (v - 0.34F) / 0.66F, 1.12) * (1 + 0.42F * (v - 0.34F) / 0.66F);
        return w + 0.60F * (float) Math.exp(-v * 20);
    }

    /**
     * 立ち昇る炎の胴。置いた所から +Y へ高さ h、腹の半径 r。塊が下から上へ送られ、先ほど大きく揺れて千切れる。
     * hot0/hot1=根元と先の熱、tear=先の千切れ 0..1
     */
    static void body(FxDraw d, FxStyle s, int segs, int rows, float r, float h, float a, float seed, float twist, float hot0, float hot1, float tear) {
        d.lathe(s, segs, rows, (u, v, o) -> {
            float lump = 1 + 0.13F * Mth.sin(v * 9.5F - a * 0.95F + seed) + 0.10F * Mth.sin(u * 2 * Mth.TWO_PI + v * 7 - a * 0.6F + seed * 2);
            o.set(r * candle(v) * lump, h * v, 1, Mth.lerp((float) Math.pow(v, 0.8), hot0, hot1));
            o.dx = Mth.sin(v * 4.4F - a * 0.46F + seed) * r * 0.55F * v;
            o.dz = Mth.cos(v * 3.8F - a * 0.39F + seed * 1.7F) * r * 0.55F * v;
            o.du = twist * v;
            o.erode = tear * CoreCurve.smooth((v - 0.45F) / 0.55F);
        });
    }

    /** 迦楼羅炎のように外へ巻く火の舌。胴の面に沿って n 枚が昇りながら育ち、先を丸めて消える */
    static void curls(FxDraw d, FxStyle s, int n, float r, float h, float a, float speed, float size, float gone) {
        for (int i = 0; i < n; i++) {
            float q = Mth.frac(a * speed + i * 0.618F), v = 0.06F + 0.72F * q, k = CoreCurve.smooth(q / 0.25F) * (1 - 0.35F * q), burn = Math.max(gone, CoreCurve.smooth((q - 0.62F) / 0.38F));
            if (burn >= 0.98F || k <= 0.02F) continue;
            d.push().rotY(i * 137.5F + a * 3.2F).move(0, h * v, r * candle(v) * 0.70F).petal(s, size * k, size * 0.58F * k, 82 - 20 * q, -95 - 130 * q, 0.35F, 0.45F, burn).pop();
        }
    }

    private static final FxPath PATH = new FxPath(), WIDE = new FxPath();
    private static final float[] WIDTHS = new float[8];

    /**
     * 線香花火の松葉。中心から弾けた線が、先で割れ、さらに割れて、根元から順に消える。
     * under は昼の明るい背景でも線を読ませる焦げた下描き（要らなければ null）。axis のまわり wide°×tall° に n 本（axis=null なら四方八方）。k=進み 0..1
     */
    static void needles(FxDraw d, FxStyle under, FxStyle s, Vec3 at, Vec3 axis, float wide, float tall, int n, float len, float width, float k, int seed) {
        if (k <= 0 || k >= 1) return;
        Random r = new Random(seed * 7919L + 17);
        Vec3 side = null, up = null;
        if (axis != null) {
            side = Math.abs(axis.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(-axis.z, 0, axis.x).normalize();
            up = side.cross(axis).normalize();
        }
        for (int i = 0; i < n; i++) {
            Vec3 dir;
            if (axis == null) {
                dir = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            } else {
                double y = Math.toRadians(((i + r.nextFloat()) / n - 0.5) * wide), p = Math.toRadians((r.nextFloat() - 0.5) * tall);
                dir = axis.add(side.scale(Math.tan(y))).add(up.scale(Math.tan(p))).normalize();
            }
            needle(d, under, s, at, dir, len * (0.55F + 0.45F * r.nextFloat()), width, k * (1.12F - 0.12F * r.nextFloat()), r, 0);
        }
    }

    private static void needle(FxDraw d, FxStyle under, FxStyle s, Vec3 at, Vec3 dir, float len, float width, float k, Random r, int depth) {
        float head = CoreCurve.out(k / 0.55F), tail = CoreCurve.smooth((k - 0.22F) / 0.62F);
        Vec3 e = dir.add(0, -0.10 * len, 0).scale(len);
        if (head - tail > 0.02F && k > 0) {
            PATH.clear();
            int m = depth == 0 ? 4 : 2;
            for (int j = 0; j <= m; j++) {
                float q = tail + (head - tail) * j / m;
                WIDTHS[j] = width * (0.35F + 0.65F * j / m) * (1 - 0.6F * k);
                PATH.add(at.x + e.x * q, at.y + dir.y * len * q - 0.10 * len * len * q * q, at.z + e.z * q, WIDTHS[j], 1);
            }
            if (under != null) d.ribbon(under, wide(PATH, depth));
            d.ribbon(s, PATH);
        }
        if (depth == 2) return;
        Vec3 tip = new Vec3(at.x + e.x, at.y + dir.y * len - 0.10 * len * len, at.z + e.z);
        int c = depth == 0 ? 3 : 2;
        for (int j = 0; j < c; j++) {
            Vec3 off = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).scale(0.42);
            float l = len * (0.26F + 0.16F * r.nextFloat());
            float kk = (k - 0.24F) / 0.76F;
            if (kk > 0) needle(d, under, s, tip, dir.add(off).normalize(), l, width * 0.72F, kk, r, depth + 1);
            else skip(r, depth + 1);
        }
    }

    /** 下描きは芯より太く。細い枝ほど比を上げて潰れないようにする */
    private static FxPath wide(FxPath p, int depth) {
        WIDE.clear();
        for (int i = 0; i < p.size(); i++) {
            Vec3 v = p.point(i);
            WIDE.add(v.x, v.y, v.z, WIDTHS[i] * (2.3F + 0.3F * depth), 0.85F);
        }
        return WIDE;
    }

    /** まだ出ない枝の分だけ乱数を進める。形が時間で変わらないように */
    private static void skip(Random r, int depth) {
        if (depth == 2) return;
        for (int j = 0; j < 2; j++) {
            r.nextGaussian();
            r.nextGaussian();
            r.nextGaussian();
            r.nextFloat();
            skip(r, depth + 1);
        }
    }
}
