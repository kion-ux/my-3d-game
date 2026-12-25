package dev.kiso.ninkai.client.jutsu.hiden.sumi;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.combat.Targets;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 墨染流の画材。濃墨・薄墨・紙の白。光らせず、掠れとにじみだけで見せる */
final class SumiInk {
    static final Vec3 UP = new Vec3(0, 1, 0);
    /** 濃墨。いちばん明るい所でも、濡れた照りだけ */
    static final FxRamp KOI = FxRamp.stops(0F, 0x08070C, 0.45F, 0x121118, 0.8F, 0x24222C, 0.94F, 0x4A4654, 1F, 0x7C7686);
    /** 薄墨。にじみの縁 */
    static final FxRamp USU = FxRamp.stops(0F, 0x35323E, 0.4F, 0x5F5B67, 0.72F, 0x98928F, 1F, 0xD6CEBE);
    static final FxRamp KAMI = FxRamp.stops(0F, 0x968A78, 0.35F, 0xD2C6AE, 0.65F, 0xF0E8D6, 1F, 0xFFFDF6);

    private SumiInk() {}

    static FxStyle sprite(String name, FxRamp ramp) {
        return FxStyle.sprite(name).ramp(ramp).glow(0).bloom(0).lit(0.35F).soft(0);
    }

    /** 毛の筋の通った筆の面。edge は帯の両脇・両端の掠れ */
    static FxStyle brush(FxRamp ramp, float heat, float side) {
        return FxStyle.tile("fude", "noise").ramp(ramp).heat(heat).glow(0).bloom(0).lit(0.2F).calm(0.35F).edge(0.02F, side).edgeSoft(0.08F).soft(0);
    }

    /** 大筆が空に残す筆跡 */
    static BrushTrail trail(boolean wet, float life) {
        BrushTrail t = new BrushTrail(wet ? KOI : USU, life);
        t.layer(0).ramp(KAMI).heat(0.5F).bloom(0).glow(0).lit(0.6F).alpha(wet ? 0.62F : 0.5F); // 縁に紙の白が残る。暗い所でも形が沈まない
        t.layer(1).heat(0.8F).bloom(0).glow(0);
        t.layer(2).heat(0.55F).bloom(0).glow(0);
        return t;
    }

    /** 飛び散る墨の粒。長く尾を引いて落ち、地に点を残す */
    static void drops(FxContext c, Vec3 at, float r, Vec3 dir, float spread, float slow, float fast, float min, float max, int n) {
        c.emit("water_droplet").ramp(KOI).matte().lit(0.35F).at(at).sphere(r).dir(dir, spread).speed(slow, fast).gravity(0.045F).drag(0.95F).life(10, 26).size(min, max).sizeCurve(Curve.SHRINK).rotation(0, 360).streak(0.75F).pickFrame().dieOnHit().burst(n);
    }

    /** 薄墨の霧。水に落とした墨のように広がって消える */
    static void mist(FxContext c, Vec3 at, float r, Vec3 drift, float min, float max, int n, float alpha) {
        c.emit("ink_cloud").ramp(USU).matte().lit(0.4F).soft(0.7F).at(at).sphere(r).outward().speed(0.02F, 0.10F).inherit(drift).drag(0.88F).turbulence(0.004F, 0.5F).life(12, 26).size(min, max).sizeCurve(Curve.of(0, 0.45F, 0.35F, 1, 1, 1.25F))
            .erode(Curve.of(0, 0.05F, 0.4F, 0.30F, 1, 1)).alpha(alpha, Curve.HOLD_FADE).rotation(-90, 90).burst(n);
    }

    /** 地の染み。濃い芯のまわりに薄墨がにじみ、ゆっくり消える */
    static void stain(FxContext c, Vec3 at, float size, int life) {
        double y = Targets.groundY(c.level, at.x, at.y + 0.6, at.z, 1, 5);
        if (Double.isNaN(y)) return;
        Vec3 g = new Vec3(at.x, y, at.z);
        float yaw = c.rand(0, 360);
        String s = "ink_splash_" + (1 + c.random.nextInt(5));
        c.decal(sprite("ink_blot", USU).lit(0.7F).alpha(0.55F).frameAt(0.8F), g, size * 1.25F, yaw + 60, (int) (life * 0.8F));
        c.decal(sprite(s, KOI).lit(0.6F).alpha(0.92F).frameAt(0.62F), g, size, yaw, life);
    }

    /** 肉球の跡。dir=爪先の向き */
    static void paw(FxContext c, Vec3 at, Vec3 dir, float size, int life) {
        double y = Targets.groundY(c.level, at.x, at.y + 0.6, at.z, 1, 4);
        if (Double.isNaN(y)) return;
        Vec3 g = new Vec3(at.x, y, at.z), f = dir.multiply(1, 0, 1).normalize(), r = f.cross(UP);
        FxStyle s = sprite("ink_blot", KOI).lit(0.6F).frameAt(0.35F);
        c.decal(s.copy(), g.subtract(f.scale(size * 0.25)), size * 0.95F, c.rand(0, 360), life);
        for (int i = 0; i < 4; i++) {
            float a = (i - 1.5F) * 0.52F;
            c.decal(s.copy(), g.add(f.scale(Mth.cos(a) * size * 0.72)).add(r.scale(Mth.sin(a) * size * 0.86)), size * 0.42F, c.rand(0, 360), life);
        }
    }

    /** 棘の立った墨の王冠。k=開き 0..1 gone=散り 0..1 */
    static void crown(FxDraw d, FxStyle ink, Vec3 at, float r, float k, float gone, int seed) {
        int n = 13;
        for (int i = 0; i < n; i++) {
            float h = Mth.frac(Mth.sin(seed + i * 12.99F) * 437.5F), a = (i + 0.6F * h) * 360F / n, len = r * (0.55F + 0.85F * h * h + (i % 3 == 0 ? 0.35F : 0)) * k;
            d.at(at).rotY(a).move(0, 0, r * (0.22F + 0.25F * k)).petal(ink.erode(gone), len, r * (0.20F + 0.10F * h), 74 - 34 * h - 26 * gone, -34 - 30 * gone, 0.35F, 0, gone);
        }
    }
}
