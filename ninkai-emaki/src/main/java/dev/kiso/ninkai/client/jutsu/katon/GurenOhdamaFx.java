package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 火遁・紅蓮大玉の見た目。溜めは炎の蕾、飛ぶ間は花弁に包まれた火の玉、着弾で紅い蓮が咲いて燃え尽きる */
final class GurenOhdamaFx {
    /** 紅蓮の色: 墨を含んだ紅 → 緋 → 橙 → 白熱 */
    static final FxRamp GUREN = FxRamp.stops(0F, 0x16020A, 0.15F, 0x560713, 0.33F, 0xB3101E, 0.52F, 0xEE3A1B, 0.70F, 0xFF7E22, 0.84F, 0xFFC652, 0.95F, 0xFFF0B0, 1F, 0xFFFFF2);
    /** 芯の色: 緋から白熱まで */
    private static final FxRamp CORE = FxRamp.stops(0F, 0xB8240E, 0.3F, 0xFF6E1A, 0.6F, 0xFFB93E, 0.85F, 0xFFEBA0, 1F, 0xFFFFF4);
    private static final FxRamp SOOT = FxRamp.stops(0F, 0x0B0706, 0.45F, 0x1E1512, 0.8F, 0x4A3A33, 1F, 0x7A675C);
    private static final FxRamp BLAST = FxRamp.stops(0F, 0x120809, 0.25F, 0x3A0A10, 0.45F, 0xB01C14, 0.65F, 0xF4601C, 0.85F, 0xFFC65C, 1F, 0xFFF8D8);

    private static final SkyTone YUUYAKE = SkyTone.of(0x3E0710, 0xB62A18, 0xFFA848).streak(0xFFDCA0, 0.85F).swirl(0.25F).glow(0xFFE2A8, 0.85F).cloud(0.55F, 0x4C0E18, 0xFFA050).land(0xFF9A58, 0.60F, 0.28F).dim(0.28F);
    private static final Kage AKA = Kage.of(0xC21A10, 0x120406, 0xFFE9B0, 2).flip(1), KIN = Kage.of(0xFFE6A8, 0x2A0608, 0xFF5A20, 1).then(0x8A0E10, 0xFFE6A8, 0xFFFFFF, 1);
    /** 花弁の色。先の焦げ茶 → 深紅 → 橙 → 芯の白金 */
    private static final FxRamp HANA = FxRamp.stops(0F, 0x140806, 0.12F, 0x34130C, 0.24F, 0x74101A, 0.38F, 0xC61C22, 0.52F, 0xF04A1E, 0.66F, 0xFF8A2C, 0.80F, 0xFFC860, 0.91F, 0xFFF0B8, 1F, 0xFFFDF2);
    /** 満開の花が爆ぜる tick（サーバーの GurenOhdama.SAKU と同じ） */
    private static final int SAKU = 19;

    private GurenOhdamaFx() {}

    static void register() {
        ChargeFx.register("katon/guren_ohdama", GurenOhdamaFx::gather);
        FxRegistry.register("katon/guren_ohdama/breath", GurenOhdamaFx::breath);
        FxRegistry.registerEntity("katon/guren_ohdama/ball", (JutsuProjectile e) -> new Ball(e));
        FxRegistry.register("katon/guren_ohdama/burst", GurenOhdamaFx::burst);
        FxRegistry.register("katon/guren_ohdama/mankai", GurenOhdamaFx::mankai);
    }

    /** 流れる炎の殻。u は周方向、v は高さ。塗りに近い光なので昼でも紅が飛ばない */
    private static FxStyle flame(float u, float v, float speed) {
        return FxStyle.tile("flame", "noise").uvA(u, v).scrollA(0.006F, speed).uvB(u + 1, v * 1.5F).scrollB(-0.01F, speed * 1.6F).warp(0.5F).ramp(GUREN).glow(0.32F).bloom(0.4F);
    }

    /** 炎でできた花弁。flow は根元から先への流れ */
    private static FxStyle leaf(float flow) {
        return FxStyle.tile("flame", "noise").uvA(1.6F, 0.55F).scrollA(0, flow).uvB(1.1F, 0.9F).scrollB(0.003F, flow * 1.4F).warp(0.3F).calm(0.58F).ramp(GUREN).glow(0.08F).bloom(0.36F).edge(0.05F, 0).edgeSoft(0.08F).soft(0);
    }

    // ------------------------------------------------------------ 溜め: 掌の間で炎の蕾がふくらむ

