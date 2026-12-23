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
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 風遁・旋風陣の見た目。深い翠の渦を、筆で引いたような白い風の帯が巻き上がる */
final class SenpuujinFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 疾風の色: 深い翠 → 青磁 → 白 */
    static final FxRamp GALE = FxRamp.stops(0F, 0x0C2C33, 0.24F, 0x1B5A5E, 0.46F, 0x3F9C92, 0.66F, 0x86D6C2, 0.84F, 0xD8FAEC, 1F, 0xFFFFFF);
    private static final FxRamp GREEN = FxRamp.stops(0F, 0x23381A, 0.5F, 0x4F7A33, 1F, 0x9CC25E);

    private SenpuujinFx() {}

    static void register() {
        FxRegistry.register("futon/senpuujin/sweep", SenpuujinFx::sweep);
        FxRegistry.registerEntity("futon/senpuujin/tornado", (JutsuZone e) -> new Tornado(e));
        FxRegistry.register("futon/senpuujin/burst", SenpuujinFx::burst);
    }

    /** 流れる風の面。u が流れの向き */
    private static FxStyle wind(float u, float v, float su, float sv) {
        return FxStyle.tile("wind", "noise").uvA(u, v).scrollA(su, sv).uvB(u * 0.6F + 1, v + 0.6F).scrollB(su * 1.5F, sv * 1.4F).ramp(GALE).glow(0.10F).bloom(0.12F).soft(0.4F);
    }

    /** 筆で引いた帯。両端は掠れ、中ほどは白い */
    private static FxStyle brush(float flow) {
        return FxStyle.tile("wind", "noise").uvA(0.8F, 0.55F).scrollA(flow, 0).uvB(1.2F, 0.8F).scrollB(flow * 1.4F, 0).warp(0.12F).calm(0.62F).ramp(GALE).heat(1.42F).glow(0.10F).bloom(0.20F).edge(0.38F, 0.20F).edgeSoft(0.10F).soft(0.2F);
    }

    /** 三日月の風の刃 */
    private static FxStyle blade() {
        return FxStyle.tile("wind", "noise").uvA(1.4F, 0.5F).scrollA(-0.08F, 0).uvB(1, 1).calm(0.55F).ramp(GALE).heat(1.5F).glow(0.15F).bloom(0.35F).edge(0.02F, 0).edgeSoft(0.1F).soft(0);
    }

    /** 体を回して風を巻き起こす */
    private static void sweep(FxContext c) {
        Vec3 mid = c.pos.add(0, 1.0, 0);
        FxStyle ring = wind(3, 1, 0.10F, 0).calm(0.25F).heat(1.2F).edge(0, 0.40F), crescent = blade();
        c.draw(14, (d, t, age) -> {
            float k = 0.8F + 2.4F * CoreCurve.out(t), er = 0.12F + 0.88F * t * t;
            d.at(mid.add(0, -0.4 + t * 0.7, 0)).rotX(7).cylinder(ring.erode(er), k, k * 1.18F, 0.8F);
            d.at(mid.add(0, 0.2, 0)).rotZ(-9).cylinder(ring, k * 0.7F, k * 0.86F, 0.55F);
            for (int i = 0; i < 3; i++) d.at(mid.add(0, 0.1 + 0.25 * i, 0)).rotY(-age * (34 - i * 3) + i * 120).rotX(8 - 9 * i).slash(crescent.erode(CoreCurve.smooth((t - 0.45F) / 0.55F)), k * 0.78F, k * 1.12F, 150, 0);
        });
        c.emit("wind_streak").ramp(GALE).heat(1.3F).glow(0.2F).at(mid).ring(1.2F, 0.4F).tangent().speed(0.25F, 0.5F).drag(0.88F).life(8, 14).size(0.4F, 0.8F).alpha(0.9F, Curve.FADE).burst(14);
        for (int i = 1; i <= 4; i++) c.emit("leaf_" + i).ramp(GREEN).matte().at(c.pos.add(0, 0.4, 0)).ring(1.0F, 0.5F).tangent().speed(0.2F, 0.45F).lift(0.08F).gravity(0.01F).drag(0.93F).life(18, 34).size(0.08F, 0.15F).tumble().randomStart().burst(4);
        c.emit("dust_kick").ramp(c.dustRamp(c.pos)).matte().at(c.pos.add(0, 0.1, 0)).ring(0.8F, 0.3F).tangent().speed(0.12F, 0.26F).drag(0.86F).life(12, 20).size(0.24F, 0.46F).burst(12);
        FxScreen.shake(0.18F, 8, c.pos, 10);
        if (c.mine()) FxScreen.speedLines(0.4F, 8, 0xE6F6F0);
    }

    // ------------------------------------------------------------ 竜巻

    private static final class Tornado extends BodyFx<JutsuZone> {
        private static final int BANDS = 10;
        private final FxStyle body = wind(2, 1.7F, 0.050F, 0.010F).calm(0.22F).heat(0.74F).edge(0, 0.12F).edgeSoft(0.12F);
        private final FxStyle veil = wind(3, 1.2F, 0.070F, 0.016F).calm(0.25F).heat(1.05F).edge(0, 0.24F).edgeSoft(0.10F);
        private final FxStyle band = brush(-0.055F), edge = brush(-0.09F).heat(1.7F).calm(0.7F), crescent = blade();
        private final FxStyle mouth = wind(3, 0.8F, 0.055F, -0.012F).calm(0.35F).heat(1.05F).edge(0, 0.46F).edgeSoft(0.10F);
        private final FxStyle skirt, swirl, chunk;
        private final FxRamp dust;
        private float a, r, h, er;

        Tornado(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "futon.senpuujin.loop", 1.4F, () -> !e.ending()).fade(8, 12);
            dust = c.dustRamp(e.position());
            skirt = FxStyle.tile("wind", "noise").uvA(3, 0.7F).uvB(4, 0.9F).scrollA(0.060F, 0.006F).scrollB(0.085F, 0.014F).warp(0.12F).ramp(dust).calm(0.15F).matte().alpha(0.94F).edge(0, 0.44F).edgeSoft(0.22F).soft(0.6F);
            swirl = FxStyle.sprite("wind_swirl").ramp(GALE).heat(1.1F).glow(0.1F).bloom(0).lit(0.6F).alpha(0.85F);
            chunk = FxStyle.block(Blocks.DIRT.defaultBlockState(), e.blockPosition()).lit(1).glow(0).bloom(0);
        }

        /** 漏斗の太さ。v=高さ 0..1 */
        private float wide(float v) {
            v = Math.max(0, v);
            return r * (0.24F + 0.92F * (float) Math.pow(v, 1.35)) * (1 + 0.07F * Mth.sin(v * 17 - a * 0.42F));
        }

        /** 芯のうねり */
        private float leanX(float v) {
            return Mth.sin(v * 3.2F + a * 0.085F) * 0.62F * v;
        }

        private float leanZ(float v) {
            return Mth.cos(v * 2.6F + a * 0.071F) * 0.62F * v;
        }

        @Override
        protected void update() {
            Vec3 at = e.position();
            float r = e.radius(1), h = e.height(1);
            if (e.ending()) return;
            // 足元で巻く土煙
            c.emit("smoke_loop").ramp(dust).matte().soft(0.6F).at(at.add(0, 0.3, 0)).ring(r * 0.95F, 0.35F).orbit(UP, -13).speed(0.02F, 0.10F).lift(0.05F).drag(0.93F).life(12, 22).size(0.30F, 0.72F)
                .sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.35F)).erode(Curve.of(0, 0, 0.35F, 0.10F, 1, 1)).alpha(0.85F, Curve.HOLD_FADE).rotation(-60, 60).randomStart().burst(2);
            // 吸い上げられる小石・草・花びら。軌跡が渦の速さを見せる
            c.emit("rock_pebble").ramp(dust).matte().at(at).ring(r * 0.6F, 0.4F).orbit(UP, -17).lift(0.17F).speed(0, 0.03F).life(30, 46).size(0.05F, 0.12F).playSpeed().randomStart().burst(2);
            c.emit("leaf_" + (1 + age % 4)).ramp(GREEN).matte().at(at.add(0, 0.3, 0)).ring(r * 0.8F, 0.4F).orbit(UP, -15).lift(0.15F).speed(0, 0.05F).life(34, 52).size(0.10F, 0.18F).tumble().randomStart().burst(2);
            c.emit("petal_" + (1 + age % 4)).ramp(FxRamp.stops(0F, 0xB8607E, 0.5F, 0xF0A8C0, 1F, 0xFFE8F0)).matte().at(at.add(0, 0.3, 0)).ring(r * 0.9F, 0.4F).orbit(UP, -14).lift(0.16F).speed(0, 0.05F).life(34, 52).size(0.08F, 0.14F).tumble().randomStart().burst(1);
            // 風の筋
            c.emit("wind_streak").ramp(GALE).heat(1.5F).glow(0.2F).at(at.add(0, h * 0.45, 0)).ring(r * 1.1F, 0.4F).orbit(UP, -20).speed(0.02F, 0.10F).lift(0.08F).life(8, 14).size(0.5F, 1.0F).alpha(0.8F, Curve.FADE).burst(1);
            if (age % 6 == 0) FxScreen.shake(0.15F, 8, at, 14);
        }

        @Override
        public void render(FxDraw d, float partial) {
            a = age + partial;
            er = e.fade(partial);
            r = e.radius(partial);
            h = e.height(partial) * CoreCurve.out((a + 2) / 14F);
            Vec3 at = e.at(partial);
            float gone = 1 - er;
            // 渦を巻く土の面と、転がる土煙の輪
            d.decal(swirl.frame((a * 0.9F) % 24).erode(er), at, r * 2.1F, a * 11, 1.4F);
            for (int k = 2; k >= 0; k--) {
                float in = r * (0.30F + 0.10F * k), out = r * (0.80F + 0.36F * k), hh = h * (0.26F - 0.075F * k), wob = k * 2.1F;
                d.at(at).lathe(skirt.heat(1.1F - 0.10F * k).erode(0.26F + 0.10F * k + (0.74F - 0.10F * k) * er), 36, 7, (u, v, o) -> {
                    // 吸い寄せられて芯へ駆け上がる裾。外ほど低く、縁は千切れる
                    float lump = 1 + 0.16F * Mth.sin(u * 4 * Mth.TWO_PI + a * 0.45F + wob);
                    o.set(in + (out - in) * (float) Math.pow(1 - v, 1.6) * lump, hh * (float) Math.pow(v, 1.5) * lump, 1, 0.62F + 0.48F * v);
                    o.du = -0.9F * v;
                });
            }
            // 深い翠の胴。奥の帯・胴・手前の帯の順に重なって厚みが出る
            d.at(at).lathe(body.erode(0.10F + 0.90F * er), 36, 16, (u, v, o) -> {
                o.set(wide(v) * 0.84F * (1 + 0.06F * Mth.sin(u * 3 * Mth.TWO_PI + v * 9 + a * 0.3F)), h * v, 1, 0.80F + 0.35F * v);
                o.dx = leanX(v);
                o.dz = leanZ(v);
                o.du = -1.1F * v;
            });
            d.at(at).lathe(veil.erode(0.56F + 0.44F * er), 36, 16, (u, v, o) -> {
                o.set(wide(v) * 1.02F, h * v, 1, 0.9F + 0.3F * v);
                o.dx = leanX(v);
                o.dz = leanZ(v);
                o.du = -1.5F * v;
            });
            // 巻き上がる筆の帯
            for (int i = 0; i < BANDS; i++) {
                int k = i;
                boolean thin = i % 3 == 2;
                float c0 = Mth.frac(a * (0.011F + 0.003F * (i % 3)) + i * 0.6180F) * 1.35F - 0.18F, span = 0.34F + 0.10F * (i % 4), turns = 0.95F + 0.18F * (i % 3), wdt = thin ? 0.045F : 0.120F + 0.03F * (i % 2), off = 1.05F + 0.055F * (i % 4);
                d.at(at).cloth((thin ? edge : band).erode(er), 30, 3, (u, v, o) -> {
                    float y = c0 + (u - 0.5F) * span, tip = Mth.sin(Mth.PI * Mth.clamp(0.04F + u * 0.92F, 0, 1)), yy = y + (v - 0.5F) * wdt * tip, an = k * 2.399F - u * turns * Mth.TWO_PI - a * 0.33F, q = wide(yy) * off;
                    o.set(Mth.sin(an) * q + leanX(yy), h * yy, Mth.cos(an) * q + leanZ(yy));
                    o.erode = yy < 0.02F || yy > 0.98F ? 1 : 0;
                    o.heat = 0.70F + 0.45F * tip;
                });
            }
            // 帯のあいだを走る三日月の刃
            for (int k = 0; k < 5; k++) {
                float y = Mth.frac(a * 0.030F + k * 0.2F), w = wide(y) * 1.16F;
                d.at(at.add(leanX(y), y * h, leanZ(y))).rotY(a * 27 + k * 137).rotX(10).slash(crescent.erode(1 - (1 - CoreCurve.smooth(Math.abs(y - 0.5F) * 2.6F - 0.3F)) * gone), w * 0.86F, w, 130, 0);
            }
            // 頂: 渦の口が外へ開き、縁から千切れていく
            for (int k = 0; k < 2; k++) {
                float flare = 0.85F - 0.25F * k, rise = 0.16F - 0.10F * k;
                d.at(at.add(leanX(1), h * (0.93 - 0.05 * k), leanZ(1))).lathe(mouth.heat(1.05F - 0.18F * k).erode(0.12F + 0.10F * k + 0.78F * er), 40, 6, (u, v, o) -> {
                    float ragged = 1 + 0.10F * v * Mth.sin(u * 5 * Mth.TWO_PI - a * 0.35F);
                    o.set(wide(0.95F) * 1.0F + r * flare * v * ragged, h * (rise * v - 0.13F * v * v), 1, 1.05F - 0.25F * v);
                    o.du = -0.55F * v;
                });
            }
            // 巻き込まれて回る土くれ
            if (gone > 0.2F) d.at(at.add(0, h * 0.38, 0)).orbitShards(chunk, 9, r * 1.05F, 0.20F * gone, -17, h * 0.62F, 77);
            d.warpHeat(at.add(0, h * 0.45, 0), r * 1.5F, 0.35F * gone);
        }
    }

    /** 消える時に外へ弾ける */
    private static void burst(FxContext c) {
        FxGround g = c.ground(9);
        FxRamp dust = c.dustRamp(c.pos);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(8, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        FxStyle gust = wind(6, 1, -0.05F, 0).calm(0.2F).heat(1.25F).edge(0, 0.42F), crescent = blade();
        float yaw = c.rand(0, 360);
        c.draw(18, (d, t, age) -> {
            float k = 1.2F + 7.0F * CoreCurve.out(t), er = CoreCurve.smooth((t - 0.3F) / 0.7F);
            d.groundRing(ring.erode(0.2F + 0.8F * t).alpha(0.8F), c.pos, k * 0.7F, k, 0.8F * (1 - t) + 0.1F, g);
            d.at(c.pos.add(0, 0.4, 0)).cylinder(gust.erode(0.12F + 0.88F * er), k * 0.86F, k * 1.04F, 1.9F * (1 - t * 0.6F));
            // 八方へ飛ぶ風の刃
            for (int i = 0; i < 9; i++) {
                float tilt = i % 3 == 0 ? 90 : i % 3 == 1 ? 24 : -30, size = 1.5F + 0.5F * (i % 2);
                d.at(c.pos.add(0, 1.2 + 0.35 * (i % 3), 0)).rotY(yaw + i * 40).move(0, 0, k * 1.05F - size).rotZ(tilt).slash(crescent.erode(er), size * 0.72F, size, -68, 68);
            }
        });
        for (int i = 1; i <= 4; i++) c.emit("leaf_" + i).ramp(GREEN).matte().at(c.pos.add(0, 2.4, 0)).sphere(1.6F).outward().speed(0.25F, 0.65F).gravity(0.012F).drag(0.92F).turbulence(0.012F, 0.5F).life(36, 70).size(0.10F, 0.18F).tumble().randomStart().slide().burst(8);
        c.emit("wind_streak").ramp(FxRamp.WHITE).glow(0.25F).at(c.pos.add(0, 1.4, 0)).ring(1.4F, 0.4F).outward().speed(0.5F, 1.0F).drag(0.85F).life(8, 14).size(0.6F, 1.2F).alpha(0.9F, Curve.FADE).burst(18);
        c.emit("smoke_poof").ramp(dust).matte().soft(0.5F).at(c.pos.add(0, 0.5, 0)).ring(1.6F, 0.4F).outward().speed(0.2F, 0.45F).drag(0.84F).life(16, 28).size(0.5F, 0.95F).rotation(-60, 60).burst(16);
        c.debris(c.pos.add(0, 2, 0), UP, 0.9F, 0.45F, 14, 0.22F);
        c.draw(8, (d, t, age) -> d.warpRing(c.pos.add(0, 1.5, 0), 9, t, 0.2F, 1.4F * (1 - t)));
        FxScreen.shake(0.45F, 12, c.pos, 18);
        if (FxScreen.near(c.pos, 12) > 0.4F) FxScreen.speedLines(0.5F, 7, 0xF0FFF8);
    }
}
