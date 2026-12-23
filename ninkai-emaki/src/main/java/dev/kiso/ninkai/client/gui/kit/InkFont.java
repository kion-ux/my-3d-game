package dev.kiso.ninkai.client.gui.kit;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** UIで使う3つの書体。大きさは「字の高さ（GUI単位）」で指定する。 */
public enum InkFont {
    /** 大筆。術名・里名・呼び出しだけに使う（9未満では使わない） */
    FUDE(10F, 1.8F, 10F, "fude_s", 32F, "fude_m", 64F, "fude_l", 120F),
    /** 明朝。見出し・ラベル・数字 */
    MIDASHI(10F, 1.8F, 10F, "midashi_s", 24F, "midashi_m", 44F, "midashi_l", 80F),
    /** 本文。利用者の選んだバニラのフォントそのまま。大きさは 8 の整数倍か、GUIスケールで割り切れる値にする */
    BODY(8F, 0F, 8F);

    /** フォント定義の1字の高さ */
    final float em;
    /** 描画基準(y=0)から字の箱の上端まで */
    final float lift;
    final float box;
    private final ResourceLocation[] ids;
    private final float[] px;
    /** Component に付けて使う時の ID（ツールチップなど、キットを通さない場所用） */
    public final ResourceLocation id;

    InkFont(float em, float lift, float box, Object... raster) {
        this.em = em;
        this.lift = lift;
        this.box = box;
        ids = new ResourceLocation[Math.max(1, raster.length / 2)];
        px = new float[ids.length];
        if (raster.length == 0) {
            ids[0] = Minecraft.DEFAULT_FONT;
            px[0] = 8F;
            id = Minecraft.DEFAULT_FONT;
        } else {
            for (int i = 0; i < ids.length; i++) {
                ids[i] = NkId.of((String) raster[i * 2]);
                px[i] = (Float) raster[i * 2 + 1];
            }
            id = NkId.of(name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** 画面の実画素で size px の字を描くのに足りる、いちばん小さい版 */
    int variant(float screenPx) {
        for (int i = 0; i < px.length; i++) {
            if (px[i] >= screenPx * 0.92F) return i;
        }
        return px.length - 1;
    }

    ResourceLocation font(int variant) {
        return ids[variant];
    }

    boolean crisp() {
        return this == BODY;
    }
}
