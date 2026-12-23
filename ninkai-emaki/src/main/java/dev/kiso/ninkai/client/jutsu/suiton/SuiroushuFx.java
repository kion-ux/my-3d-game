package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 水牢珠。
 * 題: 水神の珠。二筋の流れを巻いた大きな水の珠と、術者の手からそれを繋ぐ撚り水。
 * 流れ: 足元から水が椀のように立ち、泡の爪を立てて頭上で閉じる(9) → 珠が震えて締まり、浮く → 中を泡が昇り、相手が回る → 手を離すと珠が潰れて落ち、王冠と輪の波(14) → 水浸し
 * 見せ場: 三人称=掌から伸びる撚り水の先で、珠に沈んだ相手。一人称=右下の手から中央の珠へ水が走り、中の相手が揺らいで見える
 */
final class SuiroushuFx {
    private SuiroushuFx() {}

    static void register() {
        FxRegistry.registerEntity("suiton/suiroushu/orb", (JutsuZone e) -> new Orb(e));
        FxRegistry.register("suiton/suiroushu/fall", SuiroushuFx::fall);
    }

    private static final class Orb extends BodyFx<JutsuZone> {
        private final FxStyle water = Mizu.body(1.0F, 0.45F, 0.010F, -0.016F).alpha(0.13F).heat(1.25F).soft(0.3F), rim = Mizu.lines(2, 0.5F, 0.016F, -0.02F).calm(0.45F).heat(0.60F).fresnel(1, 0.46F).soft(0.2F), film = Mizu.lines(1, 0.34F, -0.014F, 0.006F).heat(1.35F).erode(0.56F).alpha(0.85F).soft(0.2F);
        private final FxStyle lip = Mizu.claws(8, 0.02F), stream = Mizu.lines(2.2F, 0.75F, -0.055F, 0).heat(1.22F).edge(0.12F, 0.06F), spray = Mizu.claws(9, -0.045F).edge(0.10F, 0);
        private final FxStyle rope = Mizu.lines(3.2F, 1, -0.14F, 0.02F).heat(1.2F), hose = Mizu.body(3, 1, -0.10F, 0).alpha(0.40F), glint = Mizu.glint();
        private static final String[] HANDS = {"hand_r", "hand_l"};
        private final FxPose hand = new FxPose();
        private final float seed = (e.seed() & 255) * 0.0246F, r = e.fxScale();
        private Vec3 from;

        Orb(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "suiton.suiroushu.loop", 1.1F, () -> !e.ending()).fade(8, 5);
        }

