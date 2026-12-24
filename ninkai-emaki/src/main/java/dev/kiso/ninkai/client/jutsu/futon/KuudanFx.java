package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・空弾の見た目。
 * 題: 空気砲の渦輪。景色を曲げる玉が、内へ巻き込む三つの輪を後ろに連ねて飛ぶ。
 * 流れ: 掌で輪が一つに締まる(2) → 三つの輪が開きながら抜ける(6) → 着弾で一筆の円相が開き、背中へ風が抜ける(8) → 草が円く伏せ、ゆっくり起き直る(46)
 * 見せ場: 三人称=的の足元に開いた、草の円い伏せ跡と正面の円相。一人称=照準の先へ窄まっていく三つの輪
 */
final class KuudanFx {
    /** 円相の墨。縁だけ青墨が滲み、胴は胡粉の白 */
    private static final FxRamp GOFUN = FxRamp.stops(0F, 0x2C3842, 0.22F, 0x66767F, 0.42F, 0xB4C0C2, 0.66F, 0xF2F3EC, 1F, 0xFFFFFF);

    private KuudanFx() {}

    static void register() {
        FxRegistry.register("futon/kuudan/push", KuudanFx::push);
        FxRegistry.registerEntity("futon/kuudan/ball", (JutsuProjectile e) -> new Ball(e));
        FxRegistry.register("futon/kuudan/hit", KuudanFx::hit);
    }

    private static FxStyle lens() {
        return FxStyle.tile("noise", "noise").uvA(1, 0.6F).scrollA(0.02F, -0.03F).uvB(1.4F, 1).ramp(Kaze.AIR).heat(1.2F).glow(0).bloom(0).alpha(0.16F).refract().soft(0.1F);
    }

    /** 掌の前で空気が輪になって締まり、弾ける */
    private static void push(FxContext c) {
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        float s = fp ? 0.5F : 1;
        Vec3 f = c.dir.normalize(), o = c.pos.add(f.scale(fp ? 0.55 : 0.18)).add(0, fp ? -0.12 : 0, 0);
        FxStyle ring = Kaze.ring(Kaze.AIR, 3, 0.12F), cuff = Kaze.brush(Kaze.AIR, 3, 0.8F, 0.05F).edge(0, 0.40F);
        c.draw(9, (d, t, age) -> {
            float open = CoreCurve.out(age / 6F), er = CoreCurve.smooth((age - 2) / 7F);
            d.at(o).standOn(f);
            Kaze.torus(d, ring.erode(0.12F + 0.88F * er), s * (0.12F + 0.52F * open), s * 0.075F * (1 - 0.5F * open), 24, 0.18F, age);
            // 掌から袖のように開く空気の襟
            d.at(o).standOn(f).rotY(age * 16).lathe(cuff.alpha(0.5F).erode(0.55F + 0.45F * er), 20, 4, (u, v, m) -> m.set(s * (0.07F + (0.12F + 0.42F * open) * v * v), s * (0.55F * v * (0.4F + 0.6F * open)), 1, 0.9F + 0.2F * v));
        });
        c.draw(6, (d, t, age) -> d.warpRing(o.add(f.scale(0.2)), 1.5F * s, t, 0.3F, 0.8F * (1 - t)));
        if (!fp) {
            Vec3 foot = c.entity() != null ? c.entity().position() : c.pos.subtract(0, 1.2, 0);
            Kaze.dust(c, c.dustRamp(foot), 0.62F).alpha(0.40F, Curve.HOLD_FADE).at(foot.add(0, 0.16, 0).subtract(f.scale(0.3))).dir(f.scale(-1).add(0, 0.12, 0), 30).speed(0.08F, 0.20F).burst(3);
        }
    }

    private static final class Ball extends BodyFx<JutsuProjectile> {
        private final FxStyle lens = lens(), film = Kaze.ring(Kaze.AIR, 1, -0.10F).uvA(2, 1).erode(0.60F).fresnel(1, 0.30F).alpha(0.75F), ring = Kaze.ring(Kaze.AIR, 3, 0.16F), core = Kaze.ring(GOFUN, 2, 0.2F);
        private final FxStyle wake = Kaze.brush(Kaze.AIR, 0.7F, 0.6F, -0.10F).edge(0.28F, 0.22F).erode(0.58F).heat(0.8F);
        private Vec3 start;

        Ball(JutsuProjectile e) {
            super(e);
            start = e.position();
        }

