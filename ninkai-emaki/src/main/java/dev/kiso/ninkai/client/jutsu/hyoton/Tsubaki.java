package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 一輪の椿。花びらを散らさず、花ごと落ちる花。白銀世界でただひとつの赤。原点は花の芯、+Y が花の開く向き、大きさ1で直径およそ2ブロック */
final class Tsubaki {
    static final FxRamp BENI = FxRamp.stops(0F, 0x24030A, 0.18F, 0x5E0815, 0.34F, 0xA41226, 0.50F, 0xD62A3A, 0.68F, 0xF26A6C, 0.86F, 0xFFC4BC, 1F, 0xFFF4F0);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x4A2408, 0.35F, 0xB87418, 0.65F, 0xF2C23E, 0.9F, 0xFFF0A8, 1F, 0xFFFFFF), HA = FxRamp.stops(0F, 0x06160E, 0.3F, 0x123A24, 0.6F, 0x2F7048, 0.85F, 0x9CCBA8, 1F, 0xEFFFF4);
    final Kata hana = new Kata(), shibe = new Kata(), ha = new Kata(), kara = new Kata();
    private final FxStyle red = skin(BENI), gold = skin(KIN), green = skin(HA);
    private Kudake[] ware;

    private static FxStyle skin(FxRamp r) {
        return FxStyle.sprite("tsubaki_ben").ramp(r).heat(1.05F).glow(0.02F).bloom(0.14F).lit(0).soft(0).edgeSoft(0.1F).solid(true).front();
    }

    Tsubaki(int seed) {
        // 花びら: 内に3枚、外に4枚。丸く抱えて、縁がわずかに反る
        for (int i = 0; i < 7; i++) {
            boolean in = i < 3;
            float yaw = (in ? i * 120 + 20 : (i - 3) * 90 + 50) * Mth.DEG_TO_RAD, open = in ? 1.02F : 0.62F, len = in ? 0.86F : 1.06F, wide = in ? 0.52F : 0.66F;
            hana.mat().rotationY(yaw + 0.1F * (Koori.hash(seed + i) - 0.5F));
            petal(hana, len, wide, open, in ? 0.55F : 0.95F, in ? 0.92F : 1.10F, 5, 5);
        }
        // 芯: 筒になった金の蘂
        shibe.cell(8, 8, 40, 40, 64);
        for (int i = 0; i < 22; i++) {
            float a = i * 2.39996F, r = 0.05F + 0.17F * Mth.sqrt(i / 22F), x = Mth.sin(a) * r, z = Mth.cos(a) * r, h = 0.44F + 0.10F * Koori.hash(seed + i * 3);
            shibe.mat().identity();
            shibe.paint(1, 0.85F, 1).box(x, h * 0.5F, z, 0.018F, h * 0.5F, 0.018F).paint(1, 1.6F, 1).box(x * 1.1F, h, z * 1.1F, 0.036F, 0.032F, 0.036F);
        }
        for (int i = 0; i < 2; i++) {
            ha.mat().rotationY(1.1F + i * 2.5F).translate(0, -0.22F, 0.10F);
            petal(ha, 1.20F, 0.34F, -0.05F, -0.35F, 0.8F, 3, 5);
        }
        // 薄い氷の殻
        kara.sheet(0.55F).paint(1, 1, 1).lathe(0, 0, 7, 0.3F, 0.30F, -0.62F, 0.98F, -0.36F, 1.24F, 0.16F, 1.02F, 0.72F, 0.42F, 1.06F, 0.02F, 1.12F);
    }

    private static void petal(Kata k, float len, float wide, float open, float bend, float hot, int cols, int rows) {
        float[] cy = new float[rows + 1], cz = new float[rows + 1];
        for (int j = 1; j <= rows; j++) {
            float a = open + bend * (0.9F - 1.7F * (j - 0.5F) / rows);
            cy[j] = cy[j - 1] + Mth.sin(a) * len / rows;
            cz[j] = cz[j - 1] + Mth.cos(a) * len / rows;
        }
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                float[][] q = new float[4][];
                for (int n = 0; n < 4; n++) {
                    float u = (i + (n == 1 || n == 2 ? 1 : 0)) / (float) cols * 2 - 1, v = (j + (n > 1 ? 1 : 0)) / (float) rows;
                    float w = wide * (float) (Math.pow(v, 0.45) * Math.pow(1.04 - v * 0.98, 0.42)) * 1.28F + 0.05F;
                    int r = Math.round(v * rows);
                    q[n] = new float[]{u * w, cy[r] + u * u * w * 0.34F, cz[r] - u * u * w * 0.20F, (u + 1) / 2, 1 - v, hot * (0.62F + 0.42F * v + 0.22F * u * u)};
                }
                k.shade = 0.90F + 0.10F * ((i + j) % 2);
                for (float[] p : q) k.put(p[0], p[1], p[2], p[3], p[4], p[5]);
                k.shade = 1;
            }
        }
    }

    /** up=花の開く向き spin=茎まわりの回り（度） frost=凍り具合 0..1 */
    void draw(FxDraw d, Vec3 at, Vec3 up, float spin, float size, float frost, boolean deep, FxStyle ice, Vec3 sun) {
        d.at(at).standOn(up).rotY(spin).scale(size);
        Koori.facets(d, red.heat(deep ? 0.66F : 0.86F + 0.04F * frost).glow(deep ? 0 : 0.02F + 0.12F * frost), hana, sun, deep ? 0 : 0.18F * frost);
        Koori.facets(d, gold, shibe, sun, 0);
        Koori.facets(d, green.heat(1 + 0.5F * frost), ha, sun, 0.4F * frost);
        if (frost > 0.02F) Koori.facets(d, ice.erode(1 - frost), kara, sun, 1.0F);
    }

    void crack(int seed) {
        Kudake.Push p = (x, y, z, i, o) -> {
            o[0] = x * (0.05F + 0.07F * Koori.hash(i + seed));
            o[1] = 0.02F + 0.07F * Koori.hash(i * 3 + seed);
            o[2] = z * (0.05F + 0.07F * Koori.hash(i * 7 + seed));
            o[3] = 0;
        };
        ware = new Kudake[]{new Kudake(kara, 0.34F, 160, seed, p), new Kudake(hana, 0.42F, 220, seed + 5, p), new Kudake(shibe, 1, 260, seed + 9, p), new Kudake(ha, 0.5F, 60, seed + 11, p)};
        for (Kudake k : ware) k.gravity = 0.012F;
        ware[0].gravity = 0.022F;
    }

    /** 砕けた後。花びらは殻より遅く、舞いながら落ちる */
    void drawBroken(FxDraw d, Vec3 at, Vec3 up, float spin, float size, float age, FxStyle ice, Vec3 sun) {
        if (ware == null) return;
        float gone = Mth.clamp((age - 34) / 26, 0, 1);
        d.at(at).standOn(up).rotY(spin).scale(size);
        ware[1].draw(d, red.heat(0.96F).erode(gone), age, 0.2F, (float) sun.x, (float) sun.y, (float) sun.z, 0.3F);
        ware[2].draw(d, gold.erode(gone), age, 0.2F, 0, 1, 0, 0);
        ware[3].draw(d, green.erode(gone), age, 0.2F, 0, 1, 0, 0);
        ware[0].draw(d, ice.erode(Mth.clamp((age - 16) / 18, 0, 1)), age, 1.2F, (float) sun.x, (float) sun.y, (float) sun.z, 2.4F);
    }
}
