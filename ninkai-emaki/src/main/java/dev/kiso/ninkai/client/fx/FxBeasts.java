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

    /** 炎の大蛇。頭の模型は呼ぶ側で動かせる（clip: slither / hiss / bite。鎌首は {@code rear(1, 太さ×9)} と kamakubi / ikaku を組で） */
    public static FxSerpent enja(FxModel head, float length, float radius, FxRamp ramp) {
        FxStyle flames = FxStyle.tile("flame", "noise").uvA(1F, 0.7F).scrollA(0.02F, 0.05F).uvB(1.6F, 0.9F).scrollB(0.03F, 0.08F).warp(0.4F).ramp(ramp).heat(1.25F).glow(0.35F).edgeSoft(0.12F).bloom(0.7F);
        return new FxSerpent(length, radius).girth(FxSerpent.SNAKE)
            .back(burning(FxSerpent.skin("jutsu/enja_se", ramp)))
            .belly(FxSerpent.skin("jutsu/enja_hara", ramp).flow("flame", 0.35F).uvB(0.8F, 0.6F).scrollB(0F, 0.04F).heat(1.25F).bloom(0.5F))
            .fin(new FxSerpent.Fin(flames).height(radius * 1.2F).range(0.20F, 0.97F).rake(1.1F).flutter(0.35F, 2.2F, 0.45F).heat(1.0F, 0.55F).fray(1F))
            .head(head, burning(head.skin(ramp)))
            .slither(radius * 1.5F, length * 0.42F);
    }

    /** 炎の龍。頭の clip: fly / roar / bite。口は head.at("mouth")、喉の奥は "throat" */
    public static FxSerpent enryuu(FxModel head, float length, float radius, FxRamp ramp) {
        FxStyle flames = FxStyle.tile("flame", "noise").uvA(1F, 0.7F).scrollA(0.02F, 0.05F).uvB(1.6F, 0.9F).scrollB(0.03F, 0.08F).warp(0.4F).ramp(ramp).heat(1.25F).glow(0.35F).edgeSoft(0.12F).bloom(0.7F);
        FxModel fore = legs("enryuu_ashi", 1F), hind = legs("enryuu_ashi", 0.9F);
        FxStyle ridge = burning(FxSerpent.skin("jutsu/enryuu_hire", ramp)).heat(1.2F);
        return new FxSerpent(length, radius).girth(FxSerpent.DRAGON)
            .back(burning(FxSerpent.skin("jutsu/enryuu_se", ramp)))
            .belly(FxSerpent.skin("jutsu/enryuu_hara", ramp).flow("flame", 0.35F).uvB(0.8F, 0.6F).scrollB(0F, 0.04F).heat(1.25F).bloom(0.5F))
            .fin(new FxSerpent.Fin(ridge).height(radius * 1.25F).range(0F, 0.95F).rake(0.4F).flutter(0.08F, 1.6F, 0.25F).tile(radius * 4F))
            .fin(new FxSerpent.Fin(flames).height(radius * 1.7F).range(0F, 0.98F).rake(1.2F).flutter(0.35F, 2.2F, 0.45F).heat(0.95F, 0.5F).fray(1F))
            .head(head, burning(head.skin(ramp)))
            .attach(fore, 0.22F, 0F, 1F, burning(fore.skin(ramp)))
            .attach(hind, 0.60F, 0F, 0.95F, burning(hind.skin(ramp)))
            .swim(radius * 1.1F, length * 0.45F, 0.16F);
    }

    /** 水に使う共通の流れ */
    public static FxStyle flowing(FxStyle s) {
        return s.flow("water", 0.42F).uvB(0.9F, 0.7F).scrollB(0.004F, 0.03F).bloom(0.3F);
    }

    /** 水の龍（水龍・昇龍）。頭の clip: fly / roar / bite。尾びれと、水かきの背びれ・腹びれ付き */
    public static FxSerpent suiryuu(FxModel head, float length, float radius, FxRamp ramp) {
        FxModel tail = new FxModel("jutsu/suiryuu_o").play("sway"), fore = legs("suiryuu_ashi", 1F), hind = legs("suiryuu_ashi", 0.9F);
        FxStyle web = flowing(FxSerpent.skin("jutsu/suiryuu_hire", ramp)).heat(1.15F);
        FxStyle spray = FxStyle.tile("foam", "noise").uvA(0.8F, 0.8F).scrollA(0.02F, 0.03F).uvB(1.4F, 0.9F).scrollB(0.03F, 0.05F).warp(0.3F).ramp(ramp).heat(1.3F).edgeSoft(0.10F).bloom(0.4F);
        return new FxSerpent(length, radius).girth(FxSerpent.DRAGON)
            .back(flowing(FxSerpent.skin("jutsu/suiryuu_se", ramp)))
            .belly(FxSerpent.skin("jutsu/suiryuu_hara", ramp).flow("water", 0.25F).uvB(0.8F, 0.6F).scrollB(0F, 0.03F).heat(1.35F))
            .fin(new FxSerpent.Fin(web).height(radius * 1.55F).range(0F, 0.96F).rake(0.7F).flutter(0.16F, 1.8F, 0.22F).tile(radius * 4.4F))
            .fin(new FxSerpent.Fin(spray).height(radius * 0.9F).range(0.02F, 0.98F).rake(1.3F).flutter(0.3F, 2.6F, 0.35F).heat(0.9F, 0.6F).fray(1F))
            .fin(new FxSerpent.Fin(web).angle(180F).height(radius * 0.8F).range(0.55F, 0.96F).rake(0.8F).flutter(0.16F, 1.8F, 0.22F).tile(radius * 3F))
            .head(head, flowing(head.skin(ramp)))
            .tail(tail, 1F, flowing(tail.skin(ramp)))
            .attach(fore, 0.22F, 0F, 1F, flowing(fore.skin(ramp)))
            .attach(hind, 0.60F, 0F, 0.95F, flowing(hind.skin(ramp)))
            .swim(radius * 1.3F, length * 0.5F, 0.13F);
    }

    private static FxModel legs(String name, float speed) {
        return new FxModel("jutsu/" + name).play("drift", speed);
    }
}
