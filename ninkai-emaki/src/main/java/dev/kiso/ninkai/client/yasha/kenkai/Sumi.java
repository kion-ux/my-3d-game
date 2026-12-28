package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 硯海の墨の飛沫・霧・王冠・染み。紙が替われば、白にも金泥にもなる（{@link Ji#ima}） */
final class Sumi {
    static final Vec3 UP = new Vec3(0, 1, 0);

    private Sumi() {}

    static FxStyle e(String name, FxRamp ramp) {
        return FxStyle.sprite(name).ramp(ramp).glow(0).bloom(0).lit(0.35F).soft(0);
    }

    /** 今の紙の墨で */
    static FxStyle e(String name) {
        float t = Ji.teri();
        return FxStyle.sprite(name).ramp(Ji.ima()).glow(t).bloom(0.6F * t).lit(0.35F * (1 - t)).soft(0);
    }

    /** 毛の筋の通った帯 */
    static FxStyle obi(FxRamp ramp, float glow) {
        return FxStyle.tile("fude", "noise").ramp(ramp).glow(glow).bloom(0.7F * glow).lit(0.25F * (1 - glow)).uvA(2, 1).uvB(3, 1).calm(0.35F).edge(0.04F, 0.24F).edgeSoft(0.10F).soft(0);
    }

    /** 飛び散る粒。長く尾を引いて落ち、紙に点を残す */
    static FxEmitter tsubu(FxContext c, Vec3 at, float r, Vec3 dir, float spread, float slow, float fast, float min, float max) {
        float t = Ji.teri();
        return c.emit("water_droplet").ramp(Ji.ima()).glow(t).bloom(0.5F * t).lit(0.35F * (1 - t)).at(at).sphere(r).dir(dir, spread).speed(slow, fast).gravity(0.045F).drag(0.95F).life(10, 26).size(min, max).sizeCurve(Curve.SHRINK).rotation(0, 360).streak(0.75F).pickFrame().dieOnHit();
    }

    /** 薄墨の霧 */
    static FxEmitter kiri(FxContext c, Vec3 at, float r, float min, float max, float alpha) {
        int k = Kami.kami();
        return c.emit("ink_cloud").ramp(k == Kami.KON ? Ji.KIN : k == Kami.SUMI ? Ji.KAMI : Ji.USU).matte().lit(0.4F).soft(0.7F).at(at).sphere(r).outward().speed(0.02F, 0.10F).drag(0.88F).turbulence(0.004F, 0.5F).life(12, 26).size(min, max).sizeCurve(Curve.of(0, 0.45F, 0.35F, 1, 1, 1.25F))
            .erode(Curve.of(0, 0.05F, 0.4F, 0.30F, 1, 1)).alpha(alpha * (k == Kami.SHIRO ? 1 : 0.5F), Curve.HOLD_FADE).rotation(-90, 90);
    }

    /** 棘の立った墨の王冠。k=開き 0..1 gone=散り 0..1 */
    static void kan(FxDraw d, FxStyle ink, Vec3 at, float r, float k, float gone, int seed) {
        int n = 15;
        for (int i = 0; i < n; i++) {
            float h = Mth.frac(Mth.sin(seed + i * 12.99F) * 437.5F), a = (i + 0.6F * h) * 360F / n, len = r * (0.55F + 0.85F * h * h + (i % 3 == 0 ? 0.35F : 0)) * k;
            d.at(at).rotY(a).move(0, 0, r * (0.22F + 0.25F * k)).petal(ink.erode(gone), len, r * (0.20F + 0.10F * h), 74 - 34 * h - 26 * gone, -34 - 30 * gone, 0.35F, 0, gone);
        }
    }

    /** ひと打ち: 王冠と粒と霧と、地の染み */
    static void uchi(FxContext c, Vec3 at, float r) {
        Vec3 g = new Vec3(at.x, Kami.top(at) + 0.02, at.z);
        int seed = c.random.nextInt(99);
        c.draw(Math.round(11 + 3 * r), (d, t, a) -> kan(d, e("ink_drip").frameAt(0.2F), g, r, Mth.sin(Math.min(1, t * 1.7F) * Mth.HALF_PI), Mth.clamp(t * 1.6F - 0.6F, 0, 1), seed));
        tsubu(c, g.add(0, 0.2, 0), 0.25F * r, UP, 62, 0.10F, 0.30F * r, 0.05F, 0.14F * r).burst(Math.round(16 * r));
        kiri(c, g.add(0, 0.3, 0), 0.4F * r, 0.4F * r, 1.0F * r, 0.5F).burst(Math.round(6 * r));
        shimi(c, g, 1.3F * r, 90);
    }

    /** 地の染み。紙の上では紙に、外では地形に */
    static void shimi(FxContext c, Vec3 at, float size, int life) {
        float yaw = c.rand(0, 360), t = Ji.teri();
        int n = 1 + c.random.nextInt(5);
        if (!Kami.standing()) {
            c.decal(e("ink_blot", Ji.USU).lit(0.7F).alpha(0.55F).frameAt(0.8F), at, size * 1.25F, yaw + 60, (int) (life * 0.8F));
            c.decal(e("ink_splash_" + n, Ji.KOI).lit(0.6F).alpha(0.92F).frameAt(0.62F), at, size, yaw, life);
            return;
        }
        Vec3 up = Vec3.directionFromRotation(0, yaw);
        FxRamp r = Ji.ima();
        c.draw(life, (d, q, a) -> {
            float in = Math.min(1, a / 3F), gone = Mth.clamp((a - life + 26) / 26F, 0, 1);
            Ji.chi(d, at, up, size * 1.2F, e("ink_blot", Kami.kami() == Kami.SHIRO ? Ji.USU : r).frameAt(0.8F).alpha(0.35F * in * (1 - gone)), 0.008F);
            Ji.chi(d, at, up, size * in, e("ink_splash_" + n, r).glow(t).bloom(0.5F * t).frameAt(0.62F).alpha(0.92F).erode(gone), 0.012F);
        });
    }
}
