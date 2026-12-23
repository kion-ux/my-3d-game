package dev.kiso.ninkai.client.fx.core;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGlyph;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 印・溜め・発動 */
final class CastFx {
    private CastFx() {}

    static void register() {
        FxRegistry.register("core/chakra_charge", CastFx::chakraCharge);
        FxRegistry.register("core/charge_orb", CastFx::chargeOrb);
        FxRegistry.register("core/sign_flash", CastFx::signFlash);
        FxRegistry.register("core/cast_release", CastFx::release);
        FxRegistry.register("core/level_up", CastFx::levelUp);
        FxRegistry.register("core/sealed_fizzle", CastFx::fizzle);
    }

    private static FxRamp chakra(FxContext c) {
        return c.ramp(FxRamp.stops(0F, 0x0E2C5E, 0.3F, 0x2F7FD0, 0.6F, 0x7FD0F8, 0.85F, 0xDDF8FF, 1F, 0xFFFFFF));
    }

    /** 一人称の手元は近くて大きく見えるので小さくする */
    private static float near(FxPose p, float tp, float fp) {
        return p.view ? fp : tp;
    }

    // ------------------------------------------------------------ チャクラ溜め

    /** 足元から立ち昇る気。params=[tick]。続ける間は切れる前に送り直す */
    private static void chakraCharge(FxContext c) {
        Entity e = c.entity();
        int ticks = Math.round(c.param(0, 20));
        if (e == null) return;
        if (ticks <= 0) {
            CoreFx.release(c, "charge");
            return;
        }
        boolean again = CoreFx.held(c, "charge");
        FxRamp ramp = chakra(c);
        float s = c.scale;
        FxAnchor feet = FxAnchor.body(e, 0);
        FxPose p = new FxPose();
        int life = ticks + 6;
        List<FxNode> nodes = new ArrayList<>();
        FxStyle veil = FxStyle.tile("flame", "noise").uvA(3, 0.8F).scrollA(0.006F, 0.05F).uvB(2, 0.7F).scrollB(-0.008F, 0.035F).warp(0.4F).ramp(ramp).heat(0.95F).glow(1).bloom(0.45F)
            .edge(0, 0.5F).edgeSoft(0.7F).soft(0.3F);
        FxGround g = c.ground(4 * s);
        FxStyle ring = FxStyle.tile("noise", "noise").uvA(9, 0.6F).uvB(6, 0.5F).scrollB(0.01F, 0).ramp(ramp).heat(1.2F).glow(1).bloom(0.5F).edge(0, 0.5F);
        nodes.add(c.draw(life, (d, t, age) -> {
            if (!feet.resolve(d.partial(), p)) return;
            float in = again ? 1 : CoreFx.smooth(age / 6), k = in * (1 - CoreFx.smooth((age - ticks) / 6F));
            boolean fp = FxAnchor.firstPerson(e);
            Vec3 at = p.pos();
            // 気の衣: 内と外の2枚を逆向きに流す
            if (!fp) {
                d.at(at).cylinder(veil.erode(0.42F + 0.5F * (1 - k)).alpha(0.75F), 0.62F * s, 0.95F * s, 2.5F * s);
                d.at(at).rotY(70).cylinder(veil.erode(0.36F + 0.6F * (1 - k)).alpha(0.6F), 0.42F * s, 0.58F * s, 2.1F * s);
            }
            // 波紋が外から集まる
            for (int i = 0; i < 2; i++) {
                float q = 1 - ((d.time() + i * 9) % 18) / 18F, r = (0.5F + 1.9F * q) * s;
                d.groundRing(ring.alpha(k * (1 - q) * 0.9F).erode(0.35F + q * 0.4F), at, r * 0.82F, r, 0.07F, g);
            }
            d.light(at.add(0, 0.9, 0), 6 * s, ramp.at(0.55F), k * (1.1F + 0.2F * Mth.sin(d.time() * 0.7F)));
        }));
        nodes.add(c.emit(FxStyle.spark()).ramp(ramp).glow(1).bloom(0.9F).at(feet).ring(0.75F * s, 0.35F).upward(6).speed(0.08F, 0.2F).gravity(-0.006F).orbit(3).life(12, 22).size(0.02F, 0.042F)
            .sizeCurve(Curve.BELL).alpha(Curve.ONE).streak(1.6F).rate(2.2F, ticks));
        nodes.add(c.emit("rock_pebble").ramp(c.dustRamp(e.position())).matte().at(feet).ring(0.9F * s, 0.7F).upward(10).speed(0.02F, 0.05F).gravity(-0.0015F).drag(0.97F).life(16, 28).size(0.025F, 0.055F)
            .playSpeed().randomStart().sizeCurve(Curve.of(0, 0, 0.15F, 1, 0.8F, 1, 1, 0)).rate(0.5F, ticks));
        nodes.add(c.emit("smoke_poof_small").ramp(c.dustRamp(e.position())).matte().at(feet).ring(0.8F * s, 0.3F).speed(0.05F, 0.1F).drag(0.86F).life(9, 15).size(0.14F, 0.26F).alpha(0.7F, Curve.HOLD_FADE)
            .rate(0.6F, ticks));
        CoreFx.hold(c, "charge", nodes);
    }

