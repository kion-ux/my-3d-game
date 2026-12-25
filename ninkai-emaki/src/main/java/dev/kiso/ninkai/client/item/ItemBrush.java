package dev.kiso.ninkai.client.item;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.jutsu.School;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/** 忍具と巻物の効果で使い回す色と筆: 焼ける和紙、系統色の火、鉄の火花、朱の飛沫 */
public final class ItemBrush {
    /** 焦げ → 燃え際 → 和紙 */
    public static final FxRamp PAPER = FxRamp.stops(0F, 0x0F0A09, 0.20F, 0x2A1812, 0.36F, 0xB4461C, 0.44F, 0xE08A3C, 0.52F, 0xA8906C, 0.75F, 0xE0D2B2, 1F, 0xF8F1DF);
    public static final FxRamp SOOT = FxRamp.stops(0F, 0x0B0807, 0.45F, 0x1E1613, 0.8F, 0x4A3B34, 1F, 0x7A685D);
    public static final FxRamp SUMI = FxRamp.stops(0F, 0x0B0A0E, 0.6F, 0x1C1A22, 1F, 0x3A3744);
    /** 鍛えた鉄が散らす火花 */
    public static final FxRamp STEEL = FxRamp.stops(0F, 0x5A2208, 0.35F, 0xD0641C, 0.65F, 0xFFC25A, 1F, 0xFFFBEA);
    /** 刃の照り */
    public static final FxRamp BLADE = FxRamp.stops(0F, 0x2A3340, 0.4F, 0x6F8296, 0.75F, 0xC9D8E2, 1F, 0xFFFFFF);
    /** 朱墨の飛沫 */
    public static final FxRamp SHU = FxRamp.stops(0F, 0x3E0A0C, 0.45F, 0x9A1E1C, 0.8F, 0xD04432, 1F, 0xF08A6C);
    /** 名も系統も無い、素のチャクラ */
    public static final FxRamp KI = FxRamp.stops(0F, 0x123A4C, 0.35F, 0x2F8398, 0.65F, 0x7FD0CC, 0.88F, 0xDDF8EA, 1F, 0xFFFFFF);
    public static final FxRamp KINTSUGI = FxRamp.stops(0F, 0x4A2C08, 0.35F, 0xA8741E, 0.68F, 0xF0C050, 1F, 0xFFF8D8);
    public static final FxRamp KEMURI = FxRamp.stops(0F, 0x5E5C66, 0.30F, 0x86848C, 0.62F, 0xBDBAB8, 0.86F, 0xE4E0D8, 1F, 0xF8F5EC);
    private static final Map<School, FxRamp> FIRES = new EnumMap<>(School.class);

    private ItemBrush() {}

    /** その系統の色で燃える火。昼の空でも読めるよう、縁は必ず暗い */
    public static FxRamp fire(School s) {
        return FIRES.computeIfAbsent(s, k -> {
            int dark = FxRamp.mix(k.dark, 0x0A0608, 0.25F), main = k.main, bright = k.bright;
            if (k == School.NINPO) {
                main = 0xB9A98A;
                bright = 0xF4E8CC;
            }
            return FxRamp.stops(0F, dark, 0.26F, FxRamp.mix(dark, main, 0.55F), 0.52F, main, 0.78F, bright, 1F, 0xFFFFFF);
        });
    }

    /** 塗りの炎。模様は +v（根元→先）へ流れる */
    public static FxStyle flame(FxRamp r, float u, float v, float speed) {
        return FxStyle.tile("flame", "noise").uvA(u, v).scrollA(0.004F, speed).uvB(u + 1, v * 1.4F).scrollB(-0.006F, speed * 1.5F).warp(0.45F).calm(0.5F).ramp(r).glow(0.12F).bloom(0.35F).edgeSoft(0.10F);
    }

    /** 字や紋を +Z 側から正しい向きで読める板にする（quad は左右が逆） */
    public static FxDraw plate(FxDraw d, FxStyle s, float w, float h) {
        return d.push().scale(-1, 1, 1).quad(s, w, h).pop();
    }

    public static FxStyle mon(School s, FxRamp r) {
        return FxStyle.sprite("item_mon").frame(s.ordinal()).ramp(r);
    }

    /** 焼け残って舞う紙片。燃え際は火の色 */
    public static FxEmitter scraps(FxContext c, float min, float max) {
        return c.emit("item_scrap").ramp(PAPER).matte().pickFrame().tumble().gravity(0.010F).drag(0.93F).turbulence(0.012F, 0.8F).life(26, 54).size(min, max)
            .heat(Curve.of(0, 1, 0.55F, 0.85F, 1, 0.35F)).erode(Curve.of(0, 0, 0.55F, 0.08F, 1, 1)).slide();
    }

    public static FxEmitter sparks(FxContext c, FxRamp r) {
        return c.emit(FxStyle.spark()).ramp(r).glow(1).bloom(0.9F).gravity(0.022F).drag(0.94F).bounce(0.4F).life(7, 16).size(0.018F, 0.038F).sizeCurve(Curve.SHRINK).streak(1.25F);
    }

    /** 一人称の視点座標に置く（右+x 上+y 奥-z、ブロック） */
    static FxAnchor view(Vec3 v) {
        return (p, o) -> {
            o.set(true, v.x, v.y, v.z);
            return true;
        };
    }
}
