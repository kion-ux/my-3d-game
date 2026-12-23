package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 火遁・紅蓮大玉の見た目 */
final class GurenOhdamaFx {
    /** 冷えて黒く縁取られた炎から白熱した芯まで */
    private static final FxRamp CORE = FxRamp.stops(0F, 0x8E1E06, 0.3F, 0xF25A12, 0.6F, 0xFFB03A, 0.85F, 0xFFEFA8, 1F, 0xFFFFF4);
    private static final FxRamp SOOT = FxRamp.stops(0F, 0x0B0706, 0.45F, 0x1E1512, 0.8F, 0x4A3A33, 1F, 0x7A675C);

    private GurenOhdamaFx() {}

    static void register() {
        ChargeFx.register("katon/guren_ohdama", GurenOhdamaFx::gather);
        FxRegistry.register("katon/guren_ohdama/breath", GurenOhdamaFx::breath);
        FxRegistry.registerEntity("katon/guren_ohdama/ball", (JutsuProjectile e) -> new Ball(e));
        FxRegistry.register("katon/guren_ohdama/burst", GurenOhdamaFx::burst);
    }

    /** 流れる炎の殻。u は周方向、v は高さ */
    private static FxStyle flame(float u, float v, float speed) {
        return FxStyle.tile("flame", "noise").uvA(u, v).scrollA(0.006F, speed).uvB(u + 1, v * 1.5F).scrollB(-0.01F, speed * 1.6F).warp(0.5F).ramp(FxRamp.FIRE).glow(0.9F).bloom(0.7F);
    }

    // ------------------------------------------------------------ 溜め: 胸に火を吸い込む

