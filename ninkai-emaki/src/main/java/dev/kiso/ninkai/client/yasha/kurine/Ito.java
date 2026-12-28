package dev.kiso.ninkai.client.yasha.kurine;

import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.kurine.Kugutsu;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 繰音の糸。傀儡の頭・両手・背・足から出た五本が、頭の上のひと所（手板）で束ねられ、そこから繰音の指へ渡る。
 * ふだんは藤色の絹糸。打ってくる傀儡の糸だけが赤く光り、指から傀儡へ向けて光の粒が走る。
 */
final class Ito {
    static final FxRamp KINU = FxRamp.stops(0F, 0x4A3C66, 0.45F, 0xA592CC, 0.8F, 0xE2D6F6, 1F, 0xFFFCFF), AKA = FxRamp.stops(0F, 0x4A0410, 0.35F, 0xC41822, 0.65F, 0xFF5238, 0.88F, 0xFFC27A, 1F, 0xFFF6DC),
        KIN = FxRamp.stops(0F, 0x3A1E06, 0.4F, 0xB87420, 0.75F, 0xFFD070, 1F, 0xFFF8DC);
    static final FxStyle HOSO = FxStyle.strip().ramp(KINU).heat(1.2F).glow(0.62F).bloom(0.10F).soft(0), TERU = FxStyle.strip().ramp(AKA).heat(1.35F).glow(1).bloom(0.75F).soft(0), NIJIMI = FxStyle.strip().ramp(AKA).heat(0.62F).glow(0.75F).bloom(0.5F).soft(0),
        TAMA = FxStyle.spark().ramp(KIN).glow(1).bloom(1).soft(0);
    private static final FxPath P = new FxPath();
    /** 傀儡の、糸の付く所 */
    private static final String[] TSUKU = {"atama", "hand_r", "hand_l", "seaka", "foot_r"};

    private Ito() {}

    static Vec3 eye() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** 骨の今の場所 */
    static Vec3 hone(Entity e, String bone, float partial) {
        FxPose p = new FxPose();
        return FxAnchor.bone(e, bone).resolve(partial, p) && !p.view ? p.pos() : e.getPosition(partial).add(0, e.getBbHeight() * 0.6, 0);
    }

    /** 遠くても一筋に見える太さ */
    static float futosa(Vec3 p, float w) {
        return Math.max(w, (float) p.distanceTo(eye()) * 0.0013F);
    }

    /** a から b へ張る。tarumi=たるみ（正で下へ、ブロック） furue=横の震え */
    static void haru(FxDraw d, FxStyle s, Vec3 a, Vec3 b, double tarumi, double furue, float w) {
        michi(a, b, tarumi, furue, w, d.time());
        d.at(a).ribbon(s, P);
    }

