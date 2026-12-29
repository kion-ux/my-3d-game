package dev.kiso.ninkai.client.keshin;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 北辰の道具。柄の曲がりも器の角も七つ星の並びのままの大柄杓と、小さな水鏡 */
final class Hishaku {
    /** 七つ星の場所（柄杓の座標の y z）。貪狼 巨門 禄存 文曲 廉貞 武曲 破軍 の順。口は -Z を向く */
    static final float[][] HOSHI = {{3.99F, -0.55F}, {3.83F, 0.45F}, {2.67F, 0.45F}, {2.51F, -0.55F}, {1.45F, -0.66F}, {0.45F, -0.40F}, {-1.45F, 0.35F}};
    /** 器の芯と、口の高さ・半径 */
    static final float NAKA = 3.25F, KUCHI = 0.55F, HIRO = 0.74F;
    private static final float[] SOTO = {0.74F, 0.55F, 0.72F, 0.30F, 0.68F, 0F, 0.62F, -0.32F, 0.52F, -0.44F}, UCHI = {0.70F, 0.55F, 0.68F, 0.28F, 0.63F, 0F, 0.56F, -0.28F, 0F, -0.36F};
    private static final float[] FUCHI = {0.70F, 0.55F, 0.72F, 0.60F, 0.77F, 0.59F, 0.79F, 0.54F, 0.75F, 0.49F}, TAMA = {0F, 0.10F, 0.075F, 0.07F, 0.10F, 0F, 0.075F, -0.07F, 0F, -0.10F};
    private static final float[] WA = {0.99F, 0.05F, 1.02F, 0.11F, 1.10F, 0.10F, 1.14F, 0.02F, 1.10F, -0.07F, 1.00F, -0.10F};
    private static final Matrix4f T = new Matrix4f();
    private static final Vector3f A = new Vector3f(), B = new Vector3f(), X = new Vector3f(), Y = new Vector3f(), N = new Vector3f();

    private Hishaku() {}

    /** @param far 遠くから見ている（割りを粗く） */
    static void shaku(Nui.Fude f, Matrix4f m, boolean far) {
        for (int i = 3; i < 6; i++) e(f, m, HOSHI[i], HOSHI[i + 1], 0.094F - 0.006F * (i - 3), (i - 3) * 160 + 10, 150, far ? 5 : 8);
        // 器を柄に留める、銀の帯二本
        Katachi.box(f, m, 0, 2.52F, -0.30F, 0.10F, 0.035F, 0.30F, GIN, GIN, GIN, false);
        Katachi.box(f, m, 0, 2.60F, 0.10F, 0.07F, 0.030F, 0.36F, GIN, GIN, GIN, false);
        int n = far ? 12 : 24;
        T.set(m).translate(0, NAKA, 0).rotateX(-Mth.HALF_PI);
        Katachi.lathe(f, T, SOTO, n, 512, 512, 512, 64, 1, 0);
        Katachi.disc(f, T, 0.52F, -0.44F, -0.03F, n, 256, 256, 225, -1);
        Katachi.lathe(f, T, UCHI, n, 256, 577, 256, 60, -1, 0);
        Katachi.lathe(f, T, FUCHI, n, 0, 580, 256, 50, 1, 0);
        for (float[] h : HOSHI) Katachi.lathe(f, T.set(m).translate(0, h[0], h[1]), TAMA, far ? 6 : 10, 0, 580, 256, 50, 1, 0);
        // 柄の端の、銀の石突
        Katachi.lathe(f, T.set(m).translate(0, -1.45F, 0.35F).rotateX(-0.38F), new float[] {0.06F, 0.02F, 0.10F, -0.06F, 0.09F, -0.24F, 0.05F, -0.38F, 0F, -0.50F}, far ? 6 : 10, 0, 580, 256, 50, 1, 0);
    }

    private static final float[] GIN = {8, 584, 100, 40};

    /** 二つの星の間の柄。絵は横が長さ */
    private static void e(Nui.Fude f, Matrix4f m, float[] a, float[] b, float r, float px, float pw, int sides) {
        A.set(0, a[0], a[1]);
        B.set(0, b[0], b[1]);
        N.set(B).sub(A).normalize();
        X.set(1, 0, 0);
        Y.set(N).cross(X).normalize();
        for (int i = 0; i < sides; i++) {
            float p = i * Mth.TWO_PI / sides, q = (i + 1) * Mth.TWO_PI / sides;
            for (int k = 0; k < 4; k++) {
                float w = k == 0 || k == 3 ? p : q, c = Mth.cos(w), s = Mth.sin(w), nx = X.x * c + Y.x * s, ny = X.y * c + Y.y * s, nz = X.z * c + Y.z * s;
                Vector3f o = k < 2 ? A : B;
                Katachi.put(f, m, o.x + nx * r, o.y + ny * r, o.z + nz * r, nx, ny, nz, px + (k < 2 ? 0 : pw), 514 + 60F * (k == 0 || k == 3 ? i : i + 1) / sides);
            }
        }
    }

    /** 水鏡。+Z が水の面。size 1 で半径 1 ブロックほど */
    static void kagami(Nui.Fude f, Matrix4f m, float size, float spin, boolean far) {
        T.set(m).scale(size, size, 0.4F + 0.6F * Math.min(1, size)).rotateX(Mth.HALF_PI).rotateY(spin);
        int n = far ? 20 : 40;
        Katachi.disc(f, T, 1.01F, 0.03F, 0, n, 768, 256, 250, 1);
        Katachi.disc(f, T, 1.02F, -0.09F, -0.05F, n, 256, 256, 250, -1);
        Katachi.lathe(f, T, WA, n, 512, 578, 512, 60, 1, 0);
    }
}
