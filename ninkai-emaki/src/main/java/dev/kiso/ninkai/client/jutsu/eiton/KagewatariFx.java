package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kagewatari.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 影渡りの見た目。体は本当に地面の下へ沈み、本当に浮かび上がる */
final class KagewatariFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private KagewatariFx() {}

    static void register() {
        FxRegistry.register("eiton/kagewatari/shizumu", KagewatariFx::shizumu);
        FxRegistry.register("eiton/kagewatari/ukabu", KagewatariFx::ukabu);
        FxRegistry.register("eiton/kagewatari/kiru", KagewatariFx::kiru);
    }

    private static void shizumu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 at = c.pos;
        long t0 = c.level.getGameTime();
        Kage.shizumeru(e, p -> {
            float t = c.level.getGameTime() - t0 + p;
            // 位置の知らせが届くまでは沈んだまま待つ
            if (t < WATARU + 1.5F) return t < SHIZUMU + 0.5F ? 2.2F * CoreCurve.in(CoreCurve.clamp((t - 0.5F) / (SHIZUMU - 0.5F))) : Kage.NAI;
            // 先に腕だけ（1.55 沈んだまま）、それから体を引き上げる
            float te = CoreCurve.back(CoreCurve.clamp((t - TE) / 2.5F)), mi = CoreCurve.smooth((t - TE - 3) / (TATSU - TE - 3F));
            return t > TATSU + 1 ? Float.NaN : Math.max(0, 2.3F - 0.72F * te - 1.58F * mi);
        });
        Kage.mizu(c, at, 1.5F, 0, 24);
        c.after(4, () -> Kage.shizuku(c, at.add(0, 0.1, 0), UP, 24, 0.34F, 12));
        if (FxAnchor.firstPerson(e)) {
            c.after(1, () -> FxScreen.vignette(0x020204, 1F, WATARU - 1, 7));
            c.after(3, () -> FxScreen.ink(1F, WATARU - 3, 6));
            c.after(WATARU + 1, () -> FxScreen.wave(0.7F, 2, 9));
        }
    }

    private static void ukabu(FxContext c) {
        Vec3 at = c.pos;
        Kage.mizu(c, at, 1.6F, 0, 34);
        // 縁をつかむ手の雫、引き上げる体から流れ落ちる影
        c.after(TE - HIRAKU, () -> Kage.shizuku(c, at.add(0, 0.2, 0), UP, 20, 0.42F, 14));
        Entity e = c.entity();
        if (e != null) c.emit("ink_blot").ramp(Kage.SUMI).glow(0).at(c.bone("body")).sphere(0.42F, 0.8F).upward(180).speed(0.01F, 0.04F).gravity(0.04F).life(8, 15).size(0.05F, 0.14F).sizeCurve(Curve.SHRINK).streak(1.2F).after(TE + 2 - HIRAKU).rate(3.4F, 10);
        FxStyle fuchi = FxStyle.sprite("shadow_flame").ramp(Kage.SUMI).glow(0).lit(0);
        c.emit(fuchi).at(at).ring(1.35F, 0.12F).upward(8).speed(0.01F, 0.05F).life(9, 16).size(0.4F, 0.95F).erode(Curve.of(0, 0.05F, 0.6F, 0.2F, 1, 1)).playSpeed().rate(1.6F, 14);
    }

    /** 引き上げざまの一太刀: 影の雫が三日月になる */
    private static void kiru(FxContext c) {
        float yaw = (float) (Mth.atan2(c.dir.x, c.dir.z) * Mth.RAD_TO_DEG);
        FxStyle s = FxStyle.tile("slash", "noise").uvA(1, 1).uvB(2, 1).calm(0.35F).ramp(Kage.HA).glow(0.25F).bloom(0.4F).lit(0).soft(0).edge(0.02F, 0.28F).edgeSoft(0.06F);
        c.draw(8, (d, t, age) -> {
            double a1 = Mth.lerp(CoreCurve.out(age / 2.2F), -95, 88), a0 = Mth.lerp(CoreCurve.smooth((age - 1) / 5F), -100, a1);
            d.at(c.pos).rotY(yaw).rotZ(-28).rotX(-8).cloth(s.erode(CoreCurve.smooth((age - 2) / 6F)), 14, 3, (u, v, n) -> {
                double g = Math.toRadians(a0 + (a1 - a0) * u), r = 2.7 - 1.15 * v * Math.sin(Math.PI * (0.12 + 0.88 * u) * 0.92);
                n.set((float) (Math.sin(g) * r), 0, (float) (Math.cos(g) * r));
            });
        });
        Kage.shizuku(c, c.pos.add(c.dir.scale(1.6)), c.dir.add(0, 0.25, 0), 40, 0.4F, 12);
        FxScreen.shake(0.22F, 5, c.pos, 16);
    }
}
