package dev.kiso.ninkai.client.jutsu.taijutsu;

import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・瞬歩の見た目。
 * 題: 版ずれ。多色刷りの浮世絵の版（墨・朱・藍）がずれて剥がれるように、置き去りの姿が割れる。
 * 流れ: 沈む(0〜2) → 版がずれた残像と砂煙、筆の一線が背後へ回り込む(2〜4) → 首筋に朱の隙(〜38) → 残像が欠けて墨の屑になる(〜20)。
 * 見せ場: 三色の自分が立ったまま、もう背後に居る1枚。一人称では、相手越しに置いてきた自分の抜け殻が見える。
 */
final class ShunpoFx {
    private static final FxRamp SUMI_BAN = FxRamp.stops(0F, 0x0C0B11, 0.35F, 0x2B2933, 0.65F, 0x6E6871, 0.88F, 0xC9BFAC, 1F, 0xF2E9D4);
    private static final FxRamp SHU_BAN = FxRamp.stops(0F, 0x6E1512, 0.4F, 0xC23A2C, 0.75F, 0xEC7A55, 1F, 0xFFD9B0);
    private static final FxRamp AI_BAN = FxRamp.stops(0F, 0x0D1530, 0.45F, 0x1F3766, 0.8F, 0x4A72A6, 1F, 0xA9C6DC);

    /** 狙った相手ごとの、残っている隙の印 */
    private static final Map<Entity, FxNode> MARKS = new WeakHashMap<>();

    private ShunpoFx() {}

    static void register() {
        FxRegistry.register("taijutsu/shunpo/step", ShunpoFx::step);
        FxRegistry.register("taijutsu/shunpo/opening", ShunpoFx::opening);
        FxRegistry.register("taijutsu/shunpo/crit", ShunpoFx::crit);
    }