        @Override
        protected void update() {
            Vec3 at = e.position(), v = e.velocity();
            // 足元の草と塵が、通り過ぎてから吸われて立つ
            double y = Targets.groundY(c.level, at.x, at.y, at.z, 1, 3);
            if (!Double.isNaN(y) && at.y - y < 2.2 && age > 1) {
                Vec3 g = new Vec3(at.x, y + 0.05, at.z);
                FxRamp gr = Kaze.grass(c, g);
                c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.12, 0)).ring(0.3F, 0.5F).upward(20).speed(0.03F, 0.08F).inherit(v.scale(0.14)).drag(0.88F).life(10, 17).size(0.16F, 0.30F).burst(1);
                if (gr != null) c.emit("leaf_2").ramp(gr).matte().at(g.add(0, 0.1, 0)).ring(0.35F, 0.6F).upward(30).speed(0.06F, 0.16F).inherit(v.scale(0.22)).gravity(0.012F).drag(0.92F).life(16, 28).size(0.05F, 0.09F).tumble().randomStart().burst(2);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, grow = CoreCurve.back((a + 0.8F) / 4F);
            Vec3 at = e.at(partial), way = e.heading(partial), cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            // 目の前では小さく。的を隠さない
            float near = Mth.clamp((float) at.distanceTo(cam) / 4F, 0.25F, 1), r = 0.34F * grow * near;
            float flown = (float) at.distanceTo(start);
            d.at(at).standOn(way).rotY(a * 21).scale(1, 0.80F, 1).sphere(lens, r * 1.12F);
            d.at(at).standOn(way).rotY(-a * 30).scale(1, 0.80F, 1).sphere(film, r * 1.16F);
            // 三つの輪。後ろほど大きく、ほどけている
            for (int i = 0; i < 3; i++) {
                float back = 0.12F + i * (0.74F + 0.08F * i);
                if (flown < back) continue;
                float w = r * (1.26F + 0.50F * i) * (1 + 0.06F * Mth.sin(a * 1.7F - i * 1.4F));
                d.at(at.subtract(way.scale(back))).standOn(way).rotY(a * (i % 2 == 0 ? 14 : -11) + i * 60);
                Kaze.torus(d, (i == 0 ? core : ring).erode(0.02F + 0.13F * i), w, r * (0.30F - 0.050F * i), 28, 0.10F + 0.07F * i, a + i * 3);
            }
            float tail = Math.min(3.0F, flown);
            if (tail > 0.6F) d.at(at).face(way.scale(-1)).rotZ(a * 25).cone(wake, r * 0.8F, r * 1.5F, tail);
        }
    }

    private static void hit(FxContext c) {
        Vec3 f = c.dir.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.dir.normalize(), at = c.pos;
        float s = c.scale, turn = c.rand(0, 360);
        FxStyle enso = Kaze.brush(GOFUN, 1.6F, 1, 0).heat(2.5F).edge(0.02F, 0.16F).lit(0.25F).soft(0).bias(0.5F);
        FxStyle ring = Kaze.ring(Kaze.AIR, 5, 0.14F), jet = Kaze.brush(Kaze.AIR, 1.2F, 2.4F, 0).uvA(2.4F, 1.0F).scrollA(0, -0.16F).edge(0, 0.42F);
        FxStyle ball = lens();
        // 正面: 一筆の円相
        c.draw(15, (d, t, age) -> {
            float k = s * (0.60F + 0.62F * CoreCurve.back(age / 5F));
            Kaze.enso(d.at(at.subtract(f.scale(0.45))).face(f.scale(-1)).rotZ(turn), enso.erode(CoreCurve.smooth((t - 0.30F) / 0.70F)), k, CoreCurve.out((age + 0.8F) / 3F));
        });
        // 押し潰れて広がる輪と、背中へ抜ける風
        c.draw(11, (d, t, age) -> {
            float open = CoreCurve.out(t), er = CoreCurve.smooth((t - 0.25F) / 0.75F);
            if (age < 3) d.at(at).standOn(f).scale(1, 0.45F, 1).sphere(ball, s * (0.4F + 0.55F * open));
            Kaze.torus(d.at(at).standOn(f), ring.erode(0.1F + 0.9F * er), s * (0.35F + 1.05F * open), s * 0.15F * (1 - 0.6F * t), 30, 0.22F, age);
            // 相手の背中へ抜けていく輪
            Kaze.torus(d.at(at.add(f.scale(s * (0.5 + 2.3 * open)))).standOn(f), ring.erode(0.04F + 0.96F * er), s * (0.30F + 0.62F * open), s * 0.13F * (1 - 0.5F * t), 28, 0.14F, age + 7);
            d.at(at.add(f.scale(0.2))).face(f).rotZ(age * 13).cone(jet.erode(0.22F + 0.78F * er), s * 0.26F, s * (0.5F + 0.45F * open), s * 2.6F * CoreCurve.out(age / 4F));
        });
        c.draw(8, (d, t, age) -> d.warpRing(at, 3.4F * s, t, 0.25F, 1.0F * (1 - t)));
        double y = Targets.groundY(c.level, at.x, at.y, at.z, 1, 3);
        if (!Double.isNaN(y)) {
            Vec3 foot = new Vec3(at.x, y, at.z);
            Kaze.parted(c, foot, 1.55F * s, 46);
            Kaze.dust(c, c.dustRamp(foot), 0.34F).at(foot.add(0, 0.2, 0)).ring(0.7F, 0.3F).outward().speed(0.12F, 0.22F).lift(0.02F).burst(7);
            c.emit("leaf_2").ramp(Kaze.leafy(c, foot)).matte().at(foot.add(0, 0.2, 0)).ring(0.6F, 0.5F).outward().speed(0.10F, 0.30F).lift(0.12F).gravity(0.018F).drag(0.92F).turbulence(0.008F, 0.6F).life(22, 40).size(0.05F, 0.10F).tumble().randomStart().slide().burst(14);
        } else {
            Kaze.dust(c, c.dustRamp(at), 0.26F).at(at).sphere(0.2F).dir(f, 40).speed(0.10F, 0.24F).burst(4);
        }
        c.debris(at.subtract(f.scale(0.2)), f.scale(-0.4).add(0, 1, 0), 0.6F, 0.22F, 4, 0.10F);
        c.emit("wind_streak").ramp(Kaze.AIR).glow(0.1F).at(at).sphere(0.3F).dir(f, 18).speed(0.35F, 0.7F).drag(0.84F).life(6, 10).size(0.30F, 0.55F).alpha(0.9F, Curve.FADE).burst(5);
        FxScreen.shake(0.10F, 5, at, 8);
    }
}
