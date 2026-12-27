package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 雪月花の太刀と鞘。寸法は px、握りが原点、切先は -Z、刃は -Y。濡れたような藍の鞘に三日月の透かし鍔、刀身は霜を吹いた鋼 */
final class Tachi {
    static final float LONG = 27.5F, FROM = 2.3F;
    private static final FxRamp HAGANE = FxRamp.stops(0F, 0x0C1830, 0.24F, 0x33507A, 0.46F, 0x7E9FC4, 0.66F, 0xC4D8EA, 0.84F, 0xF2F9FF, 1F, 0xFFFFFF),
        URUSHI = FxRamp.stops(0F, 0x04060F, 0.35F, 0x0D1736, 0.62F, 0x24407C, 0.84F, 0x7FA0DA, 1F, 0xF0F6FF), GIN = FxRamp.stops(0F, 0x2A2F3E, 0.35F, 0x747C92, 0.65F, 0xC9CFDC, 1F, 0xFFFFFF), ITO = FxRamp.stops(0F, 0x0E1430, 0.4F, 0x27376E, 0.75F, 0x5C74B8, 1F, 0xC8D4F2);
    private final Kata mi = new Kata().sheet(0.05F), hamon = new Kata(), tsuba = new Kata().sheet(0.12F), tsuka = new Kata().sheet(0.14F), hishi = new Kata().sheet(0.2F), saya = new Kata().sheet(0.06F), kana = new Kata().sheet(0.1F);
    private final FxStyle steel = metal("noise", HAGANE), lacquer = metal("noise", URUSHI), silver = metal("noise", GIN), cloth = FxStyle.tile("nuno").ramp(ITO).glow(0).lit(0.4F).soft(0).solid(true), same = FxStyle.tile("nuno").ramp(Koori.YUKI).heat(1.1F).glow(0).lit(0.4F).soft(0).solid(true), frost = FxStyle.sprite("shimo_hashiri").ramp(Koori.SHIMO).heat(1.2F).glow(0.30F).bloom(0.5F).lit(0).soft(0).bias(0.004F);
    private float shown = -1;

    private static FxStyle metal(String t, FxRamp r) {
        return FxStyle.tile(t).calm(0.72F).ramp(r).glow(0.02F).bloom(0.12F).lit(0.25F).soft(0).solid(true);
    }

    /** 反り。t=0 鍔元 1 切先 */
    private static float sori(float t) {
        return 2.4F * t * t;
    }

