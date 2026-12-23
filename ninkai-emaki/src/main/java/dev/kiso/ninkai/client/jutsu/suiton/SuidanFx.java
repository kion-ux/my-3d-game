package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 水弾。
 * 題: 震えながら飛ぶ水玉。当たると王冠になる。
 * 流れ: 口元で水がはじける(3) → 縮み伸びする玉が飛ぶ（尾に小玉を従える） → 王冠が立ち(4) 泡の爪にちぎれ(9) → 濡れ跡と水たまり(120)
 * 見せ場: 三人称=的の胸に立つ横向きの王冠。一人称=中央へ吸い込まれていく透きとおった玉と、的で開く王冠
 */
final class SuidanFx {
    private SuidanFx() {}

    static void register() {
        FxRegistry.register("suiton/suidan/spit", SuidanFx::spit);
        FxRegistry.registerEntity("suiton/suidan/ball", (JutsuProjectile e) -> new Ball(e));
        FxRegistry.register("suiton/suidan/splash", c -> Mizu.crown(c, c.pos, c.dir, c.scale, 4, Math.abs(c.dir.y) < 0.3));
    }

    /** 口からはじけ出る水の襟 */
    private static void spit(FxContext c) {
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        Vec3 from = c.pos.add(c.dir.scale(fp ? 0.55 : 0.15)).add(0, fp ? -0.24 : 0, 0);
        FxStyle collar = Mizu.claws(3, 0.03F), sheet = Mizu.body(2, 0.8F, 0.02F, -0.12F);
        float k0 = (fp ? 0.55F : 1) * c.scale;
        c.draw(8, (d, t, age) -> {
            float k = CoreCurve.out((age + 0.7F) / 4F), er = CoreCurve.smooth((age - 2.5F) / 5F);
            d.at(from).standOn(c.dir).lathe(sheet.erode(0.1F + 0.9F * er), 18, 3, (u, v, o) -> o.set(k0 * (0.05F + 0.20F * k * v), k0 * (0.34F * k * v), 1, 0.8F + 0.6F * v));
            d.at(from).standOn(c.dir).rotY(age * 9).lathe(collar.erode(0.05F + 0.95F * er), 24, 4, (u, v, o) -> o.set(k0 * (0.23F + 0.34F * v) * k, k0 * (0.30F + 0.20F * v - 0.22F * v * v) * k, 1, 1));
        });
        Mizu.drops(c, 0.045F).at(from).dir(c.dir, 34).speed(0.22F, 0.55F).drag(0.92F).life(8, 15).burst(fp ? 9 : 16);
        Mizu.haze(c, 0.24F).at(from.add(c.dir.scale(0.3))).dir(c.dir, 30).speed(0.03F, 0.12F).burst(fp ? 1 : 3);
    }

    private static final class Ball extends BodyFx<JutsuProjectile> {
        private final FxStyle water = Mizu.body(1.6F, 1.1F, 0.012F, -0.05F).alpha(0.34F).heat(1.25F), rim = Mizu.lines(2, 1, 0.02F, -0.06F).calm(0.55F).heat(0.52F).fresnel(1, 0.36F).alpha(0.95F), film = Mizu.lines(1, 0.8F, 0.02F, -0.09F).heat(1.45F).erode(0.66F).alpha(0.9F);
        private final FxStyle glint = Mizu.glint(), tail = Mizu.lines(1.2F, 0.6F, -0.12F, 0).heat(1.3F).edge(0.02F, 0.30F).erode(0.18F);
        private final Vec3[] trail = new Vec3[9];
        private final float seed = (e.seed() & 255) * 0.0246F;

        Ball(JutsuProjectile e) {
            super(e);
        }

        @Override
        protected void update() {
            System.arraycopy(trail, 0, trail, 1, trail.length - 1);
            trail[0] = e.position();
            Mizu.drops(c, 0.030F).at(e.position()).sphere(0.22F).outward().speed(0.01F, 0.05F).inherit(e.velocity().scale(0.45)).gravity(0.03F).life(7, 14).burst(2);
            if (age % 3 == 1) Mizu.beads(c, 0.05F).at(e.position()).sphere(0.18F).speed(0, 0.03F).inherit(e.velocity().scale(0.55)).life(8, 14).sizeCurve(Curve.SHRINK).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, r = 0.36F * e.fxScale() * CoreCurve.back((a + 1.2F) / 4F), wob = 0.10F + 0.20F * (float) Math.exp(-a * 0.10F);
            Vec3 at = e.at(partial), v = e.velocity();
            // 撃った本人の目の前では小さく。的を隠さない
            r *= Mth.clamp((float) at.distanceTo(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) / 3.2F - 0.12F, 0.18F, 1);
            Vec3 way = v.lengthSqr() < 1.0E-5 ? c.dir : v.normalize();
            // 後ろへ伸びてちぎれる水の尾と、遅れて付いてくる小玉
            if (trail[2] != null) {
                FxPath p = new FxPath().add(at, r * 0.72F);
                for (int i = 1; i < 5 && trail[i] != null; i++) p.add(trail[i].lerp(trail[i - 1], partial), r * (0.62F - 0.13F * i));
                d.ribbon(tail, p);
                for (int i = 0; i < 2; i++) {
                    if (trail[4 + i * 2] == null) break;
                    Vec3 q = trail[3 + i * 2].lerp(trail[2 + i * 2], partial).add(0, Mth.sin(a * 0.8F + i * 2) * 0.05, 0);
                    blob(d, q, way, r * (0.38F - 0.13F * i), a + i * 3, seed + i, 0.16F);
                }
            }
            blob(d, at, way, r, a, seed, wob);
            d.billboard(glint, at, r * 1.05F, 0);
        }

        private void blob(FxDraw d, Vec3 at, Vec3 way, float r, float a, float seed, float wob) {
            for (int k = 0; k < 3; k++) {
                float q = k == 0 ? 0.98F : k == 1 ? 1.02F : 1.0F;
                d.at(at).standOn(way).rotY(a * (k == 2 ? -7 : 5)).lathe(k == 0 ? water : k == 1 ? rim : film, 20, 12, (u, v, o) -> {
                    float an = (v - 0.5F) * Mth.PI, ax = Mth.sin(an), g = r * q * Mizu.jelly(ax, u * Mth.TWO_PI, a, seed, wob);
                    // 前は風に押されて平たく、後ろは雫のように尖る
                    float y = ax * (ax > 0 ? 0.88F : 1.16F + 0.25F * ax * ax);
                    o.set(Mth.cos(an) * g * (ax < 0 ? 1 - 0.16F * ax * ax : 1), y * g, 1, 0.75F + 0.35F * v);
                });
            }
        }
    }
}
