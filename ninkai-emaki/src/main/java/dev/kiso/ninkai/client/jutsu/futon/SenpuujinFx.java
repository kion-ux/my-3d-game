package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 風遁・旋風陣の見た目 */
final class SenpuujinFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private SenpuujinFx() {}

    static void register() {
        FxRegistry.register("futon/senpuujin/sweep", SenpuujinFx::sweep);
        FxRegistry.registerEntity("futon/senpuujin/tornado", (JutsuZone e) -> new Tornado(e));
        FxRegistry.register("futon/senpuujin/burst", SenpuujinFx::burst);
    }

    private static FxStyle wind(float u, float v, float su, float sv) {
        return FxStyle.tile("wind", "noise").uvA(u, v).scrollA(su, sv).uvB(u + 1, v + 1).scrollB(su * 1.6F, sv * 1.4F).ramp(FxRamp.WIND).glow(0.25F).lit(0.6F).bloom(0.12F);
    }

    /** 体を回して風を巻き起こす */
    private static void sweep(FxContext c) {
        Vec3 mid = c.pos.add(0, 1.0, 0);
        FxStyle ring = wind(5, 1, -0.10F, 0).alpha(0.8F).edge(0.1F, 0.4F).erode(0.15F);
        c.draw(14, (d, t, age) -> {
            float k = 0.8F + 2.2F * CoreCurve.out(t);
            d.at(mid.add(0, -0.4 + t * 0.7, 0)).rotY(age * 38).rotX(7).cylinder(ring.alpha(0.8F * (1 - t)), k, k * 1.18F, 0.8F);
            d.at(mid.add(0, 0.2, 0)).rotY(-age * 30).rotZ(-9).cylinder(ring, k * 0.7F, k * 0.86F, 0.55F);
        });
        c.emit("wind_streak").ramp(FxRamp.WIND).glow(0.3F).at(mid).ring(1.2F, 0.4F).tangent().speed(0.25F, 0.5F).drag(0.88F).life(8, 14).size(0.4F, 0.8F).alpha(0.8F, Curve.FADE).burst(12);
        c.emit("dust_kick").ramp(c.dustRamp(c.pos)).matte().at(c.pos.add(0, 0.1, 0)).ring(0.8F, 0.3F).tangent().speed(0.12F, 0.26F).drag(0.86F).life(12, 20).size(0.24F, 0.46F).burst(10);
        FxScreen.shake(0.16F, 8, c.pos, 10);
        if (c.mine()) FxScreen.speedLines(0.4F, 8, 0xE6F6F0);
    }

    // ------------------------------------------------------------ 竜巻

    private static final class Tornado extends BodyFx<JutsuZone> {
        private final FxStyle inner = wind(3, 2, -0.05F, 0.02F).alpha(0.85F).edge(0, 0.22F);
        private final FxStyle outer = wind(4, 1.5F, 0.035F, 0.015F).alpha(0.42F).edge(0, 0.3F);
        private final FxStyle skirt;
        private final FxStyle rope = FxStyle.strip().ramp(FxRamp.WHITE).glow(0.4F).bloom(0.3F).alpha(0.7F);
        private final FxRamp dust;

        Tornado(JutsuZone e) {
            super(e);
            dust = c.dustRamp(e.position());
            skirt = FxStyle.tile("smoke", "noise").uvA(5, 1).uvB(4, 1).scrollA(-0.045F, 0.012F).scrollB(-0.07F, 0.02F).ramp(dust).matte().edge(0, 0.5F).edgeSoft(0.22F).soft(0.5F);
        }

        @Override
        protected void update() {
            Vec3 at = e.position();
            float r = e.radius(1), h = e.height(1);
            if (e.ending()) return;
            // 足元で巻く土煙
            c.emit("smoke_loop").ramp(dust).matte().soft(0.6F).at(at.add(0, 0.25, 0)).ring(r * 0.75F, 0.3F).tangent().speed(0.16F, 0.30F).lift(0.04F).drag(0.93F).life(16, 28).size(0.4F, 0.8F)
                .alpha(0.55F, Curve.PUFF).rotation(-60, 60).randomStart().burst(2);
            // 吸い上げられる小石・草・花びら
            c.emit("rock_pebble").ramp(dust).matte().at(at).ring(r * 0.5F, 0.4F).orbit(UP, 15).lift(0.16F).speed(0, 0.03F).life(30, 46).size(0.05F, 0.12F).playSpeed().randomStart().burst(1);
            c.emit("leaf_" + (1 + age % 4)).ramp(FxRamp.stops(0F, 0x23381A, 0.5F, 0x4F7A33, 1F, 0x9CC25E)).matte().at(at.add(0, 0.3, 0)).ring(r * 0.7F, 0.4F).orbit(UP, 13).lift(0.14F).speed(0, 0.04F).life(34, 52).size(0.09F, 0.16F)
                .tumble().randomStart().burst(2);
            // 流れる白い筋
            c.emit("wind_streak").ramp(FxRamp.WIND).glow(0.3F).at(at.add(0, h * 0.4, 0)).ring(r * 0.95F, 0.3F).tangent().orbit(UP, 16).speed(0.1F, 0.2F).lift(0.06F).life(8, 14).size(0.5F, 1.0F).alpha(0.65F, Curve.FADE).burst(1);
            if (age % 8 == 0) FxScreen.shake(0.13F, 9, at, 13);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, r = e.radius(partial), h = e.height(partial) * CoreCurve.out((a + 2) / 14F), er = e.fade(partial), f = 1 - er;
            Vec3 at = e.at(partial);
            d.at(at).rotY(-a * 13).tornado(inner.erode(0.16F + 0.84F * er), r * 0.20F, r, h, 0.55F, 1.1F);
            d.at(at).rotY(a * 7).tornado(outer.erode(0.28F + 0.72F * er), r * 0.34F, r * 1.22F, h * 1.02F, 0.55F, -0.9F);
            d.at(at).rotY(-a * 10).cylinder(skirt.erode(0.42F + 0.58F * er).alpha(0.7F), r * 1.02F, r * 0.62F, h * 0.13F);
            // 縁を走る風の縄
            for (int k = 0; k < 3; k++) {
                float y = (a * 0.035F + k / 3F) % 1F, w = Mth.lerp(y, r * 0.24F, r * 1.08F), fade = Mth.sin(y * Mth.PI) * f;
                d.at(at.add(0, y * h, 0)).rotY(-a * 26 + k * 120).rotX(6).slash(rope.alpha(0.75F * fade), w * 0.93F, w, 0, 210);
            }
            d.warpHeat(at.add(0, h * 0.45, 0), r * 1.5F, 0.4F * f);
        }
    }

    /** 消える時に外へ弾ける */
    private static void burst(FxContext c) {
        FxGround g = c.ground(9);
        FxRamp dust = c.dustRamp(c.pos);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(8, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        FxStyle gust = wind(10, 1, -0.04F, 0).alpha(0.8F).edge(0.05F, 0.4F);
        c.draw(16, (d, t, age) -> {
            float k = 1.2F + 6.2F * CoreCurve.out(t);
            d.groundRing(ring.erode(t * t).alpha(0.9F), c.pos, k * 0.7F, k, 0.9F * (1 - t) + 0.1F, g);
            d.at(c.pos.add(0, 0.5, 0)).rotY(age * 9).cylinder(gust.erode(0.15F + 0.85F * t), k * 0.85F, k, 1.5F * (1 - t * 0.5F));
        });
        c.emit("wind_streak").ramp(FxRamp.WHITE).glow(0.35F).at(c.pos.add(0, 1.4, 0)).ring(1.4F, 0.4F).outward().speed(0.5F, 1.0F).drag(0.85F).life(8, 14).size(0.6F, 1.2F).alpha(0.8F, Curve.FADE).burst(16);
        c.emit("smoke_poof").ramp(dust).matte().soft(0.5F).at(c.pos.add(0, 0.5, 0)).ring(1.6F, 0.4F).outward().speed(0.2F, 0.45F).drag(0.84F).life(16, 28).size(0.5F, 0.95F).rotation(-60, 60).burst(14);
        c.draw(8, (d, t, age) -> d.warpRing(c.pos.add(0, 1.5, 0), 8, t, 0.2F, 1.2F * (1 - t)));
        FxScreen.shake(0.4F, 11, c.pos, 18);
    }
}
