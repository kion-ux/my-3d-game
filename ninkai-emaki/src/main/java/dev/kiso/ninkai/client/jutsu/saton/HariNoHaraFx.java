package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.HariNoHara.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.saton.HariNoHara;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 砂遁・玻璃の原 一音の見た目。時刻は HariNoHara（サーバー）と同じ定数を読む。硝子の草花と床は {@link HariGl} が描く */
final class HariNoHaraFx {
    /** 鏡が日を奪った昼: 沈んだ青緑。光るのは針だけ */
    private static final SkyTone KAGERI = SkyTone.of(0x16242F, 0x36535E, 0x9DB3A8).cloud(0.35F, 0x223640, 0xD8E6D6).glow(0xF4FFE8, 0.35F).streak(0xBFD8C8, 0.25F).land(0x9FC0C0, 0.50F, 0.30F).dim(0.42F).haze(0.25F);
    /** 夕映え: 藍から薔薇、地平は金 */
    private static final SkyTone YUUBAE = SkyTone.of(0x2B2D62, 0xB4567A, 0xFFB667).cloud(0.45F, 0x5A3460, 0xFFD79A).glow(0xFFE2A4, 0.75F).streak(0xFF9E6A, 0.35F).stars(0.12F).land(0xFFC79A, 0.55F, 0.34F).haze(0.25F);
    private static final Kage ICHION = Kage.of(0x1A1430, 0xFFE9C0, 0xFFFFFF, 1).then(0xFFF6E4, 0x241A3A, 0xFF9E6A, 2);
    private static final FxRamp TETSU = FxRamp.stops(0F, 0x06060A, 0.3F, 0x17181F, 0.6F, 0x3B3E49, 0.85F, 0x8C93A2, 1F, 0xE8EEF6);
    private static final FxRamp KAGAMI = FxRamp.stops(0F, 0x07080E, 0.22F, 0x1B1E2A, 0.42F, 0x3F6470, 0.60F, 0x9CCFC6, 0.78F, 0xF0FBEA, 1F, 0xFFFFFF);
    private static final FxRamp HI = FxRamp.stops(0F, 0x140A12, 0.22F, 0x4A1A20, 0.45F, 0xC8492A, 0.7F, 0xFFB046, 1F, 0xFFF8DC);
    private static final FxRamp NETSU = FxRamp.stops(0F, 0x4A0A06, 0.3F, 0xD8400E, 0.6F, 0xFFA63C, 1F, 0xFFFBE6);
    private static final FxRamp SHIRO = SunaTsunamiFx.SHIRO;
    static final FxRamp HARI_IRO = FxRamp.stops(0F, 0x3E6E74, 0.35F, 0x9FD4CE, 0.7F, 0xE6FBF4, 1F, 0xFFFFFF);
    /** 鏡の一片(16px)を何ブロックに描くか */
    private static final float OOKISA = 1.85F;

    private HariNoHaraFx() {}

