package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Haniwa.*;
import static dev.kiso.ninkai.jutsu.pack.saton.SunaKyojin.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.saton.Haniwa;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 砂遁・砂の守人の見た目。時刻は Haniwa と SunaKyojin（サーバー）の定数を読む */
final class SunaKyojinFx {
    /** 土器を焼いた夕焼け。低い日が、砂と素焼きを同じ色に染める */
    private static final SkyTone YUUYAKE = SkyTone.of(0x5E6E86, 0xD9A878, 0xF8DCA4).cloud(0.40F, 0x9A6E5C, 0xFFEBC4).glow(0xFFE2A0, 0.45F).land(0xF0B880, 0.34F, 0.18F).dim(0.10F).haze(0.22F);
    private static final Kage TSUCHI_KAGE = Kage.of(0xC8703A, 0x2A120C, 0xFFE9BE, 2).flip(1);

    private static final FxRamp SUNA = SunaNami.SUNA;
    private static final FxRamp SUYAKI = FxRamp.stops(0F, 0x2C130C, 0.25F, 0x6E3820, 0.5F, 0xB0683E, 0.75F, 0xDC9C66, 1F, 0xF6D2A0);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private SunaKyojinFx() {}

    static void register(IEventBus bus) {
        bus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(Haniwa.TYPE.get(), HaniwaRenderer::new));
        FxRegistry.register("saton/suna_kyojin/okiru", SunaKyojinFx::okiru);
        FxRegistry.register("saton/suna_kyojin/maku", SunaKyojinFx::maku);
        FxRegistry.register("saton/suna_kyojin/tataku", SunaKyojinFx::tataku);
        FxRegistry.register("saton/suna_kyojin/koe", SunaKyojinFx::koe);
        FxRegistry.register("saton/suna_kyojin/nagu", SunaKyojinFx::nagu);
        FxRegistry.register("saton/suna_kyojin/moguru", SunaKyojinFx::moguru);
        FxRegistry.register("saton/suna_kyojin/kake", SunaKyojinFx::kake);
        FxRegistry.register("saton/suna_kyojin/kuzure", SunaKyojinFx::kuzure);
        FxRegistry.register("saton/suna_kyojin/moru", SunaKyojinFx::moru);
        FxRegistry.register("saton/suna_kyojin/ashi", SunaKyojinFx::ashi);
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    private static float clamp(float t) {
        return CoreCurve.clamp(t);
    }

    private static FxStyle suna() {
        return FxStyle.tile("noise", "flow").uvA(5, 1.2F).uvB(3, 2).warp(0.25F).calm(0.45F).ramp(SUNA).glow(0).bloom(0).lit(0.75F).soft(0).solid(true).edgeSoft(0.4F);
    }

    // ------------------------------------------------------------ 砂の丘

    /** 砂の丘。high=高さ wide=裾の半径 hollow=頂の窪み。砂は斜面をたえず流れ落ちる */
    private static void oka(FxDraw d, FxStyle s, Vec3 at, float high, float wide, float hollow, float erode, float age, int seed) {
        if (high < 0.02F) return;
        d.at(at.add(0, -0.12, 0)).lathe(s.scrollA(0, -0.02F).erode(erode), 40, 16, (u, v, o) -> {
            // v: 0=裾 1=頂
            float a = u * Mth.TWO_PI, r = 1 - v, wob = 1 + 0.10F * Mth.sin(a * 3 + seed) + 0.06F * Mth.sin(a * 5 - seed * 2);
            float y = (float) Math.pow(0.5 + 0.5 * Math.cos(Math.PI * Math.min(1, r)), 0.85) - hollow * Math.max(0, 1 - r * 3.2F);
            // 砂が滑った筋
            float suji = 0.045F * Mth.sin(a * 13 + 4 * r + seed) * Mth.sin(r * Mth.PI);
            o.set(Math.max(0.01F, r * wide * wob), high * (y + suji) + 0.03F * high * Mth.sin(r * 26 - age * 0.35F) * Mth.sin(r * Mth.PI), 1, 0.92F + 0.30F * v + 2.4F * suji + 0.10F * Mth.sin(a - 0.8F));
        });
    }

