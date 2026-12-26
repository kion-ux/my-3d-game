package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Sarekidan.*;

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
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 砂遁・砂礫弾の見た目 */
final class SarekidanFx {
    /** 那智黒と白の、磨いた石 */
    private static final FxRamp KURO = FxRamp.stops(0F, 0x07080C, 0.35F, 0x1A1D26, 0.62F, 0x3C4452, 0.82F, 0x9AA8B8, 1F, 0xFFFFFF), SHIRO = FxRamp.stops(0F, 0x7A6E62, 0.35F, 0xC4B8A4, 0.62F, 0xEEE6D6, 0.82F, 0xFFFBF2, 1F, 0xFFFFFF);
    private static final FxRamp SUNA = SunaNami.SUNA;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private SarekidanFx() {}

    static void register() {
        FxRegistry.register("saton/sarekidan/suji", SarekidanFx::hiku);
        FxRegistry.register("saton/sarekidan/hajiku", SarekidanFx::hajiku);
        FxRegistry.register("saton/sarekidan/ataru", SarekidanFx::ataru);
        FxRegistry.registerEntity("saton/sarekidan/tsubute", (JutsuProjectile e) -> new Tsubute(e));
    }

    private static FxStyle hada(int i) {
        return FxStyle.tile("noise").uvA(1, 1).calm(0.96F).ramp(i % 2 == 0 ? KURO : SHIRO).glow(0).bloom(0).lit(0.75F).soft(0).solid(true).erode(0);
    }

    /** 平たく磨かれた石。上に空の映り込みがひとつ */
    private static void ishi(FxDraw d, FxStyle s, float size) {
        d.lathe(s, 16, 9, (u, v, o) -> {
            float a = (v - 0.5F) * Mth.PI, b = u * Mth.TWO_PI, x = Mth.cos(a), y = Mth.sin(a), shine = Math.max(0, x * Mth.cos(b - 0.9F) * 0.55F + y * 0.80F);
            o.set(Math.max(0.003F, x * size), y * size * 0.62F, 1, 0.42F + 0.34F * y + 0.85F * (float) Math.pow(shine, 14));
        });
    }

    // ------------------------------------------------------------ 五本の筋

