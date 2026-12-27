package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.ShushiBakudan.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.mokuton.ShushiBakudan;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 種子爆弾の見た目。題: 花火の種。くるくる回る種(飛ぶ) → 根を張り、芽(0-6) → 茎が立ち、つぼみ(6-16) → はち切れそうに震えて膨らむ(16-26) → 大輪(26-30) → 花びらが花火のように開いて弾ける。
 */
final class ShushiFx {
    /** 花: 椿の紅 / 向日葵の金 / 桔梗の青紫 / 牡丹の桃 / 菊の白 / 百合の橙。順に 花びらの数・幅・丸み・重ね */
    private record Hana(FxRamp iro, FxRamp shin, int n, float wide, float cup, int kasane, int light) {}

    private static final Hana[] KIND = {
        new Hana(FxRamp.stops(0F, 0x4A0610, 0.35F, 0xAE1424, 0.65F, 0xE63A3C, 0.88F, 0xFF9A84, 1F, 0xFFE4D4), FxRamp.GOLD, 6, 0.86F, 0.34F, 2, 0xFF5A48),
        new Hana(FxRamp.stops(0F, 0x7A3A06, 0.35F, 0xDC8A0E, 0.65F, 0xFFC42C, 0.88F, 0xFFEB8C, 1F, 0xFFFBE0), Te.KI, 16, 0.34F, 0.10F, 2, 0xFFC840),
        new Hana(FxRamp.stops(0F, 0x1C1450, 0.35F, 0x443AB0, 0.65F, 0x7A78E8, 0.88F, 0xC4C6FF, 1F, 0xF4F4FF), FxRamp.stops(0F, 0x6A6AB0, 0.5F, 0xE8E8FF, 1F, 0xFFFFFF), 5, 1.00F, 0.22F, 1, 0x8C8CFF),
        new Hana(FxRamp.stops(0F, 0x6A1A44, 0.35F, 0xCC4C86, 0.65F, 0xF48CB4, 0.88F, 0xFFCCDE, 1F, 0xFFF4F8), FxRamp.GOLD, 9, 0.66F, 0.42F, 3, 0xFF9AC4),
        new Hana(FxRamp.stops(0F, 0x7A7258, 0.35F, 0xCEC6A4, 0.65F, 0xF4F0DC, 0.88F, 0xFFFDF4, 1F, 0xFFFFFF), FxRamp.GOLD, 20, 0.22F, 0.16F, 3, 0xFFF4C8),
        new Hana(FxRamp.stops(0F, 0x6A1E06, 0.35F, 0xD05410, 0.65F, 0xFF8C34, 0.88F, 0xFFCE8C, 1F, 0xFFF4DC), FxRamp.stops(0F, 0x4A1A08, 0.5F, 0xA0481C, 1F, 0xE8A060), 6, 0.44F, 0.20F, 1, 0xFF9A4A)};
    private static final FxRamp KAFUN = FxRamp.stops(0F, 0x8A6A14, 0.35F, 0xDCB43C, 0.7F, 0xFFE88C, 1F, 0xFFFCE4);

    private ShushiFx() {}

    static void register() {
        FxRegistry.registerEntity("mokuton/shushi_bakudan/tane", (JutsuProjectile e) -> new Tane(e));
        FxRegistry.registerEntity("mokuton/shushi_bakudan/hana", (JutsuZone e) -> new Saku(e));
        FxRegistry.register("mokuton/shushi_bakudan/hajiku", ShushiFx::hajiku);
    }

    private static FxStyle petal(FxRamp r) {
        return FxStyle.tile("flow", "noise").uvA(1.3F, 1).uvB(2, 2).calm(0.68F).ramp(r).glow(0.08F).bloom(0.12F).lit(0.5F).soft(0).solid(true);
    }

    // ------------------------------------------------------------ 種

    /** 縞の入った種に、薄い羽が二枚。回りながら飛ぶ */
    private static final class Tane extends BodyFx<JutsuProjectile> {
        private final FxStyle shell = FxStyle.tile("scales", "noise").uvA(3, 2).calm(0.4F).ramp(Te.KI).glow(0.05F).lit(0.6F).soft(0).solid(true), wing = petal(Te.AO), tail;
        private final Vec3[] was = new Vec3[8];