    /** 扇のように噴き上がって、幕になって落ちる砂 */
    private static void funka(FxContext c, Vec3 foot, Vec3 out, float tall, float wide, int delay, int seed) {
        FxStyle s = FxStyle.tile("flow", "noise").uvA(1.1F, 2.6F).uvB(2, 2).scrollA(-0.09F, 0).warp(0.18F).calm(0.3F).ramp(SUNA).glow(0).bloom(0).lit(0.6F).soft(0.4F).edgeSoft(0.35F);
        float se = SunaNami.hash(seed) * 6, heat = 0.95F + 0.3F * SunaNami.hash(seed + 5);
        c.draw(delay, 22, (d, t, age) -> {
            float up = CoreCurve.out(age / 6F), fall = Math.max(0, age - 5), gone = smooth((age - 7) / 14F);
            d.at(foot).face(out).cloth(s, 12, 12, (a, v, o) -> {
                float b = a * 2 - 1, open = wide * (0.35F + 0.9F * v) * (0.6F + 0.4F * up), yubi = 0.80F + 0.20F * Mth.sin(a * 15 + se) * Mth.sin(a * 6.7F + se * 2);
                o.set(-b * open, v * tall * up * (1 - 0.32F * b * b) * yubi - 0.030F * fall * fall * v, (0.45F * v * v * tall * 0.4F + 0.05F * age * v) + 0.4F * b * b);
                o.heat = heat * (0.6F + 0.6F * v);
                o.erode = Mth.clamp(0.08F + smooth((Math.abs(b) - 0.6F) / 0.4F) * 0.8F + 0.5F * smooth((v - 0.7F) / 0.3F) + gone * (0.75F + 0.35F * v), 0, 1);
            });
        });
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(foot).sphere(0.4F).dir(UP.add(out.scale(0.3)), 14).speed(tall * 0.05F, tall * 0.13F).gravity(0.05F).drag(0.98F).life(16, 32).size(0.05F, 0.14F).streak(1.2F).pickFrame().after(delay).burst(16);
    }

    /** 地をなめて広がる砂の輪 */
    private static void wa(FxContext c, Vec3 at, FxGround g, float from, float to, float high, int delay, int life) {
        FxStyle s = FxStyle.tile("flow", "noise").uvA(12, 1).ramp(SUNA).heat(1.15F).glow(0).bloom(0).lit(0.6F).soft(0.4F).edge(0, 0.35F);
        c.draw(delay, life, (d, t, age) -> {
            float q = Mth.lerp(CoreCurve.out(t), from, to);
            d.groundRing(s.alpha(0.9F).erode(t * t), at, q, q + (to - from) * 0.16F + 0.5F, high * (1 - t), g);
        });
    }