    private static void hiku(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), base = c.pos;
        double len = c.param(0, 4);
        int n = Math.round(c.param(1, 7));
        FxGround g = FxGround.around(c.level, base.add(f.scale(2.4)), 5);
        NkSounds.play(c.level, base.add(f), "saton.sarekidan.hiku", 1.6F, 1);
        FxStyle une = FxStyle.tile("noise").uvA(7, 1).calm(0.62F).ramp(SUNA).glow(0).bloom(0).lit(0.95F).soft(0).edgeSoft(0.45F);
        c.draw(HIKU, 150, (d, t, age) -> {
            float gone = CoreCurve.smooth((age - 112) / 38F);
            for (int k = 0; k < 5; k++) {
                float run = CoreCurve.out((age - 0.35F * k) / 5F);
                if (run <= 0.02F) continue;
                int line = k;
                d.at(base).cloth(une, 10, 26, (a, v, o) -> {
                    // 断面は、一本の溝と、両わきへ押し分けられた低い畝
                    float x = a * 2 - 1, ax = Math.abs(x), hashi = Math.min(1, Math.min(v * 9, (1 - v) * 14)), w = 0.25F * (0.55F + 0.45F * hashi), y = 0.055F * hashi * (float) Math.exp(-14 * (ax - 0.52F) * (ax - 0.52F));
                    Vec3 p = suji(f, line, v * run, len), q = suji(f, line, v * run + 0.03, len).subtract(p).normalize();
                    double px = p.x - q.z * x * w, pz = p.z + q.x * x * w;
                    o.set((float) px, (float) (g.height(base.x + px, base.z + pz) - base.y + 0.015 + y), (float) pz);
                    // 溝の底は湿って暗く、左の光を受ける畝だけが明るい
                    o.heat = 0.40F + 5.2F * y + 0.14F * (x > 0 ? -1 : 1) * CoreCurve.smooth((ax - 0.25F) / 0.3F);
                    o.erode = Mth.clamp(gone * 1.2F + CoreCurve.smooth((ax - 0.62F) / 0.38F) * 0.95F + 0.4F * (1 - hashi), 0, 1);
                });
            }
        });
        // 歯の先に立つ砂
        c.every(HIKU + 6, t -> {
            if (t < HIKU) return;
            float run = CoreCurve.out((t - HIKU + 0.5F) / 5F);
            for (int k = 0; k < 5; k++) {
                Vec3 p = base.add(suji(f, k, run, len));
                p = new Vec3(p.x, g.height(p.x, p.z) + 0.06, p.z);
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(p).sphere(0.08F).dir(f.add(0, 0.9, 0), 28).speed(0.06F, 0.18F).gravity(0.024F).life(7, 14).size(0.025F, 0.06F).pickFrame().burst(5);
                if (t % 2 == 0) c.emit("smoke_sand").ramp(SUNA).matte().at(p).sphere(0.1F).dir(f, 40).speed(0.02F, 0.06F).life(8, 14).size(0.16F, 0.32F).alpha(0.5F, Curve.BELL).burst(1);
            }
        });
        // 筋の先から、礫が回りながら跳ね上がる
        for (int i = 0; i < n; i++) {
            int k = i, at = at(i, n);
            float size = i == n - 1 ? 0.36F : 0.24F;
            Vec3 p = base.add(suji(f, suji(i), 1, len)), foot = new Vec3(p.x, g.height(p.x, p.z), p.z);
            FxStyle s = hada(i);
            c.draw(at, TAME + 1, (d, t, age) -> {
                if (age > TAME + 0.4F) return;
                float up = CoreCurve.back(age / TAME);
                ishi(d.at(foot.add(0, 1.05 * up - 0.1 * (1 - up), 0)).rotY(80 * k + 40 * age).rotX(95 * age), s, size);
            });
            c.after(at, () -> {
                NkSounds.play(c.level, foot, "saton.sarekidan.haneru", 1.1F, 0.92F + 0.04F * k);
                c.emit("sand_burst").ramp(SUNA).matte().heat(1.3F).at(foot.add(0, 0.25, 0)).upward(6).speed(0.02F, 0.05F).life(6, 9).size(0.42F, 0.55F).burst(1);
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(foot).ring(0.12F, 0.05F).upward(22).speed(0.08F, 0.2F).gravity(0.028F).life(8, 16).size(0.03F, 0.07F).pickFrame().burst(9);
            });
        }
    }

    /** 飛び出す瞬間。石のあった所に、平たい砂の輪がひとつ */
    private static void hajiku(FxContext c) {
        Vec3 f = c.dir.normalize();
        NkSounds.play(c.level, c.pos, "saton.sarekidan.tobu", 1.0F, 1.1F - 0.18F * (c.scale - 1), 0.05F);
        FxStyle wa = FxStyle.tile("flow", "noise").uvA(5, 1).ramp(SUNA).heat(1.3F).glow(0).bloom(0).lit(0.8F).edge(0, 0.4F);
        c.draw(7, (d, t, age) -> {
            float q = (0.14F + 0.55F * CoreCurve.out(t)) * c.scale;
            d.at(c.pos.subtract(f.scale(0.1 + 0.3 * t))).standOn(f).ring(wa.erode(0.1F + 0.9F * t), q * 0.55F, q);
        });
    }

    // ------------------------------------------------------------ 飛ぶ礫

    private static final class Tsubute extends BodyFx<JutsuProjectile> {
        private static final int KEEP = 7;
        private final int i = Math.round(e.fxParam());
        private final FxStyle s = hada(i), o = FxStyle.strip().ramp(SUNA).heat(1.25F).glow(0).bloom(0).lit(0.6F).edge(0.02F, 0.3F).soft(0);
        private final Vec3[] past = new Vec3[KEEP];
        private final FxPath path = new FxPath();
        private int count;

        Tsubute(JutsuProjectile e) {
            super(e);
        }

        @Override
        protected void update() {
            System.arraycopy(past, 0, past, 1, KEEP - 1);
            past[0] = e.position();
            count = Math.min(KEEP, count + 1);
            if (age > 0) c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(e.position()).sphere(e.fxScale() * 0.5F).speed(0, 0.03F).inherit(e.velocity().scale(0.15)).gravity(0.01F).life(8, 16).size(0.02F, 0.05F).pickFrame().burst(2);
        }

        @Override
        public void render(FxDraw d, float partial) {
            Vec3 at = e.at(partial), v = e.velocity();
            float z = e.fxScale();
            Vec3 f = v.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : v.normalize(), r = new Vec3(-f.z, 0, f.x).normalize();
            // 尾も熊手の三本筋
            for (int k = -1; k <= 1; k++) {
                path.clear();
                for (int j = count - 1; j >= 0; j--) {
                    Vec3 p = (j == 0 ? at.subtract(f.scale(z * 0.4)) : past[j]).add(r.scale(k * z * (0.55 + 0.12 * j))).add(0, -0.10 * z * Math.abs(k), 0);
                    path.add(p.x, p.y, p.z, z * (k == 0 ? 0.20F : 0.13F) * (1 - j / (float) KEEP), 1);
                }
                if (path.size() > 1) d.ribbon(o.alpha(k == 0 ? 0.95F : 0.75F), path);
            }
            ishi(d.at(at).face(f).rotZ(16 * (i % 3 - 1)).rotY((age + partial) * 63), s, z);
        }
    }

    // ------------------------------------------------------------ 当たる

    /** 砂が五つの歯に裂けて噴き、石は跳ね返って転がる */
    private static void ataru(FxContext c) {
        float s = c.scale / 0.24F;
        int seed = c.raw.seed(), i = Math.round(c.param(0, 0));
        Vec3 f = c.dir.lengthSqr() < 1e-6 ? UP.scale(-1) : c.dir.normalize(), back = f.scale(-1);
        NkSounds.play(c.level, c.pos, "saton.sarekidan.ataru", 1.3F, 1.08F - 0.10F * s, 0.05F);
        FxStyle ha = FxStyle.tile("flow", "noise").uvA(1, 1.6F).calm(0.5F).ramp(SUNA).glow(0).bloom(0).lit(0.7F).soft(0);
        float turn = c.rand(0, 360);
        c.draw(10, (d, t, age) -> {
            float open = CoreCurve.out(age / 2.6F), er = CoreCurve.smooth((age - 2.5F) / 7F);
            d.at(c.pos).standOn(back).rotY(turn);
            for (int k = 0; k < 5; k++) {
                float l = (0.62F + 0.34F * SunaNami.hash(seed + k)) * s * open;
                d.push().rotY(72 * k + 18 * SunaNami.hash(seed + k + 9)).move(0, 0, 0.08F).petal(ha.heat(1.25F - 0.3F * t).erode(er), l, l * 0.24F, 38 - 16 * t, -24, 0.3F, 0.5F, er).pop();
            }
        });
        c.emit("smoke_sand").ramp(SUNA).matte().at(c.pos).sphere(0.12F).dir(back, 60).speed(0.03F, 0.12F).drag(0.86F).life(12, 24).size(0.35F * s, 0.75F * s).sizeCurve(Curve.POP).alpha(0.75F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.4F, 0.1F, 1, 1)).burst(4);
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(c.pos).sphere(0.1F).dir(back, 60).speed(0.10F, 0.32F).gravity(0.03F).life(10, 22).size(0.03F, 0.08F).streak(1.2F).pickFrame().burst(Math.round(14 * s));
        if (s > 1.2F) FxScreen.shake(0.2F, 5, c.pos, 12);
        // 磨かれた石は割れない。跳ねて、転がって、砂に沈む
        FxGround g = c.ground(3);
        FxStyle hada = hada(i);
        double[] q = {c.pos.x, c.pos.y, c.pos.z, back.x * 0.09 + c.rand(-0.06F, 0.06F), 0.22, back.z * 0.09 + c.rand(-0.06F, 0.06F)}, was = q.clone();
        c.every(46, age -> {
            System.arraycopy(q, 0, was, 0, 3);
            for (int k = 0; k < 3; k++) q[k] += q[3 + k];
            q[4] -= 0.04;
            double floor = g.height(q[0], q[2]) + c.scale * 0.5;
            if (q[1] < floor) {
                q[1] = floor;
                q[4] = q[4] < -0.1 ? -q[4] * 0.4 : 0;
                q[3] *= 0.78;
                q[5] *= 0.78;
            }
        });
        c.draw(46, (d, t, age) -> {
            float p = d.partial(), sink = CoreCurve.smooth((age - 34) / 12F);
            ishi(d.at(Mth.lerp(p, was[0], q[0]), Mth.lerp(p, was[1], q[1]) - sink * c.scale * 1.4, Mth.lerp(p, was[2], q[2])).rotY(turn + 50 * CoreCurve.out(age / 14F)).rotX(260 * (1 - CoreCurve.out(age / 16F))), hada, c.scale);
        });
    }
}