    static void register() {
        HariGl.init();
        FxRegistry.register("saton/hari_no_hara/hara", HariNoHaraFx::hara);
        FxRegistry.register("saton/hari_no_hara/hiza", HariNoHaraFx::hiza);
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    // ------------------------------------------------------------ 場所

    private static final class Ba {
        final Vec3 at, f, r, foot;
        final float far, high;
        final FxGround g;

        Ba(FxContext c) {
            at = c.pos;
            Vec3 w = c.dir.multiply(1, 0, 1);
            f = w.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : w.normalize();
            r = new Vec3(-f.z, 0, f.x);
            far = c.param(0, 14);
            foot = c.entity() != null ? c.entity().position() : at.subtract(f.scale(far));
            g = FxGround.around(c.level, at, (float) HIROSA + 2);
            Vec3 up = on(0, -far + 2, 2);
            HitResult h = c.level.clip(new ClipContext(up, up.add(0, 40, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
            high = h.getType() == HitResult.Type.MISS ? 1 : (float) Mth.clamp((h.getLocation().y - up.y) / 34, 0.25, 1);
        }

        Vec3 on(double side, double ahead, double up) {
            return at.add(r.scale(side)).add(f.scale(ahead)).add(0, up, 0);
        }

        Vec3 yuka(double side, double ahead, double up) {
            Vec3 p = on(side, ahead, 0);
            return new Vec3(p.x, g.height(p.x, p.z) + up, p.z);
        }

        /** 光の針の先 */
        Vec3 saki(double t) {
            double[] q = HariNoHara.hari(t);
            return yuka(q[0], q[1], 0.05);
        }

        /** 大鏡の中心。空の高みから、夕日の座る地平へ滑る */
        Vec3 kagami(float t) {
            float k = smooth((t - YUUHI + 8) / 26F), rise = CoreCurve.out((t - HIRAKU) / 16F);
            Vec3 a = on(0, -1, 12 + 18 * high * rise), b = on(0, 50, 7.5 - 0.035 * Math.max(0, t - YUUHI - 18));
            // まっすぐではなく、日の道のように弧を描いて落ちる
            return a.lerp(b, k).add(0, 9 * high * Mth.sin(k * Mth.PI) * (1 - 0.4 * k), 0);
        }

        /** 鏡の面の向き */
        Vec3 muki(float t) {
            float k = smooth((t - YUUHI + 8) / 26F);
            Vec3 down = new Vec3(0, -1, 0).add(f.scale(-0.42)).normalize();
            return down.lerp(f.scale(-1).add(0, 0.02, 0), k).normalize();
        }
    }

    // ------------------------------------------------------------ 本番

    private static void hara(FxContext c) {
        Ba b = new Ba(c);
        if (c.mine()) {
            Stage.quiet(OWARI);
            // 針が触れる前と、一音の前に、音がいったん全部消える
            c.after(HARI - 6, () -> Stage.hush(6));
            c.after(HAJIKU - 9, () -> Stage.hush(9));
            c.after(HAJIKU - 4, () -> Sakuga.hold(4, 0.05F));
            c.after(HAJIKU, () -> Stage.kage(ICHION, () -> b.kagami(HAJIKU)));
            c.after(HAJIKU + 5, () -> Sakuga.look(Sakuga.Look.GENGA, 0, 2, 1, 0x2A2140, 0xFFF0D8));
        }
        Stage.sky(b.at, 170, KAGERI, 14, YUUHI - 22, 14).glowAt(b.kagami(ATSUME));
        c.after(YUUHI - 6, () -> {
            Stage.sky(b.at, 170, YUUBAE, 16, OWARI - YUUHI - 26, 34).glowAt(b.kagami(YUUHI + 30));
            Stage.shine(() -> b.kagami(YUUHI + 30), 110, 0xFFB870, 0.75F, 14, OWARI - YUUHI - 30, 24);
        });
        c.after(HARI, () -> {
            Stage.bloom(c, () -> b.saki(HARI + 10), 90, 0xFFE8B8, 0.30F, 3, NUI - 6, 10);
            Stage.shine(() -> b.saki(HARI), 60, 0xFFD8A0, 0.5F, 2, 40, 10);
        });
        c.after(YUUHI + 8, () -> Stage.bloom(c, () -> b.kagami(YUUHI + 30), 130, 0xFFC070, 0.35F, 14, OWARI - YUUHI - 50, 20));
        HariGl.add(new Nohara(c, b));
        satetsu(c, b);
        kagami(c, b);
        hari(c, b);
        ichirin(c, b);
        ichion(c, b);
        oto(c, b);
        if (c.entity() instanceof LivingEntity e) cuts(e, c, b);
    }

    private static void oto(FxContext c, Ba b) {
        NkSounds.play(c.level, b.foot, "saton.hari.noboru", 4F, 1);
        c.after(HIRAKU, () -> NkSounds.play(c.level, b.foot.add(0, 8, 0), "saton.hari.hiraku", 4F, 1));
        c.after(ATSUME, () -> NkSounds.play(c.level, b.foot.add(0, 6, 0), "saton.hari.atsume", 4F, 1));
        c.after(HARI, () -> {
            NkSounds.play(c.level, b.at, "saton.hari.hari", 4F, 1);
            FxScreen.shake(0.30F, 8, b.at, 60);
        });
        c.after(HARI + 8, () -> NkSounds.play(c.level, b.on(0, -4, 1), "saton.hari.mebuku", 4F, 1));
        c.after(YUUHI, () -> NkSounds.play(c.level, b.foot.add(b.f.scale(4)), "saton.hari.yuuhi", 4F, 1));
        c.after(YUUHI + 6, () -> NkSounds.play(c.level, b.on(0, -b.far + 4, 1), "saton.hari.sayasaya", 3F, 1));
        c.after(ORU + 6, () -> NkSounds.play(c.level, b.foot.add(0, 0.6, 0), "saton.hari.oru", 3F, 1));
        c.after(HAJIKU, () -> NkSounds.play(c.level, b.foot.add(0, 1.5, 0), "saton.hari.rin", 5F, 1));
        c.after(HAJIKU + 3, () -> NkSounds.play(c.level, b.at, "saton.hari.kudakeru", 4F, 1));
        c.after(HAJIKU + 26, () -> NkSounds.play(c.level, b.at.add(0, 5, 0), "saton.hari.ame", 4F, 1));
    }

    /** 黒い砂鉄が地面から抜け出し、渦になって空へ昇る */
    private static void satetsu(FxContext c, Ba b) {
        Vec3 up = b.on(0, -1, 12 + 18 * b.high);
        FxStyle obi = FxStyle.tile("flow", "noise").uvA(5, 1).uvB(2, 1).scrollA(-0.10F, 0).warp(0.35F).ramp(TETSU).heat(0.9F).glow(0).bloom(0).lit(0.35F).soft(0.4F).edge(0.16F, 0.30F).edgeSoft(0.25F);
        FxPath path = new FxPath();
        c.draw(NOBORU, 30, (d, t, age) -> {
            for (int i = 0; i < 6; i++) {
                float head = CoreCurve.out((age - i * 0.8F) / 15F), tail = smooth((age - 9 - i * 0.6F) / 15F);
                if (head <= 0 || tail >= 1) continue;
                path.clear();
                for (int k = 0; k <= 30; k++) {
                    float u = Mth.lerp(k / 30F, tail, head), a = Mth.TWO_PI * (i / 6F + 0.85F * u) + 0.02F * age, q = 15F * (1 - u) * (1 - 0.55F * u) + 1.4F * Mth.sin(u * Mth.PI);
                    Vec3 p = b.at.add(Mth.cos(a) * q, 0, Mth.sin(a) * q);
                    double y = Mth.lerp(u * u, b.g.height(p.x, p.z) + 0.2, up.y);
                    path.add(Mth.lerp(u * u, p.x, up.x), y, Mth.lerp(u * u, p.z, up.z), (0.95F - 0.35F * u) * Math.min(1, Math.min(k, 30 - k) / 6F + 0.05F), 1);
                }
                d.ribbon(obi, path);
            }
        });
        c.every(20, t -> {
            c.emit("sand_grain").ramp(TETSU).lit(0.7F).at(b.at.add(0, 0.2, 0)).box(15, 0.2F, 15).upward(12).speed(0.05F, 0.2F).attract(() -> up, 0.06F, 2).life(16, 28).size(0.05F, 0.13F).streak(1.6F).pickFrame().burst(16);
            if (t % 2 == 0) c.emit("smoke_sand").ramp(SHIRO).matte().at(b.yuka(c.rand(-13, 13), c.rand(-13, 13), 0.3)).box(2, 0.1F, 2).upward(40).speed(0.02F, 0.08F).drag(0.94F).life(16, 28).size(0.7F, 1.5F).alpha(0.4F, Curve.BELL).burst(2);
        });
        // 術者の袖もとからも
        FxAnchor h = c.bone("hand_r");
        c.emit("sand_grain").ramp(TETSU).lit(0.6F).at(h).sphere(0.15F).upward(20).speed(0.05F, 0.16F).life(10, 18).size(0.02F, 0.06F).pickFrame().rate(4, 16);
    }

    // ------------------------------------------------------------ 大鏡

    private static void kagami(FxContext c, Ba b) {
        FxModel m = new FxModel("jutsu/hari_kagami");
        FxStyle skin = m.skin(KAGAMI).lit(0.25F).bloom(0.2F), hi = m.skin(HI).lit(0).bloom(0.5F);
        FxStyle ball = FxStyle.glow().ramp(FxRamp.stops(0F, 0xFF7A30, 0.5F, 0xFFC060, 1F, 0xFFF6DC)).glow(1).bloom(1), disc = FxStyle.disc().ramp(FxRamp.WHITE).glow(0.9F).bloom(1.2F);
        FxStyle ray = FxStyle.spokes(18, 0.12F, 0.6F).ramp(FxRamp.stops(0F, 0xE86A2C, 0.5F, 0xFFBE6A, 1F, 0xFFF2CE)).glow(1).bloom(0.6F);
        FxStyle hibi = FxStyle.sprite("hari_hibi").ramp(FxRamp.WHITE).glow(1).bloom(1);
        int end = HAJIKU + 31;
        c.after(HIRAKU, () -> {
            m.play("hari_kagami/hiraku");
            c.after(ATSUME - HIRAKU - 1, () -> m.play("hari_kagami/shiboru"));
            c.after(YUUHI - 6 - HIRAKU, () -> m.play("hari_kagami/yuuhi"));
            c.after(end - HIRAKU, () -> m.play("hari_kagami/wareru"));
            c.draw(end + 34 - HIRAKU, (d, t, a) -> {
                float age = a + HIRAKU, red = smooth((age - YUUHI + 4) / 20F), er = Math.max(1 - (age - HIRAKU) / 5F, smooth((age - end - 8) / 24F)), low = b.high;
                float size = OOKISA * (0.45F + 0.55F * low), on = smooth((age - ATSUME) / 8F);
                Vec3 p = b.kagami(age), n = b.muki(age);
                d.at(p).face(n);
                FxStyle s = red > 0.5F ? hi : skin;
                // 集める時は面が白く満ち、夕日の間は中が金に燃える
                s.erode(CoreCurve.clamp(er)).glow(red > 0.5F ? 0.55F : 0.25F * on).heat(red > 0.5F ? 0.9F + 0.45F * red : 1 + 0.35F * on);
                m.draw(d, size, s);
                float lamp = (1 - smooth((age - end) / 10F));
                if (red > 0) {
                    // 面いっぱいの日
                    Vec3 q = p.add(n.scale(1.2));
                    d.billboard(ball.alpha(0.55F * red * lamp), q, 24 * size, 0);
                    d.billboard(ball.alpha(0.65F * red * lamp), q.add(n.scale(0.5)), 12.5F * size, 0);
                    d.at(q).face(n).quad(ray.turn(age * 0.02F).alpha(0.30F * red * lamp), 30 * size, 30 * size);
                } else if (on > 0) {
                    d.billboard(ball.alpha(0.7F * on), p.add(n.scale(3)), (3 + 9 * on) * size, 0);
                    d.billboard(disc.alpha(on), p.add(n.scale(5)), (0.4F + 1.4F * on) * size, 0);
                }
            });
        });
        // 開く時に縁から零れる砂鉄
        c.every(ATSUME, t -> {
            if (t < HIRAKU + 4) return;
            c.emit("sand_grain").ramp(TETSU).lit(0.7F).at(b.kagami(t)).ring(19 * b.high, 3).upward(180).speed(0.02F, 0.12F).gravity(0.02F).life(20, 36).size(0.06F, 0.16F).pickFrame().burst(8);
        });
        c.after(end, () -> {
            Vec3 p = b.kagami(end);
            if (c.mine()) FxScreen.flash(0xFFE8C0, 0.30F, 6);
            NkSounds.play(c.level, b.foot.add(b.f.scale(12)).add(0, 6, 0), "saton.hari.wareru", 5F, 1);
            FxScreen.shake(0.4F, 10, b.foot, 60);
            c.emit("hari_kakera").ramp(HI).heat(1.5F).at(p).box(15, 12, 3).outward().speed(0.1F, 0.7F).drag(0.97F).gravity(0.012F).life(24, 46).size(0.5F, 1.5F).pickFrame().tumble().alpha(Curve.HOLD_FADE).burst(130);
            c.draw(8, (d, t, age) -> d.at(p.add(b.f.scale(-3))).face(b.f.scale(-1)).quad(hibi.alpha(1 - t), 24, 24));
        });
    }

    // ------------------------------------------------------------ 光の針

    private static void hari(FxContext c, Ba b) {
        FxStyle core = FxStyle.strip().ramp(FxRamp.WHITE).heat(2).glow(1).bloom(1.6F).soft(0), kasa = FxStyle.strip().ramp(NETSU).heat(1.5F).glow(1).bloom(0.9F).soft(0.2F), tama = FxStyle.glow().ramp(NETSU).heat(1.6F).glow(1).bloom(1.2F);
        FxStyle flare = FxStyle.flare().ramp(FxRamp.WHITE).glow(1).bloom(1.4F);
        // 鏡の返した光が、地面で大きな輪から一点へ絞られていく
        FxStyle shibori = FxStyle.ring(0.86F, 0.10F).ramp(FxRamp.stops(0F, 0xBFE8D8, 0.5F, 0xFFF2C8, 1F, 0xFFFFFF)).glow(1).bloom(0.8F), nijimi = FxStyle.glow().ramp(FxRamp.WHITE).glow(1).bloom(0.5F);
        c.draw(ATSUME - 2, HARI - ATSUME + 2, (d, t, age) -> {
            float q = Mth.lerp(CoreCurve.in(t), (float) HIROSA * 0.95F, 0.6F);
            d.decal(shibori.alpha(0.35F + 0.4F * t), b.yuka(0, 0, 0), q, age * 2, 4);
            d.decal(shibori.alpha(0.22F + 0.3F * t), b.yuka(0, 0, 0), q * 0.62F, -age * 3, 4);
            d.decal(nijimi.alpha(0.06F + 0.30F * t * t * t), b.yuka(0, 0, 0), q * 0.8F, 0, 4);
        });
        c.draw(HARI, NUI + 5, (d, t, a) -> {
            float age = a + HARI, thin = 1 - smooth((age - HARI - NUI) / 5F), hit = CoreCurve.out(a / 3F);
            Vec3 to = b.saki(age), from = b.kagami(age).add(b.muki(age).scale(3));
            float w = thin * (1 + 0.8F * (1 - smooth(a / 5F))) * (0.9F + 0.1F * Mth.sin(age * 4.1F));
            Vec3 e = from.lerp(to, Math.min(1, a / 1.2F));
            d.beam(kasa.alpha(0.35F * thin), from, e, 0.85F * w).beam(kasa.alpha(0.9F * thin), from, e, 0.30F * w).beam(core, from, e, 0.10F * w);
            if (a < 1) return;
            d.billboard(tama.alpha(0.85F * thin), to.add(0, 0.25, 0), 2.1F * hit * w, 0).billboard(flare.alpha(thin), to.add(0, 0.2, 0), 1.7F * w, age * 9);
            d.light(to.add(0, 1, 0), 15, 0xFFC878, 2.4F * thin);
            d.warpHeat(to.add(0, 1.2, 0), 2.4F, 0.5F * thin);
        });
        c.every(HARI + NUI, t -> {
            if (t < HARI) return;
            for (int k = 0; k < 2; k++) {
                Vec3 p = b.saki(t + 0.5 * k), q = b.saki(t + 0.5 * k + 0.6), go = q.subtract(p).normalize();
                c.emit("sand_grain").ramp(NETSU).heat(1.6F).glow(0.9F).bloom(0.9F).at(p).sphere(0.15F).dir(go.scale(-0.5).add(0, 1, 0), 34).speed(0.12F, 0.42F).gravity(0.035F).bounce(0.3F).life(10, 22).size(0.03F, 0.09F).streak(1.4F).pickFrame().burst(7);
                c.emit("sand_grain").ramp(SHIRO).matte().at(p).sphere(0.3F).dir(new Vec3(0, 1, 0), 50).speed(0.06F, 0.24F).gravity(0.03F).life(10, 20).size(0.05F, 0.12F).pickFrame().burst(3);
            }
            if (t % 2 == 0) c.emit("smoke_poof_small").ramp(SHIRO).matte().at(b.saki(t - 3)).sphere(0.5F).upward(20).speed(0.04F, 0.12F).drag(0.96F).life(14, 26).size(0.4F, 0.9F).alpha(0.35F, Curve.BELL).burst(2);
        });
    }

    // ------------------------------------------------------------ 一輪

    /** 折り取った桔梗。弾くまで手にあり、最後に指をひらいて落とす（落ちた物はサーバーの本物） */
    private static void ichirin(FxContext c, Ba b) {
        Entity e = c.entity();
        if (e == null) return;
        FxModel m = new FxModel("jutsu/hari_ichirin");
        FxStyle ne = m.skin(HARI_IRO).lit(0.25F).glow(0.25F).bloom(0.35F).alpha(0.92F), wa = FxStyle.ring(0.90F, 0.05F).ramp(FxRamp.WHITE).glow(1).bloom(1);
        FxAnchor hand = c.bone("hand_r");
        FxPose pose = new FxPose();
        int from = ORU + 7;
        c.draw(from, HAJIKU + 34 - from, (d, t, a) -> {
            float age = a + from, on = CoreCurve.back(a / 3F), hiku = age - HAJIKU;
            if (!hand.resolve(d.partial(), pose)) return;
            FxDraw h = d.anchor(pose);
            // 手の中でも花はまっすぐ立つ（手元の層では視点の向きに揃う）
            Vec3 te = h.toWorld(0, h.hand ? 0.02F : -0.02F, 0);
            h.at(te).face(h.hand ? new Vec3(0.2, 0, 1) : b.f.scale(-1)).rotZ(h.hand ? 8 : 5).rotX(h.hand ? 14 : -8);
            // 弾かれて震える
            if (hiku > 0) h.rotZ(26 * (float) Math.exp(-hiku * 0.20F) * Mth.sin(hiku * 3.3F));
            m.draw(h, (h.hand ? 0.52F : 0.85F) * on, ne);
            Vec3 p = m.at("hana");
            if (p == null) return;
            float g = hiku < 0 ? 0.35F + 0.15F * Mth.sin(age * 0.6F) : 1.4F * (float) Math.exp(-hiku * 0.10F) + 0.3F;
            h.light(p, 3.5F, 0xFFE4C8, g);
            if (hiku > 0 && hiku < 9) h.billboard(wa.alpha(1 - hiku / 9F), p, 0.15F + 1.5F * CoreCurve.out(hiku / 9F), 0);
        });
    }

    // ------------------------------------------------------------ 一音

    private static void ichion(FxContext c, Ba b) {
        FxStyle kabe = FxStyle.tile("noise", "flow").uvA(18, 1).uvB(9, 1).calm(0.6F).ramp(FxRamp.stops(0F, 0xBFE4E6, 0.5F, 0xF2FFFA, 1F, 0xFFFFFF)).glow(0.9F).bloom(0.7F).soft(0.3F).edge(0, 0.45F), hiku = FxStyle.tile("water", "noise").uvA(14, 1).ramp(HARI_IRO).alpha(0.4F).glow(0.2F).bloom(0).soft(0.2F).edge(0, 0.4F).refract();
        c.after(HAJIKU, () -> {
            Vec3 at = c.entity() == null ? b.foot : c.entity().position();
            float max = (float) HIROSA + b.far;
            int life = Math.round(max / (float) OTO) + 2;
            FxGround g = FxGround.around(c.level, at, max);
            FxScreen.shake(0.35F, 14, at, 60);
            c.draw(life, (d, t, age) -> {
                float q = age * (float) OTO;
                d.groundRing(hiku.alpha(0.55F * (1 - t * t)), at, q - 0.2F, q + 1.1F, 3.4F, g);
                d.groundRing(kabe.alpha(0.55F * (1 - t * t)).erode(0.25F + 0.4F * t), at, q, q + 0.25F, 1.5F, g);
                if (age < 12) d.warpRing(at.add(0, 1.4, 0), 11, 0.08F + 0.9F * age / 12F, 0.12F, 0.7F * (1 - age / 12F));
            });
            // 輪の通った所から欠片と光が跳ねる
            c.every(life, t -> {
                float q = (t + 0.5F) * (float) OTO;
                int n = 4 + (int) (q * 0.9F);
                for (int i = 0; i < n; i++) {
                    float a = c.rand(0, Mth.TWO_PI);
                    Vec3 p = at.add(Mth.cos(a) * q, 0, Mth.sin(a) * q);
                    if (p.subtract(b.at).horizontalDistance() > HIROSA) continue;
                    p = new Vec3(p.x, g.height(p.x, p.z) + c.rand(0.1F, 1.6F), p.z);
                    Vec3 o = new Vec3(Mth.cos(a), 1.3, Mth.sin(a));
                    c.emit("hari_kakera").ramp(HARI_IRO).lit(0.2F).glow(0.45F).bloom(0.5F).at(p).sphere(0.3F).dir(o, 30).speed(0.12F, 0.45F).gravity(0.022F).drag(0.98F).life(18, 36).size(0.05F, 0.17F).pickFrame().tumble().alpha(Curve.HOLD_FADE).burst(3);
                    if (i % 2 == 0) c.emit("hari_hikari").ramp(FxRamp.WHITE).at(p).sphere(0.5F).dir(o, 40).speed(0.05F, 0.3F).drag(0.94F).life(8, 20).size(0.08F, 0.26F).pickFrame().alpha(Curve.BELL).burst(1);
                }
            });
        });
        // 光の雨。舞い上がった粉が、夕日を受けて降りてくる
        c.every(OWARI - 8, t -> {
            if (t < HAJIKU + 12) return;
            int n = t < HAJIKU + 38 ? 20 : 9;
            // 術者のまわりにも、目の前を横切る大きな粒
            c.emit("hari_hikari").ramp(FxRamp.stops(0F, 0xFF9E5A, 0.4F, 0xFFD9A0, 0.7F, 0xE8FFF8, 1F, 0xFFFFFF)).at(b.foot.add(b.f.scale(2)).add(0, 4.2, 0)).box(6, 1.6F, 6).upward(180).speed(0.02F, 0.06F).gravity(0.003F).drag(0.985F).turbulence(0.003F, 0.3F).life(30, 54).size(0.05F, 0.12F).pickFrame().spin(-4, 4).alpha(Curve.of(0, 0, 0.12F, 1, 0.3F, 0.35F, 0.45F, 1, 0.6F, 0.3F, 0.78F, 1, 1, 0)).burst(4);
            c.emit("hari_hikari").ramp(FxRamp.stops(0F, 0xFF9E5A, 0.4F, 0xFFD9A0, 0.7F, 0xE8FFF8, 1F, 0xFFFFFF)).at(b.on(0, -2, 7.5)).box((float) HIROSA * 0.9F, 3.5F, (float) HIROSA * 0.9F).upward(180).speed(0.02F, 0.07F).gravity(0.0035F).drag(0.985F).turbulence(0.003F, 0.3F).life(34, 60).size(0.09F, 0.26F).pickFrame().spin(-4, 4).alpha(Curve.of(0, 0, 0.12F, 1, 0.3F, 0.35F, 0.45F, 1, 0.6F, 0.3F, 0.78F, 1, 1, 0)).burst(n);
            c.emit("hari_kakera").ramp(HARI_IRO).lit(0.3F).glow(0.4F).bloom(0.4F).at(b.on(0, -2, 8)).box((float) HIROSA * 0.9F, 3, (float) HIROSA * 0.9F).upward(180).speed(0.03F, 0.09F).gravity(0.006F).drag(0.985F).life(30, 50).size(0.05F, 0.14F).pickFrame().tumble().alpha(Curve.HOLD_FADE).burst(n / 2);
        });
    }

    /** 溶けた砂に足を取られ、膝まで硝子になる。c.param(0)=一音までの tick */
    private static void hiza(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        float w = e.getBbWidth() * 0.62F, h = Math.min(e.getBbHeight() * 0.36F, 1.6F), stay = c.param(0, 60);
        FxStyle atsui = FxStyle.tile("noise").uvA(1, 1).ramp(NETSU).glow(0.8F).bloom(0.8F).soft(0), hari = FxStyle.tile("water", "noise").uvA(1, 1).calm(0.7F).ramp(HARI_IRO).lit(0.4F).glow(0.15F).bloom(0.2F).alpha(0.55F).fresnel(0.55F, 0.4F).soft(0).refract();
        Vec3 at = e.position();
        NkSounds.play(c.level, at, "saton.hari.hiza", 2F, 1);
        c.draw(Math.round(stay + 24), (d, t, age) -> {
            double wa = (age - stay) * OTO;
            if (c.raw != null && wa > 0 && age > stay + 10) return;
            float hot = 1 - smooth((age - 3) / 14F);
            for (int i = 0; i < 9; i++) {
                float q = SunaNami.hash(i + e.getId()), a = Mth.TWO_PI * i / 9F + q * 0.4F, up = CoreCurve.back((age - q * 4) / 7F);
                if (up <= 0) continue;
                d.at(at.add(Mth.cos(a) * w * 0.8, -0.1, Mth.sin(a) * w * 0.8)).rotY(-a * Mth.RAD_TO_DEG);
                float tall = h * (0.65F + 0.7F * q) * up, lean = 0.10F - 0.32F * tall;
                d.spike(hari.alpha(0.62F * (1 - 0.6F * hot)), w * 0.42F, tall, 5, lean, 0);
                if (hot > 0.02F) d.spike(atsui.alpha(0.9F * hot).heat(0.7F + hot), w * 0.44F, tall * 1.01F, 5, lean, 0);
            }
        });
        c.emit("sand_grain").ramp(NETSU).heat(1.6F).glow(0.9F).at(at.add(0, 0.2, 0)).ring(w, 0.2F).upward(30).speed(0.1F, 0.3F).gravity(0.03F).life(10, 20).size(0.03F, 0.08F).pickFrame().burst(24);
    }

    // ------------------------------------------------------------ 硝子の野

    private static final class Nohara implements HariGl.Scene {
        private static final int SHU = 6;
        private static final float[] TAKE = {1.5F, 1.0F, 1.1F, 6.5F, 6.5F, 6.5F}, NOBI = {15, 15, 15, 26, 26, 26};
        private final long born = FxEngine.ticks();
        private final Ba b;
        private final Entity who;
        private final HariGl.Mesh[] mesh = new HariGl.Mesh[SHU];
        private final HariGl.Hako hako = new HariGl.Hako();
        private Vec3 naru;

        /** 木の場所（右, 前, 大きさ）。引きの絵で、両側から日を縁どるように */
        private static final float[][] KI = {
            {-9.5F, 3.5F, 1.75F}, {10.5F, 1.0F, 1.25F}, {-13.5F, -5.0F, 1.05F}, {13.5F, -8.0F, 0.95F}, {-6.0F, 13.0F, 0.85F}, {7.5F, 11.5F, 1.10F}, {-16.5F, 6.5F, 0.80F}, {16.0F, 7.5F, 0.90F},
            {-11.5F, 13.5F, 0.70F}, {3.0F, 17.0F, 0.60F}, {17.5F, -1.5F, 0.70F}, {-18.0F, -1.0F, 0.62F}, {8.0F, -13.5F, 0.80F}, {-8.5F, -14.0F, 0.72F}};

        Nohara(FxContext c, Ba b) {
            this.b = b;
            this.who = c.entity();
            naru = b.foot;
            float[][] data = new float[SHU][];
            int[] n = new int[SHU];
            List<float[]>[] rows = rows(c);
            for (int s = 0; s < SHU; s++) {
                data[s] = new float[Math.max(1, rows[s].size()) * HariGl.Mesh.I];
                for (float[] q : rows[s]) System.arraycopy(q, 0, data[s], n[s]++ * HariGl.Mesh.I, HariGl.Mesh.I);
                mesh[s] = switch (s) {
                    case 0 -> HariKata.susuki();
                    case 1 -> HariKata.kikyou();
                    case 2 -> HariKata.hotarubukuro();
                    default -> HariKata.ichou(s * 977);
                };
                mesh[s].upload(data[s], n[s]);
            }
            // 頂点の置き場を作ったので、GL をもとへ戻す
            dev.kiso.ninkai.client.fx.FxShared.restore();
        }

        private List<float[]>[] rows(FxContext c) {
            @SuppressWarnings("unchecked") List<float[]>[] out = new List[SHU];
            for (int i = 0; i < SHU; i++) out[i] = new ArrayList<>();
            for (int i = 0; i < KI.length; i++) put(c, out[3 + i % 3], KI[i][0], KI[i][1], KI[i][2] * (i == 0 ? 1.2F : 1.12F + 0.2F * SunaNami.hash(i + 9)), 0.02F, i, true);
            // 向日葵の種の並びで、むらなく。所々に草の無い小径を残す
            for (int i = 0; i < 760; i++) {
                double q = HIROSA * 0.985 * Math.sqrt((i + 0.5) / 760), a = i * 2.39996;
                float h1 = SunaNami.hash(i * 3 + 1), h2 = SunaNami.hash(i * 3 + 2), h3 = SunaNami.hash(i * 3 + 3);
                double x = Math.sin(a) * q + (h1 - 0.5) * 0.7, z = Math.cos(a) * q + (h2 - 0.5) * 0.7, path = Math.abs(x - 1.8 * Math.sin(z * 0.28));
                if (z < 6 && path < 0.55 + 0.4 * h3) continue;
                if (Math.hypot(x, z + b.far) < 1.7) continue;
                // 花を折る手もとを撮る所（右の前）は、丈の低い草だけにする
                boolean temoto = x > -1.2 && x < 3.4 && z + b.far > 0 && z + b.far < 4.2;
                if (temoto && h1 < 0.6F) continue;
                float flower = SunaNami.hash(i * 5 + 7) + 0.25F * Mth.sin((float) (x * 0.5 + z * 0.37));
                int s = flower > 0.86F ? 2 : flower > 0.58F ? 1 : 0;
                put(c, out[temoto ? 0 : s], x, z, temoto ? 0.30F + 0.15F * h3 : s == 0 ? 0.70F + 0.75F * h3 : 0.72F + 0.62F * h3, 0.10F, i + 40, false);
            }
            // 折り取られる一輪と、その隣の花
            put(c, out[1], 0.10, -b.far + 0.95, 0.80F, 0.02F, 990, false);
            if (!out[1].isEmpty()) out[1].getLast()[11] = ORU + 6;
            put(c, out[1], -0.85, -b.far + 1.55, 0.95F, 0.04F, 991, false);
            put(c, out[2], -1.35, -b.far + 0.9, 1.0F, 0.04F, 992, false);
            return out;
        }

        private void put(FxContext c, List<float[]> out, double x, double z, float size, float lean, int seed, boolean tree) {
            Vec3 p = b.on(x, z, 0.6);
            double y = Targets.groundY(c.level, p.x, p.y, p.z, 4, 6);
            if (Double.isNaN(y)) return;
            BlockPos at = BlockPos.containing(p.x, y + 0.1, p.z);
            if (tree && !c.level.getBlockState(at.above()).getCollisionShape(c.level, at.above()).isEmpty()) return;
            if (!c.level.getFluidState(at).isEmpty()) return;
            int l = LevelRenderer.getLightColor(c.level, at);
            float h1 = SunaNami.hash(seed * 11 + 5), h2 = SunaNami.hash(seed * 11 + 6), h3 = SunaNami.hash(seed * 11 + 7);
            if (tree) size *= 0.35F + 0.65F * b.high;
            out.add(new float[] {(float) (p.x - b.at.x), (float) (y - b.at.y - 0.03), (float) (p.z - b.at.z), size, h1 * Mth.TWO_PI, (float) tokeru(x, z) + (tree ? 1 : 2.5F + 4 * h2), h3, (l >> 4 & 15) + 16 * (l >> 20 & 15),
                (h1 - 0.5F) * lean, (h2 - 0.5F) * lean, (h3 - 0.5F) * 0.4F, 0});
        }

        private FxShader set(HariGl.Frame f, float age, String kind) {
            FxShader s = f.use(b.at, kind);
            if (s == null) return null;
            if (age < HAJIKU && who != null && who.isAlive()) naru = who.position();
            float red = smooth((age - YUUHI + 4) / 20F), nai = smooth((age - HAJIKU - 27) / 20F), needle = age < HARI ? 0.15F : 0.55F;
            Vec3 sun = b.kagami(age).subtract(b.on(0, -b.far * 0.4, 1.5)).normalize();
            float p = Mth.lerp(red, needle, 1.25F - 0.75F * nai);
            s.set("Age", age).set("Oto", (float) (naru.x - b.at.x), (float) (naru.z - b.at.z), (float) HAJIKU, (float) OTO);
            s.set("SunDir", (float) sun.x, (float) sun.y, (float) sun.z).set("SunCol", p * Mth.lerp(red, 0.95F, 1.0F), p * Mth.lerp(red, 1.0F, 0.68F), p * Mth.lerp(red, 0.86F, 0.36F));
            s.set("Zenith", Mth.lerp(red, 0.13F, 0.24F), Mth.lerp(red, 0.22F, 0.22F), Mth.lerp(red, 0.28F, 0.48F)).set("Horizon", Mth.lerp(red, 0.60F, 1.0F), Mth.lerp(red, 0.72F, 0.66F), Mth.lerp(red, 0.68F, 0.44F));
            return s;
        }

        @Override
        public void floor(HariGl.Frame f) {
            float age = f.age(born);
            if (age < 1 || age > OWARI + 24) return;
            FxShader s = set(f, age, "YUKA");
            if (s == null) return;
            s.set("Mae", (float) b.f.x, (float) b.f.z).set("Shizumu", smooth((age - HAJIKU - 40) / 20F))
                .set("Michi", (float) (b.at.y - Math.floor(b.at.y)), smooth((OWARI + 24 - age) / 6F));
            hako.draw();
        }

        @Override
        public boolean draw(HariGl.Frame f) {
            float age = f.age(born);
            if (age < HARI) return true;
            if (age > HAJIKU + 92) return false;
            FxShader s = set(f, age, "KUSA");
            if (s == null) return false;
            float kaze = 0.35F + 0.65F * smooth((age - YUUHI) / 16F);
            s.set("Wind", (float) (b.r.x * 0.8 - b.f.x * 0.6), (float) (b.r.z * 0.8 - b.f.z * 0.6), kaze);
            // 木を先に描き、もう一度写しを取ってから草花。草ごしに木が曲がって見える
            for (int i = SHU - 1; i >= 0; i--) {
                if (i == 2) {
                    HariGl.scene(false);
                    set(f, age, "KUSA").set("Wind", (float) (b.r.x * 0.8 - b.f.x * 0.6), (float) (b.r.z * 0.8 - b.f.z * 0.6), kaze);
                }
                s.set("Take", TAKE[i]).set("Nobi", NOBI[i]).set("Ki", i > 2 ? 1F : 0F);
                mesh[i].draw();
            }
            return true;
        }

        @Override
        public void close() {
            for (HariGl.Mesh m : mesh) if (m != null) m.delete();
            hako.delete();
        }
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(LivingEntity e, FxContext c, Ba b) {
        CutList l = CutList.of(e, JutsuRank.S);
        float h = b.high;
        CutList.Spot body = l.me(0, 1.35, 0), hana = l.me(0.18, 1.45, 0.62);
        // 一: 低い正面。天を掴む。足もとから黒い砂鉄が抜けていく
        l.cut(HIRAKU).from(l.me(1.2, 0.35, 3.2)).to(l.me(0.9, 0.30, 2.7)).look(l.me(0, 1.7, 0)).roll(-5, -2).fov(0.02F, -0.04F);
        // 二: 術者の背から見上げる。砂鉄の蓮が空いっぱいに開く
        l.cut(ATSUME + 1 - HIRAKU).from(l.me(1.5, 0.45, -3.4)).to(l.me(2.0, 0.40, -5.2)).look(CutList.at(b.on(0, -3, 12 + 9 * h))).lookTo(CutList.at(b.on(0, -2, 10 + 13 * h))).roll(6, -3).fov(0.18F, 0.30F).wipe(Sakuga.Wipe.SUMI, 7, 0x10131A);
        // 三: 鏡の高さから真下。白い原と、小さな人。針が落ちる
        l.cut(13).from(CutList.at(b.on(7, -8, 5 + 22 * h))).to(CutList.at(b.on(6, -7, 3 + 19 * h))).look(CutList.at(b.on(0, -1.5, 0))).lookTo(CutList.at(b.at)).roll(-14, -6).fov(0.10F, 0.02F).free();
        // 四: 地面すれすれ。針がこちらへ走り、後ろから硝子が芽吹く
        l.cut(19).from(CutList.at(b.yuka(4.2, 5.4, 0.42))).to(CutList.at(b.yuka(7.0, 8.6, 0.60))).look(CutList.at(b.yuka(0.3, 0, 0.9))).lookTo(CutList.at(b.yuka(0, 0.5, 1.6))).roll(4, -2).fov(0.10F, 0.18F).free().wipe(Sakuga.Wipe.KIRI, 5, 0xFFF4D8);
        // 五: 育つ木々の間を、後ろへ引きながら昇る
        l.cut(YUUHI - ATSUME - 33).from(CutList.at(b.yuka(-3.6, -5.2, 0.7))).to(CutList.at(b.yuka(-1.5, -12.5, 4.4 * h))).look(CutList.at(b.yuka(-8.6, 3, 3.0))).lookTo(CutList.at(b.on(-3.0, 4, 4.4))).roll(-4, 2).fov(0.12F, 0.20F).free();
        // 六: 大鏡が日になって地平に座る。版画の一枚
        l.cut(ORU - YUUHI).from(l.me(-1.4, 1.1, -4.0)).to(l.me(-0.9, 1.0, -5.6)).look(CutList.at(b.on(0.5, 14, 6.2))).lookTo(CutList.at(b.on(0, 14, 4.6))).fov(0.16F, 0.10F).ease(CutList::linear).wipe(Sakuga.Wipe.HARAI, 8, 0xFFC27A);
        // 七: 一輪を折る。花の高さで
        l.cut(18).from(l.me(1.9, 0.62, 2.5)).to(l.me(1.55, 0.75, 2.1)).look(l.me(0.15, 0.75, 0.5)).lookTo(l.me(0.1, 1.15, 0.4)).roll(3, 0).fov(-0.04F, -0.12F);
        // 八: 正面から。沈む日に照らされた顔と、弾く前の一輪。ここで止まる
        l.cut(HAJIKU + 4 - ORU - 18).from(l.me(1.10, 1.42, 1.55)).to(l.me(0.86, 1.48, 1.32)).look(l.me(0.10, 1.50, 0.42)).roll(-4, 0).fov(-0.14F, -0.24F);
        // 九: 砕けていく波を、横から追いかける
        int s = l.side(b.at, 7, 3, 0, b.on(0, 6, 1));
        l.cut(18).from(CutList.at(b.yuka(s * 6.2, -8, 2.3))).to(CutList.at(b.yuka(s * 5.8, 6.5, 2.9))).look(CutList.at(b.yuka(-s, 0, 1.4))).lookTo(CutList.at(b.yuka(-s * 3, 17, 3.0))).ease(CutList::linear).roll(3 * s, -3 * s).fov(0.16F, 0.20F).free().wipe(Sakuga.Wipe.YABURE, 6, 0xFFF1DC);
        // 十: 割れた日を背に、光の雨
        l.cut(OWARI - 18 - HAJIKU - 22).from(l.me(-2.1, 0.40, -3.2)).to(l.me(-1.6, 0.42, -4.1)).look(CutList.at(b.on(1, 6, 6.5))).lookTo(CutList.at(b.on(0, 4, 5.0))).fov(0.20F, 0.24F).ease(CutList::linear).wipe(Sakuga.Wipe.HIKARI, 6, 0xFFE6C0);
        // 十一: 残心。足もとに、一輪だけ
        l.cut(18).from(l.me(0.9, 0.22, 2.7)).to(l.me(0.7, 0.20, 2.35)).look(l.me(0.1, 0.75, 0)).lookTo(l.me(0.1, 0.62, 0)).ease(CutList::linear).fov(-0.02F, -0.06F).roll(-2, 0);
        l.out(10);
        // 一人称: 足もとの砂 → 開く鏡 → 落ちる針 → 走る針 → 伸びる木 → 座る日 → 折る花 → 花ごしの日 → 砕けていく原 → 光の雨 → 落ちた一輪
        l.gaze(0, 5, () -> b.yuka(0, -b.far + 4, 0), 0.6F).gaze(HIRAKU - 2, 9, () -> b.kagami(ATSUME), 0.95F, 3, 0.1F).gaze(HARI - 2, 5, () -> b.on(0, 0, 1.5), 0.9F, -3, 0.2F).gaze(HARI + 10, 14, () -> b.yuka(-4, 3, 2), 0.8F).gaze(HARI + 30, 14, () -> b.on(-8, 3, 6), 0.85F, 3, 0)
            .gaze(YUUHI + 4, 14, () -> b.kagami(YUUHI + 30).add(0, -2, 0), 0.95F).gaze(ORU, 7, () -> b.yuka(0.35, -b.far + 1.3, 0.5), 0.85F, 3, 0).gaze(ORU + 16, 9, () -> b.kagami(YUUHI + 40).add(0, -4, 0), 0.9F).gaze(HAJIKU, 3, () -> b.on(0, 4, 2), 0.7F, -3, 0.25F)
            .gaze(HAJIKU + 8, 12, () -> b.on(0, 10, 3), 0.8F).gaze(HAJIKU + 28, 12, () -> b.on(2, 4, 8), 0.7F).gaze(OWARI - 14, 8, () -> b.yuka(0, -b.far + 1.4, 0), 0.5F).gaze(OWARI - 2, 10, null, 0);
        l.play();
    }
}
