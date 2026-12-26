package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kageshuriken.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.function.Function;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 影手裏剣の見た目。空には一枚、地には九枚 */
final class KageshurikenFx {
    private static final FxRamp HAGANE = FxRamp.stops(0F, 0x14161E, 0.3F, 0x39404E, 0.6F, 0x7C8798, 0.85F, 0xD4DEEA, 1F, 0xFFFFFF);

    private KageshurikenFx() {}

    static void register() {
        FxRegistry.register("eiton/kageshuriken/nageru", KageshurikenFx::nageru);
        FxRegistry.register("eiton/kageshuriken/ukeru", KageshurikenFx::ukeru);
    }

    private static void nageru(FxContext c) {
        float tobu = c.param(0, 8), kaeru = c.param(2, 22);
        int n = (int) c.param(1, 9);
        Entity who = c.entity(), foe = c.targetEntity();
        Vec3 from = c.pos, to = c.target;
        Kage.Michi m = new Kage.Michi(c.level, from, to);
        Function<Float, Vec3> mato = p -> {
            if (foe == null || foe.isRemoved() || foe.position().distanceTo(to) > 4.5) return to;
            Vec3 q = foe.getPosition(p);
            return new Vec3(q.x, Kage.takasa(c.level, q, q.y), q.z);
        };
        // 本物の一枚: 右へふくらんで行き、左へ大きく回って戻る
        Function<Float, Vec3> tobi = t -> {
            Vec3 te = who == null ? from.add(0, 1.2, 0) : who.getPosition(1).add(0, 1.15, 0);
            if (t <= tobu) {
                double q = t / tobu, s = Math.sin(q * Math.PI);
                return te.lerp(to.add(0, 1.1, 0), q).add(m.r.scale(2.0 * s)).add(0, 0.9 * s, 0);
            }
            double q = CoreCurve.clamp((t - tobu) / (kaeru - tobu)), s = Math.sin(q * Math.PI);
            return to.add(0, 1.1, 0).add(m.f.scale(Math.sin(q * Math.PI) * 4 * (1 - q))).lerp(te, q * q * (3 - 2 * q)).add(m.r.scale(-4.6 * s)).add(0, 2.6 * s, 0);
        };
        FxStyle kou = FxStyle.sprite("kage_shuriken").ramp(HAGANE).glow(0).bloom(0.1F).lit(0.6F).soft(0), kuro = FxStyle.sprite("kage_shuriken").ramp(Kage.HA).glow(0.06F).bloom(0.2F).lit(0).soft(0), sumi = FxStyle.sprite("kage_shuriken").ramp(Kage.SUMI).glow(0).lit(0),
            suji = FxStyle.tile("wind", "noise").uvA(1, 1).uvB(1, 2).ramp(FxRamp.stops(0F, 0x2A2440, 0.5F, 0x7A6AB0, 1F, 0xF0EAFF)).glow(0.3F).bloom(0.3F).soft(0).edge(0, 0.4F).edgeSoft(0.1F);
        c.draw((int) kaeru, (d, t, age) -> {
            Vec3 p = tobi.apply(age), v = p.subtract(tobi.apply(Math.max(0, age - 0.6F)));
            d.at(p).rotY((float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG)).rotZ(age < tobu ? 18 : -34).rotX(-90).rotZ(age * 74).quad(kou, 0.42F, 0.42F);
            // 風の筋
            d.at(p).cloth(suji, 2, 7, (u, w, o) -> {
                Vec3 q = tobi.apply(Math.max(0, age - (float) w * 2.6F)).subtract(p);
                o.set((float) (q.x + m.r.x * (u - 0.5) * 0.7 * (1 - w)), (float) q.y, (float) (q.z + m.r.z * (u - 0.5) * 0.7 * (1 - w)));
            });
        });
        // 地の影: 一枚が三枚に、三枚が全部に分かれて走る
        FxStyle ato = Kage.obiHada();
        c.draw((int) tobu + 5, (d, t, age) -> {
            float q = Math.min(1, age / tobu);
            for (int i = 0; i < n; i++) {
                if (q < 0.30F && i > 0 || q < 0.58F && i % 3 != 0) continue;
                float k = i;
                Function<Double, Vec3> eda = z -> eda(m, mato.apply(d.partial()), (int) k, n, z);
                Vec3 p = eda.apply((double) q);
                if (q < 1) d.decal(sumi, p, 0.52F, age * 74 + i * 33, 0.9F);
                double z1 = q, z0 = Math.max(0, Math.max(age - 4.5F, 0) / tobu);
                if (z1 - z0 > 0.01) d.at(p).cloth(ato, 2, 8, (u, v, o) -> {
                    double z = z0 + (z1 - z0) * v;
                    Vec3 a = eda.apply(z), b = eda.apply(Math.min(1, z + 0.02)), g = b.subtract(a).multiply(1, 0, 1), w = g.lengthSqr() < 1e-6 ? m.r : new Vec3(-g.z, 0, g.x).normalize();
                    Vec3 x = a.add(w.scale((u - 0.5) * 0.36 * v)).subtract(p);
                    o.set((float) x.x, (float) x.y + 0.05F, (float) x.z);
                });
            }
        });
        // 的の足もと: 黒い手裏剣が地面から生え、回りながら斬り上げる
        Kage.mizu(c, to, 2.0F, (int) tobu - 1, 26);
        FxStyle ko = FxStyle.tile("slash", "noise").uvA(1, 1).uvB(2, 1).calm(0.35F).ramp(Kage.HA).glow(0.2F).bloom(0.3F).lit(0).soft(0).edge(0.02F, 0.3F).edgeSoft(0.06F);
        c.after((int) tobu, () -> c.draw(32, (d, t, age) -> {
            Vec3 o = mato.apply(d.partial());
            for (int i = 0; i < n; i++) {
                float a = age - tatsu(i, n);
                if (a < 0 || a > 13) continue;
                float g = Mth.TWO_PI * (i * 0.382F), tatsu = CoreCurve.out(a / 3.5F), nuke = CoreCurve.in(CoreCurve.clamp((a - 3) / 9)), r = Mth.lerp(CoreCurve.smooth(a / 7), 1.55F, 0.35F) + 1.5F * nuke, y = -0.6F + 1.5F * tatsu + 3.2F * nuke, dai = i == n - 1 ? 1.45F : 0.95F;
                Vec3 p = o.add(Math.sin(g + a * 0.10) * r, y, Math.cos(g + a * 0.10) * r);
                // 横から見ると一本の線になる薄さ。抜けるころには細く裂けて消える
                d.at(p).rotY(g * Mth.RAD_TO_DEG + 90 + a * 6).rotX(-90 * (1 - tatsu)).rotZ(a * 62).quad(kuro.erode(CoreCurve.smooth((a - 7) / 6)), dai, dai);
                if (a > 1 && a < 8) d.at(o.add(0, y, 0)).rotY(g * Mth.RAD_TO_DEG).rotX(-62).slash(ko.erode(CoreCurve.smooth((a - 2) / 6)), 0.8F, 1.35F + 0.5F * nuke, -70 + a * 14, 20 + a * 26);
            }
        }));
        c.after((int) tobu + 2, () -> {
            for (int i = 0; i < n; i += 2) {
                float g = Mth.TWO_PI * (i * 0.382F);
                c.emit("ink_splash_3").ramp(Kage.SUMI).glow(0).at(to.add(Math.sin(g) * 1.5, 0.05, Math.cos(g) * 1.5)).upward(24).speed(0.10F, 0.24F).gravity(0.035F).life(8, 14).size(0.3F, 0.7F).playSpeed().after((int) tatsu(i, n)).burst(2);
            }
        });
        c.after((int) tobu + 13, () -> FxScreen.shake(0.3F, 6, to, 26));
    }

