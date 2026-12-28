package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.entity.yasha.kenkai.Moji;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 硯海の字。{@code tools/yasha/kotodama.py} の一枚から引く。{@link FxStyle#erode} を 1→0 にすると、書き順のとおりに現れる */
final class Ji {
    /** 絵の並び。kotodama.py の JI と揃える */
    static final String ORDER = "重滑止逆燃眠無跳伏進斬山川雨風左右上下不一二三十口田大硯海言霊留守消";
    /** 濃墨・薄墨・紙の白・朱・金泥 */
    static final FxRamp KOI = FxRamp.stops(0F, 0x07060A, 0.45F, 0x121118, 0.8F, 0x26242E, 0.94F, 0x4E4A5A, 1F, 0x84808E), USU = FxRamp.stops(0F, 0x35323E, 0.4F, 0x5F5B67, 0.72F, 0x98928F, 1F, 0xD6CEBE), KAMI = FxRamp.stops(0F, 0x968A78, 0.35F, 0xD2C6AE, 0.65F, 0xF0E8D6, 1F, 0xFFFDF6),
        SHU = FxRamp.stops(0F, 0x4A0A0A, 0.40F, 0xA81C16, 0.72F, 0xE2402A, 0.90F, 0xFF8A5C, 1F, 0xFFE8D0), KIN = FxRamp.stops(0F, 0x4A2C08, 0.35F, 0xB47A20, 0.65F, 0xF2BE4E, 0.88F, 0xFFECA6, 1F, 0xFFFFF4);
    /** 字ごとの、本当になった時の色 */
    private static final FxRamp[] IRO = {FxRamp.stops(0F, 0x0A0818, 0.4F, 0x2C2458, 0.75F, 0x7A66C8, 1F, 0xE0D4FF), FxRamp.stops(0F, 0x0A2A38, 0.4F, 0x2C8CA8, 0.75F, 0x9CE8F0, 1F, 0xFFFFFF), SHU, FxRamp.stops(0F, 0x0C2A1C, 0.4F, 0x2A9468, 0.75F, 0x9CF0C0, 1F, 0xF8FFF4),
        FxRamp.FIRE, FxRamp.stops(0F, 0x10143C, 0.4F, 0x3C50A8, 0.75F, 0x9CB4F8, 1F, 0xF0F4FF), FxRamp.stops(0F, 0xC8C4BC, 0.5F, 0xF6F2EA, 1F, 0xFFFFFF)};
    private static final int[] AKARI = {0x8A78E0, 0x9CE8F0, 0xFF6A4A, 0x9CF0C0, 0xFF8A3A, 0x9CB4F8, 0xFFFFFF};

    private Ji() {}

    static FxRamp iro(Moji m) {
        return IRO[m.ordinal()];
    }

    static int akari(Moji m) {
        return AKARI[m.ordinal()];
    }

    /** 今の紙に乗る墨。白い紙には濃墨、墨の紙には白、紺紙には金泥 */
    static FxRamp ima() {
        return Kami.kami() == Kami.KON ? KIN : Kami.kami() == Kami.SUMI ? KAMI : KOI;
    }

    /** 今の紙の墨が、どれだけ光るか */
    static float teri() {
        return Kami.kami() == Kami.KON ? 0.8F : Kami.kami() == Kami.SUMI ? 0.35F : 0;
    }

    /** 今の紙に乗る字 */
    static FxStyle ima(char c) {
        float t = teri();
        return FxStyle.sprite("kotodama").frame(Math.max(0, ORDER.indexOf(c))).ramp(ima()).glow(t).bloom(t * 0.7F).lit(0.25F * (1 - t)).soft(0);
    }

    /** 墨の字。光らず、まわりの明るさを少し受ける */
    static FxStyle sumi(char c) {
        return FxStyle.sprite("kotodama").frame(Math.max(0, ORDER.indexOf(c))).ramp(KOI).glow(0).bloom(0).lit(0.25F).soft(0);
    }

    /** 光る字 */
    static FxStyle hikaru(char c, FxRamp r) {
        return FxStyle.sprite("kotodama").frame(Math.max(0, ORDER.indexOf(c))).ramp(r).glow(0.85F).bloom(0.7F).soft(0);
    }

    /** 書き進み 0..1 を、欠けへ直す */
    static float kaki(float t) {
        return 1 - Mth.clamp(t, 0, 1);
    }

    /** 宙に立てる。to=読む者のいる向き h=一辺の半分 */
    static void tate(FxDraw d, Vec3 at, Vec3 to, float h, FxStyle s) {
        double l = Math.max(1.0E-4, Math.sqrt(to.x * to.x + to.z * to.z));
        float rx = (float) (to.z / l), rz = (float) (-to.x / l);
        d.at(at).cloth(s, 1, 1, (u, v, c) -> {
            float x = (u * 2 - 1) * h;
            c.set(rx * x, (1 - v * 2) * h, rz * x);
        });
    }

    /** 地に寝かせる。up=字の上の向き（読む者から見て奥） lift=面からの高さ */
    static void chi(FxDraw d, Vec3 at, Vec3 up, float h, FxStyle s, float lift) {
        chi(d, at, up, h, h, s, lift);
    }

    /** 同じ。縦の半分だけ変える（擦れて伸びた字） */
    static void chi(FxDraw d, Vec3 at, Vec3 up, float w, float h, FxStyle s, float lift) {
        if (!Kami.standing()) {
            // 紙の外（{@code 言霊} を持った者の字）は、地形に染みさせる
            d.decal(s, at, new Vec3(0, 1, 0), w, h, (float) (Mth.atan2(-up.x, -up.z) * Mth.RAD_TO_DEG), 1.6F);
            return;
        }
        int n = Math.max(1, Math.min(6, Math.round(w)));
        d.at(at).cloth(s, n, n, (u, v, c) -> {
            double x = (u * 2 - 1) * w, y = (1 - v * 2) * h, px = -up.z * x + up.x * y, pz = up.x * x + up.z * y;
            c.set((float) px, (float) (Kami.top(at.add(px, 0, pz)) - at.y) + lift, (float) pz);
        });
    }

    /** 地の輪。from から sweep 度だけ引く */
    static void wa(FxDraw d, Vec3 at, float r, float haba, float from, float sweep, FxStyle s, float lift) {
        if (sweep <= 0) return;
        boolean k = Kami.standing();
        d.at(at).cloth(s, Math.max(6, Math.round(Math.abs(sweep) / 9)), 1, (u, v, c) -> {
            float a = (from + sweep * u) * Mth.DEG_TO_RAD, q = r + (v - 0.5F) * haba, x = Mth.sin(a) * q, z = Mth.cos(a) * q;
            c.set(x, (k ? (float) (Kami.top(at.add(x, 0, z)) - at.y) : 0.06F) + lift, z);
        });
    }

    /** 地の円い面 */
    static void men(FxDraw d, Vec3 at, float r, FxStyle s, float lift) {
        boolean k = Kami.standing();
        d.at(at).cloth(s, 24, 5, (u, v, c) -> {
            float a = u * Mth.TWO_PI, q = r * v, x = Mth.sin(a) * q, z = Mth.cos(a) * q;
            c.set(x, (k ? (float) (Kami.top(at.add(x, 0, z)) - at.y) : 0.05F) + lift, z);
            c.alpha = v > 0.9F ? 0 : 1;
        });
    }
}