    private static void gather(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor mouth = c.bone("mouth");
        FxPose p = new FxPose();
        float u = fp ? 0.30F : 1F;
        FxStyle halo = FxStyle.glow().ramp(GUREN).heat(0.9F).bloom(0.5F).soft(0).front();
        FxStyle seed = FxStyle.sprite("fire_ball_small").ramp(CORE).glow(0.7F).bloom(1.0F).soft(0).front().bias(0.05F);
        FxStyle bud = leaf(0.05F).front(), outerBud = leaf(0.06F).front().heat(0.92F);
        nodes.add(c.draw(-1, (d, t, age) -> {
            if (!mouth.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            float k = level.at(d.partial()), full = CoreCurve.smooth((k - 0.94F) / 0.06F);
            float s = u * (0.10F + 0.25F * k) * (1 + (0.05F + 0.05F * full) * Mth.sin(age * (1.7F + full)));
            Vec3 at = p.pos().add(p.forward().scale(u * (0.22 + 0.12 * k)));
            o.billboard(halo.alpha(0.5F + 0.4F * k), at, s * 3.4F, 0);
            o.billboard(seed.frame((age * 1.2F) % 16), at, s, 0);
            // 花弁は溜めが進むごとに内・外の順に生え、満ちると開きかけて震える
            float in = CoreCurve.smooth((k - 0.10F) / 0.25F), out = CoreCurve.smooth((k - 0.50F) / 0.30F), tremble = full * Mth.sin(age * 2.9F) * 4;
            if (in > 0) o.at(at.subtract(p.forward().scale(s * 0.75))).standOn(p.forward()).rotY(age * 6).petals(bud, 5, s * 0.30F, s * 2.1F * in, s * 1.45F * in, 66 - 8 * k + tremble, 44 - 22 * k, 0.32F, 0.60F, 0);
            if (out > 0) o.at(at.subtract(p.forward().scale(s * 0.95))).standOn(p.forward()).rotY(36 - age * 4.4F).petals(outerBud, 7, s * 0.36F, s * 2.5F * out, s * 1.35F * out, 40 - 6 * k - tremble, 38 - 26 * k, 0.28F, 0.60F, 0);
            o.light(at, fp ? 2.2F : 7F, 0xFF6A28, 0.8F + 2.2F * k);
        }));
        // 四方の熱が渦を巻いて口元へ流れ込む
        nodes.add(c.emit(FxStyle.spark()).ramp(CORE).glow(1).bloom(1).at(mouth).local().sphere(1.5F * u, 0.8F).inward().speed(0.08F * u, 0.15F * u).orbit(new Vec3(0, 0, 1), 9).life(9, 14)
            .size(0.018F * u, 0.045F * u).sizeCurve(Curve.of(0, 0, 0.3F, 1, 1, 0.5F)).heat(Curve.of(0, 0.5F, 1, 1.2F)).streak(1.4F / u).core().rate(4.5F, 600));
        nodes.add(c.emit("fire_wisp").ramp(GUREN).glow(0.45F).bloom(0.5F).at(mouth).local().sphere(1.1F * u, 0.6F).inward().speed(0.06F * u, 0.10F * u).orbit(new Vec3(0, 0, 1), 7).life(9, 13)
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
        if (c.param(0, 0) > 0) { // 満開: 影絵と、夕焼けのように燃える空
            Vec3 there = c.pos.add(c.dir.scale(30));
            Stage.sky(c.pos, 110, YUUYAKE, 7, 40, 50).glowAt(there.add(0, 8, 0));
            Stage.shine(() -> c.pos.add(c.dir.scale(2.5)), 14, 0xFF7A30, 2.2F, 1, 6, 12);
            if (c.mine()) Stage.quiet(28);
            if (c.mine()) Stage.kage(AKA, () -> c.pos.add(c.dir.scale(3)));
        }
        Vec3 from = c.pos.add(c.dir.scale(fp ? 0.5 : 0.1)).add(0, fp ? -0.28 : 0, 0);
        FxStyle jet = flame(4, 2.6F, -0.16F).heat(1.0F).edge(0.02F, 0.4F);
        FxStyle core = flame(3, 1.8F, -0.2F).ramp(CORE).heat(1.1F).edge(0.02F, 0.35F).bloom(0.6F);
        FxStyle ring = FxStyle.ring(0.86F, 0.13F).ramp(CORE).bloom(0.9F).soft(0);
        c.draw(10, (d, t, age) -> {
            float len = (1.2F + r * 2.6F) * CoreCurve.out(age / 4F), w = r * (0.35F + 0.75F * CoreCurve.out(age / 5F)), er = CoreCurve.smooth((t - 0.45F) / 0.55F);
            d.at(from).face(c.dir).cone(jet.erode(0.20F + 0.80F * er), 0.10F, w, len);
            d.at(from).face(c.dir).rotZ(50).cone(core.erode(0.26F + 0.74F * er), 0.06F, w * 0.6F, len * 0.9F);
            // 息の圧で押し出される熱の輪
            for (int i = 0; i < 3; i++) {
                float q = age / 7F - i * 0.18F;
                if (q > 0 && q < 1) d.at(from.add(c.dir.scale(len * q))).face(c.dir).quad(ring.alpha(0.9F * (1 - q)), (0.3F + w * 1.5F * q) * 2, (0.3F + w * 1.5F * q) * 2);
            }
            d.light(from.add(c.dir.scale(len * 0.6)), 6 + r * 3, 0xFF7028, 2 * (1 - t));
        });
        c.emit("fire_tongue").ramp(GUREN).glow(0.4F).bloom(0.5F).at(from.add(c.dir.scale(0.4))).dir(c.dir, 17).speed(0.35F + r * 0.12F, 0.8F + r * 0.22F).drag(0.86F).life(7, 13).size(0.18F * r, 0.42F * r)
            .sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 0.5F)).heat(Curve.of(0, 1.3F, 1, 0.5F)).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rotation(-40, 40).rate(3.5F, 5);
        c.emit(FxStyle.spark()).ramp(CORE).glow(1).bloom(1).at(from).dir(c.dir, 24).speed(0.4F, 1.3F).drag(0.92F).gravity(0.012F).life(10, 22).size(0.03F, 0.07F).sizeCurve(Curve.SHRINK).streak(1.2F)
            .burst(26);
        c.emit("smoke_trail").ramp(FxRamp.DARK_SMOKE).matte().soft(0.5F).at(from.add(c.dir.scale(0.6))).dir(c.dir, 40).speed(0.05F, 0.24F).drag(0.88F).gravity(-0.004F).life(16, 28).size(0.16F, 0.36F)
            .alpha(0.7F, Curve.HOLD_FADE).after(2).burst(8);
        FxScreen.shake(0.12F + 0.1F * r, 8, c.pos, 12);
        if (c.mine()) FxScreen.radialBlur(0.25F + 0.1F * r, 7);
    }

