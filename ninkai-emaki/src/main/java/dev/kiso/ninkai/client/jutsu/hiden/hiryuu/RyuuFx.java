package dev.kiso.ninkai.client.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;

/** 緋の龍の組み立て。模型は緋と金の濃淡まで描き込んであり、{@code heat} で逆光の沈みから白熱までを動かす */
final class RyuuFx {
    /** 頭・脚・尾・背・腹・鬣。heat をまとめて動かすために持っておく */
    final FxModel head = new FxModel("jutsu/hiryuu");
    private final FxStyle skin, legA, legB, tailS, back, belly, crest, flame;
    final FxSerpent body;

    RyuuFx(float length, float radius) {
        FxModel fore = new FxModel("jutsu/hiryuu_ashi").play("hiryuu_ashi/drift"), hind = new FxModel("jutsu/hiryuu_ashi").play("hiryuu_ashi/drift", 0.86F), tail = new FxModel("jutsu/hiryuu_o").play("hiryuu_o/nabiku");
        head.play("hiryuu/oyogu");
        skin = coat(head.skin(HiryuusouFx.HI));
        legA = coat(fore.skin(HiryuusouFx.HI));
        legB = coat(hind.skin(HiryuusouFx.HI));
        tailS = coat(tail.skin(HiryuusouFx.HI));
        back = coat(FxSerpent.skin("jutsu/hiryuu_se", HiryuusouFx.HI));
        belly = coat(FxSerpent.skin("jutsu/hiryuu_hara", HiryuusouFx.HI));
        crest = coat(FxSerpent.skin("jutsu/hiryuu_hire", HiryuusouFx.HI));
        flame = FxStyle.tile("flame", "noise").uvA(1, 0.7F).scrollA(0.02F, 0.05F).uvB(1.6F, 0.9F).scrollB(0.03F, 0.08F).warp(0.4F).ramp(HiryuusouFx.HONO).glow(0.35F).bloom(0.7F).edgeSoft(0.12F);
        body = new FxSerpent(length, radius).girth(FxSerpent.DRAGON).back(back).belly(belly)
            .fin(new FxSerpent.Fin(crest).height(radius * 1.45F).range(0F, 0.965F).rake(0.75F).flutter(0.10F, 1.5F / radius, 0.22F).tile(radius * 4.6F))
            .fin(new FxSerpent.Fin(flame).height(radius * 1.25F).range(0.03F, 0.97F).rake(1.5F).flutter(0.30F, 2.2F / radius, 0.40F).heat(0.75F, 0.35F).fray(1))
            .head(head, skin).tail(tail, 1.25F, tailS)
            .attach(fore, 0.20F, 0, 1.05F, legA).attach(hind, 0.60F, 0, 1.0F, legB)
            .swim(radius * 1.15F, length * 0.42F, 0.15F);
        heat(0.9F, 0.3F);
    }

    private static FxStyle coat(FxStyle s) {
        return s.lit(0).soft(0).glow(0.03F).bloom(0.28F);
    }

    /** @param h 0.55=逆光の影 1=素の色 1.4=灼ける @param fire 背の炎の濃さ 0..1 */
    RyuuFx heat(float h, float fire) {
        for (FxStyle s : new FxStyle[]{skin, legA, legB, tailS, back, belly}) s.heat(h);
        crest.heat(h * 1.12F);
        flame.heat(0.6F + 0.8F * h).alpha(fire);
        return this;
    }

    static FxSerpent dragon(float length, float radius, float heat) {
        return new RyuuFx(length, radius).heat(heat, 0.6F).body;
    }
}
