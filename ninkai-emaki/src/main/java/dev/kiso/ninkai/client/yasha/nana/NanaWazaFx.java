package dev.kiso.ninkai.client.yasha.nana;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.entity.yasha.nana.Nana;
import dev.kiso.ninkai.entity.yasha.nana.NanaWaza;
import dev.kiso.ninkai.entity.yasha.nana.Narai;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 名無の映し返しとA級の技の絵。当たる場所と時は、みなサーバーと同じ式から解く。
 * 色の約束: 朱=いま当たる場所 白=静かな場所・刃 習いの色=その習いを狙っている。
 */
final class NanaWazaFx {
    private static final Vec3 UP = Mizu.UP;

    private NanaWazaFx() {}

    static void register() {
        FxRegistry.register("yasha/nana/utsushi", NanaWazaFx::utsushi);
        FxRegistry.register("yasha/nana/kirameki", NanaWazaFx::kirameki);
        FxRegistry.register("yasha/nana/otoshi", NanaWazaFx::otoshi);
        FxRegistry.register("yasha/nana/harai_furi", NanaWazaFx::haraiFuri);
        FxRegistry.register("yasha/nana/toru", NanaWazaFx::toru);
        FxRegistry.register("yasha/nana/sakimawari", NanaWazaFx::sakimawari);
        FxRegistry.register("yasha/nana/sakimawari_utsu", NanaWazaFx::sakimawariUtsu);
        FxRegistry.register("yasha/nana/fuminari", NanaWazaFx::fuminari);
        FxRegistry.register("yasha/nana/tateru", NanaWazaFx::tateru);
        FxRegistry.register("yasha/nana/kagami_ware", NanaWazaFx::kagamiWare);
        FxRegistry.register("yasha/nana/kaesu_jutsu", NanaWazaFx::kaesuJutsu);
        FxRegistry.register("yasha/nana/tooshi", NanaWazaFx::tooshi);
        FxRegistry.register("yasha/nana/mizunomi", NanaWazaFx::mizunomi);
        FxRegistry.register("yasha/nana/hajikeru", NanaWazaFx::hajikeru);
        FxRegistry.register("yasha/nana/kagami", NanaWazaFx::kagami);
        FxRegistry.register("yasha/nana/hashiri", NanaWazaFx::hashiri);
        FxRegistry.register("yasha/nana/shizumi", NanaWazaFx::shizumi);
        FxRegistry.register("yasha/nana/ou_wa", NanaWazaFx::ouWa);
        FxRegistry.register("yasha/nana/tomaru", NanaWazaFx::tomaru);
        FxRegistry.register("yasha/nana/kiriage", NanaWazaFx::kiriage);
        FxRegistry.register("yasha/nana/oriru", c -> Mizu.shibuki(c, c.pos, 0.9F));
        FxRegistry.register("yasha/nana/in", NanaWazaFx::in);
        FxRegistry.register("yasha/nana/in_keshi", NanaWazaFx::inKeshi);
        FxRegistry.register("yasha/nana/hi", NanaWazaFx::hi);
        FxRegistry.register("yasha/nana/nami", NanaWazaFx::nami);
        FxRegistry.register("yasha/nana/kaze", NanaWazaFx::kaze);
        FxRegistry.register("yasha/nana/rai", NanaWazaFx::rai);
        FxRegistry.register("yasha/nana/kiba", NanaWazaFx::kiba);
        FxRegistry.register("yasha/nana/nanatsu", NanaWazaFx::nanatsu);
        FxRegistry.register("yasha/nana/kage_utsu", NanaWazaFx::kageUtsu);
        FxRegistry.register("yasha/nana/kage_ta", NanaWazaFx::kageTa);
        FxRegistry.register("yasha/nana/kage_kiete", NanaWazaFx::kageKiete);
        FxRegistry.register("yasha/nana/nobori", NanaWazaFx::nobori);
        FxRegistry.register("yasha/nana/yameru", NanaWazaFx::kageKiete);
        KageFx.register();
        OowazaFx.register();
    }

    /** その芸がもう終わっていれば true */
    static boolean yame(FxContext c, int... waza) {
        NanaButai b = NanaButai.of(c);
        if (b == null) return false;
        for (int w : waza) if (b.now() == w) return false;
        return true;
    }

    /** 星消しのカット。指を折るたび、星が消える */
    static void kesu(NanaButai b, FxContext c, int late) {
        OowazaFx.kesu(b, c, late);
    }

    static void yure(FxContext c, float k, int ticks, Vec3 at) {
        NanaButai b = NanaButai.of(c);
        if (b != null) b.yure(k, ticks, at);
    }

    /** 狙われているのが、自分か */
    static boolean jibun(FxContext c) {
        return c.targetEntity() != null && c.targetEntity() == Minecraft.getInstance().player;
    }

    private static int utsushi(Narai n) {
        return NanaWaza.UTSUSHI + n.ordinal();
    }

    /** 水の上の、朱の円。中へ締まる輪が時を告げる */
    static void maru(FxDraw d, Vec3 g, float r, float t, float al) {
        d.at(g).floor(FxStyle.disc().ramp(Mizu.SHU).glow(0.7F).bloom(0.1F).alpha((0.10F + 0.20F * t) * al).soft(0), r, r);
        Mizu.wa(d, g, r, 0.055F, Mizu.obi(Mizu.SHU, 0.95F * al));
        Mizu.wa(d, g, Math.max(0.05F, r * (1 - t)), 0.045F, Mizu.obi(Mizu.HOSHI, 0.9F * al));
    }

    // ------------------------------------------------------------ 映し返しの始まり

    /** 消えた星が一度だけ瞬き、その習いの字が、刀を持つ手に宿る */
    private static void utsushi(FxContext c) {
        Entity e = c.entity(), to = c.targetEntity();
        int i = Mth.clamp(Math.round(c.param(0, 0)), 0, 6), n = Math.round(c.param(1, 12));
        if (e == null) return;
        FxRamp r = Mizu.narai(i);
        Hoshizora.HI[i] = 1;
        c.draw(n + 26, (d, t, a) -> {
            Vec3 o = e.getPosition(d.partial()).add(0, 2.85, 0);
            float in = Mizu.out(a / 5), al = Mizu.u((n + 26 - a) / 10), s = 0.52F + 0.5F * (1 - in);
            d.billboard(NanaFx.ji(i, in * al), o, s, 0);
            d.billboard(FxStyle.ring(0.80F, 0.06F).ramp(r).glow(1).bloom(0.6F).alpha(0.9F * in * al).soft(0), o, s * 1.75F, 0);
            for (int k = 0; k < 3; k++) {
                float u = Mth.frac(a / 9 + k / 3F);
                d.billboard(FxStyle.ring(0.86F, 0.03F).ramp(r).glow(1).bloom(0.5F).alpha(0.7F * (1 - u) * al).soft(0), o, s * (1.8F + 1.6F * u), 0);
            }
            if (to != null && a < n + 2) {
                // 相手の足元から名無へ、癖の糸が引かれる
                Vec3 p = Mizu.men(to.getPosition(d.partial())), q = Mizu.men(e.getPosition(d.partial()));
                Mizu.kawa(d, p, p.lerp(q, Mizu.out(a / n)), 0.05F, Mizu.obi(r, 0.9F * Mizu.u((n + 2 - a) / 3)));
                Mizu.wa(d, p, 0.8F, 0.05F, Mizu.obi(r, 0.9F * Mizu.u((n + 2 - a) / 3)));
            }
        });
        if (jibun(c)) FxScreen.vignette(FxRamp.mix(Mizu.rgb(i), 0x060A1C, 0.6F), 0.34F, n, 14);
    }

    // ------------------------------------------------------------ 弾: 溜めて落とす

    private static void kirameki(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        c.draw(7, (d, t, a) -> {
            Vec3 s = Mizu.kissaki(e, d.partial());
            d.billboard(Mizu.hoshi(Mizu.HOSHI, Mth.sin(t * Mth.PI)), s, 1.9F * Mth.sin(t * Mth.PI), a * 9);
            d.billboard(Mizu.ten(Mizu.HOSHI, 0.8F * (1 - t)), s, 0.9F, 0);
        });
    }

