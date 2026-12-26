package dev.kiso.ninkai.client.keshin;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** 千早の鈴。白木の短い柄に、六つの鈴が二段に付く */
final class Suzu {
    /** 鈴ひとつの輪郭（+Y が吊り輪） */
    private static final float[] BELL = {0.00F, 0.27F, 0.13F, 0.24F, 0.22F, 0.12F, 0.245F, 0.00F, 0.262F, -0.03F, 0.245F, -0.06F, 0.21F, -0.16F, 0.12F, -0.235F, 0.00F, -0.26F};
    private static final float[] GRIP = {0.00F, 1.36F, 0.06F, 1.33F, 0.055F, 1.05F, 0.09F, 1.00F, 0.05F, 0.95F, 0.05F, 0.40F, 0.13F, 0.33F, 0.13F, 0.26F, 0.065F, 0.20F, 0.075F, -0.62F, 0.10F, -0.70F, 0.00F, -0.74F};
    private static final Matrix4f T = new Matrix4f();

    private Suzu() {}

    static void bell(Nui.Fude f, Matrix4f m, float size, boolean far) {
        Matrix4f q = size == 1 ? m : new Matrix4f(m).scale(size);
        Katachi.lathe(f, q, BELL, far ? 10 : 16, 0, 320, 512, 128, 1, 0);
        Katachi.box(f, q, 0, 0.32F, 0, 0.055F, 0.075F, 0.022F, SILVER, SILVER, SILVER, false);
    }

    private static final float[] SILVER = {8, 456, 60, 60};

    /** @param ring 鳴った直後の震え 0..1 */
    static void staff(Nui.Fude f, Matrix4f m, float time, float ring, boolean far) {
        Katachi.lathe(f, m, GRIP, 8, 512, 320, 512, 128, 1, 0);
        for (int i = 0; i < 6; i++) {
            boolean top = i >= 4;
            float a = top ? (i - 4) * Mth.PI + 0.6F : i * Mth.HALF_PI, r = top ? 0.27F : 0.42F, y = top ? 1.12F : 0.44F;
            float sx = Mth.sin(a) * r, cz = Mth.cos(a) * r, jig = ring * 0.5F * Mth.sin(time * 2.4F + i * 1.7F) + 0.10F * Mth.sin(time * 0.12F + i);
            // 横木の先に、少しの遊びを持って吊られる
            Katachi.box(f, T.set(m).translate(sx / 2, y + 0.08F, cz / 2).rotateY(a), 0, 0, 0, 0.022F, 0.022F, r / 2, SILVER, SILVER, SILVER, false);
            bell(f, T.set(m).translate(sx, y + 0.08F, cz).rotateY(a).rotateX(jig).rotateZ(jig * 0.6F).translate(0, -0.33F, 0), 0.86F, far);
        }
    }
}
