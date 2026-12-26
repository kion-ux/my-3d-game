package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 氷の太刀。寸法は px、握りが原点、切先は -Z、刃は -Y。反りのある透きとおった刀身に、霜の羽が刃文になって走る */
final class Yaiba {
    static final float LONG = 25, FROM = 2.4F;
    private static final FxRamp TSUKA = FxRamp.stops(0F, 0x0A1024, 0.35F, 0x1C2C52, 0.7F, 0x45618E, 1F, 0xC6D8EC);
    final Kata mi = new Kata().sheet(0.045F), hamon = new Kata(), ha = new Kata(), tsuba = new Kata().sheet(0.10F), tsuka = new Kata().sheet(0.12F), hishi = new Kata();
    private final FxStyle ice = Koori.hada().heat(1.42F).alpha(0.58F).bloom(0.3F), frost = FxStyle.sprite("shimo_hashiri").ramp(Koori.SHIMO).heat(1.25F).glow(0.35F).bloom(0.6F).lit(0).soft(0).bias(0.004F), edge = FxStyle.glow().ramp(Koori.SHIMO).heat(1.3F).glow(1).bloom(1).lit(0).soft(0), cloth = FxStyle.tile("nuno").ramp(TSUKA).glow(0).lit(0.7F).soft(0).solid(true), pearl = FxStyle.tile("nuno").ramp(Koori.YUKI).heat(1.2F).glow(0.05F).lit(0.6F).soft(0).solid(true);
    private float grown = -1;

    Yaiba() {
        int n = 14;
        float[][] p = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, tip = CoreCurve.clamp((t - 0.88F) / 0.12F), w = 2.05F - 0.55F * t, y = 2.6F * t * t, back = y + w * 0.45F, cut = Mth.lerp(tip * tip, y - w * 0.55F, back - 0.05F);
            // 背・鎬・刃
            p[i] = new float[]{back, Mth.lerp(0.55F, cut, back), cut, 0.36F * (1 - 0.35F * t) * (1 - tip), -FROM - LONG * t, t};
        }
        for (int i = 0; i < n; i++) {
            float[] a = p[i], b = p[i + 1];
            for (int s = -1; s <= 1; s += 2) {
                mi.paint(1, 0.92F, 1).quad(s * a[3], a[1], a[4], s * b[3], b[1], b[4], 0, b[0], b[4], 0, a[0], a[4]);
                mi.paint(1, 1.18F, 1).quad(0, a[2], a[4], 0, b[2], b[4], s * b[3], b[1], b[4], s * a[3], a[1], a[4]);
                float o = s * 0.05F;
                hamon.put(o, a[2], a[4], 0.12F, 1 - a[5], 1);
                hamon.put(o, b[2], b[4], 0.12F, 1 - b[5], 1);
                hamon.put(s * b[3] + o, b[1] + 0.25F, b[4], 0.88F, 1 - b[5], 1);
                hamon.put(s * a[3] + o, a[1] + 0.25F, a[4], 0.88F, 1 - a[5], 1);
                ha.put(s * 0.02F, a[2] - 0.10F, a[4], 0.5F, 0.3F, 1);
                ha.put(s * 0.02F, b[2] - 0.10F, b[4], 0.5F, 0.3F, 1);
                ha.put(s * 0.02F, b[2] + 0.12F, b[4], 0.5F, 0.7F, 1);
                ha.put(s * 0.02F, a[2] + 0.12F, a[4], 0.5F, 0.7F, 1);
            }
        }
        // 鍔: 六花の結晶
        for (int i = 0; i < 6; i++) {
            float a = i * Mth.PI / 3, x = Mth.sin(a), y = Mth.cos(a);
            tsuba.paint(1, 1.25F, 1).toge(new Vector3f(x * 0.5F, y * 0.5F, -2.0F), new Vector3f(x * 2.7F, y * 2.7F, -2.0F), 0.62F, 4, 2, 0.15F, 0.1F, 0.08F, i);
        }
        tsuba.paint(1, 1.1F, 1).box(0, 0, -2, 0.95F, 1.15F, 0.34F);
        // 柄: 藍の菱巻き。鮫皮の白が菱に覗く
        tsuka.box(0, -0.05F, 1.7F, 0.48F, 0.78F, 3.4F);
        for (int i = 0; i < 5; i++) for (int s = -1; s <= 1; s += 2) {
            float z = -0.9F + i * 1.3F, x = s * 0.50F;
            hishi.quad(x, -0.45F, z, x, -0.05F, z + 0.42F, x, 0.35F, z, x, -0.05F, z - 0.42F);
        }
        tsuba.paint(1, 1.2F, 1).toge(new Vector3f(0, -0.05F, 5.0F), new Vector3f(0, -0.05F, 6.3F), 0.70F, 6, 2, 0.4F, 0.1F, 0.05F, 9);
    }

    /** d は握りの骨の局所(px)。grow=伸び 0..1、gone=散り 0..1、flash=閃き */
    void draw(FxDraw d, float grow, float gone, float flash, Vec3 sun) {
        if (grow != grown) {
            grown = grow;
            for (Kata k : new Kata[]{mi, hamon, ha}) for (int o = 0; o < k.n; o += 9) k.v[o + 8] = CoreCurve.clamp(((-k.v[o + 2] - FROM) / LONG - grow * 1.12F + 0.12F) / 0.12F);
        }
        float g = CoreCurve.clamp(gone);
        Koori.facets(d, cloth.erode(g), tsuka, sun, 0);
        Koori.facets(d, pearl.erode(g), hishi, sun, 0);
        Koori.facets(d, ice.heat(1.42F + 0.5F * flash).erode(g), tsuba, sun, 1.6F);
        Koori.facets(d, ice.heat(1.42F + 0.9F * flash).erode(g), mi, sun, 2.2F);
        Koori.facets(d, frost.erode(g), hamon, sun, 0);
        Koori.facets(d, edge.alpha(0.55F + 0.45F * flash).erode(g), ha, sun, 0);
    }
}
