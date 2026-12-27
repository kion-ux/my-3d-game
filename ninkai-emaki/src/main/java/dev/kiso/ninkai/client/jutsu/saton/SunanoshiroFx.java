package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Sunanoshiro.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 砂遁・砂の小城の見た目。兵は一人ずつ、行き先と役目を持って歩く小さな役者。時刻は Sunanoshiro（サーバー）と同じ数を読む */
final class SunanoshiroFx {
    private static final FxRamp SUNA = FxRamp.stops(0F, 0x4A3520, 0.35F, 0xA88450, 0.7F, 0xE4C890, 1F, 0xFFF6DE), AWA = FxRamp.stops(0F, 0xCDB283, 0.5F, 0xF4E4BE, 1F, 0xFFFFFF);
    private static final FxRamp NAWA = FxRamp.stops(0F, 0x3A2412, 0.5F, 0x8A6236, 1F, 0xD8B47A);
    /** 兵の背丈（ブロック）を模型の 16px あたりに直した大きさ */
    /** 城の大きさ。術者の目の前で、向こうの敵を隠さない高さ */
    private static final float SEI = 0.30F, OOKISA = 0.80F;
    private static final List<Shiro> IMA = new ArrayList<>();

    private SunanoshiroFx() {}

    static void register() {
        FxRegistry.register("saton/sunanoshiro/oke", SunanoshiroFx::oke);
        FxRegistry.registerEntity("saton/sunanoshiro/shiro", (JutsuZone z) -> new Shiro(z));
        FxRegistry.register("saton/sunanoshiro/yumi", c -> ate(c, s -> s.yumi(c, (LivingEntity) c.entity())));
        FxRegistry.register("saton/sunanoshiro/totsugeki", c -> ate(c, s -> s.totsugeki(c, (LivingEntity) c.entity())));
        FxRegistry.register("saton/sunanoshiro/nawa", c -> ate(c, s -> s.nawa(c, (LivingEntity) c.entity())));
        FxRegistry.register("saton/sunanoshiro/tataku", c -> ate(c, s -> s.tataku(c)));
    }