    private static void gather(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor mouth = c.bone("mouth");
        FxPose p = new FxPose();
        float u = fp ? 0.30F : 1F;
        FxStyle halo = FxStyle.glow().ramp(FxRamp.FIRE).heat(0.85F).bloom(0.6F).soft(0).front();
        FxStyle seed = FxStyle.sprite("fire_ball_small").ramp(CORE).glow(1).bloom(1.2F).soft(0).front().bias(0.05F);
        nodes.add(c.draw(-1, (d, t, age) -> {
            if (!mouth.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            float k = level.at(d.partial()), s = u * (0.10F + 0.26F * k) * (1 + 0.06F * Mth.sin(age * 1.7F));
            Vec3 at = p.pos().add(p.forward().scale(u * (0.22 + 0.12 * k)));
            o.billboard(halo.alpha(0.55F + 0.4F * k), at, s * 3.6F, 0);
            o.billboard(seed.frame((age * 1.2F) % 16).alpha(1), at, s, 0);
            o.light(at, fp ? 2.2F : 7F, 0xFF8A30, 0.8F + 2.2F * k);
        }));
        // 四方の熱が渦を巻いて口元へ流れ込む
        nodes.add(c.emit(FxStyle.spark()).ramp(FxRamp.FIRE).glow(1).bloom(1).at(mouth).local().sphere(1.5F * u, 0.8F).inward().speed(0.08F * u, 0.15F * u).orbit(new Vec3(0, 0, 1), 9).life(9, 14)
            .size(0.018F * u, 0.045F * u).sizeCurve(Curve.of(0, 0, 0.3F, 1, 1, 0.5F)).heat(Curve.of(0, 0.5F, 1, 1.2F)).streak(1.4F / u).core().rate(4.5F, 600));
        nodes.add(c.emit("fire_wisp").ramp(FxRamp.FIRE).glow(0.95F).bloom(0.6F).at(mouth).local().sphere(1.1F * u, 0.6F).inward().speed(0.06F * u, 0.10F * u).orbit(new Vec3(0, 0, 1), 7).life(9, 13)
            .size(0.05F * u, 0.13F * u).sizeCurve(Curve.of(0, 0.3F, 0.5F, 1, 1, 0.2F)).rate(1.1F, 600));
        if (!fp) {
            // 足元の草が熱に煽られる
            nodes.add(c.emit("smoke_steam").ramp(FxRamp.SMOKE).matte().at(FxAnchor.body(e, 0)).ring(1.0F, 0.5F).upward(14).speed(0.02F, 0.06F).drag(0.96F).life(14, 24).size(0.12F, 0.26F).alpha(0.35F, Curve.PUFF)
                .rate(0.8F, 600));
        }
    }

    // ------------------------------------------------------------ 吐く

    private static void breath(FxContext c) {
        Entity e = c.entity();
        boolean fp = e != null && FxAnchor.firstPerson(e);
        float r = c.scale;
        Vec3 from = c.pos.add(c.dir.scale(fp ? 0.5 : 0.1)).add(0, fp ? -0.28 : 0, 0);
        FxStyle jet = flame(4, 2.6F, -0.16F).heat(1.05F).edge(0.02F, 0.4F).bloom(0.45F);
        FxStyle core = flame(3, 1.8F, -0.2F).ramp(CORE).heat(1.4F).edge(0.02F, 0.35F).bloom(0.7F);
        c.draw(9, (d, t, age) -> {
            float len = (1.2F + r * 2.6F) * CoreCurve.out(age / 4F), w = r * (0.35F + 0.75F * CoreCurve.out(age / 5F)), er = CoreCurve.smooth((t - 0.45F) / 0.55F);
            d.at(from).face(c.dir).cone(jet.erode(0.24F + 0.76F * er), 0.10F, w, len);
            d.at(from).face(c.dir).rotZ(50).cone(core.erode(0.28F + 0.72F * er), 0.06F, w * 0.6F, len * 0.9F);
            d.light(from.add(c.dir.scale(len * 0.6)), 6 + r * 3, 0xFF8A30, 2 * (1 - t));
        });
        c.emit("fire_tongue").ramp(FxRamp.FIRE).glow(0.95F).bloom(0.7F).at(from.add(c.dir.scale(0.4))).dir(c.dir, 17).speed(0.35F + r * 0.12F, 0.8F + r * 0.22F).drag(0.86F).life(7, 13).size(0.18F * r, 0.42F * r)
            .sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 0.5F)).heat(Curve.of(0, 1.4F, 1, 0.45F)).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rotation(-40, 40).rate(3.5F, 5);
        c.emit(FxStyle.spark()).ramp(FxRamp.FIRE).glow(1).bloom(1).at(from).dir(c.dir, 24).speed(0.4F, 1.3F).drag(0.92F).gravity(0.012F).life(10, 22).size(0.03F, 0.07F).sizeCurve(Curve.SHRINK).streak(1.2F)
            .burst(26);
        c.emit("smoke_trail").ramp(FxRamp.DARK_SMOKE).matte().soft(0.5F).at(from.add(c.dir.scale(0.6))).dir(c.dir, 40).speed(0.05F, 0.24F).drag(0.88F).gravity(-0.004F).life(16, 28).size(0.16F, 0.36F)
            .alpha(0.7F, Curve.HOLD_FADE).after(2).burst(8);
        FxScreen.shake(0.12F + 0.1F * r, 8, c.pos, 12);
        if (c.mine()) FxScreen.radialBlur(0.25F + 0.1F * r, 7);
    }

    // ------------------------------------------------------------ 転がる大玉

    private static final class Ball extends BodyFx<JutsuProjectile> {
        private final FxStyle halo = FxStyle.glow().ramp(FxRamp.FIRE).heat(0.62F).bloom(0.45F).soft(1F);
        private final FxStyle core = flame(3, 2, 0.05F).ramp(CORE).heat(1.5F).glow(1).bloom(0.7F);
        private final FxStyle crust = flame(4, 2.4F, 0.055F).heat(0.92F).erode(0.26F).bloom(0.35F).edgeSoft(0.2F);
        private final FxStyle soot = FxStyle.tile("smoke", "noise").uvA(4, 2).scrollA(0.01F, 0.03F).uvB(5, 3).scrollB(-0.015F, 0.05F).ramp(SOOT).glow(0.05F).bloom(0).lit(0.5F).erode(0.58F).edgeSoft(0.18F);
        private final FxStyle rim = FxStyle.disc().ramp(FxRamp.FIRE).glow(1).heat(1.1F).fresnel(0.95F, 0.55F).bloom(0.8F).alpha(0.75F);
        private final FxStyle tail = flame(4, 1.6F, -0.13F).heat(1.25F).edge(0.04F, 0.55F).erode(0.12F);
        private final FxStyle tail2 = flame(3, 1.3F, -0.17F).ramp(CORE).heat(1.6F).edge(0.04F, 0.5F).erode(0.2F).bloom(0.9F);
        private Vec3 way = Vec3.ZERO;

        Ball(JutsuProjectile e) {
            super(e);
            way = c.dir;
        }

        @Override
        protected void update() {
            Vec3 v = e.velocity(), at = e.position();
            float r = e.fxScale();
            if (v.lengthSqr() > 1.0E-4) way = v.normalize();
            // 転がりながら舐める炎
            c.emit("fire_tongue").ramp(FxRamp.FIRE).glow(0.95F).bloom(0.6F).at(at).sphere(r * 0.95F, 0.15F).outward().speed(0.02F, 0.08F).inherit(v.scale(0.45)).lift(0.05F).drag(0.92F).life(7, 13)
                .size(0.22F * r, 0.46F * r).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 0.3F)).heat(Curve.of(0, 1.25F, 1, 0.5F)).erode(Curve.of(0, 0, 0.5F, 0, 1, 1)).rotation(-30, 30).burst(4);
            // 後ろへ流れる黒煙。熱いうちは赤く光る
            Vec3 back = at.subtract(way.scale(r * 1.1));
            c.emit("smoke_loop").ramp(FxRamp.stops(0F, 0x14100F, 0.4F, 0x3A2A24, 0.7F, 0x8A5A3A, 1F, 0xFFB060)).glow(0.15F).bloom(0.1F).lit(0.75F).soft(0.7F).at(back).sphere(r * 0.7F).speed(0.02F, 0.07F).inherit(v.scale(0.18))
                .gravity(-0.004F).drag(0.93F).life(20, 36).size(0.40F * r, 0.75F * r).sizeCurve(Curve.of(0, 0.6F, 1, 1.35F)).alpha(0.62F, Curve.of(0, 0, 0.12F, 1, 1, 0)).rotation(-60, 60).randomStart().burst(2);
            c.emit(FxStyle.spark()).ramp(FxRamp.FIRE).glow(1).bloom(1).at(at).sphere(r * 0.8F).dir(way.scale(-1).add(0, 0.25, 0), 60).speed(0.05F, 0.35F).inherit(v.scale(0.5)).gravity(0.012F).drag(0.95F).life(12, 26)
                .size(0.025F, 0.065F).sizeCurve(Curve.SHRINK).streak(1).core().burst(5);
            // 地面が近ければ焦がして進む
            double y = Targets.groundY(c.level, at.x, at.y, at.z, 1, Mth.ceil(r * 1.9F));
            if (!Double.isNaN(y)) {
                Vec3 foot = new Vec3(at.x, y, at.z);
                c.decal(FxStyle.sprite("ink_blot").ramp(SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.75F).frameAt(c.rand(0, 1)), foot, r * c.rand(0.75F, 1.05F), c.rand(0, 360), 160);
                c.decal(FxStyle.tile("crack", "noise").uvA(0.7F, 0.7F).uvB(1, 1).ramp(FxRamp.LAVA).heat(1.3F).glow(1).bloom(0.6F).erode(0.35F), foot, r * 0.8F, c.rand(0, 360), 34);
                c.emit("dust_kick").ramp(c.dustRamp(foot)).matte().at(foot.add(0, 0.1, 0)).ring(r * 0.8F, 0.4F).speed(0.05F, 0.14F).lift(0.03F).drag(0.88F).life(10, 18).size(0.2F * r, 0.36F * r).burst(2);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, r = e.fxScale() * CoreCurve.out((a + 1.5F) / 5F) * (1 + 0.025F * Mth.sin(a * 1.9F));
            Vec3 at = e.at(partial);
            float roll = a * 24F;
            d.billboard(halo.alpha(0.8F), at, r * 2.5F, 0);
            // 進む向きに尾を引く
            d.at(at).face(way.scale(-1)).rotZ(a * 11).cone(tail, r * 0.96F, r * 0.18F, r * 3.0F);
            d.at(at).face(way.scale(-1)).rotZ(-a * 14).cone(tail2, r * 0.72F, r * 0.08F, r * 2.3F);
            // 芯 → 冷えた皮 → 煤 → 縁の光
            d.at(at).face(way).rotX(roll).sphere(core, r * 0.90F);
            d.at(at).face(way).rotX(roll * 0.82F).rotZ(40).sphere(crust, r * 0.98F);
            d.at(at).face(way).rotX(roll * 0.65F).rotZ(-55).sphere(soot, r * 1.02F);
            d.at(at).sphere(rim, r * 1.06F);
            d.warpHeat(at.subtract(way.scale(r * 1.4)).add(0, r * 0.5, 0), r * 1.9F, 0.35F);
            d.light(at, 8 + r * 5, 0xFF7E28, 2.2F);
        }
    }

    // ------------------------------------------------------------ 着弾

    private static void burst(FxContext c) {
        float r = c.scale;
        FxGround g = c.ground(r * 5);
        double gy = Targets.groundY(c.level, c.pos.x, c.pos.y, c.pos.z, 2, Mth.ceil(r + 1.5F));
        boolean grounded = !Double.isNaN(gy);
        Vec3 foot = grounded ? new Vec3(c.pos.x, gy, c.pos.z) : c.pos, mid = foot.add(0, r * 0.7, 0);
        // 白い閃き
        FxStyle flash = FxStyle.sprite("blast_flash").ramp(CORE).glow(1).bloom(1.4F).soft(0).bias(0.6F);
        FxStyle glare = FxStyle.glow().ramp(FxRamp.FIRE).heat(1.1F).bloom(0.6F).soft(0);
        c.draw(6, (d, t, age) -> {
            d.billboard(glare.alpha((1 - t) * 0.8F), mid, r * (2.8F + 1.2F * t), 0);
            d.billboard(flash.frameAt(t), mid, r * (2.6F + 1.2F * CoreCurve.out(t)), 14);
        });
        // 膨らむ火の球 → 裂けて消える
        FxStyle shell = flame(5, 2.4F, 0.03F).bloom(0.45F).edgeSoft(0.25F), inner = flame(3, 1.8F, 0.04F).ramp(CORE).bloom(0.6F);
        c.draw(16, (d, t, age) -> {
            float k = r * (0.9F + 1.55F * CoreCurve.out(age / 9F));
            d.at(mid).rotY(age * 6).sphere(inner.heat(1.45F - 0.9F * t).erode(0.1F + 0.95F * CoreCurve.smooth(t * 1.5F)), k * 0.84F);
            d.at(mid).rotY(-age * 5).sphere(shell.heat(1.12F - 0.55F * t).erode(0.12F + 0.9F * CoreCurve.smooth((t - 0.15F) / 0.85F)), k);
        });
        // 火柱: 渦を巻いて噴き上がる2重の炎
        FxStyle column = flame(4, 2.2F, -0.09F).edge(0.03F, 0.45F), column2 = flame(3, 1.6F, -0.12F).ramp(CORE).edge(0.03F, 0.4F).bloom(1.1F);
        if (grounded) c.draw(1, 26, (d, t, age) -> {
            float h = r * 5.2F * CoreCurve.out(age / 8F), er = CoreCurve.smooth((t - 0.35F) / 0.65F);
            d.at(foot).rotY(age * 15).cylinder(column.heat(1.12F - 0.45F * t).erode(0.12F + 0.9F * er), r * 1.05F, r * (0.7F + 0.6F * t), h);
            d.at(foot).rotY(-age * 21).cylinder(column2.heat(1.5F - 0.8F * t).erode(0.16F + 0.9F * er), r * 0.62F, r * 0.42F, h * 0.86F);
        });
        // 地を走る火の輪と土煙の輪
        FxStyle fireRing = flame(14, 0.8F, -0.05F).heat(1.5F).edge(0, 0.45F).bloom(0.9F);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(Math.round(r * 6), 1).uvB(Math.round(r * 4), 1).scrollA(0, -0.02F).ramp(c.dustRamp(foot)).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        if (grounded) c.draw(18, (d, t, age) -> {
            float k = r * (0.8F + 4.0F * CoreCurve.out(t));
            d.groundRing(dust.erode(t * t).alpha(0.95F), foot, k * 0.70F, k * 1.04F, r * 0.75F * (1 - t) + 0.15F, g);
            if (t < 0.75F) d.groundRing(fireRing.erode(0.1F + 1.2F * t), foot, k * 0.80F, k * 0.98F, r * 0.55F * (1 - t), g);
        });
        // 炎の塊が八方へ
        c.emit("blast_round").ramp(FxRamp.stops(0F, 0x120C0A, 0.25F, 0x3E1408, 0.45F, 0xC23C0A, 0.65F, 0xFF8A24, 0.85F, 0xFFD98A, 1F, 0xFFFFF0)).glow(0.7F).bloom(0.55F).lit(0.5F).soft(0.8F).at(mid).sphere(r * 0.7F, 0.5F)
            .outward().speed(0.10F * r, 0.26F * r).lift(0.05F * r).drag(0.84F).gravity(-0.003F).life(18, 32).size(0.55F * r, 1.05F * r).sizeCurve(Curve.of(0, 0.45F, 0.25F, 1, 1, 1.2F)).rotation(-70, 70).burst(13);
        c.emit("fire_burst").ramp(FxRamp.FIRE).glow(1).bloom(0.8F).at(mid).sphere(r * 0.5F).outward().speed(0.12F * r, 0.3F * r).drag(0.8F).life(9, 15).size(0.6F * r, 1.1F * r).rotation(0, 360).burst(7);
        // 立ち昇る黒煙。40tick かけて茸のように開く
        c.emit("smoke_billow").ramp(FxRamp.stops(0F, 0x0C0908, 0.35F, 0x2A1F1B, 0.65F, 0x5A463C, 1F, 0x96806F)).glow(0).bloom(0).lit(0.85F).soft(1F).at(mid).sphere(r * 0.6F).upward(26).speed(0.10F * r, 0.24F * r).drag(0.92F)
            .gravity(-0.002F).life(46, 84).size(0.8F * r, 1.5F * r).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.35F)).alpha(0.85F, Curve.of(0, 0, 0.08F, 1, 0.55F, 0.9F, 1, 0)).rotation(-40, 40).after(3).burst(15);
        // 火の粉と燃えさし
        FxStyle streak = FxStyle.strip().ramp(FxRamp.FIRE).heat(1.1F).bloom(0.6F).soft(0);
        c.emit(FxStyle.spark()).ramp(FxRamp.FIRE).glow(1).bloom(1.1F).at(mid).sphere(r * 0.5F).upward(78).speed(0.3F, 0.55F + 0.2F * r).gravity(0.028F).drag(0.965F).bounce(0.35F).life(22, 50).size(0.04F, 0.10F)
            .sizeCurve(Curve.of(0, 1, 0.7F, 0.8F, 1, 0)).streak(1.1F).core().burst(46);
        c.emit("fire_ember").ramp(FxRamp.FIRE).glow(1).bloom(0.8F).at(mid).sphere(r * 0.4F).upward(62).speed(0.32F, 0.6F + 0.16F * r).gravity(0.034F).drag(0.98F).bounce(0.3F).life(26, 46).size(0.08F, 0.17F).playSpeed()
            .trail(streak, 0.07F, 6).burst(12);
        c.emit(FxStyle.glow()).ramp(FxRamp.FIRE).glow(1).bloom(0.8F).at(mid).sphere(r * 2.2F).upward(30).speed(0.02F, 0.08F).gravity(-0.002F).turbulence(0.006F, 0.5F).drag(0.98F).life(40, 90).size(0.02F, 0.045F)
            .alpha(Curve.BELL).after(8).burst(34);
        if (grounded) {
            FxStyle scorch = FxStyle.sprite("rock_crack_1").ramp(SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.95F).frame(11.9F);
            c.decal(FxStyle.glow().ramp(SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.85F), foot, r * 2.7F, 0, 420);
            c.decal(scorch, foot, r * 2.4F, c.rand(0, 360), 420);
            c.decal(FxStyle.tile("crack", "noise").uvA(1.6F, 1.6F).uvB(1.3F, 1.3F).ramp(FxRamp.LAVA).heat(1.5F).glow(1).bloom(0.9F).erode(0.2F), foot, r * 1.7F, c.rand(0, 360), 90);
            c.debris(foot.add(0, 0.3, 0), new Vec3(0, 1, 0), 0.85F, 0.35F + 0.1F * r, Math.round(8 + r * 7), 0.26F + 0.03F * r);
        }
        c.draw(9, (d, t, age) -> d.warpRing(mid, r * 6.5F, t, 0.2F, 1.4F * (1 - t)));
        c.draw(46, (d, t, age) -> d.light(mid.add(0, r * 0.5, 0), 10 + r * 7, 0xFF8430, (age < 3 ? 3.6F : 2.6F * (1 - t) * (1 - t)) * (0.9F + 0.1F * Mth.sin(age * 2.3F))));
        float near = FxScreen.near(c.pos, 14 + r * 10);
        FxScreen.flash(0xFFC890, 0.30F * near, 5);
        FxScreen.shake(Math.min(1F, 0.35F + 0.25F * r), 14 + Math.round(r * 4), c.pos, 20 + r * 12);
        if (near > 0.45F) FxScreen.chroma(0.5F * near, 8);
    }
}
