package dev.kiso.ninkai.client.fx;

/**
 * 術でできた生き物の組み立て見本。そのまま使ってよいし、色階段・大きさ・うねりを変えてもよい。
 * どれも呼ぶたびに新しい1体を作るので、レシピの先頭で1回だけ呼んで使い回す。
 */
public final class FxBeasts {
    private FxBeasts() {}

    /** 炎の色階段（大蛇・炎龍用。{@link FxRamp#FIRE} より影が深く、形の彫りが見える） */
    public static final FxRamp ENJA = FxRamp.stops(0F, 0x1C0304, 0.16F, 0x5E0D08, 0.38F, 0xC92E0A, 0.60F, 0xFF7A1C, 0.80F, 0xFFC95C, 1F, 0xFFFBE4);

    /** 炎の素材に使う共通の流れ */
    public static FxStyle burning(FxStyle s) {
        return s.flow("flame", 0.50F).uvB(1.3F, 0.55F).scrollB(0.006F, 0.045F).bloom(0.55F);
    }

    /** 炎の大蛇。頭の模型は呼ぶ側で動かせる（clip: slither / hiss / bite） */
    public static FxSerpent enja(FxModel head, float length, float radius, FxRamp ramp) {
        FxStyle flames = FxStyle.tile("flame", "noise").uvA(1F, 0.7F).scrollA(0.02F, 0.05F).uvB(1.6F, 0.9F).scrollB(0.03F, 0.08F).warp(0.4F).ramp(ramp).heat(1.25F).glow(0.35F).edgeSoft(0.12F).bloom(0.7F);
        return new FxSerpent(length, radius).girth(FxSerpent.SNAKE)
            .back(burning(FxSerpent.skin("jutsu/enja_se", ramp)))
            .belly(FxSerpent.skin("jutsu/enja_hara", ramp).flow("flame", 0.35F).uvB(0.8F, 0.6F).scrollB(0F, 0.04F).heat(1.25F).bloom(0.5F))
            .fin(new FxSerpent.Fin(flames).height(radius * 1.5F).range(0F, 0.97F).rake(1.1F).flutter(0.35F, 2.2F, 0.45F).heat(1.0F, 0.55F).fray(1F))
            .head(head, burning(head.skin(ramp)))
            .slither(radius * 1.5F, length * 0.42F);
    }

    /** 炎の龍。頭の clip: fly / roar / bite。口は head.at("mouth")、喉の奥は "throat" */
    public static FxSerpent enryuu(FxModel head, float length, float radius, FxRamp ramp) {
        FxStyle flames = FxStyle.tile("flame", "noise").uvA(1F, 0.7F).scrollA(0.02F, 0.05F).uvB(1.6F, 0.9F).scrollB(0.03F, 0.08F).warp(0.4F).ramp(ramp).heat(1.25F).glow(0.35F).edgeSoft(0.12F).bloom(0.7F);
        FxStyle ridge = burning(FxSerpent.skin("jutsu/enryuu_hire", ramp)).heat(1.2F);
        return new FxSerpent(length, radius).girth(FxSerpent.DRAGON)
            .back(burning(FxSerpent.skin("jutsu/enryuu_se", ramp)))
            .belly(FxSerpent.skin("jutsu/enryuu_hara", ramp).flow("flame", 0.35F).uvB(0.8F, 0.6F).scrollB(0F, 0.04F).heat(1.25F).bloom(0.5F))
            .fin(new FxSerpent.Fin(ridge).height(radius * 1.25F).range(0F, 0.95F).rake(0.4F).flutter(0.08F, 1.6F, 0.25F).tile(radius * 4F))
            .fin(new FxSerpent.Fin(flames).height(radius * 1.7F).range(0F, 0.98F).rake(1.2F).flutter(0.35F, 2.2F, 0.45F).heat(0.95F, 0.5F).fray(1F))
            .head(head, burning(head.skin(ramp)))
            .swim(radius * 1.1F, length * 0.45F, 0.16F);
    }
}
