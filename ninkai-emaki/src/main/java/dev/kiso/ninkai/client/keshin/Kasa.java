package dev.kiso.ninkai.client.keshin;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** 澪の番傘。紙と骨を、開き具合から毎回組み立てる。+Y が石突の先、手元が原点 */
final class Kasa {
    static final float RIB = 3.05F, TOP = 2.75F;
    private static final int RIBS = 28;
    private static final float[] BAMBOO = {8, 452, 480, 88}, BLACK = {520, 452, 480, 88}, SILVER = {8, 552, 200, 60};

    private Kasa() {}

    /** 縁の半径と高さ */
    static float edge(float open) {
        return RIB * Mth.sin(slope(open));
    }

    static float rim(float open) {
        return TOP - RIB * Mth.cos(slope(open));
    }

    private static float slope(float open) {
        return Mth.lerp(Mth.clamp(open, 0, 1.05F), 5.0F, 71.0F) * Mth.DEG_TO_RAD;
    }

    static void draw(Nui.Fude f, Matrix4f m, float open) {
        if (f.gone()) return;
        float a = slope(open), fold = 0.62F * (1 - Mth.clamp(open, 0, 1));
        int rows = 6;
        float[] top = new float[rows * 2 + 2], under = new float[rows * 2 + 2];
        for (int i = 0; i <= rows; i++) {
            float t = i / (float) rows, b = a * (0.86F + 0.14F * t), r = 0.05F + RIB * t * Mth.sin(b), y = TOP - RIB * t * Mth.cos(b) - 0.10F * t * t * open;
            top[i * 2] = r;
            top[i * 2 + 1] = y;
            under[i * 2] = i == rows ? r : r * 0.985F;
            under[i * 2 + 1] = i == rows ? y : y - 0.035F;
        }
        Katachi.lathe(f, m, top, RIBS * 2, 0, 1, 1024, 253, 1, fold);
        Katachi.lathe(f, m, under, RIBS * 2, 0, 257, 1024, 190, -1, fold);
        // 柄・石突・轆轤・受け骨
        Katachi.lathe(f, m, new float[] {0, TOP + 0.42F, 0.05F, TOP + 0.38F, 0.06F, TOP + 0.05F, 0.13F, TOP, 0.13F, TOP - 0.16F, 0.06F, TOP - 0.2F}, 8, 520, 452, 480, 88, 1, 0);
        Katachi.lathe(f, m, new float[] {0.055F, TOP - 0.1F, 0.055F, 0.35F, 0.075F, 0.33F, 0.075F, -0.75F, 0.09F, -0.80F, 0, -0.84F}, 8, 8, 452, 480, 88, 1, 0);
        float run = Mth.lerp(Mth.clamp(open, 0, 1), TOP - 2.35F, TOP - 0.95F), hold = 0.46F, hb = a * 0.92F, hr = RIB * hold * Mth.sin(hb), hy = TOP - RIB * hold * Mth.cos(hb) - 0.05F;
        Katachi.lathe(f, m, new float[] {0.06F, run + 0.10F, 0.15F, run + 0.07F, 0.15F, run - 0.09F, 0.06F, run - 0.12F}, 8, 520, 452, 480, 88, 1, 0);
        for (int i = 0; i < RIBS / 2; i++) {
            float q = i * Mth.TWO_PI / (RIBS / 2F), s = Mth.sin(q), c = Mth.cos(q), w = 0.022F, nx = c, nz = -s;
            for (int side = 0; side < 2; side++) {
                float e = side == 0 ? 1 : -1;
                Katachi.put(f, m, s * 0.12F + nx * w, run, c * 0.12F + nz * w, s, -0.4F * e, c, BAMBOO[0], BAMBOO[1]);
                Katachi.put(f, m, s * hr + nx * w, hy, c * hr + nz * w, s, -0.4F * e, c, BAMBOO[0] + 300, BAMBOO[1]);
                Katachi.put(f, m, s * hr - nx * w, hy, c * hr - nz * w, s, -0.4F * e, c, BAMBOO[0] + 300, BAMBOO[1] + 14);
                Katachi.put(f, m, s * 0.12F - nx * w, run, c * 0.12F - nz * w, s, -0.4F * e, c, BAMBOO[0], BAMBOO[1] + 14);
            }
        }
        // 石突に結んだ藍の糸と、縁から下がる銀の雫
        float er = edge(open), ey = rim(open) - 0.10F * open;
        for (int i = 0; i < RIBS / 2; i++) {
            float q = i * Mth.TWO_PI / (RIBS / 2F);
            Katachi.box(f, m, Mth.sin(q) * er * 0.985F, ey - 0.12F, Mth.cos(q) * er * 0.985F, 0.022F, 0.10F, 0.022F, SILVER, SILVER, SILVER, false);
        }
    }
}