    // ------------------------------------------------------------ 掌の玉

    /** 合掌した掌の間の白熱する玉と放射の光。params=[tick]（0で消す） */
    private static void chargeOrb(FxContext c) {
        Entity e = c.entity();
        int ticks = Math.round(c.param(0, 20));
        if (ticks <= 0) {
            CoreFx.release(c, "orb");
            return;
        }
        boolean again = CoreFx.held(c, "orb");
        FxRamp ramp = c.ramp(FxRamp.SPARK);
        FxAnchor palms = c.bone("palms");
        FxPose p = new FxPose();
        float s = c.scale;
        FxStyle halo = FxStyle.glow().ramp(ramp).heat(0.75F).bloom(0.4F).soft(0).front();
        FxStyle core = FxStyle.glow().ramp(ramp).heat(3).bloom(1.6F).soft(0).front().bias(0.1F);
        FxStyle disc = FxStyle.disc().ramp(FxRamp.WHITE).glow(1).bloom(1.2F).soft(0).front().bias(0.12F);
        FxStyle rays = FxStyle.spokes(28, 0.22F, 0.6F).ramp(ramp).heat(1.15F).bloom(0.7F).soft(0).front();
        FxStyle fine = FxStyle.spokes(46, 0.45F, 0.85F).ramp(ramp).heat(1.4F).bloom(0.5F).soft(0).front();
        FxStyle ring = FxStyle.ring(0.8F, 0.1F).ramp(ramp).bloom(0.6F).soft(0).front();
        List<FxNode> nodes = new ArrayList<>();
        nodes.add(c.draw(ticks + 4, (d, t, age) -> {
            if (!palms.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            float k = (again ? 1 : CoreFx.out(age / 5)) * (1 - CoreFx.smooth((age - ticks) / 4F));
            float time = d.time(), beat = 0.92F + 0.08F * Mth.sin(time * 1.9F) + 0.05F * Mth.sin(time * 5.3F);
            float r = near(p, 0.17F, 0.075F) * s * k * beat;
            Vec3 at = p.pos();
            o.billboard(halo.alpha(0.85F * k), at, r * 5.2F, 0);
            // 逆向きに回る長短2組の光条
            o.billboard(rays.turn(time * 0.11F).alpha(0.9F * k), at, r * (4.4F + 0.5F * Mth.sin(time * 0.9F)), 0);
            o.billboard(fine.turn(-time * 0.19F).alpha(0.75F * k), at, r * 3.1F, 0);
            // 吸い込まれる輪
            float q = 1 - (time % 9) / 9F;
            o.billboard(ring.a(0.8F, 0.05F + 0.07F * q).alpha(k * (1 - q) * 0.95F), at, r * (1.3F + 4.2F * q), 0);
            o.billboard(core.alpha(k), at, r * 1.95F, 0);
            o.billboard(disc.alpha(k), at, r * 0.72F, 0);
            o.light(at, near(p, 4.5F, 1.6F) * s, ramp.at(0.6F), 1.7F * k * beat);
        }));
        boolean fp = e != null && FxAnchor.firstPerson(e);
        float u = fp ? 0.42F : 1;
        nodes.add(c.emit(FxStyle.spark()).ramp(ramp).glow(1).bloom(1).at(palms).local().sphere(0.75F * u * s, 0.85F).inward().speed(0.045F * u * s, 0.075F * u * s).orbit(new Vec3(0.2, 0.3, 1), 7).life(8, 11)
            .size(0.014F * u, 0.030F * u).sizeCurve(Curve.of(0, 0, 0.3F, 1, 1, 0.6F)).alpha(Curve.of(0, 0, 0.3F, 1, 1, 1)).streak(1.2F / u).core().rate(2.4F, ticks));
        CoreFx.hold(c, "orb", nodes);
    }

    // ------------------------------------------------------------ 印

    /** 印を1つ結んだ瞬間。params=[HandSign の番号]。一人称は照準の少し上の決まった所、他人からは頭の上に灯る（何の術が来るか読める） */
    private static void signFlash(FxContext c) {
        int i = Mth.clamp(Math.round(c.param(0, 12)), 0, HandSign.values().length - 1);
        char kanji = HandSign.values()[i].kanji.charAt(0);
        FxRamp ramp = c.ramp(FxRamp.VERMILION);
        FxAnchor palms = c.bone("palms");
        FxPose p = new FxPose();
        float s = c.scale, tilt = c.rand(-7, 7), start = c.rand(0, 1);
        FxStyle ink = FxGlyph.style(kanji, FxRamp.INK).glow(0).bloom(0).soft(0).front().bias(0.06F).edgeSoft(0.1F);
        FxStyle fire = FxGlyph.style(kanji, ramp).heat(1.1F).glow(1).bloom(1.1F).soft(0).front().bias(0.03F);
        FxStyle halo = FxStyle.glow().ramp(ramp).heat(0.7F).bloom(0.35F).soft(0).front();
        FxStyle ring = FxStyle.brushRing(0.8F, 0.11F).soft(0).front().bias(0.02F);
        FxStyle pulse = FxStyle.ring(0.86F, 0.1F).ramp(ramp).bloom(0.5F).soft(0).front();
        Entity e = c.entity();
        FxAnchor over = e == null ? palms : FxAnchor.body(e, 1);
        c.draw(13, (d, t, age) -> {
            if (e != null && FxAnchor.firstPerson(e)) p.set(true, 0, -0.30, -0.78).look(0, 0, -1);
            else if (!over.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            float h = near(p, 0.24F, 0.078F) * s;
            Vec3 at = p.pos().add(0, 0.52 * s, 0);
            float write = CoreFx.smooth(age / 2.4F), gone = CoreFx.smooth((age - 7F) / 6F), press = 1 + 0.30F * (1 - CoreFx.out(age / 3F));
            o.billboard(halo.alpha(0.9F * (1 - gone) * CoreFx.out(age / 2)), at, h * 1.9F, 0);
            float r = CoreFx.out(age / 6F);
            o.billboard(pulse.a(0.86F, 0.12F * (1 - r)).alpha(1 - r), at, h * (0.9F + 1.4F * r), 0);
            o.billboard(ring.brush(CoreFx.smooth(age / 4F), start).alpha(0.95F).erode(gone), at, h * 1.32F, 0);
            // 縁が系統色に燃え、芯は墨
            float er = Math.max(1 - write, gone);
            for (int k = 0; k < 4; k++) {
                float a = k * Mth.HALF_PI + 0.785F, q = h * 0.055F;
                Vec3 off = o.right().scale(Mth.cos(a) * q).add(o.up().scale(Mth.sin(a) * q));
                o.billboard(fire.erode(er).alpha(0.55F), at.add(off), h * press, tilt);
            }
            o.billboard(ink.erode(er), at, h * press, tilt);
            o.light(at, near(p, 3F, 1.1F), ramp.at(0.55F), 1.1F * (1 - t));
        });
        float u = e != null && FxAnchor.firstPerson(e) ? 0.3F : 1;
        c.emit(FxStyle.glow()).ramp(ramp).glow(1).bloom(0.9F).at(palms).ring(0.18F * u, 0.1F).speed(0.04F * u, 0.11F * u).lift(0.03F * u).drag(0.9F).life(7, 13).size(0.016F * u, 0.03F * u)
            .sizeCurve(Curve.SHRINK).core().burst(8);
    }

    // ------------------------------------------------------------ 発動

    /** 術が放たれた瞬間。params=[術の格 0..4] */
    private static void release(FxContext c) {
        Entity e = c.entity();
        float tier = Mth.clamp(c.param(0, 1), 0, 4), s = c.scale * (0.45F + tier * (0.18F + 0.02F * tier)); // 等級でE 0.45 … A・S 1.5。小技は控えめに
        FxRamp ramp = c.ramp(FxRamp.SPARK);
        FxAnchor palms = c.bone("palms");
        FxPose p = new FxPose();
        boolean fp = e != null && FxAnchor.firstPerson(e);
        FxStyle star = FxStyle.sprite("blast_flash").ramp(ramp).glow(0.9F).bloom(1).soft(0).front().bias(0.1F);
        FxStyle halo = FxStyle.glow().ramp(ramp).heat(1.1F).bloom(0.8F).soft(0).front();
        FxStyle ring = FxStyle.ring(0.86F, 0.1F).ramp(ramp).bloom(0.7F).soft(0).front();
        float rot = c.rand(0, 360);
        c.draw(7, (d, t, age) -> {
            if (!palms.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            float h = near(p, 0.75F, 0.17F) * s, k = CoreFx.out(t);
            Vec3 at = p.pos();
            o.billboard(halo.alpha((1 - t) * 0.9F), at, h * 2.2F, 0);
            o.billboard(star.frameAt(t), at, h * (0.8F + 0.4F * k), rot);
            if (!p.view) o.at(at).face(c.dir).quad(ring.a(0.86F, 0.12F * (1 - t)).alpha(1 - t), h * (0.4F + 2F * k), h * (0.4F + 2F * k));
            o.light(at, near(p, 6F, 1.8F) * s, ramp.at(0.6F), 2.4F * (1 - t));
        });
        // 気が足元まで抜けて土埃の輪になる
        Vec3 feet = e == null ? c.pos : e.position();
        FxRamp dust = c.dustRamp(feet);
        FxContext at = c.with(feet, c.dir, s);
        FxGround g = at.ground(3 * s);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(7, 1).uvB(5, 1).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.3F);
        FxStyle glow = FxStyle.tile("noise", "noise").uvA(9, 0.6F).uvB(6, 0.5F).ramp(ramp).heat(1.3F).glow(1).bloom(0.6F).edge(0, 0.5F);
        c.draw(11, (d, t, age) -> {
            float k = (0.5F + 1.9F * CoreFx.out(t)) * s;
            d.groundRing(wave.erode(0.15F + 0.85F * t * t).alpha(0.8F), feet, k * 0.68F, k, 0.2F * s * (1 - t) + 0.04F, g);
            d.groundRing(glow.erode(0.2F + 0.8F * t), feet, k * 0.92F, k * 1.12F, 0.06F, g);
        });
        at.emit("smoke_poof_small").ramp(dust).matte().at(feet.add(0, 0.12, 0)).ring(0.5F * s, 0.15F).speed(0.12F * s, 0.22F * s).drag(0.82F).life(9, 16).size(0.18F * s, 0.32F * s).burst(8);
        if (!fp) {
            c.emit(FxStyle.spark()).ramp(ramp).glow(1).bloom(1).at(palms).dir(c.dir, 50).speed(0.12F, 0.45F).drag(0.88F).life(7, 14).size(0.03F, 0.055F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(14);
        }
    }

    /** 封じられていて不発。煙がしぼむ */
    private static void fizzle(FxContext c) {
        FxAnchor palms = c.bone("palms");
        Entity e = c.entity();
        float u = e != null && FxAnchor.firstPerson(e) ? 0.3F : 1;
        c.emit("smoke_poof_small").ramp(FxRamp.DARK_SMOKE).matte().at(palms).sphere(0.1F * u).upward(60).speed(0.02F * u, 0.07F * u).drag(0.88F).life(9, 16).size(0.1F * u, 0.2F * u).burst(6);
        FxPose p = new FxPose();
        FxStyle seal = FxGlyph.style('封', FxRamp.VERMILION).heat(1.1F).glow(0.2F).bloom(0.5F).soft(0).front();
        c.draw(16, (d, t, age) -> {
            if (!palms.resolve(d.partial(), p)) return;
            d.anchor(p).billboard(seal.erode(Math.max(1 - age / 2, CoreFx.smooth((t - 0.5F) * 2))), p.pos().add(0, near(p, 0.5F, 0.11F), 0), near(p, 0.28F, 0.08F), -6);
        });
    }

    // ------------------------------------------------------------ 位が上がった

    private static void levelUp(FxContext c) {
        Entity e = c.entity();
        FxAnchor feet = e == null ? FxAnchor.at(c.pos) : FxAnchor.body(e, 0);
        FxPose p = new FxPose();
        boolean fp = e != null && FxAnchor.firstPerson(e);
        FxRamp gold = FxRamp.GOLD;
        FxGround g = c.ground(5);
        // 地面に金の筆で円を描き、光の筋が立ち、頭上に「忍」
        FxStyle ink = FxStyle.brushRing(0.82F, 0.15F).ramp(gold).heat(1.2F).glow(0.9F).bloom(0.7F).lit(0);
        FxStyle veil = FxStyle.tile("wind", "noise").uvA(1, 1.2F).scrollA(0, 0.03F).uvB(5, 0.6F).scrollB(0.004F, 0.045F).warp(0.2F).ramp(gold).heat(1.1F).glow(1).bloom(0.6F).edge(0, 0.5F).edgeSoft(0.6F);
        FxStyle glyph = FxGlyph.style('忍', gold).heat(1.35F).glow(0.55F).bloom(1).soft(0);
        FxStyle back = FxStyle.glow().ramp(gold).heat(0.6F).bloom(0.3F).soft(0);
        FxStyle ring = FxStyle.tile("noise", "noise").uvA(12, 0.6F).uvB(8, 0.5F).ramp(gold).heat(1.4F).glow(1).bloom(0.6F).edge(0, 0.5F);
        c.draw(56, (d, t, age) -> {
            if (!feet.resolve(d.partial(), p)) return;
            Vec3 at = p.pos();
            float in = CoreFx.smooth(age / 10), out = 1 - CoreFx.smooth((age - 36) / 20);
            d.decal(ink.brush(in, 0.1F).erode(1 - out), at, 2.1F, 0, 1.5F);
            float w = CoreFx.out((age - 8) / 14F);
            if (age > 8 && w < 1) d.groundRing(ring.erode(w), at, 1.7F + 2.6F * w, 2.0F + 2.9F * w, 0.1F, g);
            if (age > 7 && !fp) {
                float k = CoreFx.out((age - 7) / 6F) * out;
                d.at(at).cylinder(veil.erode(0.3F + 0.7F * (1 - k)).alpha(0.8F), 1.25F, 1.05F, 3.4F);
            }
            if (age > 9) {
                float write = CoreFx.smooth((age - 9) / 10F), gone = CoreFx.smooth((age - 42) / 13F);
                Vec3 top = at.add(0, 2.75 + 0.15 * CoreFx.out((age - 9) / 30F), 0);
                if (!fp) {
                    d.billboard(back.alpha(0.6F * write * (1 - gone)), top, 1.25F, 0);
                    d.billboard(FxGlyph.write(glyph, Math.min(write, 1 - gone)), top, 0.62F, 0);
                }
            }
            d.light(at.add(0, 1, 0), 8, 0xFFC860, 1.9F * in * out);
        });
        c.emit(FxStyle.spark()).ramp(gold).glow(1).bloom(1).at(feet).ring(1.35F, 0.5F).upward(8).speed(0.06F, 0.2F).orbit(2).life(18, 34).size(0.025F, 0.055F).sizeCurve(Curve.BELL).streak(1.2F).after(7).rate(3, 22);
        c.emit(FxStyle.flare().ramp(gold).bloom(1)).at(feet).ring(1.2F, 1.2F).upward(20).speed(0.05F, 0.11F).drag(0.97F).life(16, 30).size(0.08F, 0.2F).sizeCurve(Curve.BELL).rotation(0, 0).after(9).rate(0.7F, 26);
        if (c.mine()) FxScreen.vignette(0x8A5A14, 0.25F, 14, 26);
    }
}
