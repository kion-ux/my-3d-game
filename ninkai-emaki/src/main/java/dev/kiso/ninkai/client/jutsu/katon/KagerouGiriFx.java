package dev.kiso.ninkai.client.jutsu.katon;

import static dev.kiso.ninkai.jutsu.pack.katon.KagerouGiri.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 逃げ水。夏の道の先で揺れる物は、もうそこにはいない。
 * 流れ: 体が下から揺らぐ(0-4) → 抜け殻が陽炎になって立ちのぼる → 半秒の無音、宙に髪の毛ほどの線が一本 → 線が端から白く灼け(15) → 線をはさんで世界が食い違い(19) → 火の三日月と、線なりの炎の幕(23) → 術者は背を向けたまま、指の火を振って消す(36)。
 */
final class KagerouGiriFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 熱: 地の影は葡萄色、腹は朱、芯は生成りの白 */
    private static final FxRamp HI = FxRamp.stops(0F, 0x2C0818, 0.20F, 0x7E1220, 0.40F, 0xDE3A14, 0.60F, 0xFF8424, 0.80F, 0xFFCE6A, 0.93F, 0xFFF6D4, 1F, 0xFFFFFF);
    /** 陽炎: 枇杷色から白。薄く、向こうが透ける */
    private static final FxRamp KAGE = FxRamp.stops(0F, 0x7A3A1C, 0.4F, 0xD88A4A, 0.75F, 0xFFDCA8, 1F, 0xFFFFF4);

    private KagerouGiriFx() {}

    static void register() {
        Zure.init();
        FxRegistry.register("katon/kagerou_giri/yuragi", KagerouGiriFx::yuragi);
        FxRegistry.register("katon/kagerou_giri/nuke", KagerouGiriFx::nuke);
        FxRegistry.register("katon/kagerou_giri/sen", KagerouGiriFx::sen);
    }

    /** 輪郭が揺らぐ。腰だめの手に、鯉口のような火 */
    private static void yuragi(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        FxStyle haze = FxStyle.strip().ramp(KAGE).heat(0.95F).glow(0.55F).bloom(0.3F).soft(0.2F), tongue = Homura.fire(HI, 1.1F, 0.7F, 0.10F).glow(0.3F).bloom(0.8F).front();
        FxPath path = new FxPath();
        c.draw(6, (d, t, a) -> {
            Vec3 o = who.getPosition(d.partial());
            float k = CoreCurve.smooth(a / 3) * (1 - CoreCurve.smooth((a - 4) / 2));
            for (int i = 0; i < 3; i++) d.warpHeat(o.add(0, 0.35 + 0.65 * i, 0), 1.0F + 0.2F * i, 0.34F * k);
            for (int i = 0; i < 7; i++) {
                float an = i * 0.9F + 0.4F, r = 0.42F + 0.12F * (i % 3);
                path.clear();
                for (int j = 0; j <= 10; j++) {
                    float v = j / 10F, w = Mth.sin(v * 9 - a * 1.1F + i * 2) * 0.09F;
                    path.add(o.x + Mth.cos(an) * (r + w), o.y + 0.05 + (1.2 + 0.25 * (i % 4)) * v * CoreCurve.out(a / 4), o.z + Mth.sin(an) * (r + w), 0.022F * Mth.sin(Mth.PI * v), 0.55F * k);
                }
                d.ribbon(haze, path);
            }
            if (!hand.resolve(d.partial(), p)) return;
            float s = p.view ? 0.34F : 1;
            FxDraw h = d.anchor(p);
            h.at(p.pos()).faceCamera().petal(tongue.heat(1.4F), 0.62F * s * k, 0.24F * s * k, 88, 8, 0.2F, 0.6F, 0.1F);
            if (!p.view) d.light(p.pos(), 4, 0xFF9040, 1.4F * k);
        });
        // 抜け殻。抜ける直前の姿がそのまま残り、下から陽炎にほどける
        c.after(NUKE - 1, () -> c.ghost(who, FxContext.ghostStyle(KAGE, 0.45F).alpha(0.85F), 17));
    }

    private static void nuke(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Vec3 from = c.pos, to = c.target, f = c.dir;
        FxStyle haze = FxStyle.strip().ramp(KAGE).heat(0.95F).glow(0.5F).bloom(0.3F).soft(0.2F), low = FxStyle.tile("wind", "noise").uvA(3, 1).uvB(2, 1).scrollA(-0.10F, 0).warp(0.3F).calm(0.5F).ramp(KAGE).heat(0.95F).glow(0.45F).bloom(0.3F).edge(0.15F, 0.30F).edgeSoft(0.4F).soft(0.3F);
        FxPath path = new FxPath();
        c.draw(20, (d, t, a) -> {
            // 逃げ水: 抜け殻の周りと、通った道の低い所が揺れ続ける
            for (int i = 0; i < 3; i++) d.warpHeat(from.add(0, 0.3 + 0.75 * i + 0.03 * a, 0), 1.2F, 0.42F * (1 - t));
            for (int i = 1; i <= 5; i++) d.warpHeat(from.lerp(to, i / 6F).add(0, 0.25, 0), 0.9F, 0.30F * (1 - t) * (1 - t));
            for (int i = 0; i < 8; i++) {
                float an = i * 0.785F, r = 0.34F + 0.10F * (i % 3), rise = a * 0.05F;
                path.clear();
                for (int j = 0; j <= 12; j++) {
                    float v = j / 12F, w = Mth.sin(v * 8 - a * 0.6F + i * 2) * (0.07F + 0.10F * t);
                    path.add(from.x + Mth.cos(an) * (r + w), from.y + rise + 0.1 + (1.5 + 0.3 * (i % 3)) * v, from.z + Mth.sin(an) * (r + w), 0.026F * Mth.sin(Mth.PI * v), 0.6F * (1 - t));
                }
                d.ribbon(haze, path);
            }
            // 走った筋。地に低く、一瞬
            if (a < 7) {
                path.clear();
                for (int j = 0; j <= 12; j++) path.add(from.lerp(to, j / 12F).add(0, 0.55 + 0.05 * Mth.sin(j), 0), 0.34F * Mth.sin(Mth.PI * (0.08F + 0.92F * j / 12F)));
                d.ribbon(low.alpha(0.8F).erode(0.10F + 0.90F * a / 7), path);
            }
        });
        // 着いた足が土を削る
        c.emit("smoke_poof_b").ramp(c.dustRamp(to)).matte().at(to.add(0, 0.08, 0)).dir(f.add(0, 0.25, 0), 40).speed(0.05F, 0.20F).drag(0.86F).life(10, 20).size(0.14F, 0.34F).alpha(0.7F, Curve.HOLD_FADE).rotation(0, 360).burst(9);
        c.debris(to.add(0, 0.1, 0), f.add(0, 0.6, 0), 30, 0.22F, 5, 0.16F);
        if (c.mine()) c.after(2, () -> Stage.hush(YAKE - NUKE - 4));
        if (c.mine()) saki(c, who);
        // 指の火: 立てた指に残り火がともり、振り払って消える
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        int on = MOE - NUKE + 3, off = HARAU - NUKE;
        FxStyle tongue = Homura.fire(HI, 1.1F, 0.7F, 0.10F).glow(0.3F).bloom(0.8F).front(), halo = FxStyle.glow().ramp(HI).heat(0.95F).glow(1).bloom(0.8F).soft(0).front(), tail = FxStyle.strip().ramp(HI).glow(0.6F).bloom(0.7F).soft(0).front();
        Vec3[] old = new Vec3[7];
        int[] seen = {0};
        c.draw(on, off - on + 9, (d, t, a) -> {
            if (!who.isAlive() || !hand.resolve(d.partial(), p)) return;
            FxDraw h = d.anchor(p);
            float s = p.view ? 0.36F : 1, age = a + on, k = CoreCurve.back((age - on) / 4) * (1 - CoreCurve.smooth((age - off - 1) / 4));
            Vec3 up = p.view ? new Vec3(0, 1, 0) : UP, tip = p.pos().add(up.scale(0.16 * s));
            // 振った手の軌跡に火が伸びる（手の速さをためておく）
            if ((int) (a * 2) != seen[0]) {
                System.arraycopy(old, 0, old, 1, old.length - 1);
                old[0] = tip;
                seen[0] = (int) (a * 2);
            }
            if (k > 0.02F) {
                h.at(tip).faceCamera().petal(tongue.heat(1.45F), 0.50F * s * k * (1 + 0.12F * Mth.sin(a * 1.7F)), 0.20F * s * k, 88 + 6 * Mth.sin(a * 0.9F), 6, 0.2F, 0.6F, 0.06F);
                h.billboard(halo.alpha(0.7F * k), tip.add(up.scale(0.10 * s)), 0.42F * s, 0);
                if (!p.view) d.light(tip, 4.5F, 0xFF9A48, 1.3F * k);
            }
            if (age > off - 1) {
                path.clear();
                float out = 1 - CoreCurve.smooth((age - off - 2) / 6);
                for (int j = old.length - 1; j >= 0; j--) if (old[j] != null) path.add(old[j].x, old[j].y, old[j].z, 0.09F * s * (1 - j / (float) old.length) * out, 1);
                if (path.size() > 1) h.ribbon(tail.heat(1.2F).erode(1 - out), path);
            }
        });
        c.after(off + 1, () -> {
            if (!hand.resolve(1, p)) return;
            Vec3 at = p.view ? c.entity().getEyePosition().add(who.getLookAngle().scale(0.8)).add(0, -0.3, 0) : p.pos();
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(at).dir(new Vec3(-f.z, -0.35, f.x), 28).speed(0.10F, 0.30F).gravity(0.02F).drag(0.92F).bounce(0.3F).life(8, 20).size(0.015F, 0.04F).streak(1.4F).burst(14);
        });
    }

    /** 一人称: 斬り口は背の敵だけで終わらず、向いている先の景色まで続いている。灼けた線が目の前を渡り、景色が一瞬ずれる */
    private static void saki(FxContext c, LivingEntity who) {
        Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x);
        float th = 21 * Mth.DEG_TO_RAD, half = 4.6F, burst = MOE - NUKE;
        Vec3 L = r.scale(Mth.cos(th)).add(0, Mth.sin(th), 0);
        FxStyle hot = FxStyle.strip().ramp(HI).glow(0.8F).bloom(0.8F).soft(0), star = FxStyle.flare().ramp(HI).heat(1.5F).glow(1).bloom(1).soft(0);
        FxPath path = new FxPath();
        c.draw(MOE - NUKE + 6, (d, t, a) -> {
            float yaku = CoreCurve.clamp((a - (YAKE - NUKE) - 1.2F) / 2.6F), slide = a - (ZURE - NUKE), after = a - burst;
            if (yaku <= 0 || !who.isAlive() || !FxAnchor.firstPerson(who)) return;
            Vec3 o = who.getEyePosition(d.partial()).add(f.scale(6)).add(0, -0.45, 0), A = o.subtract(L.scale(half)), B = o.add(L.scale(half));
            float cool = CoreCurve.smooth((after + 1) / 5);
            path.clear();
            for (int i = 0; i <= 16; i++) {
                float v = i / 16F * yaku;
                path.add(A.lerp(B, v), 0.022F * Mth.sin(Mth.PI * (0.02F + 0.96F * v)));
            }
            d.ribbon(hot.heat(1.4F - 0.8F * cool).erode(cool), path);
            if (yaku < 1) d.billboard(star, A.lerp(B, yaku), 0.55F, a * 30);
            if (slide > 0 && after < 3) Zure.cut(A, B, 0.30F * CoreCurve.back(slide / 1.6F) * (after > 0 ? 1 - CoreCurve.in(after / 3) : 1), 3.0F, after > 0 ? 0 : 0.7F);
        });
    }

    // ------------------------------------------------------------ 線

    private static void sen(FxContext c) {
        LivingEntity e = c.entity() instanceof LivingEntity l ? l : null;
        float pre = c.param(0, 11);
        int no = (int) c.param(1, 0);
        boolean main = c.param(2, 1) > 0.5F;
        Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x);
        float th = (main ? 21 : no % 2 == 0 ? 38 : -28) * Mth.DEG_TO_RAD, half = (main ? 2.7F : 1.5F) + (e == null ? 0 : e.getBbWidth() * 0.4F), h = e == null ? 0 : e.getBbHeight() * 0.56F;
        Vec3 L = r.scale(Mth.cos(th)).add(0, Mth.sin(th), 0), U = r.scale(-Mth.sin(th)).add(0, Mth.cos(th), 0);
        FxStyle hair = FxStyle.strip().ramp(KAGE).heat(1.05F).glow(0.4F).bloom(0.2F).soft(0), hot = FxStyle.strip().ramp(HI).glow(1).bloom(1).soft(0), star = FxStyle.flare().ramp(HI).heat(1.5F).glow(1).bloom(1).soft(0), core = FxStyle.glow().ramp(HI).heat(1.4F).glow(1).bloom(1).soft(0);
        FxStyle moon = FxStyle.tile("flame", "noise").uvA(3.2F, 0.8F).scrollA(0.05F, 0.05F).uvB(4, 1.4F).scrollB(0.03F, 0.08F).warp(0.45F).calm(0.45F).ramp(HI).glow(0.4F).bloom(0.9F).edge(0.04F, 0.30F).edgeSoft(0.20F), curtain = Homura.fire(HI, 1.2F, 0.75F, 0.09F).glow(0.25F).bloom(0.8F), kaze = FxStyle.tile("flame", "noise").uvA(2.6F, 0.8F).scrollA(-0.10F, 0.02F).uvB(3.4F, 1.3F).scrollB(-0.14F, 0.03F).warp(0.5F).calm(0.4F).ramp(HI).glow(0.4F).bloom(0.7F).edge(0.12F, 0.32F).edgeSoft(0.25F).soft(0.2F);
        FxPath path = new FxPath();
        float seed = c.rand(0, 20), burst = pre + MOE - YAKE, slide = pre + ZURE - YAKE;
        Vec3[] last = {c.pos.add(0, h, 0)};
        c.draw((int) burst + 24, (d, t, a) -> {
            if (e != null && e.isAlive() && !e.isRemoved() && a < burst + 2) last[0] = e.getPosition(d.partial()).add(0, h, 0);
            Vec3 o = last[0], A = o.subtract(L.scale(half)), B = o.add(L.scale(half));
            float yaku = CoreCurve.clamp((a - pre) / 3.6F), after = a - burst;
            // 髪の毛ほどの線。気づかないほど薄い
            if (yaku < 1) {
                float in = CoreCurve.smooth((a - 1) / 3), w = Mth.clamp((float) o.distanceTo(cam()) * 0.0014F, 0.005F, 0.02F);
                path.clear();
                path.add(A, 0).add(A.lerp(B, 0.15), w).add(A.lerp(B, 0.85), w).add(B, 0);
                d.ribbon(hair.alpha(0.55F * in), path);
                float g = Mth.frac(a / 9);
                d.billboard(star.alpha(0.5F * in * Mth.sin(Mth.PI * g)), A.lerp(B, g), 0.14F, 0);
            }
            // 端から白く灼ける
            if (yaku > 0) {
                float cool = CoreCurve.smooth((after - 3) / 19F), w = (0.030F + 0.030F * CoreCurve.smooth((a - slide) / 4)) * (1 - 0.5F * cool);
                path.clear();
                for (int i = 0; i <= 16; i++) {
                    float v = i / 16F * yaku;
                    path.add(A.lerp(B, v), w * Math.min(1, 6 * Math.min(v + 0.02F, 1.02F - v)));
                }
                d.ribbon(hot.heat(1.5F - 0.95F * cool).erode(cool), path);
                if (yaku < 1) {
                    Vec3 p = A.lerp(B, yaku);
                    d.billboard(core, p, 0.34F, 0);
                    d.billboard(star, p, 0.85F + 0.2F * Mth.sin(a * 5), a * 30);
                    d.light(p, 6, 0xFFC890, 2.2F);
                } else if (after < 0) d.light(o, 6, 0xFFC890, 1.4F);
            }
            // 世界が食い違う
            if (a > slide && after < 3) {
                float k = CoreCurve.back((a - slide) / 1.6F) * (after > 0 ? 1 - CoreCurve.in(after / 3) : 1);
                Zure.cut(A, B, (main ? 0.42F : 0.24F) * k * (1 + 0.06F * Mth.sin(a * 9)), main ? 2.6F : 1.3F, after > 0 ? 0 : 0.9F);
            }
            if (after < 0) return;
            float big = main ? 1 : 0.62F, burn = CoreCurve.smooth((after - 3) / 16F);
            // 炎の幕: 線の上へ高く、下へ短く
            int n = main ? 15 : 9;
            for (int i = 0; i < n; i++) {
                float v = (i + 0.5F) / n, env = Mth.sin(Mth.PI * v), up = CoreCurve.out((after - Math.abs(v - 0.5F) * 2.5F) / 5);
                if (up <= 0) continue;
                float len = (0.7F + 1.7F * env) * (0.72F + 0.5F * Hanabi.hash(i + no * 31)) * big * up;
                Vec3 p = A.lerp(B, v);
                d.at(p).face(f).rotZ(-th * Mth.RAD_TO_DEG + 14 * (v - 0.5F)).petal(curtain.heat(1.45F - 0.7F * burn), len, 0.62F * big, 84, i % 2 == 0 ? 20 : -20, 0.35F, 0.5F, burn);
                if (i % 2 == 0) d.at(p).face(f).rotZ(180 - th * Mth.RAD_TO_DEG).petal(curtain.heat(1.3F - 0.7F * burn), len * 0.45F, 0.44F * big, 84, 18, 0.35F, 0.5F, burn);
            }
            // 火の三日月が、斬った向きへ抜けていく
            float go = CoreCurve.out(after / 8), gone = CoreCurve.smooth((after - 2) / 9F);
            if (gone < 1) {
                float R = (2.2F + 1.3F * go) * big;
                d.at(o.subtract(f.scale(1.5 * big)).add(f.scale(1.7 * go))).face(f).rotZ(-th * Mth.RAD_TO_DEG).slash(moon.heat(1.6F - 0.6F * go).erode(0.03F + 0.97F * gone), R * 0.66F, R, -74, 74);
            }
            if (after < 5) {
                d.billboard(core.alpha(1 - after / 5), o, 1.5F * big, 0);
                d.billboard(star.alpha(1 - after / 5), o, 3.0F * big * (1 - after / 8), -th * Mth.RAD_TO_DEG);
            }
            // 火の風: 燃え上がった勢いが、背を向けた術者の両脇を低く抜けていく
            if (main && after < 13) for (int i = -2; i <= 2; i++) {
                if (i == 0) continue;
                float run = 9.5F * CoreCurve.out((after - Math.abs(i) * 0.5F) / 9), tail = 9.5F * CoreCurve.smooth((after - Math.abs(i) * 0.5F - 2) / 10), off = i * 0.62F + Math.signum(i) * 0.35F;
                if (run <= 0.1F) continue;
                path.clear();
                for (int j = 0; j <= 14; j++) {
                    float v = j / 14F, q = Mth.lerp(v, tail, run);
                    path.add(o.x + f.x * q + r.x * (off + 0.12 * q * Math.signum(i)) + r.x * 0.12 * Mth.sin(q * 1.6F - a * 0.8F + i), o.y - h * 0.35 + 0.28 * Mth.sin(q * 0.8F + i * 1.7F + seed) + (Math.abs(i) - 1) * 0.55, o.z + f.z * q + r.z * (off + 0.12 * q * Math.signum(i)), (0.17F + 0.05F * Math.abs(i)) * Mth.sin(Mth.PI * (0.06F + 0.92F * v)), 1);
                }
                d.ribbon(kaze.heat(1.35F - 0.06F * after).erode(0.05F + 0.95F * CoreCurve.smooth((after - 4) / 9)), path);
            }
            d.light(o.add(f.scale(5 * CoreCurve.out(after / 8))), 8 * big, 0xFF8C3C, 2.0F * (1 - burn));
            d.light(o, 13 * big, 0xFF8C3C, 3.4F * (1 - burn) * (0.9F + 0.1F * Mth.sin(a * 2)));
            d.warpHeat(o.add(0, 0.8 + after * 0.04, 0), 2.0F * big, 0.40F * (1 - burn));
        });
        c.after((int) pre, () -> c.every(4, i -> {
            if (i == 0) return;
            Vec3 p = last[0].add(L.scale(half * (2 * i / 3.6 - 1)));
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(p).dir(L.add(0, 0.4, 0), 50).speed(0.06F, 0.24F).gravity(0.025F).drag(0.93F).life(7, 16).size(0.015F, 0.04F).streak(1.4F).burst(6);
        }));
        c.after((int) burst, () -> {
            for (int i = 0; i < 9; i++) {
                Vec3 p = last[0].add(L.scale(half * (i / 4.0 - 1) * 0.92));
                c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(p).dir(U.add(f.scale(1.3)), 34).speed(0.14F, 0.52F).gravity(0.018F).drag(0.94F).bounce(0.35F).life(12, 32).size(0.02F, 0.055F).streak(1.5F).burst(main ? 7 : 3);
            }
            // 舞い上がり、術者の両脇を抜けていく火の粉
            c.emit("fire_ember").ramp(HI).glow(0.7F).bloom(0.6F).at(last[0]).sphere(1.3F).dir(f.add(0, 0.14, 0), 24).speed(0.16F, 0.55F).lift(0.006F).drag(0.955F).turbulence(0.012F, 0.6F).life(22, 48).size(0.05F, 0.12F).burst(main ? 26 : 8);
            c.emit("smoke_loop").ramp(FxRamp.stops(0F, 0x140A12, 0.5F, 0x46303A, 1F, 0x9A7F80)).lit(0.6F).glow(0).bloom(0).at(last[0].add(0, 0.6, 0)).sphere(0.9F).upward(24).speed(0.02F, 0.07F).lift(0.02F).drag(0.94F).life(26, 44).size(0.25F, 0.55F).sizeCurve(Curve.POP).alpha(0.40F, Curve.HOLD_FADE).rotation(0, 360).randomStart().after(6).burst(6);
            FxScreen.shake(main ? 0.34F : 0.18F, 7, last[0], 26);
        });
    }

    private static Vec3 cam() {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }
}
