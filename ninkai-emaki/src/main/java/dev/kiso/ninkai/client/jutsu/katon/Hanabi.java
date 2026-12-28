package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 打ち上げ花火の星。一粒ずつが空気に止められながら飛び、重さで垂れ、自分の通った跡に火の尾を残す。
 * 場所は時刻だけで決まるので、尾は「少し前の自分」を結べばよい。
 */
public final class Hanabi {
    public static final FxRamp KIN = FxRamp.stops(0F, 0x1C0A04, 0.25F, 0x6A3208, 0.48F, 0xD07E1C, 0.70F, 0xFFBE48, 0.88F, 0xFFE9A4, 1F, 0xFFFFF2);
    public static final FxRamp BENI = FxRamp.stops(0F, 0x2A0208, 0.32F, 0x9C1020, 0.58F, 0xF03A2C, 0.80F, 0xFF9468, 1F, 0xFFF0E0);
    public static final FxRamp RURI = FxRamp.stops(0F, 0x060C30, 0.32F, 0x1C48C8, 0.58F, 0x4E9CFF, 0.80F, 0xB4E2FF, 1F, 0xF4FCFF);
    public static final FxRamp MOMO = FxRamp.stops(0F, 0x2A0626, 0.32F, 0xA81C7C, 0.58F, 0xFF4EA6, 0.80F, 0xFFAED4, 1F, 0xFFF4F8);
    public static final FxRamp FUJI = FxRamp.stops(0F, 0x140630, 0.32F, 0x5A20B4, 0.58F, 0xA656F0, 0.80F, 0xDCAEFF, 1F, 0xFBF2FF);
    public static final FxRamp TAKE = FxRamp.stops(0F, 0x04201A, 0.32F, 0x0E7A5C, 0.58F, 0x36CE94, 0.80F, 0xA8F5CC, 1F, 0xF0FFF6);
    public static final FxRamp GIN = FxRamp.stops(0F, 0x10142A, 0.32F, 0x5A688E, 0.58F, 0xB4C4E4, 0.80F, 0xEAF2FF, 1F, 0xFFFFFF);

    private static final FxPath PATH = new FxPath();
    public final Vec3 o;
    public final int n;
    /** 飛ぶ向き × 届く距離 */
    public final float[] x, y, z;
    /** 空気の重さ（大きいほど一気に開いて止まる）と、落ちる速さ */
    public float drag = 0.17F, fall = 0.05F;

    private Hanabi(Vec3 o, int n) {
        this.o = o;
        this.n = n;
        x = new float[n];
        y = new float[n];
        z = new float[n];
    }

    /** 玉に隙間なく詰めた星。どの向きにも同じ間で飛ぶ。wob=届く距離のばらつき */
    public static Hanabi tama(Vec3 o, int n, float r, float wob, int seed) {
        Hanabi h = new Hanabi(o, n);
        for (int i = 0; i < n; i++) {
            float v = 1 - 2 * (i + 0.5F) / n, a = i * 2.39996F + seed, q = Mth.sqrt(1 - v * v), rr = r * (1 + (hash(i * 7 + seed) - 0.5F) * wob);
            h.x[i] = Mth.cos(a) * q * rr;
            h.y[i] = v * rr;
            h.z[i] = Mth.sin(a) * q * rr;
        }
        return h;
    }

    public Hanabi air(float drag, float fall) {
        this.drag = drag;
        this.fall = fall;
        return this;
    }

    public static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F + 4.1F) * 43758.547F);
    }

    public Vec3 at(int i, float t) {
        float f = 1 - (float) Math.exp(-drag * t);
        return o.add(x[i] * f, y[i] * f - fall * (t - f / drag), z[i] * f);
    }

    /** 火の尾の素材。u=通った向き */
    public static FxStyle o(FxRamp ramp) {
        return FxStyle.sprite("hanabi_o").ramp(ramp).glow(0.86F).bloom(0.9F).lit(0).soft(0);
    }

    public static FxStyle ten(FxRamp ramp) {
        return FxStyle.glow().ramp(ramp).glow(1).bloom(1.1F).lit(0).soft(0);
    }

    /** 星 i の尾。len=何tick前まで残るか、cut=古い端が消えた時刻、w=幅の半分 */
    public void tail(FxDraw d, FxStyle s, int i, float t, float len, float w, int seg) {
        float a = Math.max(0, t - len);
        if (t - a < 0.3F) return;
        PATH.clear();
        for (int j = 0; j <= seg; j++) {
            float u = j / (float) seg, q = Mth.lerp((float) Math.pow(u, 0.75), a, t), f = 1 - (float) Math.exp(-drag * q);
            PATH.add(o.x + x[i] * f, o.y + y[i] * f - fall * (q - f / drag), o.z + z[i] * f, w * (0.35F + 0.65F * u), 1);
        }
        d.ribbon(s.frame((d.time() * 0.7F + i * 1.7F) % 6), PATH);
    }

    /** 開いた瞬間の芯。白い珠と、横へ長い筋 */
    public static void shin(FxDraw d, Vec3 o, FxStyle glow, FxStyle ray, float r, float age, float turn) {
        if (age > 7) return;
        float k = CoreCurve.out(age / 2.5F), e = 1 - age / 7;
        d.billboard(glow.heat(1.5F * e + 0.4F).alpha(e), o, r * (0.55F + 0.55F * k), 0);
        d.billboard(ray.turn(turn).alpha(e * e), o, r * (0.9F + 0.5F * k), 0);
    }
}
