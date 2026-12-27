package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Ryuusa.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 砂遁・流砂の見た目 */
final class RyuusaFx {
    private static final FxRamp SUNA = SunaNami.SUNA, HANE = FxRamp.stops(0F, 0x3A3A34, 0.35F, 0x8E9A86, 0.6F, 0xD2E2C8, 0.8F, 0xF2FBE8, 1F, 0xFFFFFF), KARADA = FxRamp.stops(0F, 0x15100C, 0.4F, 0x4A3A28, 0.7F, 0x8C7450, 1F, 0xD8C498);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private RyuusaFx() {}

    static void register() {
        FxRegistry.register("saton/ryuusa/hashiru", RyuusaFx::hashiru);
        FxRegistry.registerEntity("saton/ryuusa/suribachi", (JutsuZone z) -> new Suribachi(z));
        FxRegistry.register("saton/ryuusa/kagerou", RyuusaFx::kagerou);
    }

    // ------------------------------------------------------------ 手から的へ走る、うねる筋

    private static void hashiru(FxContext c) {
        Vec3 a = c.pos, b = c.target, f = b.subtract(a).multiply(1, 0, 1);
        double len = Math.max(0.5, f.length());
        Vec3 n = f.scale(1 / len), r = new Vec3(-n.z, 0, n.x);
        float run = c.param(0, 4);
        FxGround g = FxGround.around(c.level, a.add(f.scale(0.5)), (float) (len * 0.5 + 2));
        NkSounds.play(c.level, a, "saton.ryuusa.hajimari", 2.0F, 1);
        FxStyle s = FxStyle.tile("noise").uvA(8, 1).calm(0.7F).ramp(SUNA).glow(0).bloom(0).lit(0.85F).soft(0).edgeSoft(0.3F);
        c.draw(34, (d, t, age) -> {
            float head = CoreCurve.clamp((age + 1) / (run + 1)), gone = CoreCurve.smooth((age - 14) / 18F);
            d.at(a).cloth(s, 6, 40, (u, v, o) -> {
                double q = v * head * len, w = 0.42 * Math.sin(q * 1.5) * Math.min(1, q * 0.6), x = (u - 0.5) * 0.62 * Math.min(1, (1 - v) * 8 + 0.2);
                Vec3 p = n.scale(q).add(r.scale(w + x));
                float hi = Mth.sin(u * Mth.PI) * 0.16F * Math.min(1, (1 - v) * 10);
                o.set((float) p.x, (float) (g.height(a.x + p.x, a.z + p.z) - a.y + 0.02 + hi), (float) p.z);
                o.heat = 0.75F + 2.2F * hi + 0.15F * (u - 0.5F);
                o.erode = Mth.clamp(gone + 0.25F * v * gone, 0, 1);
            });
        });
        c.every((int) run + 1, t -> {
            Vec3 p = a.add(n.scale(len * (t + 0.5) / (run + 1)));
            p = new Vec3(p.x, g.height(p.x, p.z) + 0.1, p.z);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(p).sphere(0.25F).dir(n.add(0, 0.8, 0), 30).speed(0.08F, 0.22F).gravity(0.03F).life(9, 18).size(0.03F, 0.08F).pickFrame().burst(12);
            c.emit("smoke_sand").ramp(SUNA).matte().at(p).sphere(0.2F).dir(n, 40).speed(0.03F, 0.09F).life(10, 18).size(0.3F, 0.6F).alpha(0.6F, Curve.HOLD_FADE).burst(2);
        });
    }

    // ------------------------------------------------------------ すり鉢

    private static final class Suribachi extends BodyFx<JutsuZone> {
        private static final int COLS = 72, ROWS = 20;
        private final Vec3 at = e.position();
        private final FxModel ago = new FxModel("jutsu/arijigoku");
        private final FxStyle suna = FxStyle.tile("noise", "flow").uvA(9, 2).uvB(5, 1).calm(0.62F).ramp(SUNA).solid(true).glow(0).bloom(0).lit(0.95F).soft(0).edgeSoft(0.35F), hada = ago.plain().lit(1).glow(0).bloom(0);
        private final float yaw;
        private FxGround g = FxGround.around(c.level, at, HANKEI + 1.5F);
        private float mawari, mawariO;

        Suribachi(JutsuZone z) {
            super(z);
            Vec3 d = z.owner() == null ? new Vec3(0, 0, 1) : z.owner().position().subtract(at);
            yaw = (float) (Mth.atan2(d.x, d.z) * Mth.RAD_TO_DEG) + 12;
            LoopSound.follow(z, "saton.ryuusa.nagare", 1.7F, () -> !z.ending()).fade(6, 16);
        }

