package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・火燕の見た目。
 * 題: 燕返し。鎌の形の翼と深い二股の尾だけで「燕」と分かる切り絵を、炎で染める。
 * 流れ: 口元の火の渦から一羽ずつ飛び出す → 羽ばたいて左右と上へ大きく散る → 身を傾けて一斉に翻る → 翼を畳んで刺さる → 羽の形の火の粉がひらひら落ちる。
 * 見せ場: 散った5羽が翻った瞬間、二股の尾の筋が空に大きな花火の骨のような弧を描いて残る1枚。
 */
final class HitsubameFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 羽: 影は茜、縁は朱、腹と前縁は山吹から白 */
    private static final FxRamp WING = FxRamp.stops(0F, 0x4A0610, 0.20F, 0x9C1412, 0.40F, 0xE43C12, 0.60F, 0xFF7E22, 0.78F, 0xFFC24A, 0.92F, 0xFFF0B0, 1F, 0xFFFFF4);
    private static final int KEEP = 16;

    private HitsubameFx() {}

    static void register() {
        FxRegistry.registerEntity("katon/hitsubame/swallow", (JutsuProjectile e) -> new Swallow(e));
        FxRegistry.register("katon/hitsubame/breath", HitsubameFx::breath);
        FxRegistry.register("katon/hitsubame/burst", HitsubameFx::burst);
    }

    private static final class Swallow extends BodyFx<JutsuProjectile> {
        private final FxModel bird = new FxModel("jutsu/tsubame");
        private final FxStyle skin = bird.skin(WING).flow("flame", 0.55F).uvB(1.4F, 1.4F).scrollB(0, -0.05F).glow(0.32F).bloom(0.7F);
        private final FxStyle streak = Homura.fire(WING, 0.28F, 2.2F, 0.05F).calm(0.78F).edge(0.22F, 0.05F).heat(0.92F).bloom(0.45F), wisp = FxStyle.strip().ramp(Homura.SPARKS).heat(0.72F).glow(0.5F).bloom(0.5F).soft(0);
        private final Vec3[][] tail = new Vec3[2][KEEP], wing = new Vec3[2][KEEP];
        private final FxPath path = new FxPath();
        private int count;
        private float bank, bankO;
        private Vec3 dir, dirO;

        Swallow(JutsuProjectile e) {
            super(e);
            dir = dirO = e.velocity().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : e.velocity().normalize();
            bird.play("flap", 1.25F);
        }

        /** 口元では火の粉ほど小さく、飛び出しながら育つ */
        private static float size(float t) {
            return 0.10F + 0.92F * CoreCurve.back(t / 6F);
        }

        @Override
        protected void update() {
            dirO = dir;
            bankO = bank;
            Vec3 v = e.velocity();
            if (v.lengthSqr() > 1e-6) dir = dir.lerp(v.normalize(), 0.75).normalize();
            // 曲がる側へ深く傾く
            double yaw = dirO.x * dir.z - dirO.z * dir.x;
            bank += (Mth.clamp((float) (yaw * 460), -82, 82) - bank) * 0.38F;
            if (age == 13) bird.play("dive");
            Vec3 at = e.position(), right = right(dir, bank);
            float s = size(age);
            for (int k = 0; k < 2; k++) {
                System.arraycopy(tail[k], 0, tail[k], 1, KEEP - 1);
                System.arraycopy(wing[k], 0, wing[k], 1, KEEP - 1);
                int sg = k == 0 ? 1 : -1;
                tail[k][0] = at.add(dir.scale(-1.30 * s)).add(right.scale(0.35 * s * sg));
                wing[k][0] = at.add(dir.scale(-0.20 * s)).add(right.scale(1.18 * s * sg));
            }
            count = Math.min(KEEP, count + 1);
            if (age > 2 && age % 2 == 0) {
                c.emit("feather").ramp(WING).glow(0.3F).bloom(0.5F).heat(0.9F).at(tail[age / 2 % 2][0]).sphere(0.10F).speed(0.01F, 0.05F).inherit(dir.scale(0.12)).gravity(0.004F).drag(0.93F).turbulence(0.006F, 0.6F).life(14, 26).size(0.08F, 0.15F).sizeCurve(Curve.SHRINK)
                    .heat(Curve.of(0, 1.15F, 1, 0.35F)).playSpeed().randomStart().spin(-6, 6).burst(1);
            }
            if (age > 1) c.emit(FxStyle.glow()).ramp(Homura.SPARKS).glow(1).heat(0.9F).bloom(0.7F).at(at).sphere(0.4F * s).speed(0.01F, 0.04F).lift(0.01F).drag(0.95F).life(8, 18).size(0.025F, 0.05F).sizeCurve(Curve.SHRINK).burst(1);
        }

        private static Vec3 right(Vec3 f, float bank) {
            Vec3 r = Math.abs(f.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(-f.z, 0, f.x).normalize(), u = r.cross(f);
            float a = bank * Mth.DEG_TO_RAD;
            return r.scale(Mth.cos(a)).add(u.scale(-Mth.sin(a)));
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), s = size(t);
            Vec3 at = e.at(partial), f = dirO.lerp(dir, partial).normalize();
            float b = Mth.lerp(partial, bankO, bank);
            for (int k = 0; k < 2; k++) {
                Vec3 r = right(f, b);
                int sg = k == 0 ? 1 : -1;
                ribbon(d, streak, tail[k], at.add(f.scale(-1.18 * s)).add(r.scale(0.33 * s * sg)), 0.085F * s, t + k * 3, 0.09F, KEEP);
                ribbon(d, wisp, wing[k], at.add(f.scale(-0.15 * s)).add(r.scale(1.12 * s * sg)), 0.030F * s, t, 0, 7);
            }
            bird.draw(d.at(at).face(f).rotZ(b), 0.92F * s, skin);
            d.light(at, 4.5F, 0xFF7A2A, 1.2F);
        }

        /** 二股の尾から伸びる炎の筋。先へ行くほどゆらいで細る */
        private void ribbon(FxDraw d, FxStyle st, Vec3[] h, Vec3 now, float w, float t, float sway, int keep) {
            path.clear();
            int n = Math.min(count, keep);
            for (int i = n - 1; i >= 1; i--) {
                float k = i / (float) (n - 1), o = sway * i / keep * 2.4F;
                path.add(h[i].x + Mth.sin(t * 0.5F + i * 0.9F) * o, h[i].y + 0.02 * i + Mth.cos(t * 0.4F + i * 0.8F) * o, h[i].z + Mth.sin(t * 0.45F + i * 1.1F) * o, w * (float) Math.pow(1 - k, 1.1) * Math.min(1, 0.45F + i * 0.3F), 1 - k * k);
            }
            path.add(now.x, now.y, now.z, w * 0.25F, 1);
            if (path.size() > 1) d.ribbon(st, path);
        }
    }

    // ------------------------------------------------------------ 口元の火の渦

    private static void breath(FxContext c) {
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        Vec3 f = c.dir.normalize(), o = c.pos.add(f.scale(fp ? 0.55 : 0.12)).add(0, fp ? -0.34 : 0, 0);
        float s = fp ? 0.42F : 1;
        FxStyle ring = Homura.fire(WING, 3, 0.8F, 0.08F).edge(0, 0.25F).heat(1.1F), tongue = Homura.fire(WING, 1.2F, 0.5F, 0.06F).calm(0.62F);
        c.draw(10, (d, t, age) -> {
            float open = CoreCurve.back(age / 3F), gone = CoreCurve.smooth((t - 0.45F) / 0.55F), r = 0.15F * s * open;
            d.at(o).standOn(f);
            d.lathe(ring.erode(0.1F + 0.88F * gone), 16, 5, (u, v, m) -> {
                float l = 1 + 0.18F * Mth.sin(u * 4 * Mth.TWO_PI + age * 1.2F);
                m.set(r * (0.45F + 1.5F * v) * l, 0.42F * s * v * open, 1, 1.35F - 0.75F * v);
            });
            // 巣から羽が立つように開く小さな火の舌
            for (int i = 0; i < 6; i++) d.push().rotY(i * 60 + age * 9).move(0, 0.16F * s, r * 0.9F).petal(tongue.heat(1.15F - 0.4F * t), 0.36F * s * open, 0.11F * s, 62, -60 - 40 * t, 0.3F, 0.4F, gone).pop();
            d.light(o, 5, 0xFF8A34, 1.8F * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(o).dir(f, 40).speed(0.15F, 0.5F).drag(0.92F).gravity(0.01F).life(8, 18).size(0.02F * (fp ? 0.6F : 1), 0.045F * (fp ? 0.6F : 1)).sizeCurve(Curve.SHRINK).streak(1.2F).burst(16);
    }

    // ------------------------------------------------------------ 刺さって羽が散る

    private static void burst(FxContext c) {
        Vec3 f = c.dir.lengthSqr() < 1e-6 ? UP : c.dir.normalize(), at = c.pos;
        FxStyle plume = Homura.fire(WING, 1.1F, 0.6F, 0.05F).calm(0.62F), flash = FxStyle.flare().ramp(Homura.SPARKS).heat(1).bloom(0.8F).soft(0);
        float z = c.rand(0, 360);
        c.draw(15, (d, t, age) -> {
            float open = 1.35F * CoreCurve.back(age / 3.5F), gone = CoreCurve.smooth((t - 0.35F) / 0.65F);
            // 二枚の翼が左右へ振り抜ける形。中央の羽は短く、両端は長い
            d.at(at).standOn(f.scale(-1).add(0, 0.5, 0).normalize()).rotY(z);
            for (int i = 0; i < 10; i++) {
                float q = (i % 5) / 4F, side = i < 5 ? 0 : 180, l = (0.55F + 0.85F * q) * open;
                d.push().rotY(side + (q - 0.5F) * 74).petal(plume.heat(1.25F - 0.55F * t), l, l * 0.24F, 34 - 20 * q, -46 - 30 * t, 0.3F, 0.4F, gone).pop();
            }
            if (age < 2.5F) d.billboard(flash.alpha(1 - age / 2.5F), at, 0.8F + age * 0.15F, z);
            d.light(at, 6, 0xFF8234, 2.2F * (1 - t));
        });
        c.emit("feather").ramp(WING).glow(0.3F).bloom(0.5F).at(at).sphere(0.25F).dir(UP, 85).speed(0.08F, 0.26F).drag(0.88F).gravity(0.006F).turbulence(0.010F, 0.5F).life(26, 48).size(0.13F, 0.24F).sizeCurve(Curve.of(0, 0.6F, 0.15F, 1, 0.7F, 0.9F, 1, 0))
            .heat(Curve.of(0, 1.2F, 0.5F, 0.8F, 1, 0.3F)).playSpeed().randomStart().spin(-8, 8).burst(12);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(at).sphere(0.15F).upward(90).speed(0.2F, 0.55F).drag(0.92F).gravity(0.025F).life(8, 18).size(0.025F, 0.05F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(10);
        c.emit("smoke_poof_small").ramp(FxRamp.DARK_SMOKE).matte().soft(0.3F).at(at).sphere(0.2F).upward(40).speed(0.03F, 0.08F).drag(0.92F).life(12, 20).size(0.22F, 0.36F).alpha(0.6F, Curve.PUFF).after(3).burst(2);
        FxScreen.shake(0.14F, 4, at, 9);
    }
}
