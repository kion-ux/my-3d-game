package dev.kiso.ninkai.client.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 登龍門: 登るほど滝に緋が差し、登りきると、緋の龍が登り手のまわりを巻いて天へ抜ける */
final class TakiFx {
    private TakiFx() {}

    static void rung(FxContext c) {
        int n = (int) c.param(0, 1);
        Vec3 at = c.pos;
        c.emit(FxStyle.spark()).ramp(HiryuusouFx.HONO).glow(1).bloom(1).at(at.add(0, 0.8, 0)).ring(0.7F, 0.3F).upward(20).speed(0.10F, 0.22F + 0.04F * n).drag(0.95F).life(12, 26).size(0.03F, 0.07F + 0.01F * n).streak(1.6F).core().burst(8 + 6 * n);
        c.emit("water_droplet").ramp(HiryuusouFx.HONO).glow(0.3F).at(at.add(0, 0.5, 0)).ring(0.8F, 0.3F).outward().speed(0.05F, 0.16F).lift(0.12F).gravity(0.03F).life(10, 20).size(0.04F, 0.10F).pickFrame().burst(10);
        if (c.param(1, 0) == 0) return;
        Stage.shine(() -> at.add(0, 6, 0), 40, 0xFF8A40, 0.7F, 6, 40, 30);
        FxSerpent dragon = RyuuFx.dragon(26, 0.85F, 0.95F).start(at.add(2.4, -10, 0), new Vec3(0, 1, 0.3));
        c.draw(78, (d, t, age) -> {
            double a = age * 0.17, r = 2.6 + 0.06 * Math.max(0, age - 30), y = -8 + age * 0.62;
            dragon.follow(at.add(Math.cos(a) * r, y, Math.sin(a) * r), d.time()).dying(CoreCurve.smooth((age - 54) / 22)).draw(d);
            d.light(at.add(0, Mth.clamp((float) y, -2, 14), 0), 12, 0xFF8A40, 2 * (1 - t));
        });
        c.emit("fire_ember").ramp(HiryuusouFx.KIN).glow(1).bloom(1).at(at.add(0, 8, 0)).box(3, 5, 3).upward(180).speed(0.01F, 0.04F).gravity(0.001F).turbulence(0.008F, 0.5F).drag(0.98F).life(50, 100).size(0.04F, 0.10F).alpha(Curve.BELL).rotation(0, 360).after(20).burst(40);
    }
}