    Tachi() {
        int n = 14;
        float[][] p = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, tip = CoreCurve.clamp((t - 0.90F) / 0.10F), w = 1.55F - 0.45F * t, y = sori(t), back = y + w * 0.5F;
            p[i] = new float[]{back, Mth.lerp(0.62F, y - w * 0.5F, back), Mth.lerp(tip * tip, y - w * 0.5F, back - 0.04F), 0.27F * (1 - 0.3F * t) * (1 - tip), -FROM - LONG * t, t};
        }
        for (int i = 0; i < n; i++) {
            float[] a = p[i], b = p[i + 1];
            for (int s = -1; s <= 1; s += 2) {
                mi.paint(1, 0.55F, 1).quad(s * a[3], a[1], a[4], s * b[3], b[1], b[4], 0, b[0], b[4], 0, a[0], a[4]);
                mi.paint(1, 1.35F, 1).quad(0, a[2], a[4], 0, b[2], b[4], s * b[3], b[1], b[4], s * a[3], a[1], a[4]);
                float o = s * 0.04F;
                hamon.put(o + s * 0.05F, a[2], a[4], 0.15F, 1 - a[5], 1);
                hamon.put(o + s * 0.05F, b[2], b[4], 0.15F, 1 - b[5], 1);
                hamon.put(s * b[3] + o, b[1], b[4], 0.85F, 1 - b[5], 1);
                hamon.put(s * a[3] + o, a[1], a[4], 0.85F, 1 - a[5], 1);
            }
        }
        // 鍔: 欠けた月。輪の内に、ずれた円の透かし
        int m = 18;
        for (int i = 0; i < m; i++) {
            float a = i * Mth.TWO_PI / m, b = (i + 1) * Mth.TWO_PI / m, r = 2.35F;
            float[] A = tsuki(a, r), B = tsuki(b, r);
            for (int s = -1; s <= 1; s += 2) {
                float z = -2 + s * 0.17F;
                tsuba.paint(s < 0 ? 1 : 0.8F, 1, 1).quad(A[2], A[3], z, B[2], B[3], z, B[0], B[1], z, A[0], A[1], z);
            }
            tsuba.paint(0.7F, 1.3F, 1).quad(A[0], A[1], -2.17F, B[0], B[1], -2.17F, B[0], B[1], -1.83F, A[0], A[1], -1.83F);
        }
        tsuba.paint(1, 1.1F, 1).box(0, 0, -2, 0.62F, 0.95F, 0.24F);
        // 柄: 鮫皮に藍の菱巻き、銀の柄頭
        tsuka.box(0, -0.03F, 1.9F, 0.42F, 0.70F, 3.8F);
        for (int i = 0; i < 6; i++) for (int s = -1; s <= 1; s += 2) {
            float z = -1.1F + i * 1.2F, x = s * 0.44F;
            hishi.quad(x, -0.42F, z, x, -0.04F, z + 0.38F, x, 0.34F, z, x, -0.04F, z - 0.38F);
        }
        kana.paint(1, 1.1F, 1).box(0, -0.03F, 5.8F, 0.50F, 0.78F, 0.32F);
        // 鞘: 刀身と同じ反り。鯉口・栗形・小尻は銀
        for (int i = 0; i < 12; i++) {
            float a = i / 12F, b = (i + 1) / 12F, za = -FROM - 0.2F - (LONG + 1.4F) * a, zb = -FROM - 0.2F - (LONG + 1.4F) * b;
            fuda(saya, sori(a), za, 1.10F - 0.22F * a, sori(b), zb, 1.10F - 0.22F * b);
        }
        fuda(kana, 0, -FROM, 1.20F, sori(0.03F), -FROM - 1.1F, 1.20F);
        fuda(kana, sori(0.97F), -FROM - (LONG + 1.4F) * 0.97F, 0.98F, sori(1.02F), -FROM - (LONG + 1.4F) * 1.02F, 0.94F);
        kana.box(0.66F, sori(0.2F), -FROM - LONG * 0.2F, 0.22F, 0.34F, 0.75F);
    }

    /** 月の輪の外の点と内の点 */
    private static float[] tsuki(float a, float r) {
        float x = Mth.sin(a), y = Mth.cos(a), in = 0.62F + 0.30F * Math.max(0, Mth.cos(a - 0.9F));
        return new float[]{x * r, y * r, x * r * in * 0.98F, y * r * in * 0.98F};
    }

    /** 平たい八角の筒ひと節 */
    private static void fuda(Kata k, float ya, float za, float ha, float yb, float zb, float hb) {
        for (int i = 0; i < 8; i++) {
            float a = (i + 0.5F) * Mth.TWO_PI / 8, b = (i + 1.5F) * Mth.TWO_PI / 8, t = 0.62F, up = Mth.cos((a + b) / 2);
            k.paint(0.80F + 0.20F * up, 0.85F + 0.55F * Math.max(0, up), 1).quad(Mth.sin(a) * ha * t, ya + Mth.cos(a) * ha, za, Mth.sin(b) * ha * t, ya + Mth.cos(b) * ha, za, Mth.sin(b) * hb * t, yb + Mth.cos(b) * hb, zb, Mth.sin(a) * hb * t, yb + Mth.cos(a) * hb, zb);
        }
    }

    /** d は握りの骨の局所(px)。len=鞘から出ている長さ 0..1、gone=散り 0..1、flash=閃き */
    void draw(FxDraw d, float len, float gone, float flash, Vec3 sun) {
        if (len != shown) {
            shown = len;
            for (Kata k : new Kata[]{mi, hamon}) for (int o = 0; o < k.n; o += 9) k.v[o + 8] = (-k.v[o + 2] - FROM) / LONG > len + 0.001F ? 1 : 0;
        }
        float g = CoreCurve.clamp(gone);
        Koori.facets(d, cloth.erode(g), tsuka, sun, 0);
        Koori.facets(d, same.erode(g), hishi, sun, 0);
        Koori.facets(d, silver.heat(1.1F + 0.6F * flash).erode(g), tsuba, sun, 1.2F);
        if (len <= 0) return;
        Koori.facets(d, steel.heat(1.05F + 0.9F * flash).erode(g), mi, sun, 2.0F);
        Koori.facets(d, frost.erode(g).alpha(0.45F + 0.55F * flash), hamon, sun, 0);
    }

    void saya(FxDraw d, float gone, Vec3 sun) {
        float g = CoreCurve.clamp(gone);
        Koori.facets(d, lacquer.erode(g), saya, sun, 1.4F);
        Koori.facets(d, silver.heat(1.1F).erode(g), kana, sun, 1.0F);
    }
}
