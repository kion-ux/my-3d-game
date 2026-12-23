package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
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
 * 火遁・不知火の見た目。
 * 題: 海に並ぶ怪火「不知火」。一つの親火が横一列の青い灯に分かれ、手前から順に大きな和蝋燭の炎になる。
 * 流れ: 0t 掌の親火 → 2〜11t 青い種火が奥へ点り、足元に焼き印と波紋 → 11t から3tごとに種火が沈み、青い根から朱の火柱が噴く → 先が千切れて火の粉の螺旋 → 焼き印だけが残る。
 * 見せ場: 手前は散る火の粉、中ほどは盛りの火柱、奥はまだ青い灯。三つの姿が一列に並ぶ1枚。
 */
final class ShiranuiFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 種火: 夜の海の藍 → 瑠璃 → 浅葱 → 白 */
    private static final FxRamp SEED = FxRamp.stops(0F, 0x070B2E, 0.22F, 0x18289A, 0.46F, 0x2A6CF0, 0.70F, 0x6CCBFF, 0.88F, 0xCDF4FF, 1F, 0xFFFFFF);
    /** 火柱: 葡萄色 → 茜 → 朱 → 山吹 → 白 */
    private static final FxRamp FLAME = FxRamp.stops(0F, 0x1A0412, 0.15F, 0x5E0A22, 0.33F, 0xC01E1A, 0.52F, 0xF2561A, 0.70F, 0xFF9C2C, 0.86F, 0xFFD96E, 1F, 0xFFFBDC);
    private static final int FIRST = 11, BEAT = 3;

    private ShiranuiFx() {}

    static void register() {
        FxRegistry.register("katon/shiranui/omen", ShiranuiFx::omen);
        FxRegistry.register("katon/shiranui/pillar", ShiranuiFx::pillar);
    }

    private static FxStyle brand(FxRamp ramp) {
        return FxStyle.sprite("shiranui_mon").ramp(ramp).glow(1).bloom(0.7F);
    }

    private static float size(int i, int n) {
        return i == n - 1 ? 1.45F : 0.62F + 0.05F * i;
    }

    // ------------------------------------------------------------ 親火と、奥へ点っていく種火

    private static void omen(FxContext c) {
        Entity e = c.entity();
        int n = c.raw.params().length / 3;
        Vec3[] at = new Vec3[n];
        for (int i = 0; i < n; i++) at[i] = c.pos.add(c.param(i * 3, 0), c.param(i * 3 + 1, 0), c.param(i * 3 + 2, 0));
        boolean fp = e != null && FxAnchor.firstPerson(e);
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        FxStyle body = Homura.fire(SEED, 2, 0.8F, 0.06F).heat(1.05F), core = Homura.fire(SEED, 2, 0.6F, 0.08F).heat(1.6F), halo = FxStyle.glow().ramp(SEED).heat(0.62F).bloom(0.4F).soft(0.4F);
        // 掌に親火。ふくらんで、地を走る火になって離れる
        FxStyle bodyF = body.copy().front().soft(0), coreF = core.copy().front().soft(0), haloF = halo.copy().front().soft(0);
        c.draw(9, (d, t, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            float s = (fp ? 0.26F : 1F) * CoreCurve.back(age / 3F) * (1 - CoreCurve.smooth((age - 4) / 5F));
            Vec3 q = p.pos().add(0, fp ? 0.05 : 0.10, 0);
            o.billboard(haloF.alpha(0.55F), q.add(0, 0.2 * s, 0), s * 0.75F, 0);
            Homura.body(o.at(q), bodyF.erode(0.05F), 12, 7, 0.17F * s, 0.80F * s, age * 1.4F, 0, 0.4F, 1.05F, 0.55F, 0.4F);
            Homura.body(o.at(q), coreF, 10, 5, 0.09F * s, 0.42F * s, age * 1.6F, 1, 0.3F, 1.1F, 0.8F, 0.2F);
            o.light(q, fp ? 2 : 5, 0x4A90FF, 1.6F * s);
        });
        if (n == 0) return;
        // 地を滑る青い火の筋
        FxStyle run = FxStyle.strip().ramp(SEED).heat(1.0F).bloom(0.6F).soft(0.1F).bias(0.1F);
        Vec3 start = c.pos.add(c.dir.scale(0.7));
        c.draw(1, 14, (d, t, age) -> {
            float head = age / 10F * n, tail = head - 3.2F;
            FxPath path = new FxPath();
            for (int j = 0; j <= 18; j++) {
                float q = Mth.clamp(tail + (head - tail) * j / 18F, 0, n);
                int i = Math.min(n - 1, (int) q);
                Vec3 a = i == 0 ? start : at[i - 1], b = at[i], v = a.lerp(b, q - i);
                path.add(v.x + Mth.sin(q * 3.1F + age) * 0.10F, v.y + 0.10, v.z + Mth.cos(q * 2.7F) * 0.10F, 0.11F * j / 18F * Math.min(1, (n + 0.4F - head) + 1), 1);
            }
            if (tail < n) d.ribbon(run, path);
        });
        FxStyle ripple = FxStyle.ring(0.86F, 0.07F).ramp(SEED).heat(0.62F).bloom(0.2F);
        FxStyle ball = FxStyle.disc().ramp(SEED).heat(1.5F).glow(0.5F).bloom(0.9F).soft(0);
        for (int i = 0; i < n; i++) {
            int k = i;
            float s = size(i, n), z = i * 1.7F;
            int born = 2 + i, live = FIRST + BEAT * i - born;
            Vec3 g = at[i];
            FxStyle mark = brand(SEED), hot = brand(Homura.SPARKS);
            FxStyle b = body.copy(), q = core.copy(), h = halo.copy(), rp = ripple.copy(), bl = ball.copy();
            c.draw(born, live + 1, (d, t, age) -> {
                if (e != null && !e.isAlive()) return;
                // 点る: ぽっと行き過ぎてから落ち着く。噴く前の4tは縮んで地へ沈む
                float left = live - age, sink = CoreCurve.in(1 - Mth.clamp(left / 4F, 0, 1)), on = CoreCurve.back(age / 4F), r = (0.70F + 0.45F * s) * on * (1 - 0.55F * sink);
                float y = (0.55F + 0.10F * Mth.sin(age * 0.33F + z)) * (1 - sink);
                Vec3 f = g.add(0, y, 0);
                float w = 1.25F * s * CoreCurve.out(age / 5F);
                d.decal(mark.heat(0.62F + 0.10F * Mth.sin(age * 0.5F)).alpha(0.9F * (1 - sink)), g, w, -age * 1.4F, 1.4F);
                if (sink > 0.01F) d.decal(hot.heat(0.7F + 0.6F * sink).alpha(sink), g, w * (1 + 0.12F * sink), -age * 1.4F, 1.4F);
                // 水面のような波紋が足元へ広がる
                for (int j = 0; j < 2; j++) {
                    float m = Mth.frac(age / 16F + j * 0.5F);
                    d.decal(rp.alpha((1 - m) * 0.55F * on), g, w * (0.7F + 1.25F * m), 0, 1.4F);
                }
                d.billboard(h.alpha(0.42F * on), f.add(0, 0.16 * r, 0), 0.80F * r, 0);
                Homura.body(d.at(f.add(0, -0.10 * r, 0)), b.erode(0.04F), 12, 8, 0.23F * r, 1.10F * r, age * 1.1F, z, 0.4F, 1.1F, 0.5F, 0.5F);
                Homura.body(d.at(f.add(0, -0.04 * r, 0)), q, 10, 5, 0.12F * r, 0.55F * r, age * 1.3F, z + 1, 0.3F, 1.15F, 0.7F, 0.2F);
                d.billboard(bl, f.add(0, 0.10 * r, 0), 0.085F * r, 0);
                if (k % 2 == 0 || k == n - 1) d.light(f, 4.5F, 0x3C86FF, 1.3F * on);
            });
            c.emit("fire_wisp").ramp(SEED).glow(0.3F).bloom(0.4F).at(g.add(0, 0.5, 0)).ring(0.25F, 0.3F).upward(20).speed(0.02F, 0.06F).life(10, 18).size(0.05F, 0.11F).after(born + 1).burst(2);
        }
    }

    // ------------------------------------------------------------ 火柱

    private static void pillar(FxContext c) {
        float s = c.scale, z = c.rand(0, 6);
        boolean last = c.param(1, 0) > 0.5F, wet = c.param(2, 0) > 0.5F;
        Vec3 g = c.pos;
        float h = (last ? 6.8F : 6.0F) * s, r = 0.60F * s;
        int life = last ? 40 : 23, hold = last ? 17 : 8;
        FxStyle outer = Homura.fire(FLAME, 3, 1.5F, 0.085F).heat(0.94F), mid = Homura.fire(FLAME, 3, 1.2F, 0.11F).heat(1.25F), core = Homura.fire(FLAME, 2, 0.9F, 0.13F).heat(1.75F).bloom(0.7F);
        FxStyle root = Homura.fire(SEED, 4, 0.7F, 0.07F).heat(1.05F).edge(0, 0.34F).bloom(0.5F), tongue = Homura.fire(FLAME, 1.4F, 0.5F, 0.05F).calm(0.62F).edge(0.05F, 0);
        FxStyle flash = FxStyle.glow().ramp(SEED).heat(1.1F).bloom(0.7F).soft(0);
        FxStyle rope = Homura.fire(FLAME, 0.8F, 1.6F, 0.10F).heat(1.45F).edge(0.30F, 0.12F);
        c.draw(life, (d, t, age) -> {
            // 2tで噴き上がって行き過ぎ、揺れながら保ち、足元から離れて千切れる
            float up = age < 2.4F ? 0.35F + 0.80F * CoreCurve.out(age / 2.4F) : 1 + 0.15F * (float) Math.exp(-(age - 2.4F) * 0.45F) * Mth.cos((age - 2.4F) * 0.9F);
            float off = CoreCurve.smooth((age - hold) / (life - hold)), foot = h * 0.72F * off * off, hh = h * up * (1 + 0.12F * off) - foot, rr = r * (age < 2 ? 0.70F + 0.35F * age / 2 : 1.05F) * (1 - 0.62F * off);
            float er = 0.90F * CoreCurve.smooth((off - 0.18F) / 0.82F);
            FxDraw o = d.at(g.add(0, foot - 0.05, 0));
            Homura.body(o, core.erode(er), 12, 9, rr * 0.42F, hh * 0.66F, age, z + 2, 0.6F, 1.1F, 0.72F, 0.35F);
            Homura.body(o, mid.erode(0.10F + 0.90F * er), 16, 11, rr * 0.72F, hh * 0.84F, age, z + 1, -0.7F, 1.12F, 0.66F, 0.55F);
            Homura.body(o, outer.erode(0.30F + 0.70F * er), 18, 13, rr, hh, age, z, 0.9F, 1.15F, 0.52F, 0.60F);
            Homura.curls(d.at(g.add(0, foot, 0)), tongue.heat(1.05F), last ? 9 : 5, rr, hh, age + z * 4, 0.055F, (last ? 1.7F : 1.25F) * s * Math.min(1, up), er);
            // 巻き上がる二筋の炎
            for (int k = 0; k < 2; k++) {
                float a0 = k * Mth.PI + z + age * 0.52F;
                d.at(g.add(0, foot, 0)).cloth(rope.erode(er), 2, 14, (u, v, n) -> {
                    float an = a0 + v * 5.4F, w = rr * (0.55F + 0.75F * Homura.candle(v)), y = hh * (0.90F * v + (u - 0.5F) * 0.085F);
                    n.set(Mth.sin(an) * w, y, Mth.cos(an) * w);
                    n.heat = 1.1F - 0.45F * v;
                });
            }
            // 青い根。種火がまだそこで燃えている
            float blue = 1 - CoreCurve.smooth((age - hold * 0.8F) / 9F);
            if (blue > 0) d.at(g).lathe(root.erode(1 - blue), 18, 5, (u, v, m) -> {
                float lick = 0.75F + 0.5F * Mth.sin(u * 5 * Mth.TWO_PI + age * 0.8F) * v;
                m.set(rr * (1.55F - 0.55F * v) * (0.9F + 0.15F * CoreCurve.out(age / 3)), h * 0.24F * v * lick, 1, 1.2F - 0.45F * v);
            });
            if (age < 3) d.billboard(flash.alpha(1 - age / 3F), g.add(0, 0.5 * s, 0), (1.5F + 0.4F * age) * s, 0);
            d.light(g.add(0, h * 0.35, 0), 5 + 4.5F * s, age < 2 ? 0x8FB4FF : 0xFF7A30, (age < 2 ? 2.8F : 2.0F) * (1 - off) * (0.9F + 0.1F * Mth.sin(age * 2.1F)));
            d.warpHeat(g.add(0, h * 0.6, 0), 1.2F * s, 0.30F * (1 - off));
        });
        // 焼き印: 噴いた瞬間に白熱し、冷えて炭の跡になる
        FxStyle hot = brand(Homura.SPARKS), black = FxStyle.sprite("shiranui_mon").ramp(Homura.SOOT).heat(0.45F).glow(0).bloom(0).lit(0.6F);
        if (!wet) {
            c.decal(FxStyle.glow().ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.75F), g, 1.6F * s, 0, 300);
            c.decal(black, g, 1.32F * s, 0, 300);
        }
        c.draw(56, (d, t, age) -> d.decal(hot.heat(1.35F - 1.05F * CoreCurve.out(t)).alpha(1 - 0.3F * t).erode(CoreCurve.smooth((t - 0.45F) / 0.55F)), g, 1.32F * s, 0, 1.4F));
        // 衝撃の低い輪と土煙
        FxGround ground = c.ground(4 * s);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(8, 1).uvB(6, 1).scrollA(0, -0.02F).ramp(wet ? FxRamp.SMOKE : c.dustRamp(g)).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
        c.draw(13, (d, t, age) -> {
            float k = s * (0.8F + 2.0F * CoreCurve.out(t));
            d.groundRing(dust.erode(0.20F + 0.80F * t).alpha(0.8F), g, k * 0.65F, k * 1.05F, 0.42F * s * (1 - t) + 0.05F, ground);
        });
        if (wet) c.emit("smoke_steam").ramp(FxRamp.SMOKE).matte().soft(0.5F).at(g).ring(0.8F * s, 0.5F).upward(30).speed(0.08F, 0.2F).drag(0.92F).life(20, 34).size(0.4F, 0.8F).sizeCurve(Curve.of(0, 0.4F, 1, 1.4F)).alpha(0.7F, Curve.PUFF).burst(6);
        else c.debris(g.add(0, 0.2, 0), UP, 0.6F, 0.30F * s, last ? 14 : 5, 0.18F);
        // 三段目: 渦を巻いて昇る火の粉
        FxStyle streak = FxStyle.strip().ramp(Homura.SPARKS).heat(0.95F).bloom(0.5F).soft(0);
        c.emit(FxStyle.glow()).ramp(Homura.SPARKS).glow(1).heat(1.2F).bloom(0.8F).at(g.add(0, 0.4, 0)).ring(0.85F * s, 0.5F).orbit(UP, 15).lift(0.20F * s + 0.06F).speed(0.0F, 0.02F).drag(0.985F).life(24, 40).size(0.035F, 0.065F).sizeCurve(Curve.SHRINK).trail(streak, 0.026F, 6).after(3).burst(last ? 16 : 7);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(g.add(0, 0.2, 0)).ring(0.4F * s, 0.4F).upward(24).speed(0.4F * s, 0.95F * s).gravity(0.035F).drag(0.96F).bounce(0.3F).life(14, 28).size(0.03F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(last ? 22 : 8);
        // 千切れた先は黒く冷えて流れる
        c.emit("smoke_billow").ramp(FxRamp.stops(0F, 0x0E0809, 0.35F, 0x2A1B1B, 0.6F, 0x5A4038, 0.8F, 0xA0502E, 1F, 0xFF9A48)).glow(0.05F).bloom(0.1F).lit(0.8F).soft(0.7F).at(g.add(0, h * 0.86, 0)).sphere(0.3F * s).upward(30).speed(0.04F, 0.10F).drag(0.94F).gravity(-0.002F)
            .life(26, 42).size(0.42F * s, 0.70F * s).sizeCurve(Curve.of(0, 0.4F, 0.3F, 0.9F, 1, 1.4F)).heat(Curve.of(0, 1.3F, 0.25F, 0.85F, 1, 0.6F)).erode(Curve.of(0, 0.05F, 0.5F, 0.1F, 1, 1)).alpha(0.8F, Curve.HOLD_FADE).rotation(-40, 40).after(hold + 2).burst(last ? 4 : 1);
        FxScreen.shake(last ? 0.5F : 0.12F + 0.05F * s, last ? 14 : 5, g, last ? 26 : 12);
        if (last) {
            c.draw(9, (d, t, age) -> d.warpRing(g.add(0, 1.6, 0), 7, t, 0.2F, 1.2F * (1 - t)));
            FxScreen.flash(0xFFB070, 0.12F * FxScreen.near(g, 30), 4);
            // 最後の火柱から、また小さな青い灯がこぼれて海へ帰るように漂う
            c.emit("fire_onibi").ramp(SEED).glow(0.35F).bloom(0.6F).at(g.add(0, h * 0.4, 0)).ring(1.2F, 0.6F).outward().speed(0.03F, 0.09F).lift(0.02F).turbulence(0.006F, 0.4F).drag(0.98F).life(50, 80).size(0.13F, 0.24F).sizeCurve(Curve.of(0, 0.2F, 0.15F, 1, 0.7F, 0.9F, 1, 0)).rotation(0, 0).playSpeed().randomStart().after(26).burst(7);
        }
    }
}