    /** pos=元の場所 target=現れる場所 dir=現れた後の向き params=[相手がいるか, 相手のid] */
    private static void step(FxContext c) {
        Entity e = c.entity();
        Vec3 from = c.pos, to = c.target;
        boolean behind = c.param(0, 0) > 0.5F, own = e != null && FxAnchor.firstPerson(e);
        Vec3 flat = to.subtract(from).multiply(1, 0, 1), go = flat.lengthSqr() < 1e-3 ? c.dir : flat.normalize(), side = new Vec3(-go.z, 0, go.x);
        double dist = to.distanceTo(from);

        // 版ずれの残像
        FxCapture cap = e == null ? null : FxCapture.entity(e, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (cap != null && !cap.isEmpty()) {
            FxStyle[] ban = {plate(cap, AI_BAN), plate(cap, SHU_BAN), plate(cap, SUMI_BAN)};
            ban[0].bias(-0.25F);
            ban[1].bias(-0.15F);
            ban[2].bias(0.2F);
            float[] lag = {0.15F, -0.15F, 0}, last = {13, 15, 21};
            c.draw(21, (d, t, age) -> {
                float off = CoreCurve.back(age / 4F) + age * 0.02F;
                for (int i = 0; i < 3; i++) {
                    float k = age / last[i], gone = CoreCurve.in((k - 0.2F) / 0.8F);
                    if (k >= 1) continue;
                    Vec3 p = from.add(d.right().scale(lag[i] * off * (1 + age * 0.05))).add(0, i == 2 ? 0 : -0.03 * off, 0);
                    d.at(p).captured(ban[i].erode(gone).alpha(i == 2 ? 0.95F : 0.88F), cap);
                }
            });
            // 剥がれた墨の屑が、行った先へ吸われていく
            c.emit("ink_drip").ramp(INK).matte().lit(0.3F).at(from).points(cap).dir(go.add(0, 0.12, 0), 24).speed(0.03F, 0.22F).drag(0.93F).turbulence(0.02F, 0.8F).life(12, 26).size(0.035F, 0.09F).sizeCurve(Curve.SHRINK)
                .rotation(0, 360).pickFrame().after(4).burst(22);
            // 道の途中に、薄墨の影がふたつ
            FxStyle faint = plate(cap, USUZUMI);
            int n = dist > 3 ? 2 : 0;
            c.draw(1, 7, (d, t, age) -> {
                for (int i = 0; i < n; i++) {
                    float k = (i + 1F) / (n + 1);
                    if (own && i == n - 1) continue;
                    d.at(way(from, to, side, k, behind)).captured(faint.erode(0.35F + 0.65F * CoreCurve.smooth(t * (1.35F - 0.3F * k))).alpha(0.7F), cap);
                }
            });
        }

        // 筆の一線。相手の脇を回り込んで背後へ
        FxPath path = new FxPath();
        FxStyle ink = FxStyle.sprite("ink_trail").ramp(INK).glow(0).bloom(0).soft(0).lit(0.25F), red = brush(SHU).edge(0.3F, 0.3F).heat(1.2F);
        c.draw(13, (d, t, age) -> {
            float head = CoreCurve.out(age / 2.2F), tail = CoreCurve.smooth((age - 2) / 11F);
            if (head - tail < 0.02F) return;
            for (int layer = 0; layer < 3; layer++) {
                path.clear();
                for (int i = 0; i <= 20; i++) {
                    // 画の頭（濃い方）が行き先
                    float u = i / 20F, k = Mth.lerp(u, head, tail);
                    Vec3 p = way(from, to, side, k, behind);
                    float w = (layer == 0 ? 0.17F : layer == 1 ? 0.07F : 0.035F) * (0.35F + 0.65F * Mth.sin(3.14F * Math.min(1, u * 0.9F + 0.12F)));
                    path.add(p.x, p.y + (layer == 0 ? 0.62 : layer == 1 ? 1.18 : 0.70) + 0.05 * Mth.sin(k * 9), p.z, w, 1);
                }
                d.ribbon(layer == 2 ? red.erode(tail) : ink.erode(CoreCurve.in(tail)), path);
            }
        });

        // 一人称: 景色が筆の筋になって横へ流れ、背中に変わる
        if (own) {
            FxScreen.speedLines(0.85F, 4, 0x17161D);
            FxScreen.radialBlur(0.45F, 3);
            FxStyle band = brush(INK).front(), thin = brush(SHUZUMI).front();
            c.draw(4, (d, t, age) -> {
                Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), look = d.right().cross(d.up()).scale(-1);
                for (int i = 0; i < 6; i++) {
                    float y = (i - 2.5F) * 0.21F + (i % 2) * 0.05F, x = -2.2F + 4.6F * CoreCurve.out(age / 3) - (i % 3) * 0.35F;
                    boolean shu = i % 3 == 1, odd = i % 2 == 1;
                    Line l = u -> eye.add(look.scale(1.0)).add(d.up().scale(y)).add(d.right().scale(x - 1.9 * (1 - u)));
                    stroke(d, (shu ? thin : band).erode(0.25F + 0.6F * t), 10, false, l, u -> (shu ? 0.03F : (odd ? 0.075F : 0.055F)) * (0.3F + 0.7F * u), u -> 0.5F * (1 - u));
                }
            });
        }

        // 砂煙: 去った所は後ろへ蹴り、着いた所は滑って止まる
        kickDust(c, from, go.scale(-1), 1.5F, 12);
        Vec3 up = from.add(0, 0.1, 0);
        FxRamp dust = c.dustRamp(from);
        FxGround g = c.ground(3);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(7, 1).uvB(4, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
        c.draw(11, (d, t, age) -> {
            float k = 0.25F + 1.35F * CoreCurve.out(t);
            d.groundRing(wave.erode(0.08F + 0.92F * t).alpha(0.95F), from, k * 0.55F, k, 0.34F * (1 - t) + 0.05F, g);
        });
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(up).ring(0.35F, 0.6F).upward(24).speed(0.05F, 0.15F).drag(0.88F).orbit(7).life(16, 30).size(0.26F, 0.5F)
            .sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.45F, 0.12F, 1, 1)).rotation(-50, 50).burst(8);
        FxStyle scuff = FxStyle.sprite("ink_stroke_1").ramp(INK).glow(0).bloom(0).lit(1).alpha(0.75F);
        float yaw = (float) (Mth.atan2(go.x, go.z) * Mth.RAD_TO_DEG);
        for (int i = 0; i < 2; i++) c.decal(scuff.frame(15), from.add(side.scale(i * 0.36 - 0.18)).add(go.scale(-0.15)), 0.42F, yaw + 90, 60);
        c.after(1, () -> {
            kickDust(c, to, go, own ? 0.7F : 1.1F, own ? 4 : 8);
            ring(c, 0, to.add(0, 1.0, 0), c.dir, 0.2F, own ? 0 : 0.85F, -0.25F, 7, own ? 0 : 0.7F);
        });
    }

    private static FxStyle plate(FxCapture cap, FxRamp ramp) {
        return FxStyle.ghost(cap.texture).ramp(ramp).glow(0).bloom(0).lit(0.45F).edgeSoft(0.06F);
    }

    /** 元の場所から行き先へ。相手がいれば脇へ膨らんで回り込む */
    private static Vec3 way(Vec3 from, Vec3 to, Vec3 side, float k, boolean around) {
        Vec3 p = from.lerp(to, k);
        if (!around) return p;
        double b = Math.min(1.35, from.distanceTo(to) * 0.4) * Math.pow(Math.sin(Math.PI * Math.min(1, k)), 0.8) * (0.55 + 0.9 * k);
        return p.add(side.scale(b));
    }

    /** 首筋に浮かぶ朱の一筆。受付が終わるにつれて細る。target=相手 params=[tick] */
    private static void opening(FxContext c) {
        Entity foe = c.targetEntity();
        if (foe == null) return;
        int life = Math.round(c.param(0, 36));
        FxStyle red = FxStyle.sprite("ink_stroke_3").ramp(SHU).heat(4).glow(0.1F).bloom(0.35F).soft(0).bias(0.6F).front(), ink = FxStyle.sprite("ink_stroke_3").ramp(INK).glow(0).bloom(0).soft(0).bias(0.5F).front();
        float s = Mth.clamp(foe.getBbWidth() / 0.6F, 0.8F, 2.6F);
        FxNode old = MARKS.put(foe, c.draw(4, life, (d, t, age) -> {
            Vec3 p = foe.getPosition(d.partial()).add(0, foe.getBbHeight() * 0.80, 0);
            Vec3 toCam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(p).normalize().scale(foe.getBbWidth() * 0.62);
            float draw = Math.min(0.95F, age / 4F), gone = CoreCurve.in((t - 0.6F) / 0.4F), beat = 1 + 0.10F * Mth.sin(age * 0.9F) * (1 - gone), z = 0.24F * s * beat;
            d.billboard(ink.frameAt(draw).erode(gone), p.add(toCam), z * 1.14F, 18);
            d.billboard(red.frameAt(draw).erode(gone), p.add(toCam), z, 18);
        }));
        if (old != null) old.kill();
    }

    /** 会心。一文字の朱が相手を横に断つ */
    private static void crit(FxContext c) {
        Entity foe = c.entity();
        FxNode mark = foe == null ? null : MARKS.remove(foe);
        if (mark != null) mark.kill();
        float s = c.scale;
        Vec3 side = new Vec3(-c.dir.z, 0, c.dir.x);
        FxStyle ink = brush(INK), red = paint(HAGUKI).heat(1.9F), paper = paint(WASHI).heat(1.5F).glow(0.2F).bloom(0.4F);
        Line cut = u -> c.pos.add(side.scale((u * 2 - 1) * 2.0 * s)).add(0, 0.34 * (u * 2 - 1) * s, 0).add(c.dir.scale(-0.45 * s + 0.35 * (u * 2 - 1) * (u * 2 - 1)));
        c.draw(10, (d, t, age) -> {
            float head = CoreCurve.out(age / 1.6F), gone = CoreCurve.in((age - 3) / 7F);
            Num body = u -> s * (1 - 0.5F * gone) * (float) Math.pow(Math.max(0, Mth.sin(3.14F * Math.min(1, u * 0.96F + 0.02F))), 0.7);
            stroke(d, ink.erode(gone), 18, false, u -> cut.at(u * head).add(0, -0.05 * s, 0), u -> 0.30F * body.at(u), u -> 0.45F * (1 - u));
            stroke(d, red.erode(gone), 18, true, u -> cut.at(u * head), u -> 0.17F * body.at(u), null);
            if (age < 3) stroke(d, paper, 18, false, u -> cut.at(u * head), u -> 0.05F * body.at(u), null);
        });
        flash(c, c.pos, c.dir, 0.95F * s, true);
        ring(c, 0, c.pos, c.dir, 0.15F, 1.25F * s, 0.4F, 8, 0.95F);
        c.emit("ink_drip").ramp(SHU).heat(3).matte().at(c.pos).dir(c.dir.add(side.scale(0.8)), 40).speed(0.1F, 0.45F).gravity(0.035F).drag(0.93F).life(9, 18).size(0.04F, 0.11F).streak(0.8F).pickFrame().burst(10);
    }
}