        @Override
        protected void update() {
            Vec3 at = e.position();
            LivingEntity in = c.level.getEntity((int) e.fxParam()) instanceof LivingEntity l ? l : null;
            if (age == 0) {
                double y = Targets.groundY(c.level, at.x, at.y, at.z, 1, 4);
                Vec3 foot = Double.isNaN(y) ? at.subtract(0, r * 0.7, 0) : new Vec3(at.x, y, at.z);
                Mizu.drops(c, 0.06F).at(foot.add(0, 0.1, 0)).ring(r * 0.95F, 0.2F).upward(26).speed(0.14F, 0.38F).burst(34);
                Mizu.haze(c, 0.7F).at(foot.add(0, 0.3, 0)).ring(r, 0.3F).outward().speed(0.04F, 0.10F).burst(6);
                Mizu.ripple(c, foot, r * 2.1F, 0, 22);
                Mizu.ripple(c, foot, r * 1.7F, 7, 20);
                Mizu.wet(c, foot, Mizu.UP, r * 1.3F, 220);
            }
            if (e.ending()) return;
            if (age == 9) {
                // 頭上で閉じる
                Mizu.drops(c, 0.05F).at(at.add(0, r, 0)).sphere(0.3F).upward(55).speed(0.12F, 0.32F).burst(18);
                FxScreen.shake(0.16F, 6, at, 12);
            }
            if (in != null && in == Minecraft.getInstance().getCameraEntity()) {
                FxScreen.wave(0.5F, 3, 6);
                FxScreen.vignette(0x0C2350, 0.6F, 3, 8);
            }
            if (age > 4) {
                c.emit("water_bubble").ramp(Mizu.SHIZUKU).glow(0.05F).bloom(0).lit(0.3F).at(at.subtract(0, r * 0.35, 0)).sphere(r * 0.62F).upward(12).speed(0.025F, 0.07F).gravity(-0.0015F).turbulence(0.006F, 0.6F).life(12, 24).size(0.035F, 0.11F).alpha(0.9F, Curve.HOLD_FADE).burst(2);
                if (in != null && age % 9 < 3) c.emit("water_bubble").ramp(Mizu.SHIZUKU).glow(0.08F).bloom(0).at(in.getEyePosition().add(in.getLookAngle().scale(0.3))).sphere(0.08F).upward(14).speed(0.05F, 0.09F).life(10, 18).size(0.05F, 0.10F).burst(2);
            }
            // 珠の底から滴る水と、真下の波紋
            if (age % 3 == 0) Mizu.beads(c, 0.055F).at(at.subtract(0, r * 0.92, 0)).ring(r * 0.35F, 0.8F).speed(0, 0.02F).burst(1);
            if (age % 12 == 5) {
                double y = Targets.groundY(c.level, at.x, at.y, at.z, 0, 8);
                if (!Double.isNaN(y)) Mizu.ripple(c, new Vec3(at.x + c.rand(-0.4F, 0.4F), y, at.z + c.rand(-0.4F, 0.4F)), 0.9F, 0, 18);
            }
            if (from != null && age % 2 == 0) Mizu.drops(c, 0.035F).at(from.lerp(at, c.rand(0.15F, 0.8F))).sphere(0.12F).outward().speed(0.03F, 0.10F).burst(2);
        }