    /** まっすぐ落ちる一太刀。水が、筋に沿って割れる */
    private static void otoshi(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 f = Vec3.directionFromRotation(0, e.getYRot()), o = e.position().add(0, 1.35, 0), g = Mizu.men(e.position().add(f.scale(1.6)));
        c.draw(12, (d, t, a) -> {
            Mizu.mikazuki(d, Mizu.ha(Mizu.HOSHI).heat(1.35F).alpha(1 - t).erode(0.04F + 0.9F * t * t), o, f, UP, 2.3F + 0.4F * t, 0.62F, 120 - 40 * t, -62);
            Mizu.mikazuki(d, Mizu.obi(Mizu.HOSHI, 1 - t).heat(1.7F), o, f, UP, 2.45F + 0.4F * t, 0.13F, 100 - 40 * t, -58);
        });
        Hikari.oku(10, (h, a, t) -> h.suji(o.add(0, 2, 0).add(f.scale(0.4)), g, 0.7F * (1 - t), 0xDCE8FF, 1 - t));
        Mizu.shibuki(c, g, 1.25F);
        for (int i = 1; i <= 3; i++) {
            Vec3 p = g.add(f.scale(1.2 * i));
            c.after(i, () -> Mizu.shibuki(c, p, 0.85F));
        }
        Suikyou.wa(g, 2.0F, 0.42F, 40);
        yure(c, 0.6F, 8, g);
    }

    // ------------------------------------------------------------ 跳: 足を払うふり

    private static void haraiFuri(FxContext c) {
        Entity e = c.entity();
        int n = Math.round(c.param(0, 10));
        if (e == null) return;
        FxRamp r = Mizu.narai(1);
        c.draw(n + 14, (d, t, a) -> {
            Vec3 g = Mizu.men(e.getPosition(d.partial()));
            float k = Mizu.u(a / n), al = Mizu.u((n + 14 - a) / 10), w = e.getYRot() + 90;
            Mizu.mikazuki(d, Mizu.obi(r, 0.8F * k * al), g.add(0, 0.18, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), 2.3F, 0.16F, w - 100 + 60 * k, w + 20 + 80 * k);
            // ふりの下で、手はもう上を向いている
            Vec3 h = Mizu.hone(e, "hand_l", d.partial());
            d.billboard(Mizu.ten(r, 0.7F * k * al), h, 0.45F, 0);
            for (int i = 0; i < 2; i++) d.at(h.add(0, 0.5 + 0.7 * Mth.frac(a / 8 + i * 0.5F), 0)).ring(Mizu.obi(r, 0.8F * al * (1 - Mth.frac(a / 8 + i * 0.5F))), 0.22F, 0.30F);
        });
    }

    /** 宙の人を掴む。水の縄が四方から伸びて、下へ引く */
    private static void toru(FxContext c) {
        Entity e = c.entity(), to = c.targetEntity();
        if (e == null || to == null) return;
        Vec3 o = to.position().add(0, 1.0, 0);
        for (int i = 0; i < 5; i++) {
            float w = (i * 72 + c.rand(-12, 12)) * Mth.DEG_TO_RAD;
            Vec3 g = Mizu.men(to.position().add(Mth.cos(w) * 1.7, 0, Mth.sin(w) * 1.7));
            Suikyou.wa(g, 0.6F);
            c.draw(16, (d, t, a) -> {
                Vec3 p = to.getPosition(d.partial()).add(0, 1.0, 0);
                float go = Mizu.out(a / 3), gone = Mizu.u((a - 9) / 7);
                FxPath s = new FxPath();
                for (int k = 0; k <= 10; k++) {
                    float u = k / 10F * go;
                    Vec3 q = g.lerp(p, u).add(Mth.cos(w) * 0.9 * u * (1 - u) * 2, 0.9 * u * (1 - u), Mth.sin(w) * 0.9 * u * (1 - u) * 2);
                    s.add(q.x, q.y, q.z, 0.17F * (1 - 0.6F * u), 1);
                }
                d.tube(Mizu.maku(Mizu.HOSHI, 0.08F + 0.9F * gone, 1 - gone).uvA(1, 3), s, 6);
            });
        }
        c.draw(14, (d, t, a) -> d.at(to.getPosition(d.partial()).add(0, 1.0, 0)).rotX(12).ring(Mizu.obi(Mizu.narai(1), 1 - t), 1.4F * (1 - Mizu.out(t)) + 0.42F, 1.5F * (1 - Mizu.out(t)) + 0.55F));
        c.after(5, () -> Mizu.shibuki(c, to.position(), 1.4F));
        yure(c, 0.5F, 8, o);
    }

    // ------------------------------------------------------------ 瞬: 先回り

