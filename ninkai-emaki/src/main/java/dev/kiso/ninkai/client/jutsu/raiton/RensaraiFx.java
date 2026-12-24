package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・連鎖雷の見た目。
 * 題: 分銅鎖。稲妻が弧を描いて跳び、通った後に雷の鎖が張られる。
 * 流れ: 指先から1人目へ → 3tickごとに弧を描いて次へ（枝が垂れる）→ 全員が鎖で繋がる → ぴんと張って一気に引き寄せ → 輪が弾け飛ぶ。
 * 見せ場: 敵から敵へ渡された鎖の弧と、張り詰めて全員が中心へ引かれる一瞬。一人称では右手の指先から鎖が伸びていく。
 */
final class RensaraiFx {
    /** 青白い放電: 藍墨 → 藍 → 瑠璃 → 白藍 → 白 */
    private static final FxRamp SHIRAAI = FxRamp.stops(0F, 0x080A2C, 0.20F, 0x2430A0, 0.44F, 0x5A78F4, 0.64F, 0xB4C8FF, 0.84F, 0xEEF2FF, 1F, 0xFFFFFF);
    /** 地面を照らす藍。草の緑を持ち上げないよう、緑の成分を抑えてある */
    private static final int AKARI = 0x5C48FF;
    /** 鎖の鉄: 墨 → 黒鉄 → 鋼 → 雷に照らされた縁 */
    private static final FxRamp KUROGANE = FxRamp.stops(0F, 0x05060A, 0.30F, 0x141821, 0.55F, 0x2C3444, 0.78F, 0x5F718E, 0.92F, 0xBCD4F4, 1F, 0xFFFFFF);

    private RensaraiFx() {}

    static void register() {
        FxRegistry.register("raiton/rensarai/hop", RensaraiFx::hop);
        FxRegistry.register("raiton/rensarai/haul", RensaraiFx::haul);
        FxRegistry.register("raiton/rensarai/whiff", RensaraiFx::whiff);
    }

    private static Vec3 heart(Entity e, float partial) {
        return e.getPosition(partial).add(0, e.getBbHeight() * 0.58, 0);
    }

    /** a から b への弧。lift=ふくらみ（正で上、負で垂れる） */
    private static Vec3 arch(Vec3 a, Vec3 b, double lift, double t) {
        return a.lerp(b, t).add(0, lift * 4 * t * (1 - t), 0);
    }

    /** 一人称の1本目は横へも膨らませる。真正面へ伸びる鎖は点にしか見えないため */
    private static Vec3 arch(Vec3 a, Vec3 b, double lift, double t, Vec3 side) {
        return arch(a, b, lift, t).add(side.scale(4 * t * (1 - t)));
    }