    private static void kemuri(FxContext c, Vec3 at, float r, int n, float size, int delay) {
        for (int i = 0; i < n; i++) {
            float a = Mth.TWO_PI * (i + c.rand(0, 0.6F)) / n;
            Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
            c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(o.scale(r)).add(0, 0.25, 0)).sphere(0.3F).dir(o.add(0, 0.25, 0), 16).speed(0.08F, 0.26F).drag(0.89F).life(16, 34).size(size * 0.7F, size * 1.4F).sizeCurve(Curve.POP).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.35F, 0.12F, 1, 1)).after(delay).burst(2);
        }
    }

    // ------------------------------------------------------------ 起き上がる

    private static void okiru(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos, f = c.dir;
        FxGround g = FxGround.around(c.level, at, 9 * s);
        FxStyle oka = suna();
        int seed = c.random.nextInt(100);
        Entity h = c.entity();
        NkSounds.play(c.level, at.add(0, 1, 0), "saton.haniwa.nozoku", 3F, 1);
        // 丘: 盛り上がり、目をのせて揺れ、破れて低くならされる
        c.draw(118, (d, t, age) -> {
            float up = CoreCurve.back(age / 9F), burst = smooth((age - HANERU) / 7F), gone = smooth((age - 86) / 30F);
            float yure = age > 9 && age < HANERU ? 0.05F * Mth.sin(age * 2.2F) : 0;
            oka(d, oka, at, s * (1.62F * up * (1 - 0.80F * burst) + yure) * (1 - gone), s * (2.2F + 1.6F * smooth(age / 9F) + 1.7F * burst), 0.9F * burst, gone, age, seed);
        });
        // 砂が四方から寄ってきて丘になる
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.3F).at(at.add(0, 0.15, 0)).ring(5.5F * s, 1.2F).inward().speed(0.35F, 0.6F).drag(0.96F).life(8, 13).size(0.05F, 0.12F).streak(1.6F).pickFrame().rate(34, 9);
        c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(0, 0.2, 0)).ring(3.6F * s, 0.6F).inward().speed(0.05F, 0.12F).life(10, 18).size(0.6F * s, 1.1F * s).alpha(0.5F, Curve.BELL).rate(2.2F, 9);
        // 目がのぞいたあと、頭の動きに合わせて頂から砂がこぼれる
        c.after(NOZOKU, () -> c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(at.add(0, 1.75 * s, 0)).ring(0.75F * s, 0.2F).outward().speed(0.02F, 0.07F).gravity(0.02F).life(12, 20).size(0.04F, 0.10F).pickFrame().rate(7, HANERU - NOZOKU));
        c.after(HANERU, () -> {
            NkSounds.play(c.level, at.add(0, 2, 0), "saton.haniwa.okiru", 4F, 1);
            FxScreen.shake(0.5F, 10, at, 40);
            for (int i = 0; i < 9; i++) {
                float a = Mth.TWO_PI * (i + 0.5F * SunaNami.hash(seed + i)) / 9;
                Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
                funka(c, at.add(o.scale(1.5 * s)), o, (3.2F + 2.8F * SunaNami.hash(seed + i * 3)) * s, 1.3F * s, i % 3, seed + i);
            }
            kemuri(c, at, 2.2F * s, 12, 1.1F * s, 0);
            // 体から滝になって落ちる砂
            if (h != null) {
                for (String b : new String[] {"te_r", "te_l", "kao", "ana_1", "ana_2", "ana_3"}) {
                    FxAnchor an = FxAnchor.bone(h, b);
                    c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(an).sphere(0.5F * s).upward(180).speed(0.01F, 0.05F).gravity(0.035F).life(18, 30).size(0.05F, 0.15F).streak(1.6F).pickFrame().rate(11, 20);
                    c.emit("smoke_sand").ramp(SUNA).matte().at(an).sphere(0.4F * s).upward(170).speed(0.02F, 0.08F).gravity(0.012F).life(12, 22).size(0.5F * s, 1.0F * s).alpha(0.45F, Curve.BELL).rate(0.7F, 16);
                }
            }
        });
        c.after(ORITATSU, () -> {
            FxScreen.shake(0.65F, 9, at, 40);
            wa(c, at, g, 1.5F * s, 8 * s, 1.3F * s, 0, 20);
            kemuri(c, at, 2.8F * s, 16, 1.2F * s, 0);
            c.debris(at, UP, 45, 0.4F, 16, 0.25F);
        });
        // 身震い: 首と胴の往復に合わせて、砂が輪になって飛ぶ
        c.after(ORITATSU + 4, () -> NkSounds.play(c.level, at.add(0, 5 * s, 0), "saton.haniwa.miburui", 2.5F, 1));
        for (int i = 0; i < 4; i++) {
            float dy = (i % 2 == 0 ? 5.6F : 3.8F) * s;
            c.after(ORITATSU + 4 + i * 2, () -> {
                Vec3 p = h == null ? at : h.position();
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(p.add(0, dy, 0)).ring(0.9F * s, 0.2F).tangent().lift(0.05F).speed(0.18F, 0.36F).gravity(0.03F).drag(0.95F).life(14, 26).size(0.05F, 0.13F).streak(1.4F).pickFrame().burst(34);
                c.emit("smoke_sand").ramp(SUNA).matte().at(p.add(0, dy, 0)).ring(0.9F * s, 0.3F).outward().speed(0.06F, 0.15F).drag(0.9F).life(10, 20).size(0.4F * s, 0.8F * s).alpha(0.4F, Curve.BELL).burst(5);
            });
        }
        c.after(KASHIGE, () -> NkSounds.play(c.level, at.add(0, 5.5 * s, 0), "saton.haniwa.kashige", 2.5F, 1));
    }

    /** 初めて起こした時だけの、空と構図 */
    private static void maku(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), at = c.target;
        Entity h = c.targetEntity();
        float s = c.scale;
        Supplier<Vec3> kao = () -> h == null ? at.add(0, 5.4 * s, 0) : h.position().add(0, 5.4 * s, 0);
        Stage.sky(at, 100, YUUYAKE, 7, OWARI - 14, 26).glowAt(at.add(f.scale(-60)).add(0, 14, 0));
        Stage.shine(() -> at.add(f.scale(-9)).add(0, 6, 0), 40, 0xFFC884, 0.9F, 6, OWARI - 10, 14);
        if (c.mine()) {
            Stage.quiet(OWARI);
            // 吸いきった一枚で止まり、鳴った瞬間が影絵になる
            c.after(HIBIKU - 5, () -> Stage.hush(5));
            c.after(HIBIKU - 2, () -> Sakuga.hold(2, 0.05F));
            c.after(HIBIKU, () -> Stage.kage(TSUCHI_KAGE, kao));
        }
        if (!(c.entity() instanceof LivingEntity e)) return;
        // 主から見た丘の場所を、右・前に直す
        Vec3 o = at.subtract(c.pos);
        double r = o.x * -f.z + o.z * f.x, z = o.dot(f), y = o.y;
        CutList l = CutList.of(e, JutsuRank.A);
        // 丘と目が合う。主の肩の高さから
        l.cut(HANERU).from(l.me(1.5, 0.85, 0.2)).to(l.me(1.2, 0.95, 1.2)).look(l.me(r - 0.2, y + 1.35 * s, z)).fov(-0.04F, -0.14F).roll(-3, 0);
        // 主の背ごしに、こちらを向いて伸び上がる
        l.cut(ORITATSU + 2 - HANERU).from(l.me(-1.5, 0.45, -2.4)).to(l.me(-1.9, 0.35, -3.0)).look(l.me(r, y + 2.6 * s, z)).lookTo(l.me(r, y + 4.4 * s, z)).fov(0.16F, 0.26F).roll(6, 1);
        // 身震いと、首をかしげる顔
        l.cut(KOE + 2 - ORITATSU - 2).from(l.me(r - 1.9 * s, y + 5.0 * s, z - 5.0 * s)).to(l.me(r - 1.5 * s, y + 5.3 * s, z - 4.2 * s)).look(l.me(r, y + 5.3 * s, z)).fov(0, -0.10F).roll(3, 0).wipe(Sakuga.Wipe.HARAI, 6, 0xEBC48E);
        // 吸いこんで、鳴る。足もとから口を見上げる
        l.cut(HIBIKU + 5 - KOE - 2).from(l.me(r + 3.2 * s, y + 0.9 * s, z + 5.2 * s)).to(l.me(r + 2.5 * s, y + 0.8 * s, z + 4.4 * s)).look(l.me(r, y + 4.2 * s, z)).lookTo(l.me(r, y + 4.8 * s, z + 0.4)).fov(0.14F, 0.04F).roll(-8, -3);
        // 並んで立つ二つの背
        l.cut(OWARI - HIBIKU - 5).from(l.me(r + 4.6, y + 1.5, -4.2)).to(l.me(r + 5.2, y + 1.7, -5.2)).look(l.me(r * 0.6, y + 2.9 * s, z + 1.5)).fov(0.12F, 0.18F).roll(-2, 0).wipe(Sakuga.Wipe.YABURE, 7, 0xF4E2BE);
        l.out(9);
        l.gaze(3, 7, () -> at.add(0, 1.5 * s, 0), 0.9F).gaze(HANERU, 7, kao, 0.75F, -2, 0.3F).gaze(ORITATSU + 12, 8, kao, 0.6F, 3, 0).gaze(HIBIKU - 4, 5, () -> at.add(f.scale(9)).add(0, 1.6, 0), 0.7F, 0, 0.2F).gaze(OWARI - 8, 9, null, 0);
        l.play();
    }

    // ------------------------------------------------------------ 声

    /** 吸いこんで、筒の体を鳴らす。地面の砂が、鳴った数だけの輪になって並ぶ */
    private static void koe(FxContext c) {
        Entity h = c.entity();
        if (h == null) return;
        float s = c.scale;
        int hibiku = Waza.KOE.atari;
        FxAnchor kuchi = FxAnchor.bone(h, "kuchi");
        FxPose p = new FxPose();
        Vec3[] mouth = {h.position().add(0, 5.3 * s, 0).add(c.dir.scale(0.7 * s))};
        NkSounds.play(c.level, mouth[0], "saton.haniwa.koe", 4F, 1);
        // 息を吸う: 砂が口の穴へ糸を引いて吸いこまれる
        c.draw(hibiku + 14, (d, t, age) -> {
            if (kuchi.resolve(d.partial(), p) && !p.view) mouth[0] = p.pos();
            if (age < hibiku) d.warpLens(mouth[0], 1.6F * s, 0.35F * smooth(age / hibiku));
        });
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(kuchi).sphere(3.4F * s, 0.4F).inward().speed(0.05F, 0.14F).attract(() -> mouth[0], 0.035F, 0.35F).drag(0.97F).life(10, 18).size(0.04F, 0.10F).streak(2.2F).pickFrame().rate(13, hibiku - 4);
        c.after(hibiku, () -> {
            Vec3 at = h.position(), f = Vec3.directionFromRotation(0, h.getVisualRotationYInDegrees());
            FxGround g = FxGround.around(c.level, at, 12 * s);
            FxScreen.shake(0.75F, 14, at, 45);
            if (FxScreen.near(at, 24) > 0.3F) FxScreen.radialBlur(0.22F, 5);
            // 空気の輪: 口から前と、足もとから四方へ
            c.draw(16, (d, t, age) -> {
                for (int i = 0; i < 3; i++) {
                    float a = clamp((age - i * 3) / 9F);
                    if (a > 0 && a < 1) d.warpRing(mouth[0].add(f.scale(1 + 7 * a)), (2.2F + 7 * a) * s, 0.75F, 0.16F, 0.75F * (1 - a));
                }
            });
            FxStyle oto = FxStyle.ring(0.90F, 0.035F).ramp(SUNA).heat(1.8F).glow(0.25F).bloom(0.3F).edgeSoft(0.3F);
            c.draw(17, (d, t, age) -> {
                for (int i = 0; i < 4; i++) {
                    float a = clamp((age - i * 2.4F) / 9F);
                    if (a <= 0 || a >= 1) continue;
                    float q = (0.5F + 4.4F * CoreCurve.out(a)) * s;
                    d.at(mouth[0].add(f.scale(0.4 + 5.5 * a))).face(f).quad(oto.alpha(0.85F * (1 - a)).erode(a * a), q, q);
                }
            });
            for (int i = 0; i < 3; i++) wa(c, at, g, 1.4F * s, (10 - 1.6F * i) * s, (1.6F - 0.35F * i) * s, i * 3, 20);
            // 鳴り止んだあとも地に残る、砂紋の輪
            FxStyle mon = FxStyle.tile("noise", "flow").uvA(9, 1).uvB(5, 1).ramp(SUNA).heat(0.95F).glow(0).bloom(0).lit(0.9F).calm(0.4F).edge(0, 0.5F).edgeSoft(0.4F);
            c.draw(58, (d, t, age) -> {
                for (int i = 0; i < 5; i++) {
                    float goal = (1.9F + 1.5F * i) * s, q = goal * CoreCurve.out((age - i) / 8F), gone = smooth((age - 22 - 4 * i) / 20F);
                    if (q > 0.2F && gone < 1) d.groundRing(mon.erode(0.10F + 0.9F * gone), at, q, q + 0.42F * s, 0.10F * s, g);
                }
            });
            kemuri(c, at, 2.4F * s, 14, 1.0F * s, 0);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(mouth[0]).dir(f, 26).speed(0.3F, 0.8F).drag(0.93F).gravity(0.012F).life(12, 26).size(0.05F, 0.13F).streak(1.6F).pickFrame().burst(60);
        });
    }

    // ------------------------------------------------------------ 叩く・薙ぐ

    private static void tataku(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, 7 * s);
        NkSounds.play(c.level, at, "saton.haniwa.tataku", 4F, 1);
        FxScreen.shake(0.75F, 11, at, 36);
        c.decal(FxStyle.sprite("rock_crack_1").ramp(SUYAKI).matte().alpha(0.9F), at, 3.0F * s, c.rand(0, 360), 90);
        for (int i = 0; i < 7; i++) {
            float a = Mth.TWO_PI * (i + 0.6F * SunaNami.hash(i + 13)) / 7;
            Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
            funka(c, at.add(o.scale(1.3 * s)), o, (1.8F + 1.9F * SunaNami.hash(i * 5 + 2)) * s, 1.0F * s, i % 2, i + 31);
        }
        wa(c, at, g, 0.8F * s, 5.6F * s, 1.1F * s, 0, 16);
        kemuri(c, at, 1.4F * s, 12, 1.0F * s, 0);
        c.debris(at, UP, 40, 0.5F, 20, 0.28F);
    }

    /** 直刀が掃いた、砂の三日月 */
    private static void nagu(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos, f = c.dir, eye = at.add(0, 2.25 * s, 0);
        FxScreen.shake(0.4F, 7, at, 30);
        FxStyle kuro = FxStyle.tile("flow", "noise").uvA(3, 1.2F).scrollA(-0.06F, 0).calm(0.3F).ramp(SUNA).heat(1.05F).glow(0).bloom(0).lit(0.7F).edgeSoft(0.25F), shiro = FxStyle.strip().ramp(SUNA).heat(1.9F).glow(0.5F).bloom(0.5F).edgeSoft(0.1F);
        c.draw(13, (d, t, age) -> {
            float head = Mth.lerp(CoreCurve.out((age + 1) / 4F), 80, -112), tail = Mth.lerp(smooth(age / 9F), 84, -112), er = smooth((age - 2) / 10F);
            for (int i = 0; i < 2; i++) d.at(eye.add(0, -0.45 * i * s, 0)).face(f).rotX(9).rotZ(5).slash(kuro.alpha(0.95F - 0.3F * i).erode(0.10F + 0.9F * Math.min(1, er + 0.15F * i)), (3.0F + 0.5F * i) * s, (6.6F - 0.3F * i) * s, tail, head);
            d.at(eye).face(f).rotX(9).rotZ(5).slash(shiro.alpha(1 - er).erode(er), 6.35F * s, 6.75F * s, tail, head);
        });
        for (int i = 0; i < 16; i++) {
            float a = Mth.lerp(i / 15F, 75, -100) * Mth.DEG_TO_RAD, q = c.rand(3.5F, 6.2F) * s;
            Vec3 r = new Vec3(-f.z, 0, f.x), o = r.scale(Mth.sin(a)).add(f.scale(Mth.cos(a))), go = r.scale(-Mth.cos(a)).add(f.scale(Mth.sin(a)));
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(at.add(o.scale(q)).add(0, 1.5 * s, 0)).sphere(0.5F).dir(go.add(o.scale(0.4)), 18).speed(0.2F, 0.6F).drag(0.93F).gravity(0.02F).life(12, 26).size(0.05F, 0.13F).streak(1.8F).pickFrame().burst(6);
            if (i % 3 == 0) c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(o.scale(q)).add(0, 0.4, 0)).box(0.6F, 0.2F, 0.6F).dir(o, 30).speed(0.1F, 0.3F).drag(0.88F).life(14, 26).size(0.7F * s, 1.3F * s).alpha(0.5F, Curve.BELL).burst(1);
        }
    }

    // ------------------------------------------------------------ 潜る・欠ける・漏れる・歩く

    private static void moguru(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos;
        FxStyle oka = suna();
        NkSounds.play(c.level, at, "saton.haniwa.nozoku", 2.5F, 0.8F);
        c.draw(64, (d, t, age) -> oka(d, oka, at, 1.0F * s * smooth((age - 10) / 12F) * (1 - smooth((age - 34) / 28F)), (2.0F + 1.6F * smooth((age - 8) / 14F)) * s, 0, smooth((age - 40) / 24F), age, 7));
        c.after(12, () -> kemuri(c, at, 1.8F * s, 9, 0.9F * s, 0));
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.3F).at(at.add(0, 0.2, 0)).ring(1.8F * s, 0.5F).upward(40).speed(0.08F, 0.2F).gravity(0.03F).life(12, 22).size(0.05F, 0.12F).pickFrame().after(10).rate(12, 18);
    }

    /** 一つ欠けた。かけらと、中に詰まっていた砂が落ちる */
    private static void kake(FxContext c) {
        Entity h = c.entity();
        if (h == null) return;
        float s = c.scale;
        int n = Mth.clamp((int) c.param(0, 1), 1, 5);
        FxAnchor an = FxAnchor.bone(h, "ana_" + n);
        FxPose p = new FxPose();
        Vec3 at = an.resolve(1, p) && !p.view ? p.pos() : h.position().add(0, 4 * s, 0), out = at.subtract(h.position()).multiply(1, 0, 1);
        out = out.lengthSqr() < 0.01 ? c.dir : out.normalize();
        NkSounds.play(c.level, at, "saton.haniwa.kakeru", 2.5F, 1);
        FxScreen.shake(0.2F, 5, at, 20);
        for (int i = 1; i <= 4; i++) c.emit("rock_chip_" + i).ramp(SUYAKI).lit(0.9F).at(at).sphere(0.35F * s).dir(out.add(0, 0.5, 0), 40).speed(0.12F, 0.36F).gravity(0.045F).bounce(0.35F).life(26, 50).size(0.12F * s, 0.30F * s).spin(-22, 22).burst(4);
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(an).sphere(0.2F * s).dir(out, 40).speed(0.05F, 0.18F).gravity(0.035F).life(16, 28).size(0.04F, 0.12F).streak(1.3F).pickFrame().rate(16, 14);
        c.emit("smoke_sand").ramp(SUNA).matte().at(at).sphere(0.3F).dir(out, 40).speed(0.05F, 0.16F).drag(0.9F).life(12, 22).size(0.4F * s, 0.9F * s).alpha(0.6F, Curve.BELL).burst(5);
    }

    /** ひびから漏れる細い砂。20 tick ごとに呼ばれる。param=欠けた数 */
    private static void moru(FxContext c) {
        Entity h = c.entity();
        if (h == null) return;
        int n = (int) c.param(0, 0);
        for (int i = 1; i <= Math.max(2, n); i++) {
            boolean open = i <= n;
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.35F).at(FxAnchor.bone(h, "ana_" + i)).sphere((open ? 0.10F : 0.04F) * c.scale).upward(180).speed(0.005F, 0.03F).gravity(0.022F).life(18, 30).size(0.025F, open ? 0.08F : 0.05F).streak(1.4F).pickFrame().rate(open ? 2.6F : 0.7F, 20);
        }
    }

    private static void ashi(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos;
        NkSounds.play(c.level, at, "saton.haniwa.ashi", 1.6F, 1, 0.06F);
        FxScreen.shake(0.10F, 4, at, 14);
        FxRamp dust = c.dustRamp(at);
        c.emit("smoke_sand").ramp(dust).matte().at(at.add(0, 0.12, 0)).ring(0.55F * s, 0.2F).outward().lift(0.02F).speed(0.05F, 0.12F).drag(0.88F).life(10, 20).size(0.35F * s, 0.7F * s).alpha(0.55F, Curve.BELL).burst(7);
        c.emit("sand_grain").ramp(SUNA).matte().at(at.add(0, 0.1, 0)).ring(0.5F * s, 0.2F).upward(35).speed(0.05F, 0.14F).gravity(0.03F).life(8, 16).size(0.03F, 0.08F).pickFrame().burst(8);
    }

    // ------------------------------------------------------------ 砂に還る

    /** 砂山が残り、その上で小さな埴輪がしばらく踊る */
    private static void kuzure(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos, f = c.dir;
        FxStyle oka = suna();
        FxGround g = FxGround.around(c.level, at, 7 * s);
        int deru = 44, odori = 168, kieru = deru + odori;
        NkSounds.play(c.level, at.add(0, 2 * s, 0), "saton.haniwa.kuzureru", 4F, 1);
        float top = 1.45F * s;
        c.draw(kieru + 44, (d, t, age) -> {
            float up = smooth((age - 9) / 22F), gone = smooth((age - kieru - 8) / 34F);
            oka(d, oka, at, top * up * (1 - 0.7F * gone), (1.8F + 2.2F * up + gone) * s, 0, gone, age * (age < 60 ? 1 : 0.2F), 23);
        });
        c.after(12, () -> {
            kemuri(c, at, 2.0F * s, 12, 1.1F * s, 0);
            kemuri(c, at, 1.4F * s, 10, 1.2F * s, 9);
            FxScreen.shake(0.3F, 14, at, 26);
        });
        for (int i = 0; i < 10; i++) {
            float a = Mth.TWO_PI * i / 10;
            Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(at.add(o.scale(0.9 * s)).add(0, (3.6 - 0.2 * i) * s, 0)).sphere(0.5F * s).upward(170).speed(0.02F, 0.08F).gravity(0.035F).life(16, 28).size(0.05F, 0.14F).streak(1.5F).pickFrame().after(9 + i).rate(6, 14);
            c.emit("rock_chip_" + (1 + i % 4)).ramp(SUYAKI).lit(0.9F).at(at.add(o.scale(0.9 * s)).add(0, (3.2 - 0.22 * i) * s, 0)).dir(o.add(0, 0.4, 0), 25).speed(0.08F, 0.22F).gravity(0.045F).bounce(0.3F).life(40, 90).size(0.10F * s, 0.26F * s).spin(-14, 14).after(12 + i).burst(2);
        }
        wa(c, at, g, 1.4F * s, 5.5F * s, 0.8F * s, 26, 18);
        // ぽん、と小さな一体
        FxModel ko = new FxModel("jutsu/haniwa_odori");
        FxStyle hada = ko.plain().lit(1).glow(0).bloom(0);
        Vec3 yama = at.add(0, top - 0.16, 0);
        float yaw = (float) (Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG);
        c.after(deru, () -> {
            ko.play("haniwa_odori/odoru");
            NkSounds.play(c.level, yama, "saton.haniwa.pon", 1.2F, 1);
            NkSounds.play(c.level, yama, "saton.haniwa.odoru", 1.3F, 1);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(yama).upward(40).speed(0.06F, 0.16F).gravity(0.025F).life(10, 18).size(0.03F, 0.08F).pickFrame().burst(18);
        });
        c.draw(deru, odori + 4, (d, t, age) -> {
            float born = CoreCurve.back(age / 6F), pon = clamp((age - odori) / 3F), k = 0.62F * Math.max(0.35F, Math.min(1, s));
            if (pon >= 1) return;
            // 踊りながら、砂山の頂を小さくひと回りする
            float a = age / odori * Mth.TWO_PI;
            Vec3 p = yama.add(0.32 * Mth.sin(a) * s, -0.05, 0.32 * (Mth.cos(a) - 1) * s);
            ko.draw(d.at(p).rotY(yaw + 24 * Mth.sin(age * 0.07F)).scale(1 + 0.5F * pon, born * (1 - pon), 1 + 0.5F * pon), k, hada);
        });
        c.after(kieru, () -> {
            NkSounds.play(c.level, yama, "saton.haniwa.pon", 1.4F, 0.85F);
            c.emit("smoke_sand").ramp(SUNA).matte().at(yama.add(0, 0.3, 0)).sphere(0.2F).outward().speed(0.03F, 0.09F).drag(0.88F).life(10, 18).size(0.3F, 0.55F).alpha(0.8F, Curve.HOLD_FADE).burst(8);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(yama.add(0, 0.3, 0)).sphere(0.25F).upward(60).speed(0.05F, 0.14F).gravity(0.025F).life(12, 22).size(0.03F, 0.08F).pickFrame().burst(30);
        });
    }
}