        /** 珠の表面。cover=足元からどこまで水が覆ったか */
        private void shell(FxDraw d, FxStyle s, Vec3 at, float size, float cover, float a, float fall, float spin, float dim) {
            d.at(at).rotY(spin).lathe(s, 34, 18, (u, v, o) -> {
                float an = (v * cover - 0.5F) * Mth.PI, ax = Mth.sin(an), wob = 0.028F + 0.10F * (float) Math.exp(-Math.max(0, a - 8) * 0.22F), g = size * Mizu.jelly(ax, u * Mth.TWO_PI, a * 0.62F, seed, wob);
                // 潰れる時は上から崩れて裾が広がる
                float slump = fall * (0.5F + 0.5F * ax);
                o.set(Mth.cos(an) * g * (1 + 0.55F * fall * (1 - ax) * 0.5F), ax * g * (1 - 0.75F * slump), 1, dim * (0.62F + 0.62F * v * cover));
                o.du = 0.10F * Mth.sin(v * 7 + a * 0.11F);
                o.erode = Mth.clamp(fall * 1.5F * (0.35F + 0.65F * v), 0, 1);
            });
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, f = e.fade(partial), t = f * 16, cover = Math.min(1, CoreCurve.out((a + 1) / 11F) * 1.02F), fall = CoreCurve.in(f * 1.5F), gone = CoreCurve.smooth(f * 1.6F);
            float pulse = 1 + 0.10F * (float) Math.exp(-Math.max(0, a - 9) * 0.35F) * Mth.sin(Math.max(0, a - 9) * 1.1F), size = r * pulse * (0.80F + 0.20F * CoreCurve.out(a / 8F));
            Vec3 at = e.at(partial).subtract(0, Math.min(6, 0.045 * t * t), 0);
            shell(d, water, at, size, cover, a, fall, a * 1.6F, 1);
            shell(d, film, at, size * 0.99F, cover, a, fall, -a * 2.3F, 1);
            shell(d, rim, at, size * 1.01F, cover, a, fall, a * 1.1F, 1);
            if (cover < 0.985F) {
                // 閉じていく口に立つ泡の爪
                float edge = (cover - 0.5F) * Mth.PI, cr = Mth.cos(edge) * size, cy = Mth.sin(edge) * size, tall = 0.75F * r * (1 - cover * 0.35F);
                d.at(at).rotY(a * 5).lathe(lip.uvA(Math.max(3, Math.round(cr * 7 / tall)), 0.985F), 40, 5, (u, v, o) -> o.set(Math.max(0.02F, cr + 0.02F + tall * (0.16F * v - 0.42F * v * v)), cy + tall * (-0.06F + 0.80F * v - 0.20F * v * v), 1, 1));
            }
            // 珠を巻いて走る二筋の流れ。泡の縁を従える
            float show = CoreCurve.out((a - 5) / 9F);
            if (show > 0.02F && gone < 1) {
                for (int i = 0; i < 2; i++) {
                    float tiltX = i == 0 ? 24 : -31, tiltZ = i == 0 ? 14 : 27, dir = i == 0 ? 1 : -1, arc = (i == 0 ? 5.2F : 4.4F) * show, wd = r * (i == 0 ? 0.17F : 0.12F);
                    for (int k = 0; k < 2; k++) {
                        boolean foam = k == 1;
                        d.at(at).rotZ(tiltZ).rotX(tiltX).cloth((foam ? spray : stream).erode(gone), 40, 3, (u, v, o) -> {
                            float an = dir * (a * 0.16F - u * arc), tip = Mth.sin(Mth.PI * Mth.clamp(0.05F + 0.90F * u, 0, 1)), q = size * (1.10F + 0.045F * Mth.sin(u * 14 - a * 0.5F)) + (foam ? wd * (0.55F + 1.5F * v) : 0), y = foam ? wd * (0.6F + 1.6F * v - 1.2F * v * v) * tip : (v - 0.5F) * 2 * wd * tip;
                            o.set(Mth.sin(an) * (q + (foam ? 0 : wd * 0.35F * (1 - Math.abs(2 * v - 1)))), y, Mth.cos(an) * q);
                            o.heat = foam ? 1 : 0.72F + 0.45F * v;
                        });
                    }
                }
                d.billboard(glint.alpha((1 - gone) * show), at, size * 1.02F, 0);
            }
            rope(d, partial, a, at, size, gone);
        }