    /**
     * 1跳び。entity=術者 pos=出どころの点 target=次の相手
     * params=[出どころの相手の id（術者なら -1）, 太さ, 引き寄せまでの tick, 濡れ]
     */
    private static void hop(FxContext c) {
        Entity me = c.entity(), to = c.targetEntity();
        if (to == null) return;
        int src = Math.round(c.param(0, -1)), hold = Math.round(c.param(2, 6)), seed = c.raw.seed();
        Entity from = src < 0 ? null : c.level.getEntity(src);
        float w = c.param(1, 1);
        boolean wet = c.param(3, 0) > 0.5F, fp = src < 0 && me != null && FxAnchor.firstPerson(me);
        FxAnchor hand = src < 0 ? c.bone("hand_r") : null;
        FxPose p = new FxPose();
        FxStyle bolt = RaiBolt.paint(SHIRAAI).heat(1.45F).warp(0.5F), core = RaiBolt.light(SHIRAAI);
        FxStyle link = FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.55F).ramp(KUROGANE).heat(0.95F).glow(0).bloom(0.3F).soft(0);
        if (fp) {
            bolt.front();
            core.front();
            link.front();
        }
        int life = src < 0 ? 9 : 3 + hold + 9;
        double far = c.pos.distanceTo(heart(to, 1)), lift = Math.min(2.2, 0.35 + far * 0.24) * (src < 0 ? 0.35 : 1);
        c.draw(life, (d, t, age) -> {
            Vec3 a = c.pos;
            if (hand != null && hand.resolve(d.partial(), p)) a = RaiBolt.world(p);
            else if (from != null && !from.isRemoved()) a = heart(from, d.partial());
            Vec3 b = to.isRemoved() ? c.target : heart(to, d.partial());
            float head = CoreCurve.out((age + 0.6F) / 2.4F), taut = src < 0 ? 0 : CoreCurve.back(Mth.clamp((age - hold) / 3, 0, 1)), er = CoreCurve.smooth((age - (life - 6)) / 6);
            // 弧は少しずつ緩み、引き寄せの瞬間に一直線に張る
            double sag = Mth.lerp(CoreCurve.smooth((age - 3) / 6), lift, -0.18 * Math.min(3, far)) * (1 - taut) + Mth.sin(age * 2.4F) * 0.05 * (1 - taut);
            int beat = (int) (age / 1.5F), n = Mth.clamp((int) (a.distanceTo(b) * 2.6), 8, 26);
            Vec3 side = fp ? RaiBolt.across(b.subtract(a).normalize(), 0).scale(Math.min(1.5, far * 0.16) * (1 - 0.5 * Math.min(1, age / 8))) : Vec3.ZERO;
            // 先頭を走る稲妻（枝が下へ垂れる）
            Vec3[] arc = new Vec3[n + 1], twine = new Vec3[n * 2 + 1];
            Vec3 e1 = RaiBolt.across(b.subtract(a).normalize(), 0), e2 = RaiBolt.across(b.subtract(a).normalize(), 1);
            for (int i = 0; i <= n; i++) {
                double u = i / (double) n, k = i == 0 || i == n ? 0 : 0.24 * w;
                arc[i] = arch(a, b, sag, u, side).add(e1.scale(k * RaiBolt.swing(seed + i * 7 + beat * 131))).add(e2.scale(k * RaiBolt.swing(seed + i * 11 + beat * 131)));
            }
            float bw = 0.17F * w * (age < 4 ? 1 : age < 8 ? 0.45F : 0.22F) * (fp ? 0.55F : 1);
            float start = fp ? 0.010F : bw;
            RaiBolt.line(d, bolt.erode(Math.max(er, age < 4 ? 0 : 0.3F)), arc, start, bw, 0, head);
            if (age < 4) RaiBolt.line(d, core, arc, start * 0.3F, bw * 0.3F, 0, head);
            bolt.erode(er);
            if (age < 7) for (int i = 0; i < 5; i++) {
                int j = 1 + (int) (RaiBolt.hash(seed + i * 17 + beat) * (n - 2));
                if (j / (float) n > head || fp && j < n / 2) continue;
                Vec3 fall = new Vec3(RaiBolt.swing(seed + i * 3 + beat) * 0.6, -0.7 - 0.9 * RaiBolt.hash(seed + i * 5 + beat), RaiBolt.swing(seed + i * 9 + beat) * 0.6).scale(w);
                Vec3[] br = RaiBolt.kink(arc[j], arc[j].add(fall), 5, 0.14, seed + i * 23 + beat);
                RaiBolt.line(d, bolt, br, bw * 0.55F, 0.006F, 0, 1);
                RaiBolt.line(d, bolt, RaiBolt.kink(br[2], br[2].add(fall.scale(0.4)).add(RaiBolt.swing(i + beat) * 0.35, 0, RaiBolt.swing(i * 3 + beat) * 0.35), 3, 0.08, seed + i * 29 + beat), bw * 0.32F, 0.004F, 0, 1);
            }
            // 雷の鎖。先頭が通った所から輪が連なっていく
            if (!fp || age > 1) {
                FxPath path = new FxPath();
                int m = 14;
                float show = src < 0 ? Math.min(head, 1) : CoreCurve.out(age / 3.5F);
                for (int i = 0; i <= m; i++) {
                    double u = i / (double) m * show;
                    path.add(arch(a, b, sag, u, side), 1);
                }
                float lk = (0.56F * w + 0.06F) * (fp ? 0.45F : 1) * (1 - 0.15F * taut);
                if (fp) {
                    // 目の前の輪ほど小さくして、手もとから奥まで鎖に見えるようにする
                    int[] cut = {0, 3, 7, m};
                    float[] size = {0.055F, 0.11F, 0.22F};
                    for (int k = 0; k < 3; k++) {
                        FxPath part = new FxPath();
                        for (int i = cut[k]; i <= cut[k + 1]; i++) part.add(path.point(i), 1);
                        if (part.point(0).distanceTo(part.point(cut[k + 1] - cut[k])) > size[k]) d.chain(link.erode(er).heat(0.95F + 0.2F * Mth.sin(age * 3)), part, size[k]);
                    }
                } else if (path.point(0).distanceTo(path.point(m)) > lk) d.chain(link.erode(er).heat(0.95F + 0.5F * taut + 0.2F * Mth.sin(age * 3)), path, lk);
                // 鎖に絡みつく細い放電
                if (age > 3) {
                    int tn = twine.length - 1;
                    for (int i = 0; i <= tn; i++) {
                        double u = i / (double) tn, an = i * 1.9 + beat * 0.9, r = i == 0 || i == tn ? 0 : 0.17 * w * (0.6 + 0.8 * RaiBolt.hash(seed + i + beat * 17));
                        twine[i] = arch(a, b, sag, u, side).add(e1.scale(Math.cos(an) * r)).add(e2.scale(Math.sin(an) * r));
                    }
                    RaiBolt.line(d, bolt, twine, 0.035F * w, 0.035F * w, 0, show);
                }
            }
            if (age < 8) d.light(arch(a, b, sag, 0.5 * head), 7, AKARI, 1.0F * (1 - t));
        });
        c.after(2, () -> burst(c, to, w, wet, seed));
        // 輪が弾け飛ぶ
        if (from != null) c.after(life - 5, () -> {
            Vec3 a = heart(from, 1), b = heart(to, 1);
            FxStyle ring = FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.55F).ramp(KUROGANE).heat(0.95F).glow(0).bloom(0.2F).soft(0.1F);
            Vec3[] vel = new Vec3[9];
            for (int i = 0; i < 9; i++) vel[i] = new Vec3(RaiBolt.swing(seed + i * 3), 0.7 + RaiBolt.hash(seed + i * 5), RaiBolt.swing(seed + i * 7)).scale(0.13);
            double floor = Math.min(from.getY(), to.getY()) + 0.05;
            c.draw(34, (d, t, age) -> {
                for (int i = 0; i < 9; i++) {
                    Vec3 q = a.lerp(b, (i + 0.5) / 9).add(vel[i].scale(Math.min(age, 14))).add(0, -0.020 * age * age, 0);
                    boolean down = q.y < floor;
                    if (down) q = new Vec3(q.x, floor, q.z);
                    float l = 0.46F * w + 0.06F, h = l * 0.085F * 1.6F, x = l * 0.30F, y = l * 0.5F;
                    d.at(q).rotY(i * 67);
                    if (down) d.rotZ(90); else d.rotX(age * (20 + 9 * i)).rotZ(age * (13 + 7 * i));
                    d.push().move(x, 0, 0).box(ring.erode(CoreCurve.smooth((t - 0.65F) / 0.35F)), h, h, y).move(-2 * x, 0, 0).box(ring, h, h, y).move(x, 0, y).box(ring, x, h, h).pop();
                }
            });
        });
    }

    /** 当たった相手の体から八方へ開く放射の閃き */
    private static void burst(FxContext c, Entity t, float w, boolean wet, int seed) {
        Vec3 off = new Vec3(0, t.getBbHeight() * 0.58, 0);
        FxStyle wedge = RaiBolt.paint(SHIRAAI).heat(1.6F), ring = FxStyle.ring(0.82F, 0.12F).ramp(SHIRAAI).heat(1.1F).bloom(0.8F).soft(0), star = FxStyle.flare().ramp(SHIRAAI).heat(1.3F).bloom(1).soft(0).bias(0.4F);
        float size = w * (wet ? 1.35F : 1);
        c.draw(9, (d, u, age) -> {
            Vec3 o = t.getPosition(d.partial()).add(off);
            float g = CoreCurve.back(Math.min(1, age / 2.5F)), gone = CoreCurve.smooth((u - 0.35F) / 0.65F);
            // 太く短い楔と細く長い楔が交互に並ぶ、折れた稲光の菊
            for (int i = 0; i < 12; i++) {
                float an = i * Mth.TWO_PI / 12 + RaiBolt.swing(seed + i) * 0.14F, len = size * (i % 2 == 0 ? 1.55F : 0.95F) * (0.85F + 0.3F * RaiBolt.hash(seed + i * 3)) * g;
                Vec3 q = d.right().scale(Mth.cos(an)).add(d.up().scale(Mth.sin(an))), side = d.right().scale(-Mth.sin(an)).add(d.up().scale(Mth.cos(an)));
                Vec3 a = o.add(q.scale(0.28 * size)), m = o.add(q.scale(0.28 * size + len * 0.45)).add(side.scale(0.10 * size)), m2 = o.add(q.scale(0.28 * size + len * 0.42)).add(side.scale(-0.06 * size)), e = o.add(q.scale(0.28 * size + len));
                RaiBolt.line(d, wedge, new Vec3[] {a, m, m2, e}, 0.11F * size * (1 - 0.5F * u), 0.01F, 0.92F * gone, 1);
            }
            if (age < 4) d.billboard(star, o, size * 1.1F * (1 - age / 4), 22);
            float r = size * (0.5F + 1.1F * CoreCurve.out(u));
            d.billboard(ring.a(0.82F, 0.13F * (1 - u)).alpha(1 - u), o, r, 0);
            d.light(o, 6, AKARI, 1.3F * (1 - u));
        });
        c.ghost(t, FxContext.ghostStyle(SHIRAAI, 0.42F).heat(1.4F).fresnel(0.8F, 0.35F), 6);
        c.emit(FxStyle.spark()).ramp(SHIRAAI).glow(1).bloom(1).at(t.position().add(off)).sphere(0.3F).outward().speed(0.14F, 0.42F).gravity(0.025F).drag(0.93F).bounce(0.4F).life(9, 19).size(0.022F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(14);
        c.emit("dust_kick").ramp(c.dustRamp(t.position())).matte().at(t.position().add(0, 0.08, 0)).ring(0.4F, 0.3F).outward().speed(0.06F, 0.13F).lift(0.02F).drag(0.85F).life(10, 16).size(0.2F, 0.36F).burst(5);
        // 足もとに雷の焼けと、しばらく消えない藍の残り火
        Vec3 foot = t.position();
        c.decal(FxStyle.sprite("ink_blot").ramp(FxRamp.INK).glow(0).bloom(0).lit(0.7F).alpha(0.6F).frameAt(0.8F), foot, 0.95F * size, seed % 360, 120);
        c.decal(FxStyle.tile("crack", "noise").uvA(0.8F, 0.8F).ramp(SHIRAAI).heat(0.85F).glow(0.8F).bloom(0.5F).erode(0.40F), foot, 1.05F * size, seed % 360, 26);
        if (wet) c.emit("water_droplet").ramp(FxRamp.WATER).glow(0.1F).at(t.position().add(off)).sphere(0.4F).outward().speed(0.12F, 0.30F).lift(0.08F).gravity(0.03F).drag(0.96F).life(12, 22).size(0.05F, 0.10F).burst(14);
    }

    /** 鎖が張り詰めて全員が引かれる。pos=寄せる中心 scale=人数の勢い */
    private static void haul(FxContext c) {
        Vec3 o = c.pos;
        int seed = c.raw.seed();
        FxStyle ray = RaiBolt.paint(SHIRAAI).heat(1.5F), ring = FxStyle.ring(0.8F, 0.12F).ramp(SHIRAAI).heat(1.1F).bloom(0.7F).soft(0.2F);
        // 内へ縮む輪と、中心へ吸い込まれる稲妻
        c.draw(6, (d, t, age) -> d.at(o.x, o.y - 0.9, o.z).standOn(RaiBolt.UP).rotX(90).quad(ring.a(0.8F, 0.05F + 0.10F * t), 4.2F * (1 - CoreCurve.out(t)) + 0.5F, 4.2F * (1 - CoreCurve.out(t)) + 0.5F));
        c.draw(4, 9, (d, t, age) -> {
            for (int i = 0; i < 9; i++) {
                Vec3 q = new Vec3(RaiBolt.swing(seed + i * 3), 0.25 + RaiBolt.hash(seed + i * 5), RaiBolt.swing(seed + i * 7)).normalize().scale(1.8 * CoreCurve.out(age / 2.5F));
                RaiBolt.line(d, ray, RaiBolt.kink(o, o.add(q), 6, 0.2, seed + i * 9 + (int) (age / 2)), 0.12F * (1 - t), 0.01F, 0.9F * CoreCurve.smooth((t - 0.35F) / 0.65F), 1);
            }
            d.light(o, 9, AKARI, 1.8F * (1 - t));
        });
        c.after(4, () -> {
            c.draw(6, (d, t, age) -> d.warpRing(o, 2.6F, 0.2F + 0.7F * t, 0.2F, 0.55F * (1 - t)));
            c.emit("smoke_poof").ramp(c.dustRamp(o)).matte().soft(0.8F).at(o.add(0, -0.7, 0)).ring(0.7F, 0.4F).outward().speed(0.10F, 0.24F).lift(0.02F).drag(0.86F).life(16, 28).size(0.5F, 0.9F).rotation(-40, 40).alpha(0.75F, Curve.HOLD_FADE).burst(7);
            FxScreen.shake(0.32F, 7, o, 16);
        });
    }

    /** 相手がいない: 鎖が虚空へ伸び、垂れて砕ける */
    private static void whiff(FxContext c) {
        Entity me = c.entity();
        boolean fp = me != null && FxAnchor.firstPerson(me);
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        int seed = c.raw.seed();
        FxStyle bolt = RaiBolt.paint(SHIRAAI).front(), link = FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.55F).ramp(KUROGANE).heat(0.95F).glow(0).bloom(0.3F).soft(0).front();
        c.draw(13, (d, t, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            Vec3 a = RaiBolt.world(p), b = c.pos;
            float head = CoreCurve.out(age / 3), er = CoreCurve.smooth((t - 0.45F) / 0.55F);
            double sag = -0.9 * CoreCurve.in(t) + 0.3 * (1 - t);
            FxPath path = new FxPath();
            Vec3[] arc = new Vec3[15];
            for (int i = 0; i <= 14; i++) {
                Vec3 q = arch(a, b, sag, i / 14.0 * head);
                path.add(q, 1);
                arc[i] = i == 0 ? q : q.add(RaiBolt.swing(seed + i * 3 + (int) age) * 0.14, RaiBolt.swing(seed + i * 5 + (int) age) * 0.14, RaiBolt.swing(seed + i * 7 + (int) age) * 0.14);
            }
            d.chain(link.erode(er), path, fp ? 0.22F : 0.36F);
            RaiBolt.line(d, bolt.erode(er), arc, fp ? 0.03F : 0.10F, 0.10F, 0, 1);
            d.light(b, 6, AKARI, 1.6F * (1 - t));
        });
        c.after(3, () -> c.emit(FxStyle.spark()).ramp(SHIRAAI).glow(1).bloom(1).at(c.pos).sphere(0.1F).outward().speed(0.1F, 0.35F).gravity(0.025F).drag(0.93F).bounce(0.4F).life(9, 18).size(0.02F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(14));
    }
}
