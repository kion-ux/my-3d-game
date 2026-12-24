package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷爪の見た目。
 * 題: 雷獣の五本の鉤爪。漆黒の反った爪に牡丹色の刃先。すべてを「五筋」で描く（掻き傷・軌跡・溝・背後へ抜ける紫電）。
 * 流れ: 下げた手から爪が一本ずつ伸びて地を掻く 30tick → 五筋の溝を裂いて突進 5tick → 食い込んで 2tick 止まり墨絵の一瞬 → 突き抜けた後も五本の傷が宙に止まり、6tick 後にそこから五条の紫電 → 焼けた溝に雷が残り、冷えて黒くなる。
 * 見せ場: 白黒の一瞬に開く斜めの五本傷。一人称では右下から伸びる黒い爪と、遠ざかる五筋の溝。
 */
final class RaisouFx {
    /** 牡丹の紫電: 黒紫 → 葡萄 → 牡丹 → 桜 → 白 */
    private static final FxRamp BOTAN = FxRamp.stops(0F, 0x16031C, 0.20F, 0x5C0A66, 0.42F, 0xC41EB4, 0.62F, 0xFF78D8, 0.82F, 0xFFE0F6, 1F, 0xFFFFFF);
    /** 爪の胴: 漆黒 → 黒紫 → 茄子紺 → 刃先の牡丹 */
    private static final FxRamp TSUME = FxRamp.stops(0F, 0x07030B, 0.30F, 0x1A0B28, 0.55F, 0x40185A, 0.76F, 0xA02CA6, 0.92F, 0xFF9CE4, 1F, 0xFFF4FC);
    /** 裂けた土の焦げ */
    private static final FxRamp KOGE = FxRamp.stops(0F, 0x3A2A1E, 0.3F, 0x2A1C16, 0.6F, 0x140C0C, 1F, 0x060304);
    /** 傷の芯の墨 */
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x040107, 0.5F, 0x09040E, 1F, 0x140A1C);
    private static final int AKARI = 0xB03CFF;
    /** 当たってから爪痕が爆ぜるまで（サーバーの Raisou と同じ） */
    private static final int BURST = 8;

    private RaisouFx() {}

    static void register() {
        ChargeFx.register("raiton/raisou", RaisouFx::grip);
        FxRegistry.register("raiton/raisou/dash", RaisouFx::dash);
        FxRegistry.register("raiton/raisou/rake", RaisouFx::rake);
    }

    // ------------------------------------------------------------ 爪

    private static final class Talons {
        final FxStyle body = FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.9F).ramp(TSUME).glow(0.05F).bloom(0.2F).soft(0).solid(true);
        final FxStyle edge = RaiBolt.paint(BOTAN).heat(1.35F).bias(0.03F), arc = RaiBolt.paint(BOTAN).heat(1.5F).bias(0.05F);
        final Vec3[] tips = new Vec3[5];

        Talons front() {
            body.front();
            edge.front();
            arc.front();
            return this;
        }

        /**
         * 握った拳の先に、扇に開いた五本の鉤爪。
         * @param at 拳 @param way 爪の伸びる向き @param curl 爪の先が曲がり込む向き @param len 中指の爪の長さ @param grow 0..1 を超えると伸びきり。一本ずつ順に伸びる
         */
        void draw(FxDraw d, Vec3 at, Vec3 way, Vec3 curl, float len, float grow, float er, float shake, double floor, int beat) {
            Vec3 side = way.cross(curl).normalize(), in = side.cross(way).normalize();
            float hold = d.hand ? 0.95F : 0.74F;
            body.erode(er);
            edge.erode(er);
            for (int i = 0; i < 5; i++) {
                float a = (i - 2) / 2F, g = CoreCurve.back(Mth.clamp(grow * 2.6F - Math.abs(i - 2) * 0.42F, 0, 1));
                float l = len * (1 - 0.30F * a * a - (i == 4 ? 0.12F : 0)) * g;
                tips[i] = at;
                if (g < 0.02F) continue;
                Vec3 root = at.add(side.scale(a * 0.17 * len)).subtract(in.scale(0.05 * len * (1 - a * a)));
                Vec3 out = way.add(side.scale(a * 0.62)).subtract(in.scale(0.42)).normalize();
                FxPath p = new FxPath(), q = new FxPath();
                for (int j = 0; j <= 9; j++) {
                    float t = j / 9F, w = 0.100F * len * (float) Math.pow(1 - t, 0.75) * (0.55F + 0.9F * Mth.sin(Mth.PI * Math.min(1, 0.25F + t * 0.8F)) * 0.6F);
                    // 根元は外へ張り、先は内へ鋭く曲がり込む
                    Vec3 v = root.add(out.scale(l * t)).add(in.scale(l * 0.78 * t * t)).add(side.scale(RaiBolt.swing(beat + i * 9) * shake * t * len));
                    if (v.y < floor) v = new Vec3(v.x, floor, v.z);
                    p.add(v, Math.max(0.002F, w));
                    q.add(v.add(in.scale(w * 0.85)), Math.max(0.004F, w * (0.55F + 0.85F * t)));
                    if (j == 9) tips[i] = v;
                }
                d.tube(body.heat(hold), p, 7);
                d.ribbon(edge, q);
            }
            // 爪と爪の間に走る放電
            for (int i = 0; i < 3; i++) {
                int k = (int) (RaiBolt.hash(beat * 7 + i) * 4);
                if (grow < 0.5F || er > 0.4F || RaiBolt.hash(beat + i * 31) < 0.3F) continue;
                RaiBolt.line(d, arc, RaiBolt.kink(tips[k].lerp(at, 0.15 + 0.4 * RaiBolt.hash(beat + i)), tips[k + 1].lerp(at, 0.1 + 0.4 * RaiBolt.hash(beat + i * 5)), 4, 0.07 * len, beat + i * 13), 0.035F * len, 0.010F * len, 0, 1);
            }
        }
    }

    // ------------------------------------------------------------ 溜め: 地を掻く

    private static void grip(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        Talons claw = fp ? new Talons().front() : new Talons();
        FxStyle flash = FxStyle.flare().ramp(BOTAN).heat(1.4F).bloom(1).soft(0).front();
        Vec3[] tip = {null};
        float[] full = {-1};
        nodes.add(c.draw(-1, (d, t, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            float k = level.at(d.partial()), shake = 0.02F + 0.03F * k;
            FxDraw h = d.anchor(p);
            Vec3 at = p.pos(), way, curl;
            float len;
            double floor = -1.0E9;
            if (p.view) {
                // 一人称: 右下の拳から前へ。先は内側へ曲がって的を挟む
                way = new Vec3(0.10, 0.80, -0.60).normalize();
                curl = new Vec3(-0.75, -0.10, -0.55);
                len = 0.42F + 0.16F * k;
            } else {
                Vec3 f = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), r = f.cross(RaiBolt.UP);
                // 拳から斜め後ろへ大きく張り出し、先が地面を掻く
                way = r.scale(0.50).add(f.scale(-0.78)).add(0, -0.16, 0).normalize();
                curl = new Vec3(0, -1, 0).add(f.scale(0.15));
                double gy = Targets.groundY(c.level, at.x, at.y, at.z, 0, 2);
                // 先が地面をわずかに掻く長さ
                len = 1.05F + 0.55F * k;
                if (!Double.isNaN(gy)) floor = gy + 0.02;
            }
            claw.draw(h, at, way, curl, len, 0.12F + 0.9F * k, 0, shake, floor, (int) (age / 1.5F));
            if (!p.view) tip[0] = claw.tips[2];
            h.light(at, fp ? 2 : 6, AKARI, 0.5F + 1.2F * k + (full[0] >= 0 ? 0.3F * Mth.sin(age * 2.6F) : 0));
            if (full[0] >= 0 && age - full[0] < 6) {
                float u = (age - full[0]) / 6;
                h.billboard(flash, at.add(way.scale(len * 0.5)), len * 1.7F * (1 - u), 30 * u);
            }
        }));
        // 五筋の溝が、掻くたびに後ろへ伸びる
        FxStyle groove = FxStyle.sprite("raisou_mizo").ramp(KOGE).glow(0).bloom(0).lit(0.8F), hot = FxStyle.sprite("raisou_netsu").ramp(BOTAN).glow(0.5F).bloom(0.5F);
        nodes.add(c.draw(-1, (d, t, age) -> {
            if (tip[0] == null) return;
            float k = level.at(d.partial()), yaw = -e.getViewYRot(d.partial()), h = 0.25F + 0.85F * k;
            Vec3 back = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())).scale(-h * 0.75), q = tip[0].add(back);
            d.decal(groove, q, RaiBolt.UP, 0.75F, h, yaw, 0.8F);
            d.decal(hot.heat(0.52F + 0.40F * k + 0.12F * Mth.sin(age * 1.7F)).erode(0.15F), q, RaiBolt.UP, 0.75F, h, yaw, 0.8F);
        }));
        nodes.add(c.every(-1, n -> {
            float k = level.at(1);
            if (k > 0.98F && full[0] < 0) {
                full[0] = n;
                NkSounds.play(c.level, e.position().add(0, 0.8, 0), "raiton.raisou.full", 1F, 1F);
                if (c.mine()) FxScreen.shake(0.12F, 4);
            }
            if (tip[0] == null) return;
            Vec3 g = tip[0], back = Vec3.directionFromRotation(0, e.getYRot()).scale(-1);
            if (n % 2 == 0) c.emit(FxStyle.spark()).ramp(BOTAN).glow(1).bloom(1).at(g.add(0, 0.05, 0)).ring(0.35F, 0.6F).dir(back.add(0, 0.7, 0), 34).speed(0.08F, 0.16F + 0.20F * k).gravity(0.03F).drag(0.94F).bounce(0.4F).life(7, 15).size(0.018F, 0.040F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(2 + (int) (k * 3));
            if (n % 5 == 0) {
                c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.08, 0)).ring(0.3F, 0.4F).dir(back.add(0, 0.5, 0), 40).speed(0.03F, 0.10F).drag(0.88F).life(12, 20).size(0.16F, 0.30F).burst(2);
                c.emit("rock_pebble").ramp(c.dustRamp(g)).matte().at(g).ring(0.9F, 0.7F).upward(8).speed(0.03F, 0.07F).gravity(0.002F).life(12, 20).size(0.03F, 0.07F).playSpeed().randomStart().burst(1 + (int) (2 * k));
            }
            // 満ちるほど、爪から地面へ這い出す雷
            if (n % 4 == 0 && k > 0.35F) {
                FxStyle crawl = RaiBolt.paint(BOTAN).bias(0.1F);
                Vec3 o = new Vec3(RaiBolt.swing(n * 7), 0, RaiBolt.swing(n * 11)).normalize(), a = g.add(0, 0.06, 0), b = a.add(o.scale(0.5 + 1.1 * k));
                c.draw(5, (d, t, age) -> RaiBolt.line(d, crawl, RaiBolt.kink(a, b, 6, 0.13, n + (int) age * 3), 0.05F * (1 - t), 0.008F, 0.7F * t, 1));
            }
        }));
        LoopSound.follow(e, "raiton.raisou.charge", 1.0F, () -> level.at(1) > 0).pitch(() -> 0.82F + 0.36F * level.at(1)).fade(4, 3);
    }

    // ------------------------------------------------------------ 突進

    /** entity=術者 dir=向き params=[溜め]。通った道は体の動きから自分で測る */
    private static void dash(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        float k = c.param(0, 1);
        boolean fp = FxAnchor.firstPerson(e);
        int seed = c.raw.seed();
        Vec3 dir = c.dir, flat = dir.multiply(1, 0, 1).normalize(), side = flat.cross(RaiBolt.UP);
        List<Vec3> path = new ArrayList<>(List.of(e.position()));
        List<Float> born = new ArrayList<>(List.of(0F));
        float[] end = {-1};
        int[] idle = {0};
        c.every(22, n -> {
            if (end[0] >= 0) return;
            Vec3 now = e.position(), was = path.get(path.size() - 1);
            if (now.distanceTo(was) > 0.25) {
                path.add(now);
                born.add((float) n);
                idle[0] = 0;
                tear(c, was, now, flat, k, seed + n * 13, fp);
                if (!fp && n % 2 == 0) c.ghost(e, FxContext.ghostStyle(BOTAN, 0.12F).heat(0.8F).fresnel(0.6F, 0.5F), 8);
            } else if (path.size() > 1 && ++idle[0] > 4 || n > 18) {
                end[0] = n;
            }
        });
        // 前へ突き出した爪
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        Talons claw = fp ? new Talons().front() : new Talons();
        Vec3[] fist = {null};
        c.draw(24, (d, t, age) -> {
            float gone = end[0] < 0 ? CoreCurve.smooth((age - 15) / 5) : CoreCurve.smooth((age - end[0] + 2) / 5);
            if (!hand.resolve(d.partial(), p)) return;
            FxDraw h = d.anchor(p);
            Vec3 way = p.view ? new Vec3(-0.22, 0.30, -0.95).normalize() : age < 9 ? dir : p.forward(), curl = p.view ? new Vec3(-0.7, -0.6, 0) : new Vec3(0, -1, 0).add(side.scale(-0.3));
            if (!p.view) fist[0] = p.pos();
            if (gone < 1) claw.draw(h, p.pos(), way, curl, (p.view ? 0.48F : 1.35F + 0.45F * k), 1.1F, gone, 0.03F, -1.0E9, (int) (age / 1.5F));
            if (age < 12) h.light(p.pos(), p.view ? 2 : 8, AKARI, 1.6F * (1 - age / 12));
        });
        // 宙に残る五筋。根元から千切れていく
        FxStyle dark = RaiBolt.paint(TSUME).glow(0).bloom(0).heat(0.85F), hot = RaiBolt.paint(BOTAN).heat(1.12F).bias(0.05F);
        c.draw(30, (d, t, age) -> {
            int m = path.size();
            if (m < 2) return;
            Vec3 now = end[0] < 0 ? e.getPosition(d.partial()) : path.get(m - 1);
            float die = CoreCurve.smooth((age - 8) / 10);
            if (die >= 1) return;
            double total = 0;
            for (int i = 1; i < m; i++) total += path.get(i).distanceTo(path.get(i - 1));
            for (int i = 0; i < 5; i++) {
                double off = (i - 2) * 0.27, up = 0.95 + 0.20 * (2 - Math.abs(i - 2)) - 0.12 * i;
                Vec3[] line = new Vec3[(m - 1) * 3 + 1];
                int beat = (int) (age / 2);
                for (int j = 0; j < line.length; j++) {
                    Vec3 q = j == line.length - 1 ? now : path.get(j / 3).lerp(path.get(j / 3 + 1), (j % 3) / 3.0);
                    double w = j == 0 ? 0 : 0.05 + 0.09 * die;
                    line[j] = q.add(side.scale(off * (fp ? 4.2 : 1) + RaiBolt.swing(seed + i * 31 + j * 7 + beat * 5) * w)).add(0, (fp ? up * 0.35 : up) + RaiBolt.swing(seed + i * 17 + j * 3 + beat * 5) * w, 0);
                }
                float from = Math.max(die, (float) Mth.clamp((total - 11) / total, 0, 0.8)), w = (0.15F - 0.018F * Math.abs(i - 2)) * (fp ? 0.6F : 1) * (1 - 0.4F * die);
                if (!fp) RaiBolt.line(d, dark.erode(die), line, 0.02F, w * 1.9F, from, 1);
                RaiBolt.line(d, hot.erode(die), line, 0.006F, w * 0.85F, from, 1);
            }
        });
        // 蹴り足: 土が後ろへ噴く
        Vec3 o = c.pos, back = flat.scale(-1);
        c.debris(o.add(0, 0.2, 0), back.add(0, 0.7, 0), 34, 0.30F + 0.22F * k, 10 + (int) (8 * k), 0.14F);
        c.emit("smoke_poof").ramp(c.dustRamp(o)).matte().soft(0.8F).at(o.add(0, 0.2, 0)).ring(0.5F, 0.4F).dir(back.add(0, 0.45, 0), 38).speed(0.14F, 0.40F).drag(0.86F).life(14, 26).size(0.6F, 1.25F).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.3F)).erode(Curve.of(0, 0.05F, 0.5F, 0.2F, 1, 1)).rotation(-40, 40).alpha(0.62F, Curve.HOLD_FADE).burst(5);
        FxStyle ring = FxStyle.ring(0.82F, 0.10F).ramp(BOTAN).bloom(0.6F).soft(0.2F);
        if (!fp) c.draw(6, (d, t, age) -> d.at(o.add(flat.scale(0.6)).add(0, 0.9, 0)).face(dir).quad(ring.a(0.82F, 0.12F * (1 - t)).alpha(1 - t), 0.5F + 1.5F * CoreCurve.out(t), 0.5F + 1.5F * CoreCurve.out(t)));
        if (c.mine()) {
            FxScreen.radialBlur(0.35F + 0.25F * k, 6);
            FxScreen.speedLines(0.5F + 0.3F * k, 5, 0xF6B4EC);
            FxScreen.shake(0.2F + 0.15F * k, 6);
        }
    }

    /** 1tickぶんの溝。赤く灼けた土が冷えて黒くなり、しばらく雷が這う */
    private static void tear(FxContext c, Vec3 a, Vec3 b, Vec3 flat, float k, int seed, boolean fp) {
        Vec3 mid = a.lerp(b, 0.5);
        double gy = Targets.groundY(c.level, mid.x, mid.y, mid.z, 1, 2);
        if (Double.isNaN(gy)) return;
        Vec3 g = new Vec3(mid.x, gy, mid.z), side = flat.cross(RaiBolt.UP);
        float h = (float) a.distanceTo(b) * 0.5F + 0.12F, w = 0.78F + 0.30F * k, yaw = (float) (Mth.atan2(flat.x, flat.z) * Mth.RAD_TO_DEG);
        FxStyle groove = FxStyle.sprite("raisou_mizo").ramp(KOGE).glow(0).bloom(0).lit(0.8F), hot = FxStyle.sprite("raisou_netsu").ramp(BOTAN).glow(0.45F).bloom(0.5F), crawl = RaiBolt.paint(BOTAN).heat(1.35F).bias(0.1F);
        c.draw(150, (d, t, age) -> {
            d.decal(groove.erode(CoreCurve.smooth((age - 105) / 45)), g, RaiBolt.UP, w, h, yaw, 1.3F);
            float cool = age / 52;
            if (cool < 1) d.decal(hot.heat(Mth.lerp(CoreCurve.out(cool), 1.25F, 0.42F)).erode(CoreCurve.smooth((cool - 0.35F) / 0.65F)), g, RaiBolt.UP, w, h, yaw, 1.3F);
            // 溝の中を走る残り雷
            if (age > 2 && age < 46) {
                int beat = (int) (age / 3);
                for (int i = 0; i < 2; i++) {
                    if (RaiBolt.hash(seed + beat * 7 + i) < 0.45F + 0.4F * age / 46) continue;
                    double s = ((int) (RaiBolt.hash(seed + beat * 3 + i) * 5) - 2) * 0.36 * w;
                    Vec3 q = side.scale(s).add(0, 0.09, 0), at = new Vec3(a.x, Math.min(a.y, gy + 0.6), a.z), to = new Vec3(b.x, Math.min(b.y, gy + 0.6), b.z);
                    RaiBolt.line(d, crawl, RaiBolt.kink(at.add(q), to.add(q), 7, 0.13, seed + beat * 11 + i), 0.05F, 0.02F, 0, 1);
                }
            }
            if (age < 14) d.light(g.add(0, 0.5, 0), 5, AKARI, 0.9F * (1 - age / 14));
        });
        // 溝から跳ねる土くれと火花
        c.debris(g.add(0, 0.1, 0), flat.scale(-0.5).add(0, 1, 0), 30, 0.18F + 0.12F * k, 4, 0.10F);
        c.emit("smoke_poof_small").ramp(c.dustRamp(g)).matte().soft(0.5F).at(g.add(0, 0.15, 0)).box(w * 0.8F, 0.1F, w * 0.8F).dir(flat.scale(-0.3).add(0, 0.6, 0), 36).speed(0.04F, 0.14F).drag(0.87F).life(14, 26).size(0.25F, 0.50F).rotation(-40, 40).alpha(0.75F, Curve.HOLD_FADE).burst(fp ? 2 : 4);
        c.emit(FxStyle.spark()).ramp(BOTAN).glow(1).bloom(1).at(g.add(0, 0.1, 0)).box(w * 0.8F, 0.05F, w * 0.8F).dir(flat.scale(-0.6).add(0, 0.8, 0), 34).speed(0.12F, 0.36F).gravity(0.03F).drag(0.94F).bounce(0.4F).life(9, 20).size(0.020F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(6);
    }

    // ------------------------------------------------------------ 爪痕と、背後へ抜ける紫電

    /** target=相手 pos=体の中心 dir=突進の向き params=[溜め, 最初の1体か] */
    private static void rake(FxContext c) {
        Entity t = c.targetEntity();
        boolean first = c.param(1, 1) > 0.5F;
        float k = c.param(0, 1), s = c.scale * Mth.clamp((float) eye().distanceTo(c.pos) / 5.5F, 0.42F, 1);
        int seed = c.raw.seed();
        Vec3 off = t == null ? Vec3.ZERO : c.pos.subtract(t.position());
        if (first) {
            if (c.mine() || FxScreen.near(c.pos, 16) > 0.35F) c.after(1, () -> FxScreen.impact(2, false));
            FxScreen.shake(0.55F + 0.25F * k, 10, c.pos, 22);
            if (c.mine()) FxScreen.chroma(0.5F, 6);
        }
        // 墨の黒い芯を、紫の縁が光って囲む
        FxStyle rim = RaiBolt.paint(BOTAN).heat(0.80F).bloom(0.7F).bias(0.60F), hot = RaiBolt.paint(BOTAN).heat(1.30F).bias(0.62F), ink = FxStyle.strip().ramp(SUMI).glow(0).bloom(0).heat(1).soft(0).bias(0.66F), arc = RaiBolt.paint(BOTAN).heat(1.4F).bias(0.70F);
        FxStyle star = FxStyle.flare().ramp(BOTAN).heat(1.4F).bloom(1).soft(0).bias(0.7F);
        // 術者の目には、止まっている間だけ目の前いっぱいに傷が開く。動き出せばその中を抜けていく
        boolean own = c.entity() != null && FxAnchor.firstPerson(c.entity());
        if (own) for (FxStyle q : new FxStyle[] {rim, hot, ink}) q.front();
        // 最初の1体の傷は宙に刻まれたまま止まり、BURST tick で爆ぜる。続く相手の傷はすぐに千切れる
        float hold = first ? BURST : 3;
        c.draw(own ? 5 : (int) hold + 7, (d, u, age) -> {
            Vec3 o = t == null || t.isRemoved() ? c.pos : first ? c.pos : t.getPosition(d.partial()).add(off), look = eye().subtract(o);
            if (t != null) o = o.add(look.normalize().scale(Math.min(t.getBbWidth() * 1.1, look.length() * 0.4)));
            // 右上から左下へ掻き下ろす
            Vec3 along = d.right().scale(-0.62).add(d.up().scale(-0.78)).normalize(), across = d.right().scale(0.78).add(d.up().scale(-0.62)).normalize();
            float flare = age < hold - 1 ? 0 : Math.max(0, 1 - Math.abs(age - hold) / 1.8F), pop = 1 + 0.16F * (float) Math.exp(-age * 0.8F) + 0.22F * flare;
            int beat = (int) (age / 1.5F);
            for (int i = 0; i < 5; i++) {
                float a = i - 2, g = Mth.clamp((age + 0.6F - Math.abs(a) * 0.35F) / 1.5F, 0, 1), gone = own ? CoreCurve.smooth((age - 2.6F) / 2) : CoreCurve.smooth((age - hold - Math.abs(a) * 0.3F) / 5), slide = CoreCurve.out((age - hold) / 6) * (i % 2 == 0 ? 0.42F : -0.34F);
                if (g <= 0) continue;
                float len = s * (first ? 2.15F : 1.5F) * (1 - 0.09F * a * a), w = s * (0.27F - 0.030F * Math.abs(a)) * pop * (first ? 1 : 0.75F) * (1 - 0.35F * gone);
                Vec3[] q = new Vec3[15];
                float[] fat = new float[15];
                for (int j = 0; j <= 14; j++) {
                    float x = j / 14F * 2 - 1;
                    q[j] = o.add(along.scale(len * x + slide * s)).add(across.scale(s * (a * (0.52F + 0.12F * gone) + 0.42F * (1 - x * x))));
                    fat[j] = (float) Math.pow(Math.max(0, 1 - Math.pow(Math.abs(x), 2.4)), 0.8) * (0.55F + 0.45F * (x + 1) * 0.5F);
                }
                talonCut(d, rim.erode(gone), q, fat, w * 1.9F, g);
                if (age < 2.5F || flare > 0) talonCut(d, hot.erode(gone), q, fat, w * 1.45F, g);
                talonCut(d, ink.erode(gone), q, fat, w * 1.02F, g);
                // 止まっている傷の間を、細い放電がじりじりと渡る
                if (!own && first && i < 4 && age > 2 && age < hold && RaiBolt.hash(seed + beat * 5 + i) > 0.35F) {
                    int j = 3 + (int) (RaiBolt.hash(seed + beat * 3 + i * 7) * 8);
                    Vec3 to = q[j].add(across.scale(s * 0.52F));
                    RaiBolt.line(d, arc, RaiBolt.kink(q[j], to, 4, 0.10, seed + beat * 11 + i), 0.05F * s, 0.02F * s, 0, 1);
                }
            }
            if (age < 4) d.billboard(star, o, 2.4F * s * (1 - age / 4), 38);
            if (flare > 0 && !own) d.billboard(star, o, 3.4F * s * flare, 38);
            d.light(o, 9, AKARI, age < 3 ? 2.0F : 0.8F + 2.2F * flare);
        });
        if (own && first) across(c);
        if (t != null) c.ghost(t, FxContext.ghostStyle(TSUME, 0.1F).heat(1.1F).fresnel(0.8F, 0.4F), 7);
        c.emit(FxStyle.spark()).ramp(BOTAN).glow(1).bloom(1.1F).at(c.pos).sphere(0.3F).dir(c.dir.add(0, 0.25, 0), 60).speed(0.20F, 0.70F).gravity(0.03F).drag(0.94F).bounce(0.45F).life(11, 26).size(0.024F, 0.055F).sizeCurve(Curve.SHRINK).streak(1.4F).core().burst(first ? 30 : 16);
        if (first) c.after(BURST, () -> burst(c, t, k, s, seed));
    }

    /** 一人称: 突き抜ける瞬間、画面の右上から左下へ五本の爪痕が端から端まで走る */
    private static void across(FxContext c) {
        FxPose view = new FxPose().set(true, 0, 0, -1);
        FxStyle rim = RaiBolt.paint(BOTAN).heat(0.85F).front(), ink = FxStyle.strip().ramp(SUMI).glow(0).bloom(0).soft(0).bias(0.05F).front();
        c.draw(2, 4, (d, t, age) -> {
            FxDraw h = d.anchor(view);
            Vec3 along = new Vec3(-0.83, -0.56, 0), side = new Vec3(0.56, -0.83, 0);
            for (int i = 0; i < 5; i++) {
                float a = i - 2, g = Mth.clamp((age + 0.9F - Math.abs(a) * 0.25F) / 1.3F, 0, 1), gone = CoreCurve.smooth((age - 1.6F) / 2.4F);
                if (g <= 0 || gone >= 1) continue;
                Vec3[] q = new Vec3[15];
                float[] fat = new float[15];
                for (int j = 0; j <= 14; j++) {
                    float x = j / 14F * 2 - 1;
                    q[j] = new Vec3(0, 0, -1).add(along.scale(1.75 * x)).add(side.scale(a * 0.27 + 0.16 * (1 - x * x) - 0.08));
                    fat[j] = (float) Math.pow(Math.max(0, 1 - Math.pow(Math.abs(x), 3)), 0.8);
                }
                float w = (0.115F - 0.012F * Math.abs(a)) * (1 - 0.4F * gone);
                talonCut(h, rim.erode(gone), q, fat, w, g);
                talonCut(h, ink.erode(gone), q, fat, w * 0.55F, g);
            }
        });
    }

    private static Vec3 eye() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    private static void talonCut(FxDraw d, FxStyle s, Vec3[] q, float[] fat, float w, float to) {
        FxPath p = new FxPath();
        float end = to * (q.length - 1);
        for (int j = 0; j < q.length; j++) {
            if (j <= end) p.add(q[j], Math.max(0.004F, fat[j] * w));
            else {
                p.add(q[j - 1].lerp(q[j], end - (j - 1)), 0.004F);
                break;
            }
        }
        if (p.size() > 1) d.ribbon(s, p);
    }

    /** 体を貫いて、背後へ五条の紫電が扇に噴き抜ける */
    private static void burst(FxContext c, Entity t, float k, float s, int seed) {
        Vec3 o = c.pos, dir = c.dir, side = dir.cross(RaiBolt.UP).normalize();
        double gy = Targets.groundY(c.level, o.x, o.y, o.z, 1, 3);
        float far = 4.5F + 4 * k;
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        FxStyle dark = RaiBolt.paint(TSUME).glow(0).bloom(0).heat(0.8F), hot = RaiBolt.paint(BOTAN).heat(1.12F).bias(0.05F), core = RaiBolt.light(BOTAN).bias(0.09F);
        Vec3[] ends = new Vec3[5];
        for (int i = 0; i < 5; i++) {
            float a = i - 2;
            Vec3 v = dir.scale(Math.cos(a * 0.27)).add(side.scale(Math.sin(a * 0.27))).normalize();
            Vec3 q = o.add(v.scale(far * (1 - 0.06 * a * a)));
            double g = Targets.groundY(c.level, q.x, o.y, q.z, 2, 3);
            ends[i] = new Vec3(q.x, Double.isNaN(g) ? q.y + 0.2 * (2 - Math.abs(a)) : g + 0.08, q.z);
        }
        if (t != null) c.ghost(t, FxContext.ghostStyle(BOTAN, 0.4F).heat(1.3F).fresnel(0.8F, 0.35F), 6);
        FxScreen.shake(0.5F + 0.25F * k, 10, o, 24);
        if (c.mine()) FxScreen.flash(0xF3B8FF, 0.16F, 4);
        c.draw(15, (d, u, age) -> {
            // 五条はそれぞれ、宙に残った傷の1本ずつから噴き出す
            Vec3 across = d.right().scale(0.78).add(d.up().scale(-0.62)).normalize();
            int beat = (int) (age / 2);
            float g = CoreCurve.out((age + 0.7F) / 2.2F), die = CoreCurve.smooth((age - 6) / 9);
            // 術者自身の目には、通り抜ける足もとの帯が視界を塞がないよう細く、先の方だけを見せる
            float slim = fp ? 0.42F : 1, start = fp ? Math.max(die * 0.8F, 0.45F) : die * 0.8F;
            for (int i = 0; i < 5; i++) {
                float w = slim * (0.52F - 0.055F * Math.abs(i - 2)) * (0.75F + 0.25F * k) * (1 - 0.6F * u);
                Vec3[] p = RaiBolt.kink(o.add(across.scale(s * (i - 2) * 0.5)), ends[i], 9, 0.34, seed + i * 41 + beat * 101);
                // 腰の高さを保って飛び、先だけが地へ落ちる
                for (int j = 1; j < 9; j++) {
                    double x = j / 9.0;
                    p[j] = p[j].add(0, (o.y - ends[i].y) * (x - x * x * x * x) * 0.8, 0);
                }
                RaiBolt.line(d, dark.erode(die), p, w * 1.9F, 0.05F, start, g);
                RaiBolt.line(d, hot.erode(die), p, w, 0.03F, start, g);
                if (age < 5) RaiBolt.line(d, core, p, w * 0.35F, 0.01F, start, g);
                if (age < 8) RaiBolt.forks(d, hot, p, 2, 1.1, 0.12, w * 0.4F, seed + i * 53 + beat * 17);
            }
            d.light(o.add(dir.scale(far * 0.5)), 11, AKARI, 2.4F * (1 - u));
        });
        // 雷の落ちた先が焦げる
        for (int i = 0; i < 5; i++) {
            Vec3 q = ends[i];
            c.decal(FxStyle.sprite("ink_blot").ramp(KOGE).glow(0).bloom(0).lit(0.7F).alpha(0.7F).frameAt(0.8F), q, 0.7F, seed + i * 70, 130);
            c.decal(FxStyle.tile("crack", "noise").uvA(0.9F, 0.9F).ramp(BOTAN).heat(0.62F).glow(0.6F).bloom(0.4F).erode(0.52F), q, 0.80F, seed + i * 50, 30);
            c.after(1, () -> {
                c.debris(q, dir.scale(0.4).add(0, 1, 0), 30, 0.26F, 4, 0.11F);
                c.emit("smoke_poof_small").ramp(c.dustRamp(q)).matte().soft(0.5F).at(q.add(0, 0.15, 0)).ring(0.3F, 0.4F).upward(40).speed(0.05F, 0.15F).drag(0.87F).life(14, 26).size(0.3F, 0.55F).rotation(-40, 40).alpha(0.75F, Curve.HOLD_FADE).burst(2);
            });
        }
        c.draw(7, (d, u, age) -> d.warpRing(o, 3.2F, 0.2F + 0.7F * u, 0.2F, 0.7F * (1 - u)));
        if (Double.isNaN(gy)) return;
        Vec3 foot = new Vec3(o.x, gy, o.z);
        c.debris(foot.add(0, 0.2, 0), dir.scale(0.7).add(0, 0.8, 0), 36, 0.45F, 14, 0.16F);
        c.emit("smoke_billow").ramp(c.dustRamp(foot)).matte().soft(1).at(foot.add(dir.scale(0.6)).add(0, 0.3, 0)).ring(0.7F, 0.5F).dir(dir.add(0, 0.35, 0), 36).speed(0.18F, 0.52F).drag(0.87F).life(18, 34).size(0.7F, 1.5F).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.35F)).erode(Curve.of(0, 0.05F, 0.5F, 0.25F, 1, 1)).alpha(0.62F, Curve.HOLD_FADE).rotation(-50, 50).burst(5);
    }
}