        /** 手と珠を繋ぐ撚り水。二本が互いに巻きつきながら珠へ流れ込む */
        private void rope(FxDraw d, float partial, float a, Vec3 at, float size, float gone) {
            LivingEntity who = e.owner();
            if (who == null || gone >= 1) return;
            if (FxAnchor.firstPerson(who)) {
                Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
                from = cam.getPosition().add(new Vec3(cam.getLookVector()).scale(0.85)).add(new Vec3(cam.getLeftVector()).scale(-0.30)).add(new Vec3(cam.getUpVector()).scale(-0.36));
            } else {
                // 構えで前に出ている方の手から
                Vec3 look = who.getViewVector(partial), best = null;
                for (String b : HANDS) {
                    if (!c.bone(b).resolve(partial, hand) || hand.view) continue;
                    if (best == null || hand.pos().subtract(best).dot(look) > 0) best = hand.pos();
                }
                from = best != null ? best.add(look.scale(0.12)) : who.getEyePosition(partial).subtract(0, 0.4, 0);
            }
            Vec3 way = at.subtract(from);
            double len = way.length() - size * 0.9;
            if (len < 0.3) return;
            way = way.normalize();
            Vec3 s = way.cross(Mizu.UP).normalize(), n = s.cross(way);
            // 放した後は手元から切れて、珠へ吸い込まれる
            float reach = CoreCurve.out((a + 0.5F) / 5F), cut = gone;
            int m = 26;
            for (int k = 0; k < 3; k++) {
                FxPath p = new FxPath();
                for (int i = 0; i <= m; i++) {
                    float q = Mth.lerp(i / (float) m, cut, reach), hill = Mth.sin(q * Mth.PI), an = q * 13 - a * 0.42F + k * Mth.PI, w = k == 2 ? 0 : 0.055F + 0.17F * q * q;
                    double sway = hill * (0.16 * Mth.sin(a * 0.13F + q * 4)), sag = hill * (0.10 * len * 0.12 + 0.10 * Mth.sin(a * 0.17F - q * 5)), l = len * q;
                    p.add(from.x + way.x * l + s.x * (Mth.cos(an) * w + sway) + n.x * (Mth.sin(an) * w - sag), from.y + way.y * l + s.y * (Mth.cos(an) * w + sway) + n.y * (Mth.sin(an) * w - sag), from.z + way.z * l + s.z * (Mth.cos(an) * w + sway) + n.z * (Mth.sin(an) * w - sag),
                        k == 2 ? 0.045F + 0.20F * q * q + 0.35F * (float) Math.pow(q, 9) : 0.028F + 0.062F * q, 1);
                }
                d.tube(k == 2 ? hose : rope, p, k == 2 ? 9 : 6);
            }
        }
    }

    /** 珠が落ちて潰れる: 大きな王冠と、輪になって走る小さな波 */
    private static void fall(FxContext c) {
        float r = c.scale;
        Mizu.crown(c, c.pos, Mizu.UP, r * 1.05F, 7, false);
        FxGround g = c.ground(r * 4);
        FxStyle claw = Mizu.claws(1, 0.006F), back = Mizu.body(1, 0.7F, 0.004F, -0.05F).alpha(0.66F);
        float yaw = c.rand(0, 6.28F);
        c.draw(1, 20, (d, t, age) -> {
            float k = r * (0.7F + 2.3F * CoreCurve.out((age + 1) / 15F)), h = r * 0.62F * CoreCurve.out((age + 1) / 3F) * (1 - CoreCurve.smooth((age - 4) / 15F)), er = CoreCurve.smooth((t - 0.45F) / 0.55F);
            int n = Math.max(6, Math.round(k * 5.2F / Math.max(0.3F, h)));
            for (int layer = 0; layer < 2; layer++) {
                boolean foam = layer == 1;
                d.at(c.pos).cloth((foam ? claw.uvA(Math.min(n, 30), 0.985F) : back.uvA(5, 0.7F)).erode(er), 56, 4, (u, v, o) -> {
                    float an = u * Mth.TWO_PI + yaw, lump = 0.80F + 0.20F * Mth.sin(u * 5 * Mth.TWO_PI + yaw * 3), q = foam ? k + h * (0.10F + 0.9F * v * v) : k - r * 0.95F * (1 - v) + h * 0.10F * v, y = foam ? h * lump * (0.62F + 0.62F * v - 0.42F * v * v) : h * lump * 0.68F * v * v;
                    double x = Mth.sin(an) * q, z = Mth.cos(an) * q;
                    o.set((float) x, (float) (g.height(c.pos.x + x, c.pos.z + z) - c.pos.y) + 0.03F + y, (float) z);
                    o.heat = foam ? 1 : 0.65F + 0.6F * v;
                    if (!foam) o.erode = (1 - v) * 0.7F;
                });
            }
        });
        Mizu.drops(c, 0.06F).at(c.pos.add(0, 0.3, 0)).ring(r * 0.8F, 0.4F).outward().speed(0.14F, 0.36F).lift(0.20F).burst(40);
        Mizu.haze(c, 0.9F).at(c.pos.add(0, 0.4, 0)).ring(r, 0.4F).outward().speed(0.06F, 0.14F).burst(8);
        FxScreen.shake(0.32F, 10, c.pos, 14);
    }
}
