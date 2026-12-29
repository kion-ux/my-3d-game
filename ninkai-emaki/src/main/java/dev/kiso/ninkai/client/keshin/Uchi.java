package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.StageGl;
import dev.kiso.ninkai.keshin.Keshin;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;

/** 面の内側から見た画面。木の裏が迫り、目の穴だけが光になり、やがて押し広げられる */
final class Uchi {
    @Nullable private static FxShader shader;
    /** この絵を出している見せ場。null なら出ていない */
    @Nullable static Hirogari show;

    private Uchi() {}

    static void init() {
        StageGl.OVERLAYS.add(Uchi::draw);
    }

    static void reload(ResourceManager rm) {
        if (shader != null) shader.delete();
        shader = FxShader.load(rm, "fx_screen", "keshin_uchi");
    }

    /** x y=面の中心 size=大きさ roll=傾き（度） open=押し広げ dark=闇 fire=内の火 */
    record Koma(float x, float y, float size, float roll, float open, float dark, float fire) {}

    private static void draw(float partial) {
        Hirogari h = show;
        if (h == null || shader == null) return;
        if (h.over()) {
            show = null;
            return;
        }
        Koma k = h.inside(partial);
        if (k == null) return;
        float[] e = eyes(h.kind());
        Nui.Iro iro = Nui.Iro.of(h.kind());
        float time = (float) (Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime() % 24000) + partial;
        StageGl.overlay(shader, () -> shader.set("Place", k.x, k.y, k.size, k.roll * 0.0174533F).set("Eye", e[0], e[1], e[2], e[3]).set("Lid", e[4], e[5], e[6], e[7]).set("Open", k.open, k.dark, k.fire, time)
            .set("Wood", 0.46F, 0.27F, 0.16F, 1).set("Power", (iro.inner() >> 16 & 255) / 255F, (iro.inner() >> 8 & 255) / 255F, (iro.inner() & 255) / 255F, 1));
    }

    /** 目の穴の形: 横 / 半幅 / 下の縁 / 開き / 弓なり / 外上がり / 角 / 1=片目 2=七つの星の穴 */
    private static float[] eyes(Keshin k) {
        return switch (k) {
            case HIOUGI -> new float[] {0.72F, 0.50F, 0.02F, 0.30F, 0.30F, 0.07F, 0.70F, 0};
            case MIO -> new float[] {0.68F, 0.44F, 0.12F, 0.22F, -0.10F, -0.05F, 0.60F, 0};
            case CHIHAYA -> new float[] {0.66F, 0.34F, 0.06F, 0.26F, -0.04F, 0.0F, 0.50F, 0};
            case TOONARI -> new float[] {0.70F, 0.48F, 0.04F, 0.38F, -0.12F, 0.12F, 0.55F, 1};
            case IWATO -> new float[] {0.72F, 0.46F, 0.02F, 0.24F, 0.26F, -0.04F, 0.80F, 0};
            // 目が無い。七つの小さな穴が北斗に並ぶ（2=星の穴。並びは絵の側で決まっている）
            case HOKUSHIN -> new float[] {0.40F, 0.50F, 0.10F, 0.20F, 0, 0, 0.60F, 2};
        };
    }
}