    /** 枝の道すじ: 進むほど左右へ開き、終わりは敵を囲む輪の上へ */
    private static Vec3 eda(Kage.Michi m, Vec3 mato, int i, int n, double z) {
        int oya = i % 3 - 1;
        double sub = (i / 3 - (n / 3 - 1) / 2.0), hiraki = CoreCurve.smooth((float) ((z - 0.24) / 0.3)), ko = CoreCurve.smooth((float) ((z - 0.55) / 0.25)), g = Math.PI * 2 * (i * 0.382);
        double lat = oya * 2.3 * hiraki * (1 - 0.15 * z) + sub * 0.85 * ko;
        Vec3 p = m.at(m.len * z, lat), end = mato.add(Math.sin(g) * 1.55, 0.04, Math.cos(g) * 1.55);
        double w = CoreCurve.smooth((float) ((z - 0.72) / 0.28));
        return p.lerp(end, w);
    }

    /** 受け止める: 手の中でひと回りし、影が次の枚数ぶん、足もとに並ぶ */
    private static void ukeru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.min(SAIDAI, (int) c.param(0, 9) + MASU);
        c.emit(FxStyle.spark()).ramp(HAGANE).glow(0.8F).bloom(0.6F).at(c.bone("hand_r")).sphere(0.1F, 1).speed(0.05F, 0.16F).drag(0.9F).life(5, 10).size(0.02F, 0.05F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(9);
        FxStyle sumi = FxStyle.sprite("kage_shuriken").ramp(Kage.HA).heat(0.9F).glow(0.05F).lit(0);
        c.draw(26, (d, t, age) -> {
            Vec3 p = e.getPosition(d.partial());
            float in = CoreCurve.back(age / 5), out = CoreCurve.smooth((age - 17) / 9);
            for (int i = 0; i < n; i++) {
                double g = Math.PI * 2 * i / n + age * 0.05;
                d.decal(sumi.erode(out), p.add(Math.sin(g) * 1.25 * in, 0, Math.cos(g) * 1.25 * in), 0.24F, age * 20 + i * 40, 0.8F);
            }
        });
    }
}