    /** 背と左右に、もう立っている。懐だけが、白く静か */
    private static void sakimawari(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, 16));
        float uchi = c.param(1, 2.7F), soto = c.param(2, 7.5F);
        Vec3 o = c.pos, f = c.dir, m = Mizu.migi(f), foe = c.targetEntity() == null ? o.add(f.scale(4)) : c.targetEntity().position(), g = Mizu.men(o);
        Vec3[] at = {foe.add(f.scale(2.6)), foe.add(m.scale(2.9)).add(f.scale(0.4)), foe.subtract(m.scale(2.9)).add(f.scale(0.4))};
        for (int i = 0; i < 3; i++) {
            Vec3 p = at[i];
            Hitokage h = Hitokage.tateru(Hitokage.NANASHI, new Vec3(p.x, o.y, p.z), Hitokage.muki(p, foe), true, true).tatsu("nana_kamae").iro(0x9FB8FF, 0.7F).koi(0.62F, 0.12F).owari(n + 5);
            c.after(Math.max(1, n - 5), () -> h.odoru("nana_kesa", 1.1F));
            Suikyou.wa(p, 0.6F);
        }
        c.draw(n + 2, (d, t, a) -> {
            if (yame(c, utsushi(Narai.SHUNPO))) return;
            float in = Mizu.u(a / 4), k = Mizu.u(a / n);
            d.at(g).ring(Mizu.shuji((0.12F + 0.26F * k) * in), uchi, soto);
            Mizu.wa(d, g, soto, 0.06F, Mizu.obi(Mizu.SHU, in));
            Mizu.wa(d, g.add(0, 0.01, 0), uchi, 0.07F, Mizu.obi(Mizu.HOSHI, in));
            d.at(g).floor(Mizu.ten(Mizu.HOSHI, 0.26F * in), uchi * 1.15F, uchi * 1.15F);
            Mizu.wa(d, g, Mth.lerp(k, soto, uchi), 0.05F, Mizu.obi(Mizu.SHU, 0.9F * in));
        });
    }

    private static void sakimawariUtsu(FxContext c) {
        Vec3 o = c.pos;
        float soto = c.param(0, 7.5F);
        for (int i = 0; i < 6; i++) {
            float w = (i * 60 + 15) * Mth.DEG_TO_RAD, v = w + 1.9F;
            Vec3 a = o.add(Mth.cos(w) * soto * 0.95, 0, Mth.sin(w) * soto * 0.95), b = o.add(Mth.cos(v) * soto * 0.95, 0, Mth.sin(v) * soto * 0.95);
            FxRamp q = i % 2 == 0 ? Mizu.HOSHI : Mizu.narai(2);
            c.after(1 + i / 3, () -> Mizu.suji(c, q, 0xE4DCFF, a, b, 1.0F, 0.34F, 11));
        }
        yure(c, 0.4F, 6, o);
    }

    // ------------------------------------------------------------ 滑: 踏み鳴らし

    /** 低い波の輪。半径 0.8 + 速さ x 経過 */
    private static void fuminari(FxContext c) {
        float v = c.param(0, 0.72F), saki = c.param(1, 13);
        namiWa(c, c.pos, 0.8F, v, saki, 0.62F, Mizu.narai(3));
        Mizu.shibuki(c, c.pos, 1.3F);
        yure(c, 0.5F, 7, c.pos);
    }

    /** 跳び越える輪。r0 から速さ v で saki まで。高さ h の水の土手と、朱の裾 */
    static void namiWa(FxContext c, Vec3 at, float r0, float v, float saki, float h, FxRamp iro) {
        Vec3 g = Mizu.men(at);
        int n = Mth.ceil((saki - r0) / v);
        float from = c.rand(0, 360);
        Suikyou.wa(at, 2.2F, v, n + 14);
        c.draw(n + 6, (d, t, a) -> {
            float r = r0 + Math.min(n, a) * v, gone = Mizu.u((a - n + 2) / 8), in = Mizu.u(a / 3);
            d.at(g).rotY(from).wave(Mizu.maku(iro, 0.10F + 0.85F * gone, in * (1 - gone)).uvA(Math.max(5, Math.round(r * 1.6F)), 1).glow(0.75F), r + 0.12F, 0.55F, h * in * (1 - 0.6F * gone));
            Mizu.wa(d, g, r + 0.10F, 0.07F, Mizu.obi(Mizu.SHU, in * (1 - gone)).heat(1.2F));
            Mizu.wa(d, g.add(0, h * 0.95F * in, 0), r + 0.10F, 0.035F, Mizu.obi(Mizu.HOSHI, 0.9F * in * (1 - gone)).heat(1.4F));
        });
        Hikari.oku(n + 4, (q, a, t) -> {
            float r = r0 + Math.min(n, a) * v;
            for (int i = 0; i < 4; i++) q.yumi(g.add(0, h * 0.6, 0), r, 0.30F, i * 90 + from, i * 90 + 96 + from, 0xBFD4FF, 0.9F * (1 - t));
        });
        c.every(n, i -> {
            float r = r0 + i * v;
            c.emit("water_droplet").ramp(iro).glow(0.55F).at(g.add(0, h * 0.8, 0)).ring(r, 0.05F).outward().lift(0.05F).speed(0.02F, 0.10F).gravity(0.03F).life(10, 20).size(0.03F, 0.075F).pickFrame().burst(4 + Math.round(r));
        });
    }

    // ------------------------------------------------------------ 術: 水の鏡

    /** 名無の前に、水が鏡になって立つ。映るのは、向かいの者の星 */
    private static void tateru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, 46));
        c.draw(n + 8, (d, t, a) -> {
            boolean y = yame(c, utsushi(Narai.JUTSU));
            float in = Mizu.out(a / 8), al = y ? 0 : Mizu.u((n + 8 - a) / 8);
            if (al <= 0) return;
            Vec3 f = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), o = e.getPosition(d.partial()).add(f.scale(1.25)).add(0, 1.25, 0);
            float r = 1.28F * in;
            d.at(o).face(f).rotX(90).floor(FxStyle.disc().ramp(Mizu.KURO).glow(0.15F).lit(0).alpha(0.62F * al).soft(0), r, r);
            d.at(o.add(f.scale(0.01))).face(f).rotX(90).rotY(a * 1.6F).ring(Mizu.maku(Mizu.MIZU, 0.30F, 0.55F * al).uvA(4, 1).scrollA(0.004F, -0.012F), 0.05F, r);
            d.at(o.add(f.scale(0.02))).face(f).rotX(90).ring(Mizu.obi(Mizu.HOSHI, al).heat(1.3F), r * 0.96F, r * 1.06F);
            d.at(o.add(f.scale(0.02))).face(f).rotX(90).ring(Mizu.obi(Mizu.narai(4), 0.8F * al), r * 1.12F, r * 1.16F);
            Vec3 m = Mizu.migi(f);
            for (int i = 0; i < 7; i++) {
                double[] h = Nana.HOKUTO[i];
                Vec3 p = o.add(f.scale(0.04)).add(m.scale((h[0] + 4) * 0.13 * in)).add(0, -(h[1] - 0.2) * 0.16 * in, 0);
                d.billboard(Mizu.hoshi(Mizu.narai(i), 0.9F * al), p, 0.17F, 0);
            }
            Mizu.wa(d, Mizu.men(o), 0.9F, 0.05F, Mizu.obi(Mizu.HOSHI, 0.7F * al));
        });
        Suikyou.wa(e.position(), 0.9F);
    }

    /** 鏡が割れる */
    private static void kagamiWare(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 f = Vec3.directionFromRotation(0, e.getYRot()), o = e.position().add(f.scale(1.25)).add(0, 1.25, 0);
        c.emit("mizu_kire").ramp(Mizu.HOSHI).glow(0.6F).bloom(0.2F).at(o).sphere(0.9F).dir(f, 60).speed(0.05F, 0.22F).gravity(0.02F).drag(0.95F).tumble().spin(-24, 24).life(16, 32).size(0.08F, 0.26F).pickFrame().burst(26);
        c.draw(10, (d, t, a) -> {
            d.billboard(Mizu.hoshi(Mizu.HOSHI, 1 - t), o, 2.6F * (1 - 0.4F * t), 20);
            d.at(o).face(f).rotX(90).ring(Mizu.ha(Mizu.HOSHI).uvA(5, 1).alpha(1 - t).erode(0.1F + 0.85F * t), 1.1F + 0.9F * Mizu.out(t), 1.5F + 1.4F * Mizu.out(t));
        });
        Mizu.shizuku(c, o, 0.9F, f, 70, 0.05F, 0.22F).burst(40);
        yure(c, 0.4F, 6, o);
    }

    /** 術が鏡に入り、同じ姿で返ってくる */
    private static void kaesuJutsu(FxContext c) {
        Entity e = c.entity(), to = c.targetEntity();
        int n = Math.round(c.param(0, 12));
        if (e == null || to == null) return;
        Vec3 f = Vec3.directionFromRotation(0, e.getYRot()), o = e.position().add(f.scale(1.25)).add(0, 1.25, 0);
        c.draw(n, (d, t, a) -> {
            d.billboard(Mizu.ten(Mizu.narai(4), 0.9F * t), o, 0.4F + 1.3F * t, 0);
            for (int i = 0; i < 2; i++) d.at(o).face(f).rotX(90).ring(Mizu.obi(Mizu.narai(4), Mth.frac(t * 2 + i * 0.5F)), 1.5F * (1 - Mth.frac(t * 2 + i * 0.5F)), 0.08F + 1.5F * (1 - Mth.frac(t * 2 + i * 0.5F)));
        });
        c.after(n - 2, () -> {
            Vec3 b = to.position().add(0, 1.0, 0);
            c.draw(12, (d, t, a) -> {
                Vec3 q = o.lerp(b, Mizu.out(a / 2.5F));
                d.beam(Mizu.ha(Mizu.narai(4)).heat(1.35F).alpha(1 - t).erode(0.05F + 0.9F * t), o, q, 0.75F * (1 - 0.5F * t));
                d.beam(Mizu.obi(Mizu.HOSHI, 1 - t).heat(1.6F), o, q, 0.20F * (1 - t));
                d.billboard(Mizu.hoshi(Mizu.narai(4), 1 - t), q, 2.0F * (1 - 0.5F * t), 0);
            });
            Mizu.tsubu(c, Mizu.narai(4), b, 0.4F, 0.05F, 0.25F).burst(30);
            yure(c, 0.4F, 6, b);
        });
    }

    // ------------------------------------------------------------ 受: 通し

    private static void tooshi(FxContext c) {
        int i = Math.round(c.param(0, 0));
        Vec3 o = c.pos.add(0, 1.25, 0), f = c.dir, b = o.add(f.scale(i == 2 ? 5.4 : 4.6));
        FxRamp r = i == 2 ? Mizu.narai(5) : Mizu.HOSHI;
        c.draw(9, (d, t, a) -> {
            Vec3 p = o.lerp(b, Mizu.out(a / 2));
            d.beam(Mizu.obi(r, 1 - t).heat(1.5F).edge(0.3F, 0.44F), o, p, (i == 2 ? 0.34F : 0.20F) * (1 - 0.7F * t));
            for (int k = 0; k < (i == 2 ? 3 : 2); k++) d.at(o.lerp(b, 0.35 + 0.28 * k)).face(f).rotX(90).ring(Mizu.obi(r, 0.8F * (1 - t)), 0.15F + (0.45F + 0.2F * k) * Mizu.out(t), 0.22F + (0.52F + 0.2F * k) * Mizu.out(t));
            d.billboard(Mizu.hoshi(r, 1 - t), p, (i == 2 ? 1.5F : 0.9F) * (1 - 0.4F * t), 0);
        });
        Hikari.oku(8, (h, a, t) -> h.suji(o, b, 0.22F * (1 - t), 0xDCE8FF, 1 - t));
        Mizu.hibana(c, r, b, f, 0.7F, i == 2 ? 20 : 9);
        if (i == 2) {
            Mizu.shibuki(c, b, 0.9F);
            yure(c, 0.4F, 6, b);
        }
    }

    // ------------------------------------------------------------ 押: 水の写し

    /** 立っているのは水。映らない。輪郭がゆらぐ */
    private static void mizunomi(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, 44));
        Suikyou.kakusu(e, true);
        c.after(n + 2, () -> Suikyou.kakusu(e, false));
        c.draw(n, (d, t, a) -> {
            if (yame(c, utsushi(Narai.OSU))) return;
            Vec3 g = Mizu.men(c.pos);
            float in = Mizu.u(a / 6) * Mizu.u((n - a) / 5), y = Mth.frac(a / 26F) * 1.9F;
            d.at(g).rotY(a * 3).cylinder(Mizu.maku(Mizu.MIZU, 0.52F + 0.06F * Mth.sin(a * 0.3F), 0.42F * in).uvA(3, 1.5F), 0.50F, 0.40F, 1.95F);
            d.at(g.add(0, y, 0)).ring(Mizu.obi(Mizu.HOSHI, 0.55F * in * Mth.sin(y / 1.9F * Mth.PI)), 0.46F, 0.52F);
        });
        c.every(n, i -> {
            if (yame(c, utsushi(Narai.OSU))) return;
            if (i % 9 == 0) Suikyou.wa(c.pos, 0.45F);
            if (i % 5 == 0) Mizu.shizuku(c, c.pos.add(0, 0.9 + 0.8 * c.random.nextFloat(), 0), 0.4F, UP.scale(-1), 10, 0.005F, 0.02F).burst(1);
        });
    }

    /** 写しが弾けて、水の針が八方へ */
    private static void hajikeru(FxContext c) {
        Entity e = c.entity();
        if (e != null) Suikyou.kakusu(e, false);
        Vec3 g = Mizu.men(c.pos), o = c.pos.add(0, 1.1, 0);
        for (int i = 0; i < 14; i++) {
            float w = (i * 360F / 14 + c.rand(-8, 8)) * Mth.DEG_TO_RAD, hi = c.rand(-0.15F, 0.75F), l = c.rand(3.0F, 4.6F);
            Vec3 f = new Vec3(Mth.cos(w), hi, Mth.sin(w)).normalize();
            c.draw(12, (d, t, a) -> d.at(o.add(f.scale(0.3))).face(f).rotX(90).spike(Mizu.maku(Mizu.HOSHI, 0.06F + 0.9F * t * t, 1 - t * t).uvA(2, 2).glow(0.8F), 0.20F * (1 - 0.5F * t), l * Mizu.out(a / 3), 5, 0, 0));
        }
        c.draw(14, (d, t, a) -> {
            d.billboard(Mizu.hoshi(Mizu.HOSHI, 1 - t), o, 3.2F * (1 - 0.4F * t), 0);
            d.at(o).sphere(Mizu.maku(Mizu.HOSHI, 0.25F + 0.72F * t, 0.9F * (1 - t)).uvA(5, 3), 0.6F + 2.6F * Mizu.out(t));
        });
        Mizu.shibuki(c, g, 2.0F);
        Mizu.shizuku(c, o, 0.6F, UP, 85, 0.12F, 0.42F).burst(60);
        Suikyou.wa(g, 2.6F, 0.5F, 40);
        yure(c, 0.8F, 9, o);
    }

    // ------------------------------------------------------------ 鏡走り

    /** 映った姿が、先に走り抜ける。水の上には、細い朱の筋だけ */
    private static void kagami(FxContext c) {
        int n = Math.round(c.param(0, 17)), i = Math.round(c.param(1, 0));
        Vec3 a0 = c.pos, b0 = c.target, f = b0.subtract(a0).normalize();
        Entity e = c.entity();
        float yaw = Hitokage.muki(f);
        Hitokage h = Hitokage.tateru(Hitokage.NANASHI, a0, yaw, false, true).tatsu("nana_susumu").ima(1).odoru(i % 2 == 0 ? "nana_hashiri_a" : "nana_hashiri_b", 1);
        if (e != null) Suikyou.kakusu(e, true);
        h.ugoki(a -> {
            float u = Mizu.u((a - 6) / 3F);
            h.oku(a0.lerp(b0, u), yaw);
            if (a >= 6 && a <= 9) Suikyou.wa(h.at, 0.5F);
        });
        h.owari(n - 1);
        c.after(n + 3, () -> {
            if (e != null) Suikyou.kakusu(e, false);
        });
        Vec3 g0 = Mizu.men(a0), g1 = Mizu.men(b0);
        c.draw(n + 1, (d, t, a) -> {
            if (yame(c, NanaWaza.KAGAMI)) return;
            float go = Mizu.u((a - 6) / 3), k = Mizu.u((a - 8) / (n - 8));
            if (go <= 0) return;
            Mizu.kawa(d, g0, g0.lerp(g1, go), 1.05F, Mizu.shuji(0.10F + 0.24F * k));
            for (int s = -1; s <= 1; s += 2) {
                Vec3 m = Mizu.migi(f).scale(1.05 * s);
                Mizu.kawa(d, g0.add(m), g0.lerp(g1, go).add(m), 0.035F, Mizu.obi(Mizu.SHU, 0.95F));
            }
            Mizu.kawa(d, g0.lerp(g1, k * 0.98), g0.lerp(g1, Math.min(1, k + 0.03)), 1.0F, Mizu.obi(Mizu.HOSHI, 0.9F));
        });
        Hikari.oku(14, (q, a, t) -> {
            float go = Mizu.u((a - 6) / 3), si = Mizu.u((a - 8) / 6);
            if (go > 0) q.suji(a0.lerp(b0, si * 0.9).add(0, 1.1, 0), a0.lerp(b0, go).add(0, 1.1, 0), 0.5F * (1 - si), 0xDCE8FF, 1 - si);
        });
    }

    private static void hashiri(FxContext c) {
        int i = Math.round(c.param(0, 0));
        Mizu.suji(c, Mizu.HOSHI, 0xE4EEFF, c.pos, c.target, 1.15F, 0.52F, 14);
        Mizu.suji(c, Mizu.narai(i), Mizu.rgb(i), c.pos, c.target, 0.75F, 0.22F, 12);
        Mizu.shibuki(c, c.target, 1.0F);
        if (c.param(1, 0) > 0) Mizu.hibana(c, Mizu.HOSHI, c.pos.lerp(c.target, 0.55).add(0, 1.2, 0), UP, 1.1F, 26);
        yure(c, 0.35F, 5, c.target);
    }

    // ------------------------------------------------------------ 水面渡り

    @Nullable private static Hitokage soko;

    /** 沈む。体は水へ、映った姿だけが残る */
    private static void shizumi(FxContext c) {
        Entity e = c.entity();
        int n = Math.round(c.param(0, 8));
        if (e == null) return;
        Vec3 g = Mizu.men(c.pos);
        c.draw(n + 6, (d, t, a) -> {
            for (int i = 0; i < 2; i++) Mizu.wa(d, g, 0.25F + 1.2F * Mth.frac(t * 1.6F + i * 0.5F), 0.05F, Mizu.obi(Mizu.HOSHI, 1 - Mth.frac(t * 1.6F + i * 0.5F)));
            d.at(g).floor(FxStyle.disc().ramp(Mizu.KURO).glow(0.1F).lit(0).alpha(0.7F * Mth.sin(t * Mth.PI)).soft(0), 0.8F, 0.8F);
        });
        c.after(n - 1, () -> Mizu.shibuki(c, c.pos, 0.7F));
    }

    /** 足元を追う輪。輪の下を、逆さの名無が走っている */
    private static void ouWa(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, 30)), m = Math.round(c.param(1, 13));
        float r = c.param(2, (float) NanaWaza.MINA_HIRO);
        if (soko != null) soko.kieru(2);
        Hitokage h = soko = Hitokage.tateru(Hitokage.NANASHI, c.pos, e.getYRot(), false, true).tatsu("nana_susumu").ima(1);
        h.ugoki(a -> {
            Vec3 p = e.position(), was = h.at;
            if (e.isInvisible()) h.oku(new Vec3(p.x, c.pos.y, p.z), was.distanceToSqr(p) > 0.002 ? Hitokage.muki(was, p) : h.yaw);
            if (a % 4 == 0) Suikyou.wa(h.at, 0.5F);
        });
        h.owari(n + m);
        c.draw(n, (d, t, a) -> {
            if (yame(c, NanaWaza.MINAMO)) return;
            Vec3 g = Mizu.men(e.getPosition(d.partial()));
            float in = Mizu.u(a / 5);
            for (int i = 0; i < 6; i++) {
                float w = (i * 60 + a * 6) * Mth.DEG_TO_RAD;
                Mizu.mikazuki(d, Mizu.obi(Mizu.SHU, 0.9F * in), g, new Vec3(1, 0, 0), new Vec3(0, 0, 1), r, 0.10F, w * Mth.RAD_TO_DEG, w * Mth.RAD_TO_DEG + 40);
            }
            Mizu.wa(d, g, r * (0.35F + 0.65F * Mth.frac(a / 10)), 0.035F, Mizu.obi(Mizu.HOSHI, 0.7F * in * (1 - Mth.frac(a / 10))));
        });
    }

    private static void tomaru(FxContext c) {
        int n = Math.round(c.param(0, 13));
        float r = c.param(1, (float) NanaWaza.MINA_HIRO);
        Vec3 g = Mizu.men(c.pos);
        Suikyou.wa(c.pos, 0.9F);
        if (soko != null) soko.tatsu("nana_kamae");
        c.draw(n, (d, t, a) -> {
            if (yame(c, NanaWaza.MINAMO)) return;
            maru(d, g, r, t, 1);
            d.billboard(Mizu.hoshi(Mizu.HOSHI, t), g.add(0, 0.12, 0), 0.4F + 1.3F * t * t, a * 7);
        });
        c.emit(FxStyle.spark().ramp(Mizu.HOSHI)).glow(1).bloom(0.7F).at(g).ring(r, 0.1F).inward().speed(0.05F, 0.11F).life(9, 14).size(0.016F, 0.036F).streak(1.6F).rate(4, n - 3);
    }

    private static void kiriage(FxContext c) {
        float r = c.param(0, (float) NanaWaza.MINA_HIRO);
        soko = null;
        Vec3 g = Mizu.men(c.pos);
        NanaFx.hashira(c, g, r, 5.2F, Mizu.HOSHI);
        Mizu.shibuki(c, c.pos, 1.8F);
        Suikyou.wa(c.pos, 2.2F, 0.45F, 40);
        Hikari.oku(12, (q, a, t) -> q.suji(g, g.add(0, 5.5 * Mizu.out(a / 4), 0), 1.0F * (1 - t), 0xDCE8FF, 1 - t));
        yure(c, 0.7F, 9, c.pos);
    }

    // ------------------------------------------------------------ 印返し

    static final FxRamp[] KEI = {
        FxRamp.stops(0F, 0x160A30, 0.25F, 0x7A2A6C, 0.5F, 0xFF7A4C, 0.78F, 0xFFD8A0, 1F, 0xFFFFFF), Mizu.HOSHI,
        FxRamp.stops(0F, 0x0A2030, 0.35F, 0x3C9A9C, 0.7F, 0xB4F4E4, 1F, 0xFFFFFF), FxRamp.stops(0F, 0x14083C, 0.3F, 0x5A3CD0, 0.6F, 0xB8A4FF, 0.85F, 0xF0ECFF, 1F, 0xFFFFFF),
        FxRamp.stops(0F, 0x070A18, 0.35F, 0x232A48, 0.62F, 0x565E86, 0.85F, 0xB8BEDC, 1F, 0xFFF0DC)};
    static final int[] KEI_RGB = {0xFFA878, 0xBFD4FF, 0xB4F4E4, 0xC8B8FF, 0xE0C4A8};

    private static FxRamp kei(FxContext c) {
        NanaButai b = NanaButai.of(c);
        return KEI[b == null ? 1 : Mth.clamp((int) b.who.moveArg(), 0, 4)];
    }

    /** 印を一つ結ぶ。輪が一つ増える */
    private static void in(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int k = Mth.clamp(Math.round(c.param(0, 1)), 0, 4), i = Math.round(c.param(1, 0)), n = Math.round(c.param(2, 20));
        FxRamp r = KEI[k];
        Vec3 h0 = Mizu.hone(e, "chest", 1);
        c.draw(n, (d, t, a) -> {
            if (yame(c, NanaWaza.IN)) return;
            Vec3 f = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), o = Mizu.hone(e, "hand_r", d.partial()).lerp(Mizu.hone(e, "hand_l", d.partial()), 0.5).add(f.scale(0.35));
            float in = Mizu.out(a / 5), q = 0.55F + 0.42F * i;
            d.at(o).face(f).rotX(90).rotY(a * (i % 2 == 0 ? 5 : -4)).ring(FxStyle.tile("fude", "noise").ramp(r).heat(1.2F).glow(1).bloom(0.6F).uvA(4 + 2 * i, 1).edge(0, 0.3F).erode(0.18F).alpha(0.95F * in).soft(0), q * in, (q + 0.12F) * in);
            for (int s = 0; s < 3 + i; s++) {
                float w = (s * 360F / (3 + i) + a * (i % 2 == 0 ? 5 : -4)) * Mth.DEG_TO_RAD;
                Vec3 m = Mizu.migi(f), p = o.add(m.scale(Mth.cos(w) * q)).add(0, Mth.sin(w) * q, 0);
                d.billboard(Mizu.hoshi(r, in), p, 0.24F, 0);
            }
            if (a < 6) d.billboard(Mizu.hoshi(r, 1 - a / 6), o, 1.4F, 0);
        });
        c.emit(FxStyle.spark().ramp(r)).glow(1).bloom(0.7F).at(h0).sphere(1.4F, 0.4F).inward().speed(0.03F, 0.09F).attract(() -> Mizu.hone(e, "hand_r", 1), 0.05F, 0.2F).life(12, 22).size(0.014F, 0.036F).streak(1.4F).burst(20);
        Suikyou.wa(e.position(), 0.45F);
    }

    /** 印と印が、打ち消し合う */
    private static void inKeshi(FxContext c) {
        Entity e = c.entity(), to = c.targetEntity();
        if (e == null || to == null) return;
        Vec3 a0 = e.position().add(0, 1.3, 0), b0 = to.position().add(0, 1.3, 0), m = a0.lerp(b0, 0.5), f = b0.subtract(a0).normalize();
        FxRamp r = kei(c);
        c.draw(16, (d, t, a) -> {
            float go = Mizu.out(a / 3);
            d.beam(Mizu.obi(r, 1 - t).heat(1.4F), a0, a0.lerp(m, go), 0.22F * (1 - t));
            d.beam(Mizu.obi(Mizu.HOSHI, 1 - t).heat(1.4F), b0, b0.lerp(m, go), 0.22F * (1 - t));
            for (int i = 0; i < 2; i++) d.at(m).face(f).rotX(90).ring(Mizu.ha(i == 0 ? r : Mizu.HOSHI).uvA(6, 1).alpha(1 - t).erode(0.08F + 0.88F * t), (1.2F + 0.8F * i) * Mizu.out(t), 0.25F + (1.7F + 0.9F * i) * Mizu.out(t));
            d.billboard(Mizu.hoshi(Mizu.HOSHI, 1 - t), m, 2.6F * (1 - 0.4F * t), 0);
        });
        Mizu.tsubu(c, r, m, 0.4F, 0.06F, 0.28F).burst(40);
        Suikyou.wa(m, 1.6F, 0.4F, 40);
    }

    /** 火: 朱の円のあと、星の火柱 */
    private static void hi(FxContext c) {
        int n = Math.round(c.param(0, NanaWaza.HI_MAE));
        float r = c.param(1, (float) NanaWaza.HI_HIRO);
        Vec3 g = Mizu.men(c.pos);
        FxRamp q = KEI[0];
        c.draw(n, (d, t, a) -> maru(d, g, r, t, 1));
        c.after(n, () -> {
            float from = c.rand(0, 360);
            c.draw(20, (d, t, a) -> {
                float up = Mizu.out(a / 4), gone = Mizu.u((a - 7) / 13);
                for (int i = 0; i < 3; i++) d.at(g).rotY(from + i * 110 + a * 9).tornado(FxStyle.tile("flame", "noise").ramp(i == 2 ? KEI[3] : q).heat(0.92F - 0.10F * i).glow(0.85F).bloom(0.22F).uvA(3, 0.9F).uvB(2, 1.4F).scrollA(0.01F, -0.12F).edge(0.02F, 0.42F).edgeSoft(0.25F).erode(0.34F + 0.08F * i + 0.62F * gone).alpha((0.95F - 0.2F * i) * (1 - gone)).soft(0.2F), r * (0.62F - 0.12F * i), r * (0.30F + 0.08F * i), (4.4F - 0.9F * i) * up, 0.35F, 0.9F);
            });
            c.emit("fire_ember").ramp(q).glow(1).bloom(0.7F).at(g).sphere(r * 0.6F).upward(18).speed(0.10F, 0.34F).turbulence(0.01F, 0.6F).drag(0.95F).life(18, 40).size(0.02F, 0.05F).playSpeed().burst(26);
            Mizu.sound(c, c.pos, "hi", 0.8F, 1);
            Mizu.shibuki(c, c.pos, 1.2F);
            c.light(r * 4, 0xFFA878, 1.3F, 14);
            yure(c, 0.25F, 5, c.pos);
        });
        Hikari.oku(n + 16, (h, a, t) -> {
            float u = (a - n) / 16;
            if (u > 0) h.suji(g, g.add(0, 4.5 * Mizu.out(u * 4), 0), 1.6F * (1 - u), 0xFFA878, 1 - u);
        });
    }

    /** 水: 端から端までの波。星を含んで透ける */
    private static void nami(FxContext c) {
        float v = c.param(0, 0.68F), saki = c.param(1, 24);
        Vec3 g = Mizu.men(c.pos), f = c.dir, m = Mizu.migi(f);
        int n = Mth.ceil(saki / v), i0 = Math.round(c.param(2, 0));
        float haba = 17;
        c.draw(n + 8, (d, t, a) -> {
            float q = Math.min(saki, a * v), in = Mizu.u(a / 5), gone = Mizu.u((a - n + 2) / 9), h = (1.15F + 0.15F * i0) * in * (1 - gone);
            for (int s = 0; s < 3; s++) {
                int k = s;
                Vec3 o = g.add(f.scale(q - 0.55 * k));
                FxStyle st = k == 1 ? Mizu.maku(Mizu.MIZU, 0.06F + 0.85F * gone, 0.95F * in * (1 - gone)).uvA(14, 1.3F).glow(0.45F) : Mizu.maku(Mizu.HOSHI, 0.34F + 0.6F * gone, 0.8F * in * (1 - gone)).uvA(11, 1.2F);
                d.at(o).face(f).cloth(st, 26, 5, (x, y, w) -> {
                    float z = (x - 0.5F) * 2, yy = 0.10F * Mth.sin(z * 9 + a * 0.35F + k) + 0.05F * Mth.sin(z * 23 - a * 0.5F), up = 1 - y;
                    // 波頭は前へ巻く
                    w.set(z * haba, h * (up + yy * up) * (1 - 0.12F * k), 0.75F * up * up * up - 0.25F * up - 0.02F * z * z * haba * 0.3F);
                    w.alpha = Math.min(1, (1 - Math.abs(z)) * 5);
                });
            }
            // 白い波頭
            for (int k = 0; k < 2; k++) {
                int z = k;
                d.at(g.add(f.scale(q))).face(f).cloth(k == 0 ? FxStyle.tile("nami", "foam").ramp(Mizu.HOSHI).heat(1.05F).glow(0.55F).bloom(0.25F).lit(0.3F).uvA(12, 1).uvB(9, 1).scrollA(0.004F, -0.02F).edge(0.02F, 0.30F).edgeSoft(0.3F).erode(0.30F + 0.6F * gone).alpha(in * (1 - gone)).soft(0) : Mizu.obi(Mizu.HOSHI, 0.8F * in * (1 - gone)), 26, 2, (x, y, w) -> {
                    float u = (x - 0.5F) * 2, up = 1 - y * (z == 0 ? 0.42F : 0.05F), yy = 0.10F * Mth.sin(u * 9 + a * 0.35F) + 0.05F * Mth.sin(u * 23 - a * 0.5F);
                    w.set(u * haba, h * (up + yy * up) + 0.02F, 0.78F * up * up * up - 0.25F * up - 0.02F * u * u * haba * 0.3F);
                    w.alpha = Math.min(1, (1 - Math.abs(u)) * 5);
                });
            }
            Vec3 o = g.add(f.scale(q + 0.45));
            Mizu.kawa(d, o.subtract(m.scale(haba)), o.add(m.scale(haba)), 0.06F, Mizu.obi(Mizu.SHU, in * (1 - gone)));
        });
        c.every(n, i -> {
            Vec3 p = g.add(f.scale(i * v));
            c.emit("water_droplet").ramp(Mizu.HOSHI).glow(0.5F).at(p.add(0, 0.9, 0)).box((float) Math.abs(m.x) * haba * 0.8F + 0.2F, 0.1F, (float) Math.abs(m.z) * haba * 0.8F + 0.2F).dir(f.add(0, 0.7, 0).normalize(), 30).speed(0.05F, 0.18F).gravity(0.03F).life(12, 24).size(0.03F, 0.09F).pickFrame().burst(9);
            if (i % 4 == 0) for (int s = -2; s <= 2; s++) Suikyou.wa(p.add(m.scale(s * 5)), 0.7F);
        });
        yure(c, 0.3F, 10, c.pos);
    }

    /** 風: 腰の高さの刃。幅は 1.6 + 0.16r */
    private static void kaze(FxContext c) {
        float v = c.param(0, 0.95F), saki = c.param(1, 20);
        Vec3 o = c.pos.add(0, 1.15, 0), g = Mizu.men(c.pos), f = c.dir, m = Mizu.migi(f);
        int n = Mth.ceil(saki / v), i = Math.round(c.param(2, 0));
        FxRamp r = KEI[2];
        float kata = (i % 2 == 0 ? 1 : -1) * 0.10F;
        Vec3 yoko = m.add(0, kata, 0).normalize();
        c.draw(n + 6, (d, t, a) -> {
            float q = Math.min(saki, a * v), haba = 1.6F + q * 0.16F, in = Mizu.u(a / 3), gone = Mizu.u((a - n) / 6);
            Vec3 p = o.add(f.scale(q - haba * 0.75));
            for (int k = 0; k < 3; k++) Mizu.mikazuki(d, FxStyle.tile("wind", "noise").ramp(r).heat(1.25F - 0.2F * k).glow(0.95F).bloom(0.4F).uvA(3, 1).edge(0.03F, 0.32F).erode(0.10F + 0.16F * k + 0.75F * gone).alpha((1 - 0.25F * k) * in * (1 - gone)).soft(0), p.subtract(f.scale(0.35 * k)).add(0, 0.07 * k, 0), f, yoko, haba * 1.15F, 0.42F, -64, 64);
            Mizu.mikazuki(d, Mizu.obi(r, in * (1 - gone)).heat(1.6F), p, f, yoko, haba * 1.24F, 0.07F, -62, 62);
            Mizu.kawa(d, g.add(f.scale(q)).subtract(m.scale(haba)), g.add(f.scale(q)).add(m.scale(haba)), 0.10F, Mizu.obi(Mizu.KURO, 0.6F * in * (1 - gone)));
        });
        Hikari.oku(n + 3, (h, a, t) -> {
            float q = Math.min(saki, a * v), haba = 1.6F + q * 0.16F, yaw = (float) (Mth.atan2(f.z, f.x) * Mth.RAD_TO_DEG);
            h.yumi(o.add(f.scale(q - haba * 0.75)), haba * 1.2F, 0.4F, yaw - 62, yaw + 62, KEI_RGB[2], 1);
        });
        c.every(n, k -> c.emit(FxStyle.strip().ramp(r)).glow(0.9F).at(o.add(f.scale(k * v))).box(1.2F, 0.3F, 1.2F).dir(f, 12).speed(0.2F, 0.5F).life(5, 10).size(0.02F, 0.05F).streak(5).alpha(Curve.BELL).burst(3));
        for (int k = 2; k < n; k += 3) {
            Vec3 p = c.pos.add(f.scale(k * v));
            c.after(k, () -> Suikyou.wa(p, 0.35F));
        }
    }

    /** 雷: 少し前に居た所へ */
    private static void rai(FxContext c) {
        int n = Math.round(c.param(0, NanaWaza.RAI_MAE));
        float r = c.param(1, (float) NanaWaza.RAI_HIRO);
        Vec3 g = Mizu.men(c.pos);
        FxRamp q = KEI[3];
        c.draw(n, (d, t, a) -> {
            maru(d, g, r, t, 1);
            if (a > n - 6) d.beam(Mizu.obi(q, 0.5F * (a - n + 6) / 6), g, g.add(0, 20, 0), 0.05F);
        });
        c.after(n, () -> {
            int s = c.random.nextInt();
            Vec3 top = g.add(c.rand(-3, 3), 24, c.rand(-3, 3));
            c.draw(9, (d, t, a) -> {
                FxStyle st = FxStyle.strip().ramp(q).heat(1.5F).glow(1).bloom(1).edge(0, 0.44F).alpha(1 - t * t).soft(0);
                d.bolt(st, top, g, 0.55F * (1 - t), 1.6F, 5, s + Mth.floor(a / 2));
                d.bolt(st.copy().alpha(0.7F * (1 - t)), top, g, 0.25F * (1 - t), 2.2F, 3, s + 7 + Mth.floor(a / 2));
                d.billboard(Mizu.hoshi(q, 1 - t), g.add(0, 0.3, 0), 3.0F * (1 - 0.4F * t), 0);
                Mizu.wa(d, g, r * (0.4F + 0.9F * Mizu.out(t)), 0.10F, Mizu.obi(q, 1 - t));
            });
            Hikari.oku(8, (h, a, t) -> h.suji(top, g, 0.9F * (1 - t), KEI_RGB[3], 1 - t));
            // 水の面を、枝になって走る
            for (int i = 0; i < 5; i++) {
                float w = c.rand(0, Mth.TWO_PI), l = c.rand(1.2F, 2.6F);
                int z = i;
                c.draw(8, (d, t, a) -> d.bolt(FxStyle.strip().ramp(q).heat(1.3F).glow(1).bloom(0.7F).edge(0, 0.44F).alpha(1 - t).soft(0), g, g.add(Mth.cos(w) * l, 0.03, Mth.sin(w) * l), 0.10F, 0.35F, 2, s + z * 13 + Mth.floor(a / 2)));
            }
            Mizu.shibuki(c, c.pos, 1.0F);
            Mizu.sound(c, c.pos, "rai", 0.9F, c.rand(0.94F, 1.08F));
            c.light(9, 0xC8B8FF, 1.8F, 6);
            yure(c, 0.35F, 5, c.pos);
        });
    }

    /** 土: 扇に走る牙。水の底の、黒い岩 */
    private static void kiba(FxContext c) {
        float v = c.param(0, 1.1F), saki = c.param(1, 18);
        int i0 = Math.round(c.param(2, 0));
        Vec3 g = Mizu.men(c.pos);
        int n = Mth.ceil((saki - 1) / v);
        FxRamp r = KEI[4];
        for (int k = i0 % 2 == 0 ? -1 : -2; k <= (i0 % 2 == 0 ? 1 : 2); k++) {
            if (i0 % 2 != 0 && k == 0) continue;
            Vec3 f = c.dir.yRot(k * (i0 % 2 == 0 ? 0.42F : 0.21F));
            int sj = k;
            c.draw(n, (d, t, a) -> {
                Vec3 k0 = g.add(f.scale(Math.min(saki, 2.0 + a * v)));
                d.at(k0).face(f).floor(Mizu.ten(Mizu.SHU, 0.75F), 0.75F, 2.0F);
                Mizu.kawa(d, g.add(f.scale(1)), g.add(f.scale(saki)), 0.035F, Mizu.obi(Mizu.SHU, 0.8F * (1 - t)));
            });
            for (int s = 0; s <= n; s++) {
                Vec3 p = g.add(f.scale(1 + s * v)).add(c.rand(-0.15F, 0.15F), 0, c.rand(-0.15F, 0.15F));
                float h = c.rand(1.3F, 2.1F), lx = c.rand(-0.3F, 0.3F), lz = c.rand(-0.3F, 0.3F), yaw = c.rand(0, 360);
                int seed = s * 31 + sj * 7;
                c.after(Math.max(1, s), () -> {
                    c.draw(26, (d, t, a) -> {
                        float up = Mizu.out(a / 3) * (1 - Mizu.sm((a - 14) / 12));
                        if (up > 0.02F) d.at(p.add(0, -0.05, 0)).rotY(yaw).crag(FxStyle.tile("koori", "noise").ramp(r).heat(1.2F).glow(0.24F).bloom(0.05F).lit(0.75F).uvA(1.4F, 1.4F).uvB(2, 2).calm(0.3F).soft(0).solid(true), 0.46F, h * up, 6, lx + (float) f.x * 0.45F, lz + (float) f.z * 0.45F, seed);
                    });
                    Mizu.shizuku(c, p, 0.4F, UP, 34, 0.08F, 0.26F).burst(5);
                    if (seed % 2 == 0) Suikyou.wa(p, 0.7F);
                });
            }
        }
        Hikari.oku(n + 8, (h, a, t) -> h.ten(g.add(c.dir.scale(1 + Math.min(n, a) * v)).add(0, 0.8, 0), 0.9F, KEI_RGB[4], 0.4F));
        yure(c, 0.4F, n, c.pos);
    }

    // ------------------------------------------------------------ 七つ影

    private static final Hitokage[] NANATSU = new Hitokage[7];
    private static final List<Hitokage> KIETA = new ArrayList<>();

    /** 影の立つ所。サーバーの {@code NanaWaza.kageNo} と同じ */
    private static Vec3 kageNo(FxContext c, Vec3 center, float kakudo, int i) {
        double a = kakudo + i * Mth.TWO_PI / 7;
        Vec3 p = center.add(Math.cos(a) * NanaWaza.NANA_WA, 0, Math.sin(a) * NanaWaza.NANA_WA);
        NanaButai b = NanaButai.of(c);
        if (b == null) return p;
        Vec3 h = b.who.home(), d = p.subtract(h).multiply(1, 0, 1);
        double l = d.length();
        Vec3 q = l > Nana.BA ? h.add(d.scale(Nana.BA / l)) : p;
        return new Vec3(q.x, h.y, q.z);
    }

    /** 七人が囲む。水に映るのは一人だけ */
    private static void nanatsu(FxContext c) {
        kieru();
        float kakudo = c.param(0, 0);
        int v = Math.round(c.param(1, 0)), honmono = v / 117649 % 7;
        for (int i = 0; i < 7; i++) {
            if (i == honmono) continue;
            Vec3 p = kageNo(c, c.pos, kakudo, i);
            int k = i;
            c.after(NanaWaza.NANA_CUT / 2 - 12 + i * 4, () -> {
                if (yame(c, NanaWaza.NANATSU)) return;
                NANATSU[k] = Hitokage.tateru(Hitokage.NANASHI, p, Hitokage.muki(p, c.pos), true, false).tatsu("nana_kamae").koi(1, 0.14F);
                tatsu(c, p);
            });
        }
    }

    /** 影が立つ、溶ける */
    private static void tatsu(FxContext c, Vec3 p) {
        Vec3 g = Mizu.men(p);
        c.draw(14, (d, t, a) -> d.at(g).rotY(a * 9).cylinder(Mizu.maku(Mizu.MIZU, 0.25F + 0.72F * t, 0.85F * (1 - t)).uvA(3, 1.5F), 0.55F, 0.38F, 2.0F * Mizu.out(t)));
        Mizu.shizuku(c, g, 0.4F, UP, 30, 0.05F, 0.18F).burst(6);
    }

    private static void kieru() {
        for (int i = 0; i < 7; i++) {
            if (NANATSU[i] != null) NANATSU[i].kieru(5);
            NANATSU[i] = null;
        }
    }

    /** 斬る影が、一歩出る。朱の筋が相手を追い、四 tick 前に決まる */
    private static void kageUtsu(FxContext c) {
        int k = Math.round(c.param(0, 0)), n = Math.round(c.param(1, 13)), i = Math.round(c.param(2, 0));
        Entity to = c.targetEntity();
        Hitokage h = NANATSU[Math.floorMod(k, 7)];
        if (h != null) {
            Vec3 p = c.pos;
            h.ugoki(a -> {
                if (to != null && a < h.age + n) h.oku(p, Hitokage.muki(p, to.position()));
            });
            c.after(Math.max(1, n - 8), () -> h.odoru(i % 2 == 0 ? "nana_hashiri_a" : "nana_hashiri_b", 1));
        }
        Suikyou.wa(c.pos, 0.6F);
        Vec3 g = Mizu.men(c.pos);
        Vec3[] sue = {to == null ? c.target : to.position()};
        c.draw(n, (d, t, a) -> {
            if (yame(c, NanaWaza.NANATSU)) return;
            if (to != null && a < n - 4) sue[0] = to.getPosition(d.partial());
            Vec3 b = Mizu.men(sue[0]), f = b.subtract(g).normalize(), e = b.add(f.scale(2.2));
            float in = Mizu.u(a / 3);
            Mizu.kawa(d, g, g.lerp(e, Mizu.out(a / 5)), 0.95F, Mizu.shuji((0.10F + 0.26F * t) * in));
            for (int s = -1; s <= 1; s += 2) Mizu.kawa(d, g.add(Mizu.migi(f).scale(0.95 * s)), e.add(Mizu.migi(f).scale(0.95 * s)), 0.03F, Mizu.obi(a < n - 4 ? Mizu.HOSHI : Mizu.SHU, 0.9F * in));
        });
    }

    private static void kageTa(FxContext c) {
        int k = Math.floorMod(Math.round(c.param(0, 0)), 7), i = Math.round(c.param(1, 0));
        Mizu.suji(c, i == 6 ? Mizu.HOSHI : Mizu.narai(k), i == 6 ? 0xFFFFFF : Mizu.rgb(k), c.pos, c.target, 1.1F, i == 6 ? 0.7F : 0.42F, i == 6 ? 16 : 11);
        Hitokage h = NANATSU[k];
        if (h != null) {
            Vec3 a0 = c.pos, b0 = c.target;
            int at = h.age;
            h.ugoki(a -> h.oku(a0.lerp(b0, Mizu.out((a - at + 1) / 2F))));
            h.owari(at + 3).koi(1, 0.25F);
            NANATSU[k] = null;
        }
        c.after(3, () -> Mizu.shibuki(c, c.target, i == 6 ? 1.3F : 0.7F));
        if (c.param(2, 0) > 0) Mizu.hibana(c, Mizu.HOSHI, c.pos.lerp(c.target, 0.7).add(0, 1.2, 0), UP, 1.1F, 22);
        yure(c, i == 6 ? 0.55F : 0.25F, 5, c.target);
    }

    /** 影がみな、水に戻る */
    private static void kageKiete(FxContext c) {
        for (Hitokage h : NANATSU) if (h != null) tatsu(c, h.at);
        kieru();
        if (soko != null) soko.kieru(3);
        soko = null;
        KageFx.owaru();
        Entity e = c.entity();
        if (e != null) Suikyou.kakusu(e, false);
    }

    // ------------------------------------------------------------ 昇り星

    /** 足元に北斗。星が昇り、線が立ち、潮が満ちる。升の中だけが静か */
    private static void nobori(FxContext c) {
        float k = c.param(0, (float) NanaWaza.NOBO_HIRO), saki = (float) NanaWaza.NOBO_SAKI;
        Vec3 g = Mizu.men(c.pos), mae = c.dir;
        Vec3[] h = new Vec3[7];
        for (int i = 0; i < 7; i++) h[i] = Nana.hoshi(g, mae, k, i);
        int shio = NanaWaza.NOBO_SHIO;
        c.draw(shio + 16, (d, t, a) -> {
            if (yame(c, NanaWaza.NOBORI)) return;
            float in = Mizu.out(a / 10), al = Mizu.u((shio + 16 - a) / 14), iso = Mizu.u((a - 10) / (shio - 10F));
            // 升の外は、潮が満ちてくる
            if (a < shio) {
                Mizu.wa(d, g, saki, 0.07F, Mizu.obi(Mizu.SHU, 0.9F * in));
                Mizu.wa(d, g, Mth.lerp(iso, saki, 2.4F * k), 0.06F, Mizu.obi(Mizu.SHU, 0.9F * in));
                d.at(g).ring(Mizu.shuji((0.05F + 0.22F * iso * iso) * in), 2.9F * k, saki);
            }
            // 静かな升
            masu(d, h, 0.30F * in * al);
            for (int i = 0; i < 7; i++) {
                float ag = a - i * 1.4F, on = Mizu.u(ag / 4);
                if (on <= 0) continue;
                d.at(h[i].add(0, 0.02, 0)).floor(Mizu.hoshi(Mizu.narai(i), on * al), 0.95F, 0.95F);
                Mizu.wa(d, h[i], 1.0F * k, 0.045F, Mizu.obi(Mizu.narai(i), 0.9F * on * al));
                if (i > 0) Mizu.kawa(d, h[i - 1], h[i - 1].lerp(h[i], on), 0.06F, Mizu.obi(Mizu.HOSHI, 0.95F * al));
                if (i == 3) Mizu.kawa(d, h[3], h[3].lerp(h[0], on), 0.06F, Mizu.obi(Mizu.HOSHI, 0.95F * al));
                // 星が昇る
                float u = a - (NanaWaza.NOBO_DERU + i * NanaWaza.NOBO_AIDA);
                if (u > -8 && u < 0) d.billboard(Mizu.ten(Mizu.narai(i), 0.8F * (u + 8) / 8), h[i].add(0, 0.2, 0), 0.5F + 0.1F * (u + 8), 0);
                if (u >= 0 && u < 26) {
                    float up = Mizu.out(u / 6) * 6.5F, si = Mizu.u((u - 5) / 18) * 6.5F, w = Mizu.u((26 - u) / 12);
                    d.beam(Mizu.obi(Mizu.narai(i), 0.95F * w).heat(1.3F), h[i].add(0, si, 0), h[i].add(0, up, 0), 0.34F * w);
                    d.billboard(Mizu.hoshi(Mizu.narai(i), w), h[i].add(0, up, 0), 1.25F, 0);
                    if (i > 0) senMaku(d, h[i - 1], h[i], Mizu.u(u / 5) * 2.6F * w, 0.8F * w);
                }
            }
        });
        for (int i = 0; i < 7; i++) {
            int j = i;
            c.after(NanaWaza.NOBO_DERU + i * NanaWaza.NOBO_AIDA, () -> {
                if (yame(c, NanaWaza.NOBORI)) return;
                Mizu.shibuki(c, h[j], 0.8F);
                Hikari.oku(20, (q, a, t) -> q.suji(h[j], h[j].add(0, 6.5 * Mizu.out(a / 6), 0), 0.4F * (1 - t), Mizu.rgb(j), 1 - t));
            });
        }
        c.after(shio, () -> {
            if (!yame(c, NanaWaza.NOBORI)) shio(c, g, h, saki);
        });
    }

    /** 升の内側を、淡い光で満たす */
    private static void masu(FxDraw d, Vec3[] h, float al) {
        if (al < 0.01F) return;
        Vec3 m = h[0].add(h[1]).add(h[2]).add(h[3]).scale(0.25);
        d.at(m.add(0, 0.015, 0)).cloth(FxStyle.disc().ramp(Mizu.HOSHI).glow(0.8F).bloom(0.1F).alpha(al).soft(0), 6, 6, (u, v, q) -> {
            Vec3 a = h[0].lerp(h[1], v), b = h[3].lerp(h[2], v), p = a.lerp(b, u).subtract(m);
            q.set((float) p.x, 0, (float) p.z);
        });
    }

    /** 星と星の間に立つ、薄い光の幕 */
    private static void senMaku(FxDraw d, Vec3 a, Vec3 b, float h, float al) {
        if (h < 0.05F) return;
        FxPath p = new FxPath();
        for (int i = 0; i <= 6; i++) {
            Vec3 v = a.lerp(b, i / 6.0);
            p.add(v.x, v.y + h / 2, v.z, h / 2, 1);
        }
        Vec3 f = b.subtract(a).normalize();
        double l = a.distanceTo(b);
        d.at(a.lerp(b, 0.5).add(0, h / 2, 0)).face(Mizu.migi(f)).quad(Mizu.itomaku(Mizu.HOSHI, (float) l, 1 - Mizu.u(al * 1.6F), al), (float) l / 2, h / 2);
    }

    /** 潮: 升の外の水が、いっせいに立つ */
    private static void shio(FxContext c, Vec3 g, Vec3[] h, float saki) {
        var r = c.random;
        for (int i = 0; i < 34; i++) {
            double w = r.nextDouble() * Mth.TWO_PI, q = Math.sqrt(r.nextDouble()) * saki;
            Vec3 p = g.add(Math.cos(w) * q, 0, Math.sin(w) * q);
            if (Nana.masu(p, c.pos, c.dir, NanaWaza.NOBO_HIRO, -0.7)) continue;
            float ta = 3.4F + 3.0F * r.nextFloat(), hi = 0.42F + 0.34F * r.nextFloat(), mawari = r.nextFloat() * 360;
            int okure = r.nextInt(4);
            c.after(1 + okure, () -> c.draw(18, (d, t, a) -> {
                float up = Mizu.out(a / 5), gone = Mizu.u((a - 6) / 12);
                d.at(p).rotY(mawari + a * 8).tornado(Mizu.maku(Mizu.HOSHI, 0.18F + 0.78F * gone, 0.92F * (1 - gone)).uvA(3, 0.9F).scrollA(0, -0.10F), hi * 1.1F, hi * 0.75F, ta * up, 0.25F, 1.1F);
            }));
        }
        c.draw(20, (d, t, a) -> {
            for (int i = 0; i < 4; i++) senMaku(d, h[i], h[(i + 1) % 4], 3.2F * Mizu.out(a / 4) * (1 - t), 0.9F * (1 - t));
            Mizu.wa(d, g, saki * Mizu.out(t), 0.5F * (1 - t), Mizu.ha(Mizu.HOSHI).uvA(14, 1).alpha(1 - t).erode(0.1F + 0.85F * t));
        });
        Mizu.shizuku(c, g, saki * 0.8F, UP, 18, 0.18F, 0.55F).burst(90);
        Suikyou.wa(g, 2.4F, 0.6F, 40);
        yure(c, 0.7F, 9, g);
    }
}