    private static FxPath michi(Vec3 a, Vec3 b, double tarumi, double furue, float w, float time) {
        P.clear();
        int n = tarumi == 0 && furue == 0 ? 6 : 16;
        double l = a.distanceTo(b);
        Vec3 u = b.subtract(a).normalize(), side = Math.abs(u.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(-u.z, 0, u.x).normalize();
        for (int i = 0; i <= n; i++) {
            double q = i / (double) n, k = 4 * q * (1 - q);
            Vec3 p = a.lerp(b, q).add(side.scale(furue * Math.sin(q * Math.PI * 3) * Math.sin(time * 3.1 + l))).add(0, -tarumi * k, 0);
            P.add(p, futosa(p, w));
        }
        return P;
    }

    /** 糸の上を走る光。u=先頭の場所 0..1 naga=尾の長さ(割合) */
    static void nagare(FxDraw d, FxStyle s, Vec3 a, Vec3 b, double tarumi, float u, float naga, float w) {
        P.clear();
        for (int i = 0; i <= 8; i++) {
            double q = Mth.clamp(u - naga * (1 - i / 8.0), 0, 1), k = 4 * q * (1 - q);
            Vec3 p = a.lerp(b, q).add(0, -tarumi * k, 0);
            P.add(p.x, p.y, p.z, futosa(p, w) * i / 8F, i / 8F);
        }
        d.at(a).ribbon(s, P);
    }

    /** 傀儡の頭の上、五本が束ねられる所。繰音の方へ少し引かれている */
    static Vec3 teita(Kugutsu k, Vec3 to, float partial) {
        Vec3 h = hone(k, "atama", partial), w = to.subtract(h).multiply(1, 0, 1);
        double far = w.length();
        return h.add(0, 1.5 + 0.06 * Math.min(12, far), 0).add(far < 0.1 ? Vec3.ZERO : w.scale(Math.min(0.9, far * 0.14) / far));
    }

    /**
     * 傀儡一体ぶん。
     *
     * @param yubi 糸の先（繰音の指）。null なら、天へまっすぐ抜けて消える
     * @param jiku 振り子の軸。その上を通って手へ渡る。無ければ null
     * @param usui 糸の見え方 0..1
     */
    static void kugutsu(FxDraw d, Kugutsu k, @Nullable Vec3 yubi, @Nullable Vec3 jiku, float usui) {
        float pt = d.partial(), t = k.teruFor(pt), hot = t > 0 ? Math.min(1, Math.min(t / 4F, 1)) : 0;
        Vec3 sora = k.getPosition(pt).add(0, Kugutsu.SORA + 2, 0), hub = teita(k, yubi == null ? sora : yubi, pt);
        double furue = hot > 0 ? 0.035 : 0.006;
        FxStyle s = HOSO.alpha((0.62F + 0.15F * Mth.sin(d.time() * 0.07F + k.getId())) * usui * (1 - 0.6F * hot));
        for (int i = 0; i < TSUKU.length; i++) {
            Vec3 a = hone(k, TSUKU[i], pt);
            haru(d, s, hub, a, 0, furue, 0.007F);
            if (hot > 0) {
                haru(d, NIJIMI.alpha(0.55F * hot * usui), hub, a, 0, furue, 0.045F);
                haru(d, TERU.alpha(hot * usui), hub, a, 0, furue, 0.014F);
            }
        }
        if (jiku != null) {
            // 軸まで、ぴんと張った三本。軸からは手元へ
            for (int i = -1; i <= 1; i++) haru(d, s, jiku.add(0.05 * i, 0, 0), hub, 0, furue, 0.009F);
            haru(d, NIJIMI.alpha(0.6F * usui), jiku, hub, 0, furue, 0.055F);
            haru(d, TERU.alpha(usui), jiku, hub, 0, furue, 0.018F);
            hub = jiku;
        } else if (yubi == null) {
            // 天へ抜ける。上へ行くほど闇に溶ける
            P.clear();
            for (int i = 0; i <= 10; i++) {
                Vec3 p = hub.lerp(new Vec3(hub.x, sora.y, hub.z), i / 10.0);
                P.add(p.x, p.y, p.z, futosa(p, 0.010F), 1 - i / 10F);
            }
            d.at(hub).ribbon(hot > 0 ? TERU.alpha(hot * usui) : s, P);
            return;
        }
        if (yubi == null) return;
        double sag = 0.05 * hub.distanceTo(yubi) * (1 - 0.7F * hot);
        for (int i = -1; i <= 1; i++) {
            Vec3 off = new Vec3(0, 0.035 * i, 0);
            haru(d, s, yubi.add(off), hub, sag + 0.10 * i * (1 - hot), furue * 1.6, 0.007F);
        }
        if (hot <= 0) return;
        haru(d, NIJIMI.alpha(0.6F * hot * usui), yubi, hub, sag, furue * 1.6, 0.055F);
        haru(d, TERU.alpha(hot * usui), yubi, hub, sag, furue * 1.6, 0.017F);
        for (int i = 0; i < 2; i++) {
            float u = (d.time() * 0.085F + i * 0.5F + k.getId() * 0.13F) % 1F;
            nagare(d, TERU.alpha(usui), yubi, hub, sag, u * 1.15F, 0.16F, 0.040F);
        }
        d.billboard(TAMA.alpha(hot * usui), hub, 0.16F + 0.04F * Mth.sin(d.time() * 0.8F), 0);
    }

    /** 切れた糸。撥ねて縮れながら、手元へ巻き戻る。t=0..1 */
    static void hanekaeru(FxDraw d, Vec3 moto, Vec3 saki, float t, int seed, FxStyle s, float w) {
        P.clear();
        float back = CoreCurve.out(t), curl = 0.55F * t;
        Vec3 u = saki.subtract(moto), n = Math.abs(u.normalize().y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(-u.z, 0, u.x).normalize(), v = u.normalize().cross(n);
        for (int i = 0; i <= 18; i++) {
            double q = i / 18.0 * (1 - 0.94 * back), a = i * 0.9 + seed + t * 9, r = curl * Math.pow(i / 18.0, 2);
            Vec3 p = moto.add(u.scale(q)).add(n.scale(r * Math.cos(a))).add(v.scale(r * Math.sin(a))).add(0, -0.5 * t * t * i / 18.0, 0);
            P.add(p.x, p.y, p.z, futosa(p, w), 1 - 0.4F * i / 18F);
        }
        d.at(moto).ribbon(s, P);
    }

    /** 繰音の、その傀儡を操る手。番号で左右に分ける */
    static Vec3 yubi(Yasha y, int kata, float partial) {
        return hone(y, kata % 2 == 0 ? "hand_r" : "hand_l", partial);
    }

    /** @param ten 糸の先を繰音の手ではなく天へ逃がす（早替わりの間、誰が本物か糸では分からないように） */
    static void za(FxDraw d, Yasha y, List<Kugutsu> za, boolean ten, @Nullable Vec3 jiku) {
        for (Kugutsu k : za) {
            if (k.isRemoved() || !k.strung()) continue;
            float u = switch (k.mode()) {
                case Kugutsu.ORIRU, Kugutsu.OKIRU -> CoreCurve.clamp(k.age(d.partial()) / 8F);
                case Kugutsu.NOBORU -> 1 - CoreCurve.clamp((k.age(d.partial()) - 10) / 8F);
                default -> 1;
            };
            if (u > 0) kugutsu(d, k, ten || k.mode() == Kugutsu.NOBORU || k.mode() == Kugutsu.ORIRU ? null : yubi(y, k.kata(), d.partial()), k.mode() == Kugutsu.FURIKO ? jiku : null, u);
        }
    }
}