        Tane(JutsuProjectile e) {
            super(e);
            tail = FxStyle.tile("flow").uvA(1, 1).calm(0.7F).ramp(KIND[kind(e.fxParam())].iro).glow(0.35F).bloom(0.3F).soft(0.2F).edge(0.4F, 0.35F).edgeSoft(0.5F);
        }

        @Override
        protected void update() {
            System.arraycopy(was, 0, was, 1, was.length - 1);
            was[0] = e.position().add(0, 0.05, 0);
            if (age % 2 == 0) c.emit("pollen").ramp(KAFUN).glow(0.3F).at(e.position()).sphere(0.08F).speed(0.01F, 0.03F).gravity(0.002F).life(10, 18).size(0.02F, 0.04F).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial);
            Vec3 p = e.getPosition(partial).add(0, 0.05, 0);
            FxPath path = new FxPath().add(p, 0.10F);
            for (int i = 0; i < was.length; i++) if (was[i] != null) path.add(was[i], 0.10F * (1 - (i + 1F) / was.length));
            if (path.size() > 2) d.ribbon(tail.alpha(0.8F), path);
            d.push().at(p).face(e.velocity()).rotZ(t * 34);
            d.push().scale(0.115F, 0.115F, 0.17F).sphere(shell, 1).pop();
            for (int i = 0; i < 2; i++) d.push().rotZ(i * 180).move(0, 0.08, -0.06).rotX(-60).petal(wing, 0.34F, 0.17F, 30, -30, 0.1F, 0.95F, 0).pop();
            d.pop();
        }
    }

    // ------------------------------------------------------------ 育つ

    private static final class Saku extends BodyFx<JutsuZone> {
        private final Hana h = KIND[ShushiBakudan.kind(e.fxParam())];
        private final Vec3 up = ShushiBakudan.up(e.fxParam());
        private final boolean host = e.host() != null;
        private final FxStyle petal = petal(h.iro), back = petal(h.iro).heat(0.8F), green = FxStyle.tile("flow", "noise").uvA(4, 1).uvB(6, 2).calm(0.6F).ramp(Te.WAKABA).glow(0.04F).lit(0.65F).soft(0).solid(true),
            root = FxStyle.tile("flow", "noise").uvA(3, 1).uvB(5, 2).calm(0.4F).ramp(Te.KI).glow(0.02F).lit(0.7F).soft(0).solid(true), shin = FxStyle.tile("scales").uvA(6, 3).calm(0.3F).ramp(h.shin).glow(0.15F).bloom(0.2F).lit(0.4F).soft(0).solid(true),
            halo = FxStyle.glow().ramp(h.iro).glow(0.7F).bloom(0.5F).soft(0.4F), leaf = Ha.style();
        private final Ha leaves = new Ha(6);
        private final float yaw = Te.hash(e.seed()) * 360;

        Saku(JutsuZone e) {
            super(e);
        }

        @Override
        protected void update() {
            Vec3 p = e.position();
            if (age == 0) {
                Te.burst(c, p, 0.6F, host ? 0 : 3);
                Te.leaves(c, "leaf_1", Te.AO).at(p).sphere(0.1F).upward(60).speed(0.05F, 0.14F).life(14, 26).size(0.05F, 0.09F).burst(4);
            }
            // 咲く前に、花粉を吸い集める
            if (age > 12 && age < SAKU - 2 && age % 2 == 0) c.emit("pollen").ramp(KAFUN).glow(0.6F).bloom(0.4F).at(p.add(up.scale(1.1))).sphere(1.6F, 1).inward().speed(0.02F, 0.05F).attract(() -> e.position().add(up.scale(1.1)), 0.02F, 0.12F).orbit(7).drag(0.95F).life(10, 16).size(0.025F, 0.05F).burst(2);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), size = 1.75F * e.fxScale();
            Vec3 at = e.getPosition(partial);
            float grow = CoreCurve.out((t - 2) / 12), bud = CoreCurve.smooth((t - 6) / 18), open = CoreCurve.back((t - (SAKU - 5)) / 5);
            // 三度しゃくり上げて膨らむ
            float gulp = 0;
            for (int i = 0; i < 3; i++) gulp += (float) Math.exp(-Mth.square((t - 11 - i * 5) * 0.8F));
            float quake = t > 18 ? 0.05F * Mth.sin(t * 4.3F) * Math.min(1, (t - 18) / 6) : 0;
            d.push().at(at).standOn(up).rotY(yaw).scale(size);
            // 根が面をつかむ
            for (int i = 0; i < 6; i++) {
                float k = CoreCurve.out((t - i * 0.3F) / 4), a = i * 60 + 24 * Te.hash(e.seed() + i);
                d.push().rotY(a).rotX(92 - 14 * Te.hash(i + 3)).spike(root, 0.045F, 0.42F * k, 5, 0, 0).pop();
            }
            float gulps = gulp, high = 0.62F * grow * (1 + 0.10F * gulp), lean = 0.10F * Mth.sin(t * 0.5F) * grow;
            // 茎
            d.lathe(green, 6, 5, (u, v, r) -> {
                r.set(0.042F * (1.25F - 0.45F * v) * (1 + 0.6F * gulps * (float) Math.exp(-Mth.square((v - Mth.frac(t * 0.2F)) * 6))), high * v, 1, 0.45F + 0.3F * v);
                r.dx = lean * v * v;
            });
            d.pop();
            // 葉は世界の座標で
            Vec3 side = Math.abs(up.y) > 0.5 ? new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw)) : new Vec3(0, 1, 0), cross = side.cross(up);
            leaves.clear(at);
            for (int i = 0; i < 4; i++) {
                float k = CoreCurve.back((t - 4 - i * 1.6F) / 4) * size;
                Vec3 out = side.scale(Mth.cos(i * 1.7F)).add(cross.scale(Mth.sin(i * 1.7F)));
                leaves.put(at.add(up.scale((0.10 + 0.11 * i) * grow * size)), out.add(up.scale(0.45 - 0.08 * i)), up, 0.46F * k, 0.26F * k, 0.18F, i % 2 == 0 ? 0 : 3, 1);
            }
            leaves.draw(d, leaf);
            // 花
            d.push().at(at).standOn(up).rotY(yaw).scale(size).move(lean, high, 0).rotZ(quake * 200).scale(1 + quake);
            float fat = (0.10F + 0.26F * bud) * (1 + 0.16F * gulp);
            if (open <= 0.02F) bud(d, fat, bud);
            else bloom(d, Math.min(1.12F, open), 0.92F);
            d.pop();
            if (bud > 0.3F) {
                Vec3 f = at.add(up.scale(high * size + 0.1));
                d.billboard(halo.alpha(0.12F * bud + 0.16F * Math.max(0, open)), f, 0.7F + 0.8F * bud + 0.8F * Math.max(0, open), 0);
                d.light(f, 3.5F, h.light, 0.5F * bud + 0.8F * Math.max(0, open));
            }
        }

        /** つぼみ: 萼に包まれ、色が覗く */
        private void bud(FxDraw d, float r, float k) {
            d.push().move(0, r * 0.9, 0).scale(r * 0.82F, r * (1.05F + 0.25F * k), r * 0.82F).sphere(petal, 1).pop();
            d.petals(back, 5, r * 0.25F, r * 2.3F, r * 1.5F, 82, 34, 0.5F, 0.7F, 0);
            d.petals(green, 5, r * 0.20F, r * Mth.lerp(k, 2.3F, 1.5F), r * 1.1F, Mth.lerp(k, 84, 66), 26, 0.4F, 0.9F, 0);
        }

        private void bloom(FxDraw d, float open, float r) {
            d.petals(green, 5, 0.05F, 0.34F, 0.18F, 20, -20, 0.2F, 0.9F, 0);
            for (int i = 0; i < h.kasane; i++) {
                float l = r * (1 - 0.24F * i);
                d.push().rotY(i * 180F / h.n).move(0, 0.03F * i, 0);
                d.petals(i == 0 ? back : petal, h.n, 0.06F, l * open, l * h.wide, Mth.lerp(open, 84, 14 + 19 * i), Mth.lerp(open, 30, -26), h.cup, 1, 0);
                d.pop();
            }
            d.push().move(0, 0.05, 0).scale(0.17F * open, 0.10F * open, 0.17F * open).sphere(shin, 1).pop();
        }
    }

    // ------------------------------------------------------------ 弾ける

    private static void hajiku(FxContext c) {
        Hana h = KIND[(int) c.param(0, 0) % KIND.length];
        Vec3 up = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : c.dir, at = c.pos.add(up.scale(1.0));
        FxStyle big = petal(h.iro).glow(0.22F).bloom(0.35F), thin = petal(h.iro).heat(1.15F).glow(0.30F).bloom(0.35F);
        float yaw = c.rand(0, 360);
        // 花そのものが、二重の大輪に膨らんで千切れる
        c.draw(14, (d, t, age) -> {
            float k = CoreCurve.out(t * 2.0F), gone = CoreCurve.smooth((t - 0.40F) / 0.6F);
            for (int i = 0; i < 2; i++) {
                float r = (i == 0 ? 3.1F : 2.1F) * k;
                d.push().at(at).standOn(up).rotY(yaw + i * 180F / h.n + 14 * k).petals(i == 0 ? big.erode(gone) : thin.erode(gone * 0.9F), h.n, 0.25F + 0.5F * k, r, r * h.wide * 0.85F, (i == 0 ? 10 : 42) + 16 * t, -18 - 20 * t, h.cup, 1, 0).pop();
            }
        });
        FxStyle core = FxStyle.glow().ramp(KAFUN).glow(1).bloom(1).soft(0.3F);
        c.draw(3, (d, t, age) -> d.billboard(core.alpha(0.8F * (1 - t)), at, 0.6F + 0.7F * t, 0));
        // 花粉の衝撃波
        FxGround g = c.ground(5);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(8, 0.8F).uvB(11, 1).warp(0.3F).ramp(KAFUN).matte().lit(0.4F).alpha(0.75F).edgeSoft(0.5F);
        c.draw(12, (d, t, k) -> d.groundRing(ring.erode(0.32F + 0.68F * t), c.pos, 0.4F + 2.5F * CoreCurve.out(t), 1.2F + 3.0F * CoreCurve.out(t), 0.55F * (1 - t) + 0.06F, g));
        c.draw(6, (d, t, age) -> d.warpRing(at, 3.2F, 0.2F + 0.7F * CoreCurve.out(t), 0.16F, 0.5F * (1 - t)));
        c.after(4, () -> c.emit("smoke_poof").ramp(KAFUN).matte().lit(0.35F).soft(0.5F).at(at).sphere(0.7F).outward().speed(0.07F, 0.18F).lift(0.02F).drag(0.87F).life(12, 22).size(0.30F, 0.60F).rotation(-40, 40).burst(5));
        c.emit("pollen").ramp(KAFUN).glow(0.6F).bloom(0.4F).at(at).sphere(0.3F).outward().speed(0.12F, 0.42F).gravity(0.004F).drag(0.90F).turbulence(0.01F, 0.5F).life(18, 40).size(0.03F, 0.07F).burst(30);
        c.emit("petal_1").ramp(h.iro).glow(0.08F).lit(0.4F).soft(0).at(at).sphere(0.3F).outward().speed(0.14F, 0.40F).lift(0.05F).gravity(0.007F).drag(0.92F).turbulence(0.014F, 0.4F).playSpeed().randomStart().rotation(0, 360).life(24, 48).size(0.09F, 0.18F).alpha(Curve.of(0, 1, 0.85F, 1, 1, 0)).burst(18);
        Te.leaves(c, "leaf_1", Te.AO).at(at).sphere(0.2F).outward().speed(0.10F, 0.26F).life(18, 34).size(0.07F, 0.13F).burst(6);
        c.debris(c.pos.add(up.scale(0.1)), up, 50, 0.24F, 5, 0.12F);
        c.light(7, h.light, 2.4F, 8);
        FxScreen.shake(0.34F, 7, at, 14);
    }
}
