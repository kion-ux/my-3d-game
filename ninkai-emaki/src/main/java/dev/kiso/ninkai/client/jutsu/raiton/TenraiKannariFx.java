package dev.kiso.ninkai.client.jutsu.raiton;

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
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.School;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 雷遁・天雷神鳴の見た目 */
final class TenraiKannariFx {
    private static final int BLUE = 0x8FC4FF;
    /** 暗雲。稲光で内側から照らされた時だけ青白くなる */
    private static final FxRamp CLOUD = FxRamp.stops(0F, 0x0B0D16, 0.4F, 0x1E2334, 0.75F, 0x3B4560, 1F, 0x6F7FA6);

    private TenraiKannariFx() {}

    static void register() {
        ChargeFx.register("raiton/tenrai_kannari", TenraiKannariFx::gather);
        FxRegistry.register("raiton/tenrai_kannari/strike", TenraiKannariFx::strike);
    }

    private static FxStyle bolt() {
        return FxStyle.strip().ramp(FxRamp.school(School.RAITON)).heat(1.1F).bloom(1.2F).soft(0);
    }

    // ------------------------------------------------------------ 溜め: 雲を呼び、掌へ雷を落とし続ける

    private static void gather(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        boolean fp = FxAnchor.firstPerson(e), mine = c.mine();
        FxAnchor palms = c.bone("palms");
        FxPose p = new FxPose();
        Vec3 sky = c.pos.add(0, 17, 0);
        // 渦を巻く雷雲
        FxStyle cloud = FxStyle.tile("smoke", "noise").uvA(3, 3).scrollA(0.002F, 0.003F).uvB(4, 4).scrollB(-0.003F, 0.002F).ramp(CLOUD).lit(0.35F).bloom(0).soft(2F).edgeSoft(0.3F);
        nodes.add(c.draw(-1, (d, t, age) -> {
            float k = CoreCurve.smooth(age / 16F), lit = Mth.frac(Mth.sin(Mth.floor(age / 3F) * 12.9898F) * 43758.547F) > 0.72F ? 1 : 0;
            for (int i = 0; i < 3; i++) d.at(sky.add(0, i * 1.3, 0)).rotY(age * (1.6F - i * 0.4F) + i * 77).sphere(cloud.erode(0.94F - 0.62F * k + i * 0.05F).glow(0.10F + 0.5F * lit).heat(0.9F + 0.8F * lit), 10F - i * 2.2F);
        }));
        // 掌の間に育つ雷の玉
        FxStyle orb = FxStyle.sprite("bolt_orb").ramp(FxRamp.school(School.RAITON)).glow(1).bloom(1.2F).soft(0).front().bias(0.05F);
        FxStyle halo = FxStyle.glow().ramp(FxRamp.school(School.RAITON)).heat(0.8F).bloom(0.7F).soft(0).front();
        FxStyle arc = bolt();
        float u = fp ? 0.34F : 1F;
        nodes.add(c.draw(-1, (d, t, age) -> {
            if (!palms.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            float k = level.at(d.partial()), s = u * (0.16F + 0.30F * k);
            Vec3 at = p.pos().add(0, u * 0.2, 0);
            o.billboard(halo.alpha(0.6F + 0.4F * k), at, s * 3.4F, 0);
            o.billboard(orb.frame((age * 1.2F) % 16), at, s * 1.25F, age * 9);
            for (int i = 0; i < 4; i++) {
                float a = (Mth.floor(age / 2F) * 2.4F + i * 1.57F), b = i * 2.1F + Mth.floor(age / 2F);
                Vec3 q = at.add(Mth.cos(a) * s * 1.9, Mth.sin(b) * s * 1.5, Mth.sin(a) * s * 1.9);
                o.bolt(arc, at, q, s * 0.09F, 0.24F, 1, (int) (age / 2) * 7 + i);
            }
            o.light(at, fp ? 2.6F : 11F, BLUE, 1.2F + 3F * k);
        }));
        // 雲から掌へ。溜まるほど太く、間隔が詰まる
        for (int i = 0; i < 12; i++) {
            int n = i;
            nodes.add(c.after(6 + Math.round(i * 8.5F - i * i * 0.28F), () -> {
                if (!palms.resolve(1, p)) return;
                Vec3 hand = e == null ? c.pos.add(0, 2.4, 0) : e.position().add(0, e.getBbHeight() + 0.55, 0);
                float w = 0.05F + n * 0.013F;
                double ang = c.rand(0, 6.28F), rr = c.rand(0.5F, 4.5F);
                Vec3 from = sky.add(Math.cos(ang) * rr, 0, Math.sin(ang) * rr);
                nodes.add(c.draw(6, (d, t, age) -> {
                    if (t > 0.35F && t < 0.5F) return;
                    d.bolt(bolt().alpha(1 - t * t), from, hand, w, 0.10F, 4, (int) (age / 2) + n * 13 + c.raw.seed());
                    d.light(from, 18, BLUE, 3 * (1 - t));
                }));
                nodes.add(c.emit("bolt_spark").ramp(FxRamp.school(School.RAITON)).glow(1).bloom(1).at(hand).sphere(0.2F).outward().speed(0.10F, 0.3F).gravity(0.02F).drag(0.92F).life(6, 13).size(0.08F, 0.18F).burst(7));
                FxScreen.shake(0.14F + n * 0.02F, 6, hand, 12);
                if (mine) FxScreen.flash(0xCFE4FF, 0.10F + n * 0.01F, 4);
            }));
        }
        // 足元を這う放電と、浮き上がる小石
        nodes.add(c.emit("bolt_crawl").ramp(FxRamp.school(School.RAITON)).glow(1).bloom(0.8F).at(c.pos.add(0, 0.06, 0)).ring(1.2F, 0.8F).flat().speed(0.01F, 0.05F).life(5, 9).size(0.5F, 1.0F).rotation(0, 360).randomStart().rate(0.5F, 600));
        nodes.add(c.emit("rock_pebble").ramp(c.dustRamp(c.pos)).matte().at(c.pos).ring(1.7F, 0.9F).upward(6).speed(0.02F, 0.06F).gravity(-0.0015F).life(26, 44).size(0.04F, 0.09F).alpha(Curve.HOLD_FADE).playSpeed().randomStart()
            .rate(0.8F, 600));
        if (mine) nodes.add(c.every(600, i -> {
            if (i % 5 == 0) FxScreen.mode(FxScreen.Grade.STORM, 10, 8, 14);
        }));
    }

    // ------------------------------------------------------------ 落雷

    private static void strike(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos, sky = at.add(c.rand(-5, 5), 46, c.rand(-5, 5)), mid = at.add(0, 1.2, 0);
        FxGround g = c.ground(9 * s);
        FxStyle trunk = bolt().heat(1.35F).bloom(1.7F), side = bolt();
        // 幹: 3回瞬いて細く消える
        c.draw(15, (d, t, age) -> {
            float beat = age < 5 ? 1 : age < 6.5F ? 0.25F : age < 10 ? 0.85F : 0.85F * (1 - (age - 10) / 5F);
            int seed = c.raw.seed() + (int) (age / 2.5F);
            d.bolt(trunk.alpha(Math.min(1, beat * 1.2F)), sky, at, 0.62F * s * beat + 0.05F, 0.07F, 9, seed);
            d.bolt(side.alpha(beat), sky.add(3, 0, -2), at, 0.17F * s * beat + 0.02F, 0.14F, 6, seed + 41);
            d.bolt(side, sky.add(-4, 0, 3), at, 0.13F * s * beat + 0.02F, 0.17F, 6, seed + 83);
            d.light(mid, 30 * s, BLUE, 7F * beat);
            d.light(sky, 40, BLUE, 4F * beat);
        });
        // 光の柱と着弾の閃き
        FxStyle pillar = FxStyle.tile("flow", "noise").uvA(3, 1).scrollA(0, -0.2F).uvB(2, 1).scrollB(0.03F, -0.12F).ramp(FxRamp.school(School.RAITON)).heat(1.9F).bloom(1.2F).edge(0, 0.6F);
        FxStyle flash = FxStyle.sprite("blast_flash").ramp(FxRamp.school(School.RAITON)).heat(1.5F).glow(1).bloom(1.5F).soft(0).bias(0.8F);
        FxStyle glare = FxStyle.glow().ramp(FxRamp.school(School.RAITON)).heat(1.5F).bloom(1).soft(0);
        c.draw(9, (d, t, age) -> {
            d.at(at).rotY(age * 30).cylinder(pillar.erode(CoreCurve.smooth(t)), 1.1F * s * (1 - t * 0.5F), 0.7F * s * (1 - t), 17 * s);
            d.billboard(glare.alpha(1 - t), mid, 6.5F * s, 0);
            d.billboard(flash.frameAt(t), mid, 4.4F * s * (0.8F + 0.5F * t), 21);
        });
        // 弾ける放電の半球
        FxStyle shell = FxStyle.tile("crack", "noise").uvA(3, 2).scrollA(0.02F, 0.03F).uvB(4, 3).ramp(FxRamp.school(School.RAITON)).heat(1.5F).glow(1).bloom(1.1F).fresnel(0.6F, 0.4F);
        c.draw(11, (d, t, age) -> d.at(at).rotY(age * 8).dome(shell.erode(0.25F + 0.75F * CoreCurve.smooth(t)), s * (1.2F + 4.6F * CoreCurve.out(t)), s * (1.0F + 3.2F * CoreCurve.out(t))));
        // 地を這って広がる雷。3回、だんだん遠くへ
        for (int wave = 0; wave < 3; wave++) {
            int w = wave;
            c.after(1 + wave * 7, () -> {
                int arms = 8 + w * 2;
                float len = s * (4.2F + w * 2.1F), off = c.rand(0, 6.28F);
                c.draw(9, (d, t, age) -> {
                    float grow = CoreCurve.out(age / 3.5F);
                    int seed = c.raw.seed() + w * 101 + (int) (age / 2);
                    for (int i = 0; i < arms; i++) {
                        double a = off + i * Math.PI * 2 / arms + Mth.sin(i * 7.3F) * 0.25;
                        Vec3 prev = lay(g, at, a, 0.4);
                        for (int k = 1; k <= 3; k++) {
                            Vec3 next = lay(g, at, a + Mth.sin(i * 3.1F + k * 2.2F + w) * 0.16, 0.4 + (len - 0.4) * grow * k / 3.0);
                            d.bolt(side.alpha(1 - t * t), prev, next, 0.10F * s * (1.25F - k * 0.28F), 0.16F, k == 3 ? 2 : 1, seed + i * 17 + k * 5);
                            prev = next;
                        }
                    }
                    d.light(mid, 16 * s, BLUE, 2.6F * (1 - t));
                });
                c.emit("bolt_crawl").ramp(FxRamp.school(School.RAITON)).glow(1).bloom(0.9F).at(at.add(0, 0.12, 0)).ring(len * 0.7F, 0.6F).flat().stick().speed(0.04F, 0.1F).life(6, 12).size(0.7F, 1.5F).rotation(0, 360).randomStart()
                    .burst(8);
            });
        }
        // 岩くず・土煙・火花
        FxRamp dust = c.dustRamp(at);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(14, 1).uvB(9, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(20, (d, t, age) -> {
            float k = s * (1.2F + 7.5F * CoreCurve.out(t));
            d.groundRing(ring.erode(t * t).alpha(0.95F), at, k * 0.72F, k, 1.3F * s * (1 - t) + 0.1F, g);
        });
        c.emit("smoke_billow").ramp(dust).matte().lit(0.9F).soft(1).at(at.add(0, 0.5, 0)).ring(1.6F * s, 0.7F).upward(38).speed(0.14F, 0.42F).drag(0.88F).life(34, 60).size(0.9F * s, 1.7F * s).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.3F))
            .alpha(0.8F, Curve.HOLD_FADE).rotation(-50, 50).after(1).burst(16);
        c.emit(FxStyle.spark()).ramp(FxRamp.school(School.RAITON)).glow(1).bloom(1.2F).at(mid).sphere(0.6F).upward(76).speed(0.45F, 1.2F).gravity(0.035F).drag(0.96F).bounce(0.4F).life(14, 34).size(0.04F, 0.09F).sizeCurve(Curve.SHRINK)
            .streak(1.3F).core().burst(56);
        c.debris(at.add(0, 0.4, 0), UP, 0.8F, 0.62F, Math.round(22 * s), 0.30F);
        // 焼け焦げと、赤く残るひび
        c.decal(FxStyle.glow().ramp(FxRamp.INK).glow(0).bloom(0).lit(0.8F).alpha(0.9F), at, 4.4F * s, 0, 500);
        c.decal(FxStyle.sprite("rock_crack_3").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).frame(11.9F), at, 5.2F * s, c.rand(0, 360), 500);
        c.decal(FxStyle.tile("crack", "noise").uvA(2.2F, 2.2F).uvB(1.5F, 1.5F).ramp(FxRamp.school(School.RAITON)).heat(1.5F).glow(1).bloom(1), at, 4.2F * s, c.rand(0, 360), 46);
        c.draw(10, (d, t, age) -> d.warpRing(mid, 13 * s, t, 0.16F, 1.8F * (1 - t)));
        float near = FxScreen.near(at, 48);
        FxScreen.flash(0xE4F1FF, 0.95F * near, 9);
        FxScreen.shake(1F, 24, at, 46);
        FxScreen.chroma(0.9F * near, 10);
        FxScreen.radialBlur(0.6F * near, 9);
        if (near > 0.5F) FxScreen.impact(2, true);
        if (c.mine()) FxScreen.mode(FxScreen.Grade.STORM, 1, 22, 26);
    }

    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** 中心から角度 a、距離 r の地面すれすれの点 */
    private static Vec3 lay(FxGround g, Vec3 at, double a, double r) {
        double x = at.x + Math.cos(a) * r, z = at.z + Math.sin(a) * r;
        return new Vec3(x, g.height(x, z) + 0.14, z);
    }
}