        private Vec3 soko() {
            return at.add(0, takasa(0, age), 0);
        }

        /** 中心から r の所の、砂の面の高さ（はじめの地面から）。底は浅い皿、縁で地面に溶ける */
        private static float takasa(float r, float age) {
            float k = Mth.clamp(r / (HANKEI + 0.2F), 0, 1), dig = CoreCurve.smooth((age - 1) / 12F);
            return (float) (-SOKO * dig * Math.pow(1 - k, 1.15) * (1 - 0.18 * (1 - k) * (1 - k)));
        }

        @Override
        protected void update() {
            mawariO = mawari;
            // 噛む時に一瞬だけ速く回り、終わりへ向けて止まる
            float v = 0.10F * CoreCurve.smooth(age / 10F) * (e.ending() ? Math.max(0, 1 - (age - LIFE) / 16F) : 1);
            for (int k : KAMU) if (age >= k - 3 && age < k + 2) v *= 1.7F;
            mawari += v;
            if (age < 20 && age % 2 == 0 || age % 10 == 0 || e.ending() && age % 3 == 0) g = FxGround.around(c.level, at, HANKEI + 1.5F);
            Vec3 so = soko();
            if (age == 0) {
                FxScreen.shake(0.35F, 14, at, 22);
                c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(0, 0.2, 0)).ring(4.6F, 0.4F).outward().speed(0.03F, 0.12F).drag(0.9F).life(16, 32).size(0.6F, 1.2F).alpha(0.65F, Curve.HOLD_FADE).burst(16);
            }
            if (!e.ending()) {
                // 斜面を滑る砂と小石
                for (int i = 0; i < 7; i++) {
                    float a = c.rand(0, Mth.TWO_PI), r = c.rand(1.6F, 4.7F);
                    Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a)), p = at.add(o.scale(r)).add(0, takasa(r, age) + 0.1, 0);
                    c.emit("sand_grain").ramp(SUNA).matte().heat(1.35F).at(p).sphere(0.15F).dir(new Vec3(-o.z - 0.8 * o.x, -0.42, o.x - 0.8 * o.z), 12).speed(0.10F, 0.22F).life(8, 15).size(0.04F, 0.09F).streak(1.5F).pickFrame().burst(2);
                }
                if (age % 4 == 0) {
                    float a = c.rand(0, Mth.TWO_PI);
                    c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(Mth.cos(a) * 4.4, 0.15, Mth.sin(a) * 4.4)).sphere(0.3F).dir(new Vec3(-Mth.sin(a), 0.1, Mth.cos(a)), 20).speed(0.05F, 0.12F).life(12, 22).size(0.35F, 0.75F).alpha(0.45F, Curve.BELL).burst(1);
                }
            }
            for (int i = 0; i < KAMU.length; i++) {
                boolean last = i == KAMU.length - 1;
                if (age == KAMU[i] - 6) ago.play(last ? "arijigoku/nomu" : "arijigoku/kamu");
                if (age == KAMU[i]) {
                    NkSounds.play(c.level, so, "saton.ryuusa.kamu", last ? 3.4F : 2.6F, last ? 0.86F : 1);
                    FxScreen.shake(last ? 0.5F : 0.3F, 6, so, 18);
                    funsui(so, last ? 1.5F : 1);
                }
            }
            for (int n : NAGE) if (age == n) nage(so);
        }

        /** 噛み合わさった顎の脇から、砂が扇になって噴く */
        private void funsui(Vec3 so, float k) {
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(so.add(0, 0.5, 0)).ring(0.9F, 0.3F).upward(26).speed(0.18F * k, 0.42F * k).gravity(0.036F).life(16, 32).size(0.04F, 0.12F).streak(1.2F).pickFrame().burst(Math.round(44 * k));
            c.emit("smoke_sand").ramp(SUNA).matte().at(so.add(0, 0.4, 0)).ring(1.0F, 0.3F).outward().lift(0.06F).speed(0.05F, 0.14F).drag(0.9F).life(14, 26).size(0.5F * k, 1.0F * k).alpha(0.6F, Curve.HOLD_FADE).burst(7);
            FxStyle maku = FxStyle.tile("flow", "noise").uvA(6, 2).scrollA(0, 0.05F).calm(0.35F).ramp(SUNA).glow(0).bloom(0).lit(0.75F).soft(0.25F).edgeSoft(0.35F);
            c.draw(17, (d, t, age) -> {
                float up = CoreCurve.out(age / 6F), fall = Math.max(0, age - 5);
                d.at(so).lathe(maku, 40, 8, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, yubi = 0.72F + 0.28F * Mth.sin(a * 6 + 1) * Mth.sin(a * 2.5F + 2);
                    o.set(0.9F + (0.6F + 0.9F * v) * v * up * k, v * 2.5F * k * up * yubi - 0.035F * fall * fall * v, 1, 1.35F - 0.35F * v);
                    o.erode = Mth.clamp(0.1F + 0.45F * CoreCurve.smooth((v - 0.6F) / 0.4F) + CoreCurve.smooth((age - 5) / 11F), 0, 1);
                });
            });
        }

        /** 顎で砂をすくって、縁へ浴びせる */
        private void nage(Vec3 so) {
            NkSounds.play(c.level, so, "saton.ryuusa.nage", 1.8F, 1, 0.06F);
            float a0 = c.rand(0, Mth.TWO_PI);
            FxStyle obi = FxStyle.tile("flow", "noise").uvA(1.2F, 2.4F).scrollA(0, -0.08F).calm(0.35F).ramp(SUNA).glow(0).bloom(0).lit(0.75F).soft(0.2F).edgeSoft(0.35F);
            for (int i = 0; i < 3; i++) {
                float a = a0 + i * Mth.TWO_PI / 3;
                Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
                c.draw(15, (d, t, age) -> d.at(so).face(o).cloth(obi, 8, 14, (u, v, p) -> {
                    float x = u * 2 - 1, q = CoreCurve.clamp(age / 7F - 0.5F * (1 - v)), w = 0.25F + 1.0F * q;
                    p.set(x * w, 0.4F + 3.4F * q * (1 - 0.55F * q) - 0.2F * x * x + 0.75F * q * q, 0.4F + 4.0F * q);
                    p.heat = 1.3F - 0.3F * v;
                    p.erode = Mth.clamp(0.1F + 0.6F * CoreCurve.smooth((Math.abs(x) - 0.5F) / 0.5F) + CoreCurve.smooth((age - 5) / 9F), 0, 1);
                }));
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(so.add(0, 0.6, 0)).sphere(0.3F).dir(o.add(0, 1.0, 0), 14).speed(0.26F, 0.46F).gravity(0.034F).life(16, 28).size(0.04F, 0.10F).streak(1.3F).pickFrame().burst(16);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), rot = Mth.lerp(partial, mawariO, mawari), fade = e.fade(partial), umaru = CoreCurve.smooth(fade);
            float open = CoreCurve.out((t + 1) / 9F);
            d.at(at).cloth(suna.scrollB(0, 0), COLS, ROWS, (u, v, o) -> {
                float a = u * Mth.TWO_PI, k = (float) Math.pow(v, 0.85), wob = 1 + 0.045F * Mth.sin(a * 3 + e.seed()) + 0.03F * Mth.sin(a * 7), r = Math.max(0.02F, k * (HANKEI + 0.35F) * wob * open), x = Mth.cos(a) * r, z = Mth.sin(a) * r;
                // 渦の筋: 中心へ巻きこむほど細かい、熊手の畝
                float f = a * 5 + 7.5F * (float) Math.log(0.6 + r) + rot * 5, une = Mth.sin(f), amp = 0.075F * CoreCurve.smooth(r / 1.4F) * CoreCurve.smooth((1 - v) * 6);
                float y = takasa(r / Math.max(0.3F, open), t) * (1 - umaru) + amp * une, ji = (float) (g.height(at.x + x, at.z + z) - at.y);
                // 掘れない地面では、面の上を薄く流れる。縁では地面に溶ける
                y = Math.max(y, ji + 0.05F + amp * 0.6F * une);
                o.set(x, y, z);
                float kage = 0.17F * Mth.cos(a - 2.3F) * CoreCurve.smooth((HANKEI + 0.4F - r) / 1.2F), fukai = 0.20F * (1 - v);
                o.heat = 0.92F + 0.20F * Mth.cos(f) + 0.10F * une - kage - fukai;
                o.erode = Mth.clamp(CoreCurve.smooth((v - 0.86F) / 0.14F) * 0.9F + umaru * 1.05F, 0, 1);
            });
            if (t > KAMU[0] - 8 && fade < 0.7F) ago.draw(d.at(at.add(0, takasa(0, t) - 0.10 - 2.6 * CoreCurve.in(fade / 0.6F), 0)).rotY(yaw + 9 * Mth.sin(t * 0.23F)), 1.15F, hada);
        }
    }

    // ------------------------------------------------------------ 薄羽蜉蝣

    /** すり鉢の底から一匹。羽をひろげ、ふわりと輪を描いて空へ */
    private static void kagerou(FxContext c) {
        float so = (float) -SOKO + 0.35F;
        Vec3 at = c.pos;
        FxStyle hane = FxStyle.sprite("kagerou_hane").ramp(HANE).glow(0.30F).bloom(0.35F).lit(0.8F).soft(0), karada = FxStyle.tile("noise").uvA(1, 8).calm(0.7F).ramp(KARADA).glow(0).bloom(0).lit(1).soft(0).solid(true), hige = FxStyle.strip().ramp(KARADA).glow(0).bloom(0).lit(1);
        NkSounds.play(c.level, at.add(0, -1, 0), "saton.ryuusa.hane", 1.8F, 1);
        FxPath p = new FxPath();
        float a0 = c.rand(0, 6);
        int tobu = 15, life = 96;
        java.util.function.Function<Float, Vec3> michi = age -> {
            float q = Math.max(0, age - tobu), w = a0 + q * 0.085F, r = Math.min(2.6F, q * 0.075F);
            return at.add(Mth.cos(w) * r, so * (1 - CoreCurve.smooth(q / 26F)) + 0.05F * q + 0.10F * Mth.sin(q * 0.55F) + 0.2F, Mth.sin(w) * r);
        };
        c.draw(life, (d, t, age) -> {
            Vec3 o = michi.apply(age), f = michi.apply(age + 0.8F).subtract(o);
            f = age < tobu ? new Vec3(Mth.cos(a0), 0.1, Mth.sin(a0)) : f.multiply(1, 0.6, 1).normalize();
            float open = CoreCurve.back((age - 3) / 9F), uta = age < tobu ? 6 * Mth.sin(age * 0.8F) * open : 38 * Mth.sin((age - tobu) * 1.25F), er = CoreCurve.smooth((age - life + 20) / 20F), born = CoreCurve.smooth(age / 5F), k = 1.25F * born;
            d.at(o).face(f).scale(k);
            // 細長い腹・胸・頭
            d.lathe(karada.erode(er), 8, 2, (u, v, q) -> q.set(0.001F, 0, 0, 0));
            d.push().rotX(-90 + 9).lathe(karada.erode(er), 9, 14, (u, v, q) -> {
                float z = 0.34F - v * 1.02F, w = v < 0.10F ? 0.055F * Mth.sin(v * 10 * Mth.HALF_PI) + 0.012F : v < 0.34F ? 0.075F : 0.040F * (1 - 0.45F * (v - 0.34F)) * (1 + 0.10F * Mth.sin(v * 60));
                q.set(w, -z, 1, 0.55F + 0.35F * Mth.sin(v * 55));
            }).pop();
            for (int s = 0; s < 2; s++) for (int i = 0; i < 2; i++) {
                // 前羽と後ろ羽。止まっている間は屋根の形にたたむ
                float up = (uta + (i == 1 ? 0.6F * uta : 0)) + 14 - 46 * (1 - Math.min(1, open)), sweep = (i == 0 ? -8 : 16) + 58 * (1 - Math.min(1, open));
                float l = i == 0 ? 0.62F : 0.54F, w = i == 0 ? 0.155F : 0.14F;
                d.push().move(0, 0.05, i == 0 ? 0.10 : -0.03).rotY(s == 0 ? 0 : 180).rotY(s == 0 ? sweep : -sweep).rotZ(up).move(l, 0, 0).rotX(-90).quad(hane.erode(er).heat(0.95F + 0.35F * Mth.sin(age * 0.9F + i)), l, w).pop();
            }
            Vec3 r = new Vec3(-f.z, 0, f.x).normalize();
            for (int s = -1; s <= 1; s += 2) {
                p.clear();
                for (int i = 0; i <= 3; i++) {
                    Vec3 q = o.add(f.scale(k * (0.33 + 0.075 * i))).add(r.scale(s * k * (0.03 + 0.030 * i))).add(0, k * (0.03 + 0.05 * i - 0.008 * i * i), 0);
                    p.add(q.x, q.y, q.z, k * (i == 3 ? 0.020F : 0.009F), 1 - er);
                }
                d.ribbon(hige, p);
            }
        });
        // 羽の光が、通った跡に少しだけ残る
        c.every(life - 14, t -> {
            if (t < tobu || t % 2 != 0) return;
            c.emit("sand_grain").ramp(HANE).glow(0.6F).at(michi.apply((float) t)).sphere(0.25F).upward(180).speed(0, 0.012F).gravity(0.0015F).life(16, 30).size(0.015F, 0.035F).alpha(Curve.BELL).pickFrame().burst(1);
        });
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(at.add(0, so - 0.1, 0)).ring(0.3F, 0.1F).upward(30).speed(0.03F, 0.09F).gravity(0.02F).life(10, 18).size(0.03F, 0.06F).pickFrame().burst(14);
    }
}