    // ------------------------------------------------------------ 花弁に包まれて飛ぶ大玉

    private static final class Ball extends BodyFx<JutsuProjectile> {
        private final FxStyle halo = FxStyle.glow().ramp(GUREN).heat(0.7F).bloom(0.4F).soft(1F);
        private final FxStyle core = flame(3, 2, 0.05F).ramp(CORE).heat(1.15F).glow(0.35F).bloom(0.6F);
        private final FxStyle crust = flame(4, 2.4F, 0.055F).heat(0.86F).glow(0.08F).erode(0.36F).edgeSoft(0.14F);
        private final FxStyle soot = FxStyle.tile("smoke", "noise").uvA(4, 2).scrollA(0.01F, 0.03F).uvB(5, 3).scrollB(-0.015F, 0.05F).ramp(FxRamp.stops(0F, 0x12060A, 0.5F, 0x3A0A12, 1F, 0x8A1A18)).glow(0.02F).bloom(0).erode(0.62F).edgeSoft(0.14F);
        private final FxStyle rim = FxStyle.disc().ramp(CORE).glow(1).heat(0.9F).fresnel(0.97F, 0.62F).bloom(0.7F).alpha(0.8F);
        private final FxStyle tail = flame(4, 1.6F, -0.13F).heat(0.95F).edge(0.04F, 0.55F).erode(0.10F);
        private final FxStyle tail2 = flame(3, 1.3F, -0.17F).ramp(CORE).heat(1.1F).edge(0.04F, 0.5F).erode(0.18F).bloom(0.6F);
        private final FxStyle bud = leaf(0.075F), bud2 = leaf(0.09F).heat(0.88F);
        private Vec3 way = Vec3.ZERO;

        Ball(JutsuProjectile e) {
            super(e);
            way = c.dir;
            LoopSound.follow(e, "katon.guren_ohdama.fly", 1.5F, () -> !e.isRemoved()).fade(2, 3);
        }

