package dev.kiso.ninkai.client.jutsu.eiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 影刃の見た目。地の影が鞘、抜かれるのは黒い刀身 */
final class KagebaFx {
    /** 三太刀の、斬り上がる面の向き（正面から何度） */
    private static final float[] MUKI = {62, -62, 0};

    private KagebaFx() {}

    static void register() {
        FxRegistry.register("eiton/kageba/hashiru", KagebaFx::hashiru);
        FxRegistry.register("eiton/kageba/ha", KagebaFx::ha);
    }

    private static void hashiru(FxContext c) {
        Kage.Michi m = new Kage.Michi(c.level, c.pos, c.target);
        float n = c.param(0, 4);
        FxStyle s = Kage.obiHada();
        c.draw((int) n + 18, (d, t, age) -> {
            double b = m.len * CoreCurve.smooth(age / n), a = m.len * CoreCurve.smooth((age - n - 7) / 10);
            Kage.obi(d, m, a, b, 0.34, age, s);
        });
        for (int i = 1; i * 1.4 < m.len; i++) {
            double q = i * 1.4;
            c.emit("dust_kick").ramp(c.dustRamp(c.pos)).matte().at(m.at(q, 0)).ring(0.35F, 0.3F).outward().lift(0.02F).speed(0.04F, 0.10F).drag(0.88F).life(7, 12).size(0.25F, 0.5F).alpha(Curve.HOLD_FADE).playSpeed().after((int) (q / m.len * n)).burst(2);
        }
        Kage.mizu(c, c.target, 1.7F, Math.max(0, (int) n - 2), 26);
    }

    private static void ha(FxContext c) {
        int k = (int) c.param(0, 0);
        float take = c.scale, yaw = (float) (Mth.atan2(c.dir.x, c.dir.z) * Mth.RAD_TO_DEG) + MUKI[Mth.clamp(k, 0, 2)], muki = k == 1 ? -1 : 1;
        boolean oo = k == 2;
        Vec3 at = c.pos;
        FxStyle ha = FxStyle.sprite("kage_ha").ramp(Kage.HA).glow(0.10F).bloom(0.25F).lit(0).soft(0), ato = FxStyle.tile("slash", "noise").uvA(1, 1).uvB(2, 1).calm(0.35F).ramp(Kage.HA).glow(0.25F).bloom(0.4F).lit(0).soft(0).edge(0.02F, 0.30F).edgeSoft(0.06F);
        int nokoru = oo ? 11 : 6;
        c.draw(3 + nokoru + 5, (d, t, age) -> {
            float up = CoreCurve.out(age / 2.4F), down = CoreCurve.smooth((age - 3 - nokoru) / 5), kaku = Mth.lerp(up, 84, oo ? -10 : -24) * muki + (age > 2.4F ? Mth.sin(age * 5.2F) * 2.2F * Math.max(0, 1 - (age - 2.4F) / 4) : 0);
            // 刀身: 鍔元を地の影に残したまま、弧を描いて立つ。終わりは影へ納まる
            d.at(at).rotY(yaw).rotZ(kaku).move(0, take * (0.5F - 0.06F - 1.05F * down), 0);
            if (muki < 0) d.scale(-1, 1, 1);
            d.quad(ha, take * 80 / 256F * 0.58F, take * 0.5F);
        });
        // 斬り上げた弧
        c.draw(oo ? 9 : 6, (d, t, age) -> {
            float a1 = Mth.lerp(CoreCurve.out(age / 2.4F), 84, oo ? -10 : -24), a0 = Mth.lerp(CoreCurve.smooth((age - 1) / (oo ? 7F : 4.5F)), 88, a1);
            d.at(at).rotY(yaw).cloth(ato.erode(CoreCurve.smooth((age - 2) / (oo ? 7F : 4F))), 12, 3, (u, v, n) -> {
                double g = Math.toRadians(Mth.lerp((float) u, a0, a1)) * muki, r = take * (0.98 - 0.42 * v * u);
                n.set((float) (-Math.sin(g) * r), (float) (Math.cos(g) * r), 0);
            });
        });
        Kage.shizuku(c, at.add(0, 0.1, 0), new Vec3(0, 1, 0), 34, oo ? 0.55F : 0.36F, oo ? 18 : 8);
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at).ring(0.7F, 0.3F).outward().lift(0.05F).speed(0.08F, 0.20F).drag(0.88F).life(10, 18).size(0.4F, oo ? 1.3F : 0.8F).alpha(Curve.HOLD_FADE).playSpeed().burst(oo ? 12 : 5);
        c.emit(FxStyle.spark()).ramp(Kage.HA).glow(1).bloom(1).at(at.add(0, take * 0.45, 0)).dir(new Vec3(0, 1, 0), 46).speed(0.14F, 0.44F).gravity(0.02F).drag(0.92F).life(6, 13).size(0.025F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.6F).after(1).burst(oo ? 16 : 7);
        FxScreen.shake(oo ? 0.32F : 0.12F, oo ? 7 : 4, at, 24);
    }
}