    private static void ate(FxContext c, Consumer<Shiro> f) {
        IMA.removeIf(s -> s.moto().isRemoved());
        int id = Math.round(c.param(0, -1));
        for (Shiro s : IMA) {
            if (s.moto().getId() != id) continue;
            if (c.entity() instanceof LivingEntity || c.entity() == null) f.accept(s);
            return;
        }
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    // ------------------------------------------------------------ 桶を伏せる

    private static void oke(FxContext c) {
        Vec3 at = c.pos;
        NkSounds.play(c.level, at.add(0, 0.5, 0), "saton.shiro.oke", 2F, 1);
        // 手の下へ砂が集まって、桶の形に締まる
        FxStyle hada = FxStyle.tile("noise", "flow").uvA(4, 2).uvB(3, 1).ramp(SUNA).glow(0).bloom(0).lit(0.9F).soft(0).solid(true).edgeSoft(0.1F);
        c.draw(NUKU + 1, (d, t, age) -> {
            float k = CoreCurve.out(age / 9F), pon = age > NUKU - 3 ? 1 - 0.16F * Mth.sin((age - NUKU + 3) / 3F * Mth.PI) : 1;
            d.at(at).lathe(hada.erode(1 - k), 20, 6, (u, v, m) -> m.set(OOKISA * (v > 0.86F ? 1.05F * (1 - v) / 0.14F : 1.35F - 0.30F * v), OOKISA * Math.min(v, 0.86F) * 0.9F * k * pon, 1, 0.5F + 0.2F * v + 0.05F * Mth.sin(u * 40)));
        });
        c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(at.add(0, 0.05, 0)).ring(2.6F, 0.7F).outward().speed(-0.26F, -0.12F).lift(0.03F).gravity(0.012F).life(8, 13).size(0.03F, 0.07F).pickFrame().rate(8, 9);
    }

    // ------------------------------------------------------------ 城

    /** 役目: 0=並ぶ 1=弓 2=足首へ 3=縄 4=万歳 */
    private static final class Shiro extends BodyFx<JutsuZone> {
        private final FxModel shiro = new FxModel("jutsu/sunanoshiro").wind(0.3F);
        private final FxModel[] hei = {hei("tatsu", 1), hei("aruku", 1), hei("aruku", 1.13F), hei("hiku", 1), hei("banzai", 1), hei("tsuku", 1)};
        private final double[][] p = new double[HEI][3], o = new double[HEI][3];
        private final float[] yaw = new float[HEI], yawO = new float[HEI], hop = new float[HEI];
        private final int[] yaku = new int[HEI], toki = new int[HEI];
        private final LivingEntity[] ate = new LivingEntity[HEI];
        private final boolean[] aruku = new boolean[HEI], deta = new boolean[HEI], inai = new boolean[HEI];
        private final FxPath path = new FxPath();
        private final Vec3 at = e.position(), f, r;
        private final FxGround g = FxGround.around(c.level, at, 13);
        private int nawaAt = -100, yureru = -100;
        private LivingEntity nawaE;

        Shiro(JutsuZone z) {
            super(z);
            f = Vec3.directionFromRotation(0, Math.round(z.fxParam()) % 360);
            r = new Vec3(-f.z, 0, f.x);
            IMA.add(this);
            Vec3 m = at.add(f.scale(0.95 * OOKISA));
            for (int i = 0; i < HEI; i++) {
                p[i] = new double[] {m.x, 0, m.z};
                o[i] = p[i].clone();
                yaw[i] = yawO[i] = (float) Mth.atan2(f.x, f.z);
            }
        }

        private static FxModel hei(String clip, float speed) {
            return new FxModel("jutsu/suna_hei").wind(0).play("suna_hei/" + clip, speed);
        }

        JutsuZone moto() {
            return e;
        }

        private int nokori() {
            return Math.round(e.fxParam()) / 360;
        }

        /** 列の中の持ち場 */
        private Vec3 mochiba(int i) {
            return at.add(f.scale(1.65 + 0.52 * (i / 6))).add(r.scale((i % 6 - 2.5) * 0.46 + (i / 6 % 2 == 0 ? 0 : 0.1)));
        }

        // -------------------------------------------------- 命令

        void yumi(FxContext c, LivingEntity t) {
            meirei(0, 12, 1, t);
            Vec3 naka = mochiba(3);
            NkSounds.play(c.level, naka, "saton.shiro.yumi", 2.4F, 1);
            c.after(HANATSU, () -> {
                for (int i = 0; i < 12; i++) {
                    if (inai[i] || !deta[i]) continue;
                    Vec3 from = new Vec3(p[i][0], g.height(p[i][0], p[i][2]) + SEI * 0.62, p[i][2]);
                    float w = t.getBbWidth() * 0.35F, dx = c.rand(-w, w), dz = c.rand(-w, w), dy = c.rand(0.2F, 0.75F) * t.getBbHeight(), arc = c.rand(0.6F, 1.1F);
                    FxStyle ya = FxStyle.tile("flow", "noise").ramp(AWA).glow(0.3F).bloom(0.1F).lit(0.6F).soft(0);
                    c.draw(8, (d, k, age) -> {
                        float u = Math.min(1, age / 6F);
                        Vec3 to = t.getPosition(d.partial()).add(dx, dy, dz), a = yaP(from, to, u, arc), b = yaP(from, to, Math.max(0, u - 0.06F), arc), v = a.subtract(b);
                        if (v.lengthSqr() < 1e-6 || age > 6.3F) return;
                        d.beam(ya, a.subtract(v.normalize().scale(0.34)), a, 0.022F);
                    });
                }
            });
            c.after(HANATSU + 6, () -> c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(t.position().add(0, t.getBbHeight() * 0.5, 0)).sphere(0.4F).outward().speed(0.05F, 0.14F).gravity(0.03F).life(6, 12).size(0.02F, 0.05F).pickFrame().burst(26));
        }

        private static Vec3 yaP(Vec3 a, Vec3 b, float u, float arc) {
            return a.lerp(b, u).add(0, arc * 4 * u * (1 - u), 0);
        }

        void totsugeki(FxContext c, LivingEntity t) {
            meirei(12, 24, 2, t);
            NkSounds.play(c.level, mochiba(15), "saton.shiro.toki", 2.4F, 1);
            for (int k = 0; k < 3; k++) c.after(TSUKU + 6 * k, () -> {
                NkSounds.play(c.level, t.position(), "saton.shiro.tsutsuku", 1.6F, 0.95F + 0.1F * c.random.nextFloat());
                c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(t.position().add(0, 0.18, 0)).ring(t.getBbWidth() * 0.6F, 0.12F).upward(60).speed(0.04F, 0.11F).gravity(0.03F).life(5, 10).size(0.02F, 0.045F).pickFrame().burst(14);
            });
        }

        void nawa(FxContext c, LivingEntity t) {
            meirei(24, 30, 3, t);
            nawaAt = age;
            nawaE = t;
            NkSounds.play(c.level, mochiba(27), "saton.shiro.nawa", 2.4F, 1);
            c.after(HIKU + 5, () -> {
                NkSounds.play(c.level, t.position(), "saton.shiro.banzai", 2.6F, 1);
                c.emit("smoke_sand").ramp(SUNA).matte().at(t.position().add(0, 0.1, 0)).ring(0.8F, 0.5F).outward().speed(0.05F, 0.14F).drag(0.9F).life(12, 20).size(0.3F, 0.7F).sizeCurve(Curve.POP).alpha(0.5F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.3F, 0.1F, 1, 1)).burst(7);
                // 転んだ。全員で万歳
                for (int i = 0; i < HEI; i++) {
                    if (yaku[i] == 1 || yaku[i] == 2) continue;
                    yaku[i] = 4;
                    toki[i] = age - i % 4;
                }
            });
        }

        void tataku(FxContext c) {
            yureru = age;
            Vec3 q = at.add(c.dir.scale(0.65)).add(0, 0.9, 0);
            NkSounds.play(c.level, q, "saton.shiro.tataku", 1.6F, 0.95F + 0.1F * c.random.nextFloat());
            c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(q).sphere(0.35F).dir(c.dir.add(0, 0.3, 0), 60).speed(0.05F, 0.18F).gravity(0.035F).bounce(0.3F).life(10, 18).size(0.03F, 0.08F).pickFrame().burst(26);
        }

        private void meirei(int from, int to, int y, LivingEntity t) {
            for (int i = from; i < to; i++) {
                if (!deta[i] || inai[i]) continue;
                yaku[i] = y;
                toki[i] = age;
                ate[i] = t;
            }
        }

        // -------------------------------------------------- 1 tick

        @Override
        protected void update() {
            if (age == 0) nuku();
            if (age == MON) NkSounds.play(c.level, at, "saton.shiro.taiko", 2.6F, 1);
            int n = nokori();
            float nami = nami(0);
            for (int i = 0; i < HEI; i++) {
                o[i][0] = p[i][0];
                o[i][1] = p[i][1];
                o[i][2] = p[i][2];
                yawO[i] = yaw[i];
                if (age >= MON + i * 2) deta[i] = true;
                if (!deta[i] || inai[i]) continue;
                // 城が叩かれるたびに後ろの列から崩れ、終わりの波にさらわれる
                double s = (p[i][0] - at.x) * f.x + (p[i][2] - at.z) * f.z;
                if (i >= n && n > 0 || e.ending() && s < nami) {
                    inai[i] = true;
                    c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(new Vec3(p[i][0], g.height(p[i][0], p[i][2]) + 0.12, p[i][2])).sphere(0.1F).upward(60).speed(0.02F, 0.07F).gravity(0.02F).life(8, 14).size(0.02F, 0.05F).pickFrame().burst(8);
                    continue;
                }
                susumu(i);
            }
            if (e.ending() && age % 1 == 0 && nami < 7) {
                for (int k = 0; k < 4; k++) {
                    Vec3 q = at.add(f.scale(nami)).add(r.scale(c.rand(-3.6F, 3.6F)));
                    c.emit("sand_grain").ramp(AWA).lit(0.85F).at(new Vec3(q.x, g.height(q.x, q.z) + 0.25, q.z)).sphere(0.2F).dir(f.add(0, 0.6, 0), 40).speed(0.04F, 0.14F).gravity(0.025F).life(8, 15).size(0.025F, 0.06F).pickFrame().burst(5);
                }
            }
            if (e.ending() && kuzureAt < 0) {
                kuzureAt = age;
                NkSounds.play(c.level, at, "saton.shiro.kuzure", 3F, 1);
            }
        }

        private int kuzureAt = -1;

        /** 崩しに来る波の先頭（城の中心から前へ何ブロックか） */
        private float nami(float partial) {
            return kuzureAt < 0 ? -9 : -4.2F + 0.42F * (age - 1 - kuzureAt + partial);
        }

        private void nuku() {
            NkSounds.play(c.level, at.add(0, 1, 0), "saton.shiro.nuku", 3F, 1);
            c.emit("sand_grain").ramp(SUNA).lit(0.8F).at(at.add(0, 0.2, 0)).ring(1.2F, 0.3F).outward().lift(0.08F).speed(0.05F, 0.2F).gravity(0.03F).bounce(0.35F).life(10, 20).size(0.03F, 0.08F).pickFrame().burst(70);
            c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(0, 0.2, 0)).ring(1.4F, 0.4F).outward().speed(0.06F, 0.15F).drag(0.9F).life(14, 24).size(0.4F, 0.9F).sizeCurve(Curve.POP).alpha(0.5F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.3F, 0.1F, 1, 1)).burst(9);
        }

        private void susumu(int i) {
            LivingEntity t = ate[i];
            int k = age - toki[i];
            Vec3 goal = mochiba(i);
            float hayasa = 0.11F, muku = (float) Mth.atan2(f.x, f.z);
            boolean ok = t != null && t.isAlive() && t.position().distanceTo(at) < HANI + 3;
            if (yaku[i] != 0 && yaku[i] != 4 && !ok) yaku[i] = 0;
            switch (yaku[i]) {
                case 1 -> {
                    muku = (float) Mth.atan2(t.getX() - p[i][0], t.getZ() - p[i][2]);
                    goal = new Vec3(p[i][0], 0, p[i][2]);
                    if (k > HANATSU + 10) yaku[i] = 0;
                }
                case 2 -> {
                    float a = Mth.TWO_PI * (i - 12) / 12F + 0.4F, w = t.getBbWidth() * 0.5F + 0.24F;
                    goal = t.position().add(Mth.cos(a) * w, 0, Mth.sin(a) * w);
                    hayasa = (float) Math.max(0.16, Math.hypot(goal.x - p[i][0], goal.z - p[i][2]) / Math.max(1, TSUKU - k));
                    muku = (float) Mth.atan2(t.getX() - p[i][0], t.getZ() - p[i][2]);
                    if (k > TSUKU + 18) yaku[i] = 0;
                }
                case 3 -> {
                    goal = nawaba(i, t, k);
                    hayasa = (float) Math.max(0.16, Math.hypot(goal.x - p[i][0], goal.z - p[i][2]) / Math.max(1, TSUKU + 2 - k));
                    Vec3 naka = t.position();
                    muku = (float) Mth.atan2(naka.x - p[i][0], naka.z - p[i][2]);
                    if (k > HIKU + 34) yaku[i] = 0;
                }
                case 4 -> {
                    goal = new Vec3(p[i][0], 0, p[i][2]);
                    if (k > 26) yaku[i] = 0;
                }
                default -> hayasa = 0.13F;
            }
            double dx = goal.x - p[i][0], dz = goal.z - p[i][2], len = Math.hypot(dx, dz);
            aruku[i] = len > 0.05;
            if (aruku[i]) {
                double q = Math.min(1, hayasa / len);
                p[i][0] += dx * q;
                p[i][2] += dz * q;
                if (len > 0.25) muku = (float) Mth.atan2(dx, dz);
            }
            yaw[i] = yaw[i] + 0.45F * Mth.wrapDegrees((muku - yaw[i]) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        }

        /** 縄の両端。三人ずつ、相手の左右へ */
        private Vec3 nawaba(int i, LivingEntity t, int k) {
            Vec3 d = t.position().subtract(at).multiply(1, 0, 1).normalize(), s = new Vec3(-d.z, 0, d.x);
            int side = i % 2 == 0 ? 1 : -1, n = (i - 24) / 2;
            double w = t.getBbWidth() * 0.5 + 0.55 + 0.26 * n + (k > HIKU - 2 ? 0.30 : 0);
            return t.position().add(s.scale(side * w)).subtract(d.scale(t.getBbWidth() * 0.5 + 0.12));
        }

        // -------------------------------------------------- 描く

        @Override
        public void render(FxDraw d, float partial) {
            float t = age - 1 + partial;
            if (t < 0) return;
            float fade = e.fade(partial), yuka = (float) g.height(at.x, at.z);
            shiro(d, t, partial, yuka);
            for (int i = 0; i < HEI; i++) if (deta[i] && !inai[i]) ichinin(d, i, t, partial);
            tsuna(d, t, partial);
            if (kuzureAt >= 0) yoseru(d, partial, fade);
        }

        private void shiro(FxDraw d, float t, float partial, float yuka) {
            // 波が城を過ぎるにつれて、下から溶けて沈む
            float k = kuzureAt < 0 ? 0 : smooth((nami(partial) + 0.8F) / 4.2F);
            if (k >= 1) return;
            float y = t - yureru, yure = y < 9 ? 4.5F * Mth.sin(y * 1.9F) * (1 - y / 9F) : 0;
            if (t < 17) shiro.play("sunanoshiro/nuku");
            else shiro.play("sunanoshiro/hatameku");
            d.at(at.x, yuka - 0.02 - 0.5 * k, at.z).face(f).rotZ(yure + 9 * k).scale(OOKISA * (1 + 0.30F * k), OOKISA * (1 - 0.72F * k), OOKISA * (1 + 0.30F * k));
            shiro.draw(d, 1, shiro.plain().lit(1).glow(0).bloom(0).edgeSoft(0.12F).erode(Math.max(0, k * 1.2F - 0.25F)));
        }

        private void ichinin(FxDraw d, int i, float t, float partial) {
            double x = Mth.lerp(partial, o[i][0], p[i][0]), z = Mth.lerp(partial, o[i][2], p[i][2]);
            float k = t - toki[i], ya = Mth.rotLerp(partial, yawO[i] * Mth.RAD_TO_DEG, yaw[i] * Mth.RAD_TO_DEG), up = 0;
            int m = 0;
            if (aruku[i]) {
                m = 1 + i % 2;
                up = 0.035F * Math.abs(Mth.sin(t * 0.9F + i));
            } else if (yaku[i] == 1) m = 3;
            else if (yaku[i] == 2) {
                m = 5;
                up = 0.05F * Math.abs(Mth.sin(t * 0.52F + i * 0.8F));
            } else if (yaku[i] == 3) m = 3;
            else if (yaku[i] == 4) {
                m = 4;
                up = 0.16F * Math.abs(Mth.sin(k * 0.42F));
            }
            double y = g.height(x, z) + up;
            d.at(x, y, z).rotY(ya);
            // 背丈は少しずつ違う
            float s = SEI * (0.92F + 0.16F * SunaNami.hash(i + 3));
            FxModel b = hei[m];
            b.draw(d, s, b.plain().lit(1).glow(0).bloom(0));
            if (yaku[i] == 1 && !aruku[i]) yumiE(d, i, x, y, z, ya, k, s);
        }

        /** 弓: 小枝を曲げた弧と、引かれる弦 */
        private void yumiE(FxDraw d, int i, double x, double y, double z, float ya, float k, float s) {
            Vec3 v = Vec3.directionFromRotation(0, -ya), q = new Vec3(x, y + s * 0.42, z).add(v.scale(s * 0.36));
            FxStyle ki = FxStyle.tile("noise", "flow").ramp(NAWA).glow(0).bloom(0).lit(0.9F).soft(0);
            float hiku = k < HANATSU ? smooth(k / 6F) : Math.max(0, 1 - (k - HANATSU) * 2);
            path.clear();
            for (int j = 0; j <= 6; j++) {
                float a = (j / 3F - 1) * 1.15F;
                Vec3 h = q.add(v.scale(s * (0.30 * Mth.cos(a) - 0.14 * hiku))).add(0, s * 0.52 * Mth.sin(a), 0);
                path.add(h.x, h.y, h.z, 0.011F, 1);
            }
            d.ribbon(ki, path);
            path.clear();
            Vec3 a0 = q.add(v.scale(s * (0.12 - 0.14 * hiku))).add(0, s * 0.47, 0), b0 = a0.add(0, -s * 0.94, 0), m0 = q.add(v.scale(-s * 0.32 * hiku + s * 0.10 * (1 - hiku)));
            for (Vec3 h : new Vec3[] {a0, m0, b0}) path.add(h.x, h.y, h.z, 0.005F, 1);
            d.ribbon(FxStyle.tile("noise", "flow").ramp(AWA).glow(0).bloom(0).lit(0.9F).soft(0), path);
        }

        /** 縄 */
        private void tsuna(FxDraw d, float t, float partial) {
            float k = t - nawaAt;
            if (k > HIKU + 10 || nawaE == null || !nawaE.isAlive()) return;
            path.clear();
            float hari = k < HIKU ? smooth((k - 14) / 10F) : 1, off = smooth((k - HIKU - 3) / 7F);
            int[] w = {28, 26, 24, 25, 27, 29};
            int live = 0;
            for (int j = 0; j < 6; j++) {
                int i = w[j];
                if (inai[i] || !deta[i]) continue;
                double x = Mth.lerp(partial, o[i][0], p[i][0]), z = Mth.lerp(partial, o[i][2], p[i][2]);
                if (j == 3 && live > 0) {
                    // 真ん中はたるんで地面をこすり、引くとぴんと張る
                    double x0 = Mth.lerp(partial, o[24][0], p[24][0]), z0 = Mth.lerp(partial, o[24][2], p[24][2]);
                    for (int q = 1; q < 6; q++) {
                        float u = q / 6F;
                        double mx = Mth.lerp(u, x0, x), mz = Mth.lerp(u, z0, z);
                        path.add(mx, g.height(mx, mz) + 0.13 - 0.10 * (1 - hari) * Mth.sin(u * Mth.PI), mz, 0.022F, 1);
                    }
                }
                path.add(x, g.height(x, z) + 0.13, z, 0.022F, 1);
                live++;
            }
            if (path.size() > 2) d.ribbon(FxStyle.tile("noise", "flow").uvA(12, 1).ramp(NAWA).glow(0).bloom(0).lit(0.95F).soft(0).erode(off), path);
        }

        /** 終わりの波: 後ろから寄せて、城の上を薄く洗っていく砂の波。先頭に白い泡の縁 */
        private void yoseru(FxDraw d, float partial, float fade) {
            float s = nami(partial), off = smooth((fade - 0.62F) / 0.36F);
            if (off >= 1) return;
            FxStyle mizu = FxStyle.tile("flow", "noise").uvA(2, 3).uvB(3, 2).scrollA(0, -0.03F).ramp(SUNA).glow(0).bloom(0).lit(0.9F).soft(0.1F).edge(0.02F, 0.34F).edgeSoft(0.25F), awa = FxStyle.tile("noise", "flow").uvA(7, 1).ramp(AWA).glow(0.1F).bloom(0).lit(0.95F).soft(0).edge(0.10F, 0.4F).edgeSoft(0.2F);
            d.at(at).cloth(mizu, 26, 18, (u, v, n) -> {
                float x = (u * 2 - 1) * 4.4F, saki = s - 0.09F * x * x + 0.22F * Mth.sin(x * 2.3F + s) , z = saki - v * 4.6F;
                double wx = at.x + r.x * x + f.x * z, wz = at.z + r.z * x + f.z * z;
                float h = 0.62F * (float) Math.exp(-Math.pow((v - 0.13) / 0.13, 2)) + 0.16F * (1 - v);
                n.set((float) (wx - at.x), (float) (g.height(wx, wz) - at.y) + 0.03F + h * (1 - 0.7F * off), (float) (wz - at.z));
                n.heat = 0.45F + 0.75F * h;
                n.erode = Math.max(off, Math.max(smooth((Math.abs(u * 2 - 1) - 0.7F) / 0.3F), smooth((v - 0.55F) / 0.45F)));
            });
            path.clear();
            for (int i = 0; i <= 30; i++) {
                float x = (i / 15F - 1) * 4.1F, z = s - 0.09F * x * x + 0.22F * Mth.sin(x * 2.3F + s) - 0.10F;
                double wx = at.x + r.x * x + f.x * z, wz = at.z + r.z * x + f.z * z;
                path.add(wx, g.height(wx, wz) + 0.20, wz, 0.20F * Math.min(1, Math.min(i, 30 - i) / 5F), 1);
            }
            d.ribbon(awa.erode(off), path);
        }
    }
}