        @Override
        protected void update() {
            Vec3 v = e.velocity(), at = e.position();
            float r = e.fxScale();
            if (v.lengthSqr() > 1.0E-4) way = v.normalize();
            Vec3 back = at.subtract(way.scale(r * 1.1));
            // 剥がれて舞い落ちる炎の花弁
            c.emit("petal_" + (1 + age % 4)).ramp(GUREN).glow(0.35F).bloom(0.5F).at(back).sphere(r * 0.9F, 0.4F).outward().speed(0.03F, 0.12F).inherit(v.scale(0.35)).gravity(0.006F).drag(0.93F).turbulence(0.012F, 0.6F).life(22, 40)
                .size(0.10F * r + 0.03F, 0.18F * r + 0.04F).heat(Curve.of(0, 1.3F, 0.5F, 1.0F, 1, 0.45F)).erode(Curve.of(0, 0, 0.7F, 0, 1, 1)).tumble().randomStart().burst(2);
            c.emit("fire_tongue").ramp(GUREN).glow(0.4F).bloom(0.45F).at(back).sphere(r * 0.8F, 0.3F).outward().speed(0.02F, 0.08F).inherit(v.scale(0.35)).lift(0.05F).drag(0.92F).life(7, 13)
                .size(0.22F * r, 0.46F * r).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 0.3F)).heat(Curve.of(0, 1.2F, 1, 0.5F)).erode(Curve.of(0, 0, 0.5F, 0, 1, 1)).rotation(-30, 30).burst(3);
            // 後ろへ流れる黒煙。熱いうちは赤く光る。撃った本人の一人称では、自分の煙で的が隠れないよう遠ざかってから出す
            if (age % 2 == 0 && age > 4 && !(c.mine() && FxAnchor.firstPerson(c.entity()))) c.emit("smoke_loop").ramp(FxRamp.stops(0F, 0x0E0809, 0.35F, 0x2A1B1B, 0.6F, 0x5A4038, 0.78F, 0xA0502E, 1F, 0xFF9A48)).glow(0.05F).bloom(0.1F).lit(0.8F).soft(0.7F).at(back.subtract(way.scale(r * 1.6))).sphere(r * 0.5F).speed(0.02F, 0.06F).inherit(v.scale(0.14))
                .gravity(-0.004F).drag(0.93F).life(11, 19).size(0.16F * r, 0.66F * r).sizeCurve(Curve.of(0, 0.45F, 0.3F, 0.95F, 1, 1.5F)).heat(Curve.of(0, 1.30F, 0.25F, 0.82F, 1, 0.62F)).erode(Curve.of(0, 0.18F, 0.3F, 0.36F, 1, 1)).alpha(0.50F, Curve.HOLD_FADE).rotation(-180, 180).randomStart().burst(1 + age / 2 % 2);
            c.emit("fire_tongue").ramp(GUREN).glow(0.10F).bloom(0.35F).at(back.subtract(way.scale(r * 0.8))).sphere(r * 0.7F, 0.6F).dir(way.scale(-1), 30).speed(0.02F * r, 0.07F * r).inherit(v.scale(0.25)).lift(0.02F).drag(0.92F).life(7, 15).size(0.08F * r, 0.24F * r).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 0.2F)).heat(Curve.of(0, 1.15F, 1, 0.35F)).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-180, 180).randomStart().burst(4);
            c.emit(FxStyle.spark()).ramp(CORE).glow(1).bloom(1).at(at).sphere(r * 0.8F).dir(way.scale(-1).add(0, 0.25, 0), 60).speed(0.05F, 0.35F).inherit(v.scale(0.5)).gravity(0.012F).drag(0.95F).life(12, 26)
                .size(0.025F, 0.065F).sizeCurve(Curve.SHRINK).streak(1).core().burst(5);
            // 地面が近ければ焦がして進む
            double y = Targets.groundY(c.level, at.x, at.y, at.z, 1, Mth.ceil(r * 1.9F));
            if (!Double.isNaN(y)) {
                Vec3 foot = new Vec3(at.x, y, at.z);
                c.decal(FxStyle.sprite("ink_blot").ramp(SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.75F).frameAt(c.rand(0, 1)), foot, r * c.rand(0.75F, 1.05F), c.rand(0, 360), 160);
                if (age % 3 == 0) c.decal(FxStyle.tile("crack", "noise").uvA(0.7F, 0.7F).ramp(GUREN).heat(0.80F).glow(1).bloom(0.6F).alpha(0.75F).erode(0.42F), foot, r * 1.0F, c.rand(0, 360), 18);
                c.emit("fire_tongue_b").ramp(GUREN).glow(0.4F).bloom(0.45F).at(foot).ring(r * 0.5F, 0.6F).upward(12).speed(0.01F, 0.05F).life(12, 24).size(0.16F * r + 0.05F, 0.32F * r + 0.05F).sizeCurve(Curve.of(0, 0.2F, 0.25F, 1, 1, 0.4F))
                    .erode(Curve.of(0, 0, 0.6F, 0, 1, 1)).randomStart().burst(2);
                c.emit("dust_kick").ramp(c.dustRamp(foot)).matte().at(foot.add(0, 0.1, 0)).ring(r * 0.8F, 0.4F).speed(0.05F, 0.14F).lift(0.03F).drag(0.88F).life(10, 18).size(0.2F * r, 0.36F * r).burst(1);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, r = e.fxScale() * CoreCurve.out((a + 1.5F) / 5F) * (1 + 0.025F * Mth.sin(a * 1.9F));
            Vec3 at = e.at(partial), back = way.scale(-1);
            float roll = a * 24F, flap = Mth.sin(a * 1.5F) * 4;
            d.billboard(halo.alpha(0.7F), at, r * 2.6F, 0);
            // 進む向きに尾を引く
            d.at(at).face(back).rotZ(a * 11).cone(tail, r * 0.96F, r * 0.18F, r * 3.3F);
            d.at(at).face(back).rotZ(-a * 14).cone(tail2, r * 0.70F, r * 0.08F, r * 2.4F);
            // 白橙に煮える芯 → 穴のあいた紅い殻 → 煤 → 縁の光
            d.at(at).face(way).rotX(roll).sphere(core, r * 0.88F);
            d.at(at).face(way).rotX(roll * 0.82F).rotZ(40).sphere(crust, r * 0.94F);
            d.at(at).face(way).rotX(roll * 0.65F).rotZ(-55).sphere(soot, r * 0.97F);
            d.at(at).sphere(rim, r * 1.01F);
            // 玉を抱く蓮の蕾。花弁のすき間から白熱した芯がのぞき、先は風に流されて後ろへすぼむ
            d.at(at).standOn(back).rotY(a * 9).move(0, -r * 1.20F, 0).petals(bud, 6, r * 0.02F, r * (2.95F + 0.12F * flap / 4), r * 1.12F, 3, 128, 0.10F, 0.60F, 0.06F);
            d.at(at).standOn(back).rotY(30 + a * 9).move(0, -r * 1.32F, 0).petals(bud2, 6, r * 0.02F, r * 2.45F, r * 0.92F, 5, 92 - flap * 2, 0.12F, 0.60F, 0.16F);
            d.warpHeat(at.subtract(way.scale(r * 1.4)).add(0, r * 0.5, 0), r * 1.9F, 0.35F);
            d.light(at, 8 + r * 5, 0xFF6424, 2.2F);
        }
    }

    // ------------------------------------------------------------ 満開: 大蓮が咲き、すぼみ、爆ぜる

    private static void mankai(FxContext c) {
        float r = c.scale, size = r * 1.85F;
        boolean ground = c.param(0, 1) > 0;
        Vec3 foot = c.pos, mid = foot.add(0, r * 1.5, 0);
        Stage.sky(foot, 120, YUUYAKE, 5, 46, 60).glowAt(mid);
        // 見ている人から見て花の向こう側に光を置く。芯へ持ち上げられた敵が影絵になる
        Supplier<Vec3> beyond = () -> foot.subtract(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()).multiply(1, 0, 1).normalize();
        Stage.shine(() -> foot.add(0, r * 2.2, 0).add(beyond.get().scale(r * 1.8)), r * 12, 0xFF8A38, 2.0F, 3, SAKU - 7, 4);
        Stage.bloom(c, () -> mid, r * 14, 0xFF8A40, 0.45F, 4, SAKU - 6, 6);
        // 主役: 花弁32枚の模型。葉脈の走る面は塗り、縁と蕊だけが灼ける
        FxModel hana = new FxModel("jutsu/guren_renge").play("open");
        FxStyle skin = hana.skin(HANA).flow("flame", 0.12F).uvB(1.0F, 0.7F).scrollB(0, 0.055F).glow(0.03F).bloom(0.40F).lit(0).soft(0);
        FxStyle shin = FxStyle.glow().ramp(CORE).heat(0.8F).bloom(0.6F).soft(0), sun = FxStyle.glow().ramp(CORE).heat(1.0F).glow(1).bloom(0.7F).soft(0), hashira = flame(5, 1.4F, -0.10F).ramp(CORE).heat(1.1F).edge(0.02F, 0.5F).bloom(0.7F);
        float yaw = c.rand(0, 360);
        c.draw(34, (d, t, age) -> {
            float suck = CoreCurve.smooth((age - 13) / 6), blow = CoreCurve.smooth((age - SAKU) / 13), glowing = age < SAKU ? 0.17F * (float) Math.pow(0.5F + 0.5F * Mth.sin(age * 1.35F), 3) + 0.40F * suck + 0.55F * CoreCurve.smooth((age - SAKU + 4) / 4) : 1.0F * (float) Math.exp(-(age - SAKU) * 0.34F) + 0.5F * (1 - blow);
            hana.draw(d.at(foot.add(0, 0.1, 0)).rotY(yaw), size * (age < SAKU ? 1 : 1 + 0.5F * CoreCurve.out((age - SAKU) / 10)), skin.heat(1.05F + glowing).erode(age < SAKU ? 0 : 0.10F + 0.90F * blow));
            d.light(mid, r * 7, 0xFF6A28, 2.2F + 1.6F * suck);
            // 花の芯: 蕊のあいだで煮える火。花弁の内側を下から照らして見せる
            if (age < SAKU + 1) {
                // 花の芯の向こうに白金の火の玉。持ち上げられた敵が、これを背に影絵になる
                float kk = CoreCurve.out(age / 9) * (1 - 0.25F * suck);
                Vec3 aka = foot.add(0, r * 1.5, 0).add(beyond.get().scale(r * 0.9));
                d.billboard(sun.alpha(0.9F * kk), aka, r * 2.1F * kk, 0);
                d.billboard(shin.alpha(0.45F * kk), aka, r * 3.6F * kk, 0);
                float k = CoreCurve.out(age / 9) * (1 - 0.35F * suck);
                d.billboard(shin.alpha(0.75F * k), foot.add(0, r * 0.95, 0), r * 1.9F * k, 0);
                d.at(foot.add(0, r * 0.35, 0)).rotY(age * 14).cylinder(hashira.erode(0.22F + 0.10F * Mth.sin(age * 1.3F) + 0.3F * suck), r * 0.50F * k, r * (0.95F - 0.5F * suck) * k, r * 2.3F * k);
            }
        });
        // 咲く瞬間: 花の底から広がる熱風の輪と、金の蕊から噴く火花
        FxGround g = c.ground(r * 5);
        FxStyle fire = flame(14, 0.8F, -0.05F).heat(1.25F).edge(0, 0.45F).bloom(0.6F), glare = FxStyle.glow().ramp(CORE).heat(1.0F).bloom(0.7F).soft(0);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(Math.round(r * 6), 1).uvB(Math.round(r * 4), 1).scrollA(0, -0.02F).ramp(c.dustRamp(foot)).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(14, (d, t, age) -> {
            float k = r * (0.8F + 3.6F * CoreCurve.out(t));
            if (ground) {
                d.groundRing(dust.erode(0.2F + 0.8F * t).alpha(0.8F), foot, k * 0.72F, k * 1.05F, r * 0.30F * (1 - t) + 0.1F, g);
                d.groundRing(fire.erode(0.08F + 0.92F * t), foot, k * 0.84F, k * 0.98F, r * 0.46F * (1 - t), g);
            }
            d.billboard(glare.alpha(0.8F * (1 - t)), mid, r * 2.8F, 0);
        });
        c.emit(FxStyle.spark()).ramp(FxRamp.GOLD).glow(1).bloom(1.2F).at(foot.add(0, r * 0.8, 0)).ring(r * 0.4F, 0.5F).upward(24).speed(0.35F, 0.5F + 0.26F * r).gravity(0.030F).drag(0.96F).life(12, 26).size(0.05F, 0.11F).sizeCurve(Curve.SHRINK).streak(1.5F).core().after(2).burst(40);
        for (int i = 0; i < 4; i++) c.emit("petal_" + (i + 1)).ramp(HANA).glow(0.3F).bloom(0.5F).at(mid).sphere(r * 1.6F).upward(64).speed(0.10F * r, 0.26F * r).gravity(0.008F).drag(0.92F).turbulence(0.014F, 0.5F).life(50, 100).size(0.14F, 0.16F + 0.08F * r).heat(Curve.of(0, 1.35F, 0.5F, 1.0F, 1, 0.4F))
            .erode(Curve.of(0, 0, 0.8F, 0, 1, 1)).tumble().randomStart().slide().after(3 + (i % 2) * SAKU).burst(12);
        // 咲いている間ずっと、花の内から火の粉と炎の舌が昇り続ける
        c.emit("fire_ember").ramp(CORE).glow(1).bloom(1).at(foot.add(0, r * 0.9, 0)).ring(r * 1.5F, 0.9F).upward(16).speed(0.10F * r, 0.22F * r).gravity(-0.004F).turbulence(0.012F, 0.6F).drag(0.96F).life(12, 24).size(0.05F, 0.13F).randomStart().after(3).rate(6, SAKU - 5);
        c.emit("fire_wisp").ramp(GUREN).glow(0.4F).bloom(0.5F).at(foot.add(0, r * 1.0, 0)).ring(r * 0.9F, 0.8F).upward(10).speed(0.08F * r, 0.15F * r).drag(0.95F).life(8, 15).size(0.14F * r, 0.30F * r).sizeCurve(Curve.of(0, 0.3F, 0.4F, 1, 1, 0.3F)).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rotation(-25, 25).after(3).rate(2, SAKU - 5);
        // 溜め: すぼむ花の芯へ、火の粉と光が吸い込まれる
        c.after(8, () -> Bakuen.suu(c, () -> mid, r * 5, 10, Bakuen.KAEN));
        if (c.mine()) c.after(SAKU - 4, () -> Stage.hush(4));
        c.after(SAKU, () -> {
            if (c.mine()) Stage.kage(KIN, () -> mid);
            Bakuen.saku(c, foot, r * 3.2F, Bakuen.KAEN);
            if (!ground) return;
            c.decal(FxStyle.glow().ramp(SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.9F), foot, r * 3.4F, 0, 460);
            c.decal(FxStyle.sprite("rock_crack_1").ramp(SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.95F).frame(11.9F), foot, r * 3.0F, c.rand(0, 360), 460);
            c.decal(FxStyle.tile("crack", "noise").uvA(1.5F, 1.5F).ramp(GUREN).heat(0.95F).glow(1).bloom(0.9F).erode(0.10F), foot, r * 3.2F, c.rand(0, 360), 150);
            c.debris(foot.add(0, 0.3, 0), new Vec3(0, 1, 0), 0.85F, 0.55F + 0.1F * r, Math.round(10 + r * 8), 0.30F + 0.04F * r);
        });
        FxScreen.shake(0.5F, 10, foot, 30);
        if (c.mine()) Stage.quiet(48);
        if (!(c.entity() instanceof LivingEntity e)) return;
        CutList l = CutList.of(e, JutsuRank.A);
        int lr = l.side(foot, r * 5, r * 1.2, r * 4);
        // 一: 咲く花を斜め上からのぞき込み、蕊の火と、持ち上げられる敵を見せる。術者は画面の外（的が近い時だけ横から、二人とも入れる）
        boolean apart = e.position().subtract(foot).horizontalDistance() > r * 3.4;
        l.cut(SAKU).from(apart ? l.aim(foot, lr * r * 2.2, r * 4.8, r * 4.1) : l.aim(foot, lr * r * 3.6, r * 5.0, r * 3.0)).to(apart ? l.aim(foot, lr * r * 1.7, r * 3.6, r * 3.8) : l.aim(foot, lr * r * 3.3, r * 3.7, r * 2.7))
            .ease(t -> 0.45 * t + 0.55 * CutList.inOut(t)).look(CutList.at(foot.add(0, r * 1.25, 0))).lookTo(CutList.at(foot.add(0, r * 1.5, 0))).roll(-4, 0).fov(0.10F, 0.02F).free();
        // 二: 引き。爆発の全体
        l.cut(22).from(l.aim(foot, lr * r * 4.4, r * 0.9, r * 4.4)).to(l.aim(foot, lr * r * 5.8, r * 1.5, r * 5.8)).look(CutList.at(foot.add(0, r * 1.7, 0))).fov(0.06F, 0.16F).free();
        l.gaze(1, 8, () -> mid, 0.45F, 0, 0.1F).gaze(SAKU, 3, () -> mid.add(0, r, 0), 0.4F, 3, 1.1F).gaze(SAKU + 12, 14, null, 0);
        l.play();
    }

    // ------------------------------------------------------------ 着弾: 紅い蓮が咲く

    private static void burst(FxContext c) {
        float r = c.scale;
        FxGround g = c.ground(r * 5);
        double gy = Targets.groundY(c.level, c.pos.x, c.pos.y, c.pos.z, 2, Mth.ceil(r + 1.5F));
        boolean grounded = !Double.isNaN(gy);
        Vec3 foot = grounded ? new Vec3(c.pos.x, gy, c.pos.z) : c.pos.subtract(0, r * 0.5, 0), mid = foot.add(0, r * 0.7, 0);
        // 閃き
        FxStyle flash = FxStyle.sprite("blast_flash").ramp(CORE).glow(0.9F).bloom(1.2F).soft(0).bias(0.6F);
        FxStyle glare = FxStyle.glow().ramp(CORE).heat(1.0F).bloom(0.6F).soft(0);
        c.draw(6, (d, t, age) -> {
            d.billboard(glare.alpha((1 - t) * 0.85F), mid, r * (2.6F + 1.2F * t), 0);
            d.billboard(flash.frameAt(t), mid, r * (2.8F + 1.4F * CoreCurve.out(t)), 14);
        });
        // 三重の花弁が内から順に開き、先から燃え尽きる
        float yaw = c.rand(0, 360);
        for (int ring = 0; ring < 3; ring++) {
            int q = ring;
            FxStyle st = leaf(0.045F).heat(1.02F - 0.09F * q);
            c.draw(q, 38 + q * 5, (d, t, age) -> {
                // 開ききって一拍こらえ、しおれながら先から燃え尽きる
                float k = CoreCurve.back(age / 10F), grow = CoreCurve.out(age / 7F), wilt = CoreCurve.smooth((t - 0.34F) / 0.66F);
                float open = Mth.lerp(k, 90, 60 - q * 21) - wilt * (42 - q * 13), bend = Mth.lerp(k, 34, 26) - wilt * 66;
                d.at(foot.add(0, 0.08, 0)).rotY(yaw + q * 19 + age * (1.1F - q * 0.8F)).petals(st, 8 + q * 2, r * (0.20F + 0.20F * q) * grow, r * (2.2F + q * 0.62F) * grow, r * (1.30F + 0.22F * q) * grow, open, bend, 0.34F, 0.62F,
                    CoreCurve.smooth((t - 0.42F) / 0.58F));
            });
        }
        // 花芯: 金の火花を噴く蕊と、渦を巻いて昇る炎
        FxStyle column = flame(4, 2.2F, -0.09F).edge(0.03F, 0.45F), column2 = flame(3, 1.6F, -0.12F).ramp(CORE).edge(0.03F, 0.4F).bloom(0.8F), rope = flame(2, 3F, 0.10F).ramp(CORE).edge(0.12F, 0).bloom(0.6F);
        c.draw(1, 30, (d, t, age) -> {
            float h = r * 5.4F * CoreCurve.out(age / 8F), er = CoreCurve.smooth((t - 0.35F) / 0.65F);
            d.at(foot).rotY(age * 15).cylinder(column.heat(1.05F - 0.35F * t).erode(0.16F + 0.86F * er), r * 0.72F, r * (0.42F + 0.5F * t), h);
            d.at(foot).rotY(-age * 21).cylinder(column2.heat(1.2F - 0.5F * t).erode(0.20F + 0.84F * er), r * 0.42F, r * 0.26F, h * 0.9F);
            for (int k = 0; k < 3; k++) {
                FxPath path = new FxPath();
                for (int j = 0; j <= 16; j++) {
                    float y = j / 16F, an = k * 2.094F + y * 6.4F + age * 0.42F, rad = r * (0.95F - 0.35F * y) * (0.6F + 0.4F * CoreCurve.out(age / 8F));
                    path.add(foot.x + Mth.sin(an) * rad, foot.y + h * 0.86F * y, foot.z + Mth.cos(an) * rad, r * 0.15F * Mth.sin(Mth.PI * Math.min(1, y + 0.08F)) + 0.01F, 1F);
                }
                d.tube(rope.erode(0.05F + 0.95F * er), path, 7);
            }
        });
        c.emit(FxStyle.spark()).ramp(FxRamp.GOLD).glow(1).bloom(1.2F).at(foot.add(0, 0.3, 0)).ring(r * 0.35F, 0.5F).upward(20).speed(0.35F, 0.45F + 0.28F * r).gravity(0.030F).drag(0.97F).life(16, 34).size(0.03F, 0.075F).sizeCurve(Curve.of(0, 1, 0.7F, 0.8F, 1, 0))
            .streak(1.5F).core().burst(34);
        // 地を走る火の輪と土煙の輪
        FxStyle fireRing = flame(14, 0.8F, -0.05F).heat(1.25F).edge(0, 0.45F).bloom(0.6F);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(Math.round(r * 6), 1).uvB(Math.round(r * 4), 1).scrollA(0, -0.02F).ramp(c.dustRamp(foot)).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        if (grounded) c.draw(20, (d, t, age) -> {
            float k = r * (1.0F + 4.4F * CoreCurve.out(t));
            d.groundRing(dust.erode(0.22F + 0.78F * t).alpha(0.75F * CoreCurve.smooth(age / 4F)), foot, k * 0.70F, k * 1.06F, r * 0.30F * (1 - t) + 0.10F, g);
            if (t < 0.8F) d.groundRing(fireRing.erode(0.08F + 1.15F * t), foot, k * 0.84F, k * 0.98F, r * 0.48F * (1 - t), g);
        });
        // 炎の塊が花の下から外へ転がり出る
        c.emit("blast_round").ramp(BLAST).glow(0.25F).bloom(0.4F).lit(0.35F).soft(0.8F).at(foot.add(0, r * 0.3, 0)).ring(r * 0.8F, 0.5F).outward().speed(0.14F * r, 0.30F * r).lift(0.03F * r).drag(0.84F).gravity(-0.003F).life(18, 32)
            .size(0.42F * r, 0.80F * r).sizeCurve(Curve.of(0, 0.45F, 0.25F, 1, 1, 1.2F)).rotation(-70, 70).burst(11);
        // 舞い上がった花弁が火の粉をこぼしながら降ってくる
        for (int i = 0; i < 4; i++) {
            c.emit("petal_" + (i + 1)).ramp(GUREN).glow(0.4F).bloom(0.6F).at(mid).sphere(r * 0.9F).upward(58).speed(0.16F * r, 0.40F * r + 0.12F).gravity(0.011F).drag(0.93F).turbulence(0.014F, 0.5F).life(46, 96).size(0.10F, 0.10F + 0.07F * r)
                .heat(Curve.of(0, 1.4F, 0.35F, 1.05F, 0.8F, 0.7F, 1, 0.35F)).erode(Curve.of(0, 0, 0.8F, 0, 1, 1)).tumble().randomStart().slide().after(2).burst(Math.round(5 + 3 * r));
        }
        // 黒煙: 下から炎に照らされて赤く、冷めるにつれて墨色へ。柱のように昇る分と、裾で外へ転がる分
        FxRamp smoke = FxRamp.stops(0F, 0x0B0708, 0.30F, 0x241819, 0.52F, 0x4A3833, 0.68F, 0x7A6055, 0.80F, 0xB0603A, 0.92F, 0xF08A3C, 1F, 0xFFC070);
        Curve cool = Curve.of(0, 1.40F, 0.16F, 0.98F, 0.36F, 0.72F, 1, 0.66F), tear = Curve.of(0, 0, 0.55F, 0.02F, 1, 1), puff = Curve.of(0, 0.45F, 0.22F, 0.88F, 1, 1.40F);
        for (int i = 0; i < 4; i++) {
            c.emit("smoke_billow").ramp(smoke).glow(0.05F).bloom(0.1F).lit(0.8F).soft(1F).at(foot.add(0, r * (0.9 + i * 0.95), 0)).sphere(r * (0.30F + 0.10F * i)).upward(26).speed(0.05F * r, 0.12F * r).drag(0.93F).gravity(-0.003F)
                .turbulence(0.004F, 0.3F).life(50, 86).size(r * (0.72F + 0.10F * i), r * (1.02F + 0.16F * i)).sizeCurve(puff).heat(cool).erode(tear).alpha(0.95F, Curve.HOLD_FADE).rotation(-40, 40).after(9 + i * 2).burst(3 + i);
        }
        c.emit("smoke_billow").ramp(smoke).glow(0.05F).bloom(0.1F).lit(0.8F).soft(0.8F).at(foot.add(0, r * 0.3, 0)).ring(r * 1.7F, 0.35F).outward().speed(0.08F * r, 0.15F * r).lift(0.012F).drag(0.90F).life(30, 54).size(0.45F * r, 0.72F * r)
            .sizeCurve(puff).heat(cool).erode(tear).alpha(0.9F, Curve.HOLD_FADE).rotation(-60, 60).after(8).burst(13);
        // 火の粉と燃えさし
        FxStyle streak = FxStyle.strip().ramp(CORE).heat(1.0F).bloom(0.6F).soft(0);
        c.emit(FxStyle.spark()).ramp(CORE).glow(1).bloom(1.1F).at(mid).sphere(r * 0.5F).upward(78).speed(0.3F, 0.55F + 0.2F * r).gravity(0.028F).drag(0.965F).bounce(0.35F).life(22, 50).size(0.04F, 0.10F)
            .sizeCurve(Curve.of(0, 1, 0.7F, 0.8F, 1, 0)).streak(1.1F).core().burst(46);
        c.emit("fire_ember").ramp(GUREN).glow(0.8F).bloom(0.8F).at(mid).sphere(r * 0.4F).upward(62).speed(0.32F, 0.6F + 0.16F * r).gravity(0.034F).drag(0.98F).bounce(0.3F).life(26, 46).size(0.08F, 0.17F).playSpeed()
            .trail(streak, 0.07F, 6).burst(12);
        c.emit(FxStyle.glow()).ramp(CORE).glow(1).bloom(0.8F).at(mid).sphere(r * 2.2F).upward(30).speed(0.02F, 0.08F).gravity(-0.002F).turbulence(0.006F, 0.5F).drag(0.98F).life(40, 90).size(0.02F, 0.045F)
            .alpha(Curve.BELL).after(8).burst(34);
        if (grounded) {
            FxStyle scorch = FxStyle.sprite("rock_crack_1").ramp(SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.95F).frame(11.9F);
            c.decal(FxStyle.glow().ramp(SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.85F), foot, r * 2.7F, 0, 420);
            c.decal(scorch, foot, r * 2.4F, c.rand(0, 360), 420);
            c.decal(FxStyle.tile("crack", "noise").uvA(1.5F, 1.5F).ramp(GUREN).heat(0.95F).glow(1).bloom(0.9F).erode(0.10F), foot, r * 2.6F, c.rand(0, 360), 120);
            c.debris(foot.add(0, 0.3, 0), new Vec3(0, 1, 0), 0.85F, 0.35F + 0.1F * r, Math.round(8 + r * 7), 0.26F + 0.03F * r);
        }
        c.draw(9, (d, t, age) -> d.warpRing(mid, r * 6.5F, t, 0.2F, 1.4F * (1 - t)));
        c.draw(46, (d, t, age) -> d.light(mid.add(0, r * 0.5, 0), 10 + r * 7, 0xFF6A28, (age < 3 ? 3.4F : 2.6F * (1 - t) * (1 - t)) * (0.9F + 0.1F * Mth.sin(age * 2.3F))));
        float near = FxScreen.near(c.pos, 14 + r * 10);
        FxScreen.flash(0xFF9A5C, 0.22F * near, 5);
        if (r > 1.8F && near > 0.3F) FxScreen.impact(2, false);
        FxScreen.shake(Math.min(1F, 0.35F + 0.25F * r), 14 + Math.round(r * 4), c.pos, 20 + r * 12);
        if (near > 0.45F) FxScreen.chroma(0.5F * near, 8);
    }
}
