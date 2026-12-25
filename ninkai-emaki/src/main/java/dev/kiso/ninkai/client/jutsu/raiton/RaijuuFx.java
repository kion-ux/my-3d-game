package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.raiton.Raijuu;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷獣召来の見た目。
 * 題: 雷とともに落ち、雷とともに天へ帰ると言い伝えられる六本脚の獣。雷雲の藍を毛皮に、稲妻を鬣にまとい、眼だけが琥珀に燃える。
 * 流れ: 掌から割れ目が走る(1) → 雷雲を割って躍り出る(1〜8) → 光る足跡を残して走る → 沈んで跳ぶ(10) → 噛みつき、縮んで溜める(8) → 天へ吠えて放電 → 自ら稲妻になって空へ昇る → 地に羊歯の葉の焦げ跡
 * 見せ場: 鬣を逆立てて天へ吠える獣と、足もとから根のように広がる放電、背から空へ抜ける一本の雷
 */
final class RaijuuFx {
    /** 毛皮: 雷雲の墨藍 → 群青 → 稲妻の青白 */
    private static final FxRamp STORM = FxRamp.stops(0F, 0x04040C, 0.20F, 0x0B0F26, 0.38F, 0x18245A, 0.47F, 0x2C4BA8, 0.56F, 0x5F9CF2, 0.66F, 0xB4DCFF, 0.78F, 0xF2FAFF, 1F, 0xFFFFFF);
    private static final FxRamp BOLT = FxRamp.stops(0F, 0x0A0F33, 0.25F, 0x2238A8, 0.48F, 0x5A8EFF, 0.70F, 0xC8E4FF, 0.86F, 0xFFFFFF, 1F, 0xFFFFFF);
    private static final FxRamp EYE = FxRamp.stops(0F, 0x4A1A02, 0.35F, 0xDE7410, 0.60F, 0xFFBE36, 1F, 0xFFF4C4);
    /** 焼け焦げ */
    private static final FxRamp BURN = FxRamp.stops(0F, 0x0A0910, 0.5F, 0x15131E, 1F, 0x25222F);
    /** 雷雲。暗部を持ち上げて柔らかく */
    private static final FxRamp CLOUD = FxRamp.stops(0F, 0x14151E, 0.35F, 0x222532, 0.65F, 0x3C4152, 1F, 0x6C7488);
    private static final float SIZE = 1.18F;
    private static final String[] FEET = {"foot_a_r", "foot_b_l", "foot_c_r", "foot_a_l", "foot_b_r", "foot_c_l"};

    private RaijuuFx() {}

    static void register() {
        FxRegistry.registerEntity("raiton/raijuu/beast", (JutsuZone e) -> new Beast(e));
        FxRegistry.register("raiton/raijuu/call", RaijuuFx::call);
        FxRegistry.register("raiton/raijuu/graze", RaijuuFx::graze);
        FxRegistry.register("raiton/raijuu/bite", RaijuuFx::bite);
        FxRegistry.register("raiton/raijuu/burst", RaijuuFx::burst);
    }

    private static FxStyle glowMark(String sprite) {
        return FxStyle.sprite(sprite).ramp(BOLT).heat(1.25F).glow(0.45F).bloom(0.7F).lit(0);
    }

    private static FxStyle burnMark(String sprite) {
        return FxStyle.sprite(sprite).ramp(BURN).glow(0).bloom(0).lit(0.7F).alpha(0.88F);
    }

    private static float yaw(Vec3 f) {
        return (float) Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG;
    }

    /** 雷雲の塊。大小を大きく変え、崩れながら流れる */
    private static void cloud(FxContext c, Vec3 at, float r, int n, float min, float max, Vec3 way) {
        c.emit("smoke_poof").ramp(CLOUD).matte().lit(0.55F).soft(1F).at(at).ring(r, r * 0.6F).outward().speed(0.02F, 0.09F).inherit(way).lift(0.03F).gravity(-0.001F).drag(0.90F).turbulence(0.004F, 0.4F).life(16, 34).size(min, max).sizeCurve(Curve.of(0, 0.45F, 0.3F, 1, 1, 1.25F))
            .alpha(0.55F, Curve.HOLD_FADE).erode(Curve.of(0, 0.10F, 0.45F, 0.35F, 1, 1)).rotation(-60, 60).spin(-1.2F, 1.2F).burst(n);
    }

    private static void sparks(FxContext c, Vec3 at, int n, float power, float r) {
        c.emit(FxStyle.spark()).ramp(BOLT).glow(1).heat(1.1F).bloom(0.8F).at(at).sphere(r).outward().speed(0.10F * power, 0.42F * power).lift(0.06F * power).gravity(0.022F).drag(0.93F).bounce(0.4F).life(7, 18).size(0.018F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(n);
    }

    /** 地面の起伏に沿って這う折れ線 */
    private static Vec3[] crawl(FxGround g, Vec3 a, Vec3 b, int n, double amp, int seed) {
        Vec3[] p = RaiBolt.kink(new Vec3(a.x, 0, a.z), new Vec3(b.x, 0, b.z), n, amp, seed);
        for (int i = 0; i <= n; i++) p[i] = new Vec3(p[i].x, g.height(p[i].x, p[i].z) + 0.07 + 0.10 * RaiBolt.hash(seed + i * 3), p[i].z);
        return p;
    }

    // ------------------------------------------------------------ 獣

    private static final class Beast extends BodyFx<JutsuZone> {
        private static final int KEEP = 8;
        private final FxModel beast = new FxModel("jutsu/raijuu").wind(0.6F);
        private final FxStyle fur = beast.skin(STORM).flow("noise", 0.26F).uvB(1.6F, 1.6F).scrollB(0.02F, -0.07F).glow(0.12F).bloom(0.35F);
        private final FxStyle arc = RaiBolt.paint(BOLT), core = RaiBolt.light(BOLT), eye = FxStyle.glow().ramp(EYE).glow(1).heat(1.1F).bloom(0.9F).soft(0), gaze = FxStyle.strip().ramp(EYE).glow(0.55F).heat(1.1F).bloom(0.8F).soft(0);
        private final FxStyle mane = FxStyle.strip().ramp(BOLT).glow(0.35F).heat(1.05F).bloom(0.6F).warp(0.18F).soft(0);
        /** 眼・鬣・背の跡。走る速さが線になって残る */
        private static final String[] TRACE = {"eye_r", "eye_l", "m30_r", "m30_l", "ridge2"};
        private final Vec3[][] trail = new Vec3[TRACE.length][KEEP];
        private final FxPath path = new FxPath();
        private final boolean[] down = new boolean[FEET.length];
        private int phase = -1, since, step, endAt = -1;
        private float swift, bank, bankO, pitch, pitchO, rate = 1;
        private Vec3 dir = new Vec3(0, 0, 1), dirO = dir;

        Beast(JutsuZone e) {
            super(e);
            if (e.velocity().horizontalDistanceSqr() > 1.0E-6) dir = dirO = e.velocity().multiply(1, 0, 1).normalize();
            LoopSound.follow(e, "raiton.raijuu.run", 1.5F, () -> !e.ending() && Math.round(e.fxParam()) != Raijuu.HOWL).fade(4, 5);
        }

        private void enter(int to) {
            phase = to;
            since = 0;
            switch (to) {
                case Raijuu.EMERGE -> beast.play("leap", 1.5F);
                case Raijuu.RUN -> beast.play("run", 1.7F);
                case Raijuu.PROWL -> beast.play("walk", 1.5F);
                case Raijuu.LEAP -> beast.play("leap", 1.5F);
                default -> beast.play("burst", 1.5F);
            }
        }

        @Override
        protected void update() {
            int now = Math.round(e.fxParam());
            if (now != phase) enter(now);
            else since++;
            if (e.ending() && endAt < 0) endAt = age;
            dirO = dir;
            bankO = bank;
            pitchO = pitch;
            Vec3 v = e.velocity(), flat = v.multiply(1, 0, 1);
            // 跳ぶ前に身を引く時も、獲物から顔を背けない
            if ((phase == Raijuu.LEAP || phase == Raijuu.HOWL) && flat.dot(dir) < 0) flat = Vec3.ZERO;
            if (flat.lengthSqr() > 1.0E-4) {
                Vec3 f = flat.normalize();
                double turn = dir.x * f.z - dir.z * f.x;
                dir = dir.lerp(f, 0.55).normalize();
                bank += (Mth.clamp((float) (turn * 95), -30, 30) - bank) * 0.4F;
            } else bank *= 0.7F;
            float up = flat.lengthSqr() > 1.0E-3 || phase == Raijuu.LEAP && Math.abs(v.y) > 0.05 ? (float) Mth.atan2(v.y, flat.horizontalDistance() + 0.25) * Mth.RAD_TO_DEG : 0;
            if (phase == Raijuu.HOWL) up = 0;
            pitch += (Mth.clamp(up, -38, 42) - pitch) * 0.42F;
            // 残像は前へ駆ける時だけ。その場の上下では輪になって見苦しい
            swift += (CoreCurve.smooth(((float) flat.horizontalDistance() - 0.22F) / 0.4F) - swift) * 0.5F;
            Vec3 at = e.position();
            for (int k = 0; k < TRACE.length; k++) {
                Vec3 q = beast.at(TRACE[k]);
                System.arraycopy(trail[k], 0, trail[k], 1, KEEP - 1);
                trail[k][0] = q;
            }
            if (e.ending()) return;
            feet(at);
            boolean fast = phase == Raijuu.RUN || phase == Raijuu.LEAP;
            // 体から千切れる雷雲と、毛先から散る火花
            if (phase != Raijuu.HOWL && age % 2 == 0) {
                Vec3 back = at.add(dir.scale(-1.1)).add(0, 0.95, 0);
                c.emit("smoke_poof").ramp(CLOUD).matte().lit(0.5F).soft(1F).at(back).sphere(0.45F).speed(0.01F, 0.05F).inherit(v.scale(0.30)).lift(0.02F).drag(0.90F).turbulence(0.004F, 0.5F).life(9, 17).size(0.5F, 0.95F).sizeCurve(Curve.of(0, 0.6F, 0.3F, 1, 1, 1.2F)).alpha(0.42F, Curve.HOLD_FADE)
                    .erode(Curve.of(0, 0.15F, 1, 1)).rotation(-60, 60).burst(1);
            }
            if (age % 2 == 1) sparks(c, at.add(dir.scale(c.rand(-1.6F, 1.4F))).add(0, 1.4, 0), 2, 0.7F, 0.35F);
        }

        /** 足が地に着いた瞬間に、光る足跡と短い放電を残す */
        private void feet(Vec3 at) {
            for (int i = 0; i < FEET.length; i++) {
                Vec3 q = beast.at(FEET[i]);
                if (q == null) continue;
                double y = Targets.groundY(c.level, q.x, q.y + 0.4, q.z, 1, 2);
                boolean on = !Double.isNaN(y) && q.y - y < 0.17;
                if (on && !down[i] && phase != Raijuu.HOWL) {
                    Vec3 p = new Vec3(q.x, y, q.z);
                    float h = yaw(dir) + c.rand(-8, 8);
                    step++;
                    c.decal(burnMark("raijuu_ashi"), p, 0.46F, h, 46);
                    c.decal(glowMark("raijuu_ashi"), p, 0.46F, h, 17);
                    if (step % 2 == 0) root(p, step * 97 + e.seed());
                    c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p.add(0, 0.12, 0)).upward(40).speed(0.03F, 0.09F).drag(0.88F).life(8, 15).size(0.16F, 0.30F).burst(1);
                    if (step % 3 == 0) c.debris(p.add(0, 0.1, 0), new Vec3(-dir.x, 0.9, -dir.z), 0.6F, 0.16F, 2, 0.06F);
                }
                down[i] = on;
            }
        }

        private void root(Vec3 p, int seed) {
            float a = RaiBolt.hash(seed) * Mth.TWO_PI, len = 0.8F + 1.0F * RaiBolt.hash(seed + 1);
            Vec3 q = p.add(Mth.cos(a) * len, 0, Mth.sin(a) * len);
            FxGround field = FxGround.around(c.level, p, 2.5F);
            c.draw(6, (d, t, k) -> {
                Vec3[] l = crawl(field, p, q, 5, 0.22, seed + (int) (k / 2) * 11);
                RaiBolt.line(d, arc, l, 0.075F, 0.010F, CoreCurve.smooth((t - 0.45F) / 0.55F), CoreCurve.out(t * 3));
            });
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), s = SIZE, end = e.ending() ? e.fade(partial) : 0;
            Vec3 at = e.at(partial), f = dirO.lerp(dir, partial).normalize();
            float b = Mth.lerp(partial, bankO, bank), p = Mth.lerp(partial, pitchO, pitch), gone = 0;
            if (phase == Raijuu.EMERGE) {
                // 地の割れ目から、頭を上げて躍り出る
                float k = CoreCurve.out((t + 0.6F) / 6F);
                at = at.add(0, -2.1 * (1 - k), 0);
                p += 38 * (1 - CoreCurve.smooth(t / 8F));
            }
            Vec3 face = f;
            if (end > 0) {
                // 吠えきって、稲妻になって天へ昇る
                float u = Mth.clamp((end * 18 - 4.5F) / 8F, 0, 1);
                face = f.lerp(RaiBolt.UP, CoreCurve.smooth(Math.min(1, u * 2.4F)) * 0.97).normalize();
                at = at.add(0, 1.1 * CoreCurve.smooth(u * 3) + 19 * u * u * u, 0);
                gone = CoreCurve.smooth((u - 0.30F) / 0.7F);
                p = 0;
                if (u >= 1) return;
            }
            beast.draw(d.at(at).face(face).rotX(-p).rotZ(b), s, fur.erode(gone));
            if (gone < 0.5F) glint(d, t, f);
            traces(d, partial, phase == Raijuu.HOWL ? 1 - CoreCurve.smooth((since + partial) / 3F) : swift * (1 - end));
            crackle(d, t, at, f, end);
            d.light(at.add(0, 1.2, 0), 6.5F, 0x9A84FF, (0.95F + 0.35F * Mth.sin(t * 2.3F)) * (1 - end * 0.6F));
        }

        private void glint(FxDraw d, float t, Vec3 f) {
            for (int k = 0; k < 2; k++) {
                Vec3 q = beast.at(TRACE[k]);
                if (q != null) d.billboard(eye, q.add(f.scale(0.04)), 0.15F + 0.03F * Mth.sin(t * 1.9F), 0);
            }
        }

        private void traces(FxDraw d, float partial, float keep) {
            for (int k = 0; k < TRACE.length; k++) {
                Vec3 now = beast.at(TRACE[k]);
                if (now == null) continue;
                path.clear();
                int n = 0;
                for (int i = KEEP - 1; i >= 0; i--) {
                    Vec3 q = trail[k][i];
                    if (q == null) continue;
                    // 消えていた間に離れた所は結ばない
                    if (path.size() > 0 && q.distanceToSqr(path.point(path.size() - 1)) > 2.6) {
                        path.clear();
                        n = 0;
                    }
                    float u = i / (float) KEEP;
                    path.add(q.x, q.y, q.z, 1, 1);
                    n++;
                }
                if (n < 2) continue;
                path.add(now.x, now.y, now.z, 1, 1);
                Vec3[] pts = new Vec3[path.size()];
                for (int i = 0; i < pts.length; i++) pts[i] = path.point(i);
                if (keep < 0.03F) return;
                float w = (k < 2 ? 0.085F : 0.075F) * keep;
                d.ribbon(k < 2 ? gaze : mane, FxPath.spline(pts, 4, u -> w * u * u + 0.001F));
            }
        }

        /** 毛並みの上を不規則に跳ねる小さな稲妻。溜めの間は地面からも体へ集まる */
        private void crackle(FxDraw d, float t, Vec3 at, Vec3 f, float end) {
            int beat = (int) (t / 2), seed = e.seed() + beat * 131;
            Vec3 side = f.cross(RaiBolt.UP);
            for (int i = 0; i < 3; i++) {
                if (RaiBolt.hash(seed + i) < 0.35F) continue;
                double a = RaiBolt.swing(seed + i * 7) * 1.6, w = 0.55 * (i % 2 == 0 ? 1 : -1);
                Vec3 p = at.add(f.scale(a)).add(side.scale(w)).add(0, 1.15 + 0.5 * RaiBolt.hash(seed + i * 5), 0), q = p.add(f.scale(RaiBolt.swing(seed + i * 9) * 1.1)).add(side.scale(w * 0.7)).add(0, 0.55 * RaiBolt.swing(seed + i * 13), 0);
                RaiBolt.line(d, arc, RaiBolt.kink(p, q, 5, 0.17, seed + i * 17), 0.05F, 0.012F, 0, 1);
            }
            if (phase != Raijuu.HOWL || end > 0) return;
            float k = Mth.clamp((since + t % 1) / Raijuu.GATHER, 0, 1);
            FxGround g = FxGround.around(c.level, at, 4);
            for (int i = 0; i < 7; i++) {
                float a = i * 0.898F + 0.4F * RaiBolt.swing(seed + i * 3), r = 3.4F * (1.1F - 0.75F * k);
                Vec3 from = at.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), to = at.add(Mth.cos(a) * 0.5, 0, Mth.sin(a) * 0.5);
                RaiBolt.line(d, arc, crawl(g, from, to, 6, 0.28, seed + i * 41), 0.02F, 0.09F, 0, 1);
            }
        }
    }

    // ------------------------------------------------------------ 呼び出し

    private static void call(FxContext c) {
        Vec3 me = c.pos, hole = c.target, f = c.dir.normalize();
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        FxGround g = FxGround.around(c.level, hole, 4);
        FxStyle arc = RaiBolt.paint(BOLT), glow = glowMark("raijuu_eda"), burn = burnMark("raijuu_eda");
        float h = c.rand(0, 360);
        Vec3 palm = me.add(f.scale(0.55)), side = f.cross(RaiBolt.UP);
        // 掌から割れ目へ、地を割って走る四筋
        c.draw(11, (d, t, age) -> {
            for (int i = 0; i < 4; i++) {
                Vec3 a = palm.add(side.scale((i - 1.5) * 0.28)), b = hole.add(side.scale((i - 1.5) * 0.55)).add(f.scale(0.4));
                RaiBolt.line(d, arc, crawl(g, a, b, 6, 0.24, 71 * i + (int) (age / 2) * 13), 0.10F, 0.05F, CoreCurve.smooth((age - 4) / 6F), CoreCurve.out((age + 1) / 2F));
            }
        });
        c.draw(70, (d, t, age) -> {
            float open = CoreCurve.back((age + 0.6F) / 3F);
            d.decal(burn.erode(CoreCurve.smooth((t - 0.6F) / 0.4F)), hole, 2.2F * open, h, 1.2F);
            if (age < 16) d.decal(glow.heat(1.5F - age * 0.06F).erode(CoreCurve.smooth((age - 5) / 11F)), hole, 2.2F * open, h, 1.2F);
        });
        cloud(c, hole.add(0, 0.25, 0), 0.8F, fp ? 3 : 5, 0.8F, 1.5F, f.scale(0.03));
        c.emit("smoke_poof").ramp(c.dustRamp(hole)).matte().soft(1F).at(hole.add(0, 0.1, 0)).ring(0.9F, 0.5F).outward().speed(0.05F, 0.16F).lift(0.04F).drag(0.88F).life(18, 34).size(0.7F, 1.2F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.3F)).erode(Curve.of(0, 0.05F, 0.5F, 0.25F, 1, 1)).alpha(0.6F, Curve.HOLD_FADE).rotation(-50, 50).burst(5);
        c.debris(hole.add(0, 0.2, 0), new Vec3(f.x * 0.5, 1, f.z * 0.5), 0.8F, 0.36F, 16, 0.13F);
        sparks(c, hole.add(0, 0.3, 0), 22, 1, 0.5F);
        c.light(FxAnchor.at(hole.add(0, 0.8, 0)), 8, 0x9A84FF, 1.9F, 9);
        FxScreen.shake(0.22F, 8, hole, 16);
    }

    // ------------------------------------------------------------ 当たり

    /** 駆け抜けざまに触れた相手へ、体から一本 */
    private static void graze(FxContext c) {
        Entity e = c.entity();
        FxStyle arc = RaiBolt.paint(BOLT);
        Vec3 from = c.pos;
        c.draw(8, (d, t, age) -> {
            Vec3 to = e != null && e.isAlive() ? Targets.center(e) : c.target;
            int seed = (int) (age / 2) * 37;
            for (int i = 0; i < 3; i++) {
                Vec3 q = to.add(0, (i - 1) * 0.45, 0);
                RaiBolt.line(d, arc, RaiBolt.kink(from, q, 6, 0.22, seed + i * 7), 0.09F * (1 - t), 0.03F, CoreCurve.smooth((t - 0.4F) / 0.6F), CoreCurve.out(t * 5));
            }
        });
        sparks(c, c.target, 10, 0.9F, 0.3F);
    }

    /** 上下の牙が噛み合う形に、稲妻が閉じる */
    private static void bite(FxContext c) {
        Vec3 f = c.dir.normalize(), at = c.pos, side = f.cross(RaiBolt.UP);
        float s = c.scale;
        FxStyle fang = FxStyle.tile("fude", "noise").uvA(1, 0.8F).calm(0.7F).ramp(BOLT).heat(1.1F).glow(0.12F).bloom(0.4F).soft(0), arc = RaiBolt.paint(BOLT);
        c.draw(9, (d, t, age) -> {
            float shut = CoreCurve.back((age + 0.8F) / 2.2F), er = CoreCurve.smooth((t - 0.4F) / 0.6F);
            for (int j = 0; j < 2; j++) {
                int sg = j == 0 ? 1 : -1;
                for (int i = -2; i <= 2; i++) {
                    float big = Math.abs(i) == 1 ? 1.25F : 0.8F;
                    Vec3 q = at.subtract(f.scale(0.75 * s - 0.08 * i * i)).add(side.scale(i * 0.24 * s)).add(0, sg * s * (1.15 - 0.62 * shut), 0);
                    d.at(q).face(f).rotZ(sg > 0 ? 180 : 0).petal(fang.erode(0.04F + 0.96F * er), 0.62F * big * s, 0.19F * s, 0, 12, 0.2F, 0.7F, 0);
                }
            }
            for (int i = 0; i < 3; i++) RaiBolt.line(d, arc, RaiBolt.kink(at, at.add(RaiBolt.swing(i * 5 + (int) age) * 1.3, RaiBolt.swing(i * 9 + (int) age) * 1.1, RaiBolt.swing(i * 13 + (int) age) * 1.3), 5, 0.2, i * 31 + (int) age * 7), 0.07F * (1 - t), 0.01F, 0, 1);
        });
        sparks(c, at, 18, 1.1F, 0.3F);
        FxScreen.shake(0.18F, 6, at, 12);
    }

    // ------------------------------------------------------------ 放電

    private static void burst(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, 6);
        FxStyle arc = RaiBolt.paint(BOLT), thin = RaiBolt.light(BOLT), edge = FxStyle.strip().ramp(STORM).heat(0.62F).glow(0).bloom(0).soft(0), glow = glowMark("raijuu_eda"), burn = burnMark("raijuu_eda");
        float h = c.rand(0, 360);
        int seed = c.random.nextInt(10000);
        // 天の雷を背に負い、獣も敵も縁だけが光る
        Vec3 sky = at.subtract(c.dir.normalize().scale(1.5)).add(0, 6, 0);
        Stage.shine(() -> sky, 16, 0xBFD8FF, 1.2F, 2, 6, 5);
        // 焼け跡: 一気に広がる羊歯の葉
        c.draw(130, (d, t, age) -> {
            float open = CoreCurve.back((age + 0.7F) / 3F);
            d.decal(burn.erode(CoreCurve.smooth((t - 0.6F) / 0.4F)), at, 5.0F * open, h, 1.8F);
            if (age < 34) d.decal(glow.heat(1.6F - 0.030F * age).erode(CoreCurve.smooth((age - 8) / 26F)), at, 5.0F * open, h, 1.8F);
        });
        // 根のように地を走る放電
        c.draw(15, (d, t, age) -> {
            float to = CoreCurve.out((age + 0.8F) / 3F), from = CoreCurve.smooth((age - 6) / 9F);
            for (int i = 0; i < 9; i++) {
                float a = i * 0.698F + 0.35F * RaiBolt.swing(seed + i), r = 3.4F + 1.8F * RaiBolt.hash(seed + i * 3);
                int k = seed + i * 101 + (int) (age / 2.5F) * 13;
                Vec3[] l = crawl(g, at, at.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), 8, 0.42, k);
                RaiBolt.line(d, arc, l, 0.24F * (1 - 0.6F * t), 0.03F, from, to);
                if (age > 1 && from < 0.6F) RaiBolt.forks(d, arc, l, 2, 1.2, 0.20, 0.07F, k + 5);
            }
            // 地から跳ね上がる弧
            for (int i = 0; i < 5; i++) {
                float q = age - i * 1.3F;
                if (q < 0 || q > 5) continue;
                float a = seed + i * 2.2F, r = 1.6F + 0.5F * i;
                Vec3 a0 = at.add(Mth.cos(a) * r, 0.05, Mth.sin(a) * r), b0 = at.add(Mth.cos(a + 0.7F) * (r + 0.9F), 0.05, Mth.sin(a + 0.7F) * (r + 0.9F));
                Vec3[] l = RaiBolt.kink(a0, b0, 8, 0.16, seed + i * 7 + (int) (q / 2) * 3);
                for (int j = 0; j < l.length; j++) l[j] = l[j].add(0, 1.7 * Mth.sin(Mth.PI * j / (l.length - 1F)), 0);
                RaiBolt.line(d, arc, l, 0.09F, 0.05F, CoreCurve.smooth((q - 2) / 3F), CoreCurve.out((q + 0.5F) / 2F));
            }
        });
        // 天へ帰る一本の雷
        Vec3 top = at.add(c.rand(-3, 3), 24, c.rand(-3, 3));
        c.draw(6, 15, (d, t, age) -> {
            float rise = CoreCurve.out((age + 0.7F) / 3F), from = CoreCurve.smooth((age - 5) / 9F) * 0.96F, w = 1 - 0.55F * t;
            Vec3[] l = RaiBolt.kink(at.add(0, 0.2, 0), top, 11, 1.25, seed + (age < 6 ? (int) (age / 2) * 17 : 51));
            RaiBolt.line(d, edge, l, 0.82F * w, 0.36F * w, from, rise);
            RaiBolt.line(d, arc.heat(1.35F), l, 0.66F * w, 0.28F * w, from, rise);
            RaiBolt.line(d, thin, l, 0.20F * w, 0.08F * w, from, rise);
            if (age > 1 && age < 9) RaiBolt.forks(d, arc.heat(1.2F), l, 7, 3.4, 0.6, 0.15F * w, seed + (int) (age / 2) * 17);
        });
        c.after(6, () -> {
            FxScreen.flash(0xCFE0FF, 0.30F * FxScreen.near(at, 26), 5);
            FxScreen.shake(0.30F, 9, at, 26);
        });
        // 吹き飛ばされる雷雲・土・火花
        c.emit("smoke_poof").ramp(CLOUD).matte().lit(0.55F).soft(1F).at(at.add(0, 0.35, 0)).ring(1.6F, 0.8F).outward().speed(0.10F, 0.26F).lift(0.03F).drag(0.87F).life(24, 46).size(1.1F, 2.1F).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0.08F, 0.45F, 0.32F, 1, 1)).alpha(0.58F, Curve.HOLD_FADE).rotation(-60, 60).burst(8);
        c.emit("smoke_poof").ramp(c.dustRamp(at)).matte().soft(1F).at(at.add(0, 0.15, 0)).ring(1.0F, 0.6F).outward().speed(0.16F, 0.40F).lift(0.02F).drag(0.86F).life(20, 38).size(0.9F, 1.6F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.3F)).erode(Curve.of(0, 0.05F, 0.5F, 0.25F, 1, 1)).alpha(0.68F, Curve.HOLD_FADE).rotation(-50, 50).burst(8);
        sparks(c, at.add(0, 0.9, 0), 50, 1.5F, 0.6F);
        c.debris(at.add(0, 0.3, 0), RaiBolt.UP, 0.9F, 0.5F, 22, 0.15F);
        c.draw(8, (d, t, age) -> d.warpRing(at.add(0, 1, 0), 6.5F, t, 0.20F, 1.1F * (1 - t)));
        c.light(FxAnchor.at(at.add(0, 1.6, 0)), 14, 0xA892FF, 2.6F, 14);
        c.light(FxAnchor.at(at.add(0, 7, 0)), 18, 0xB4A4FF, 1.5F, 16);
        // 名残: 焼け跡に、しばらく小さな放電が這う
        c.every(46, i -> {
            if (i < 14 || c.random.nextFloat() > 0.34F) return;
            float a = c.rand(0, Mth.TWO_PI), r = c.rand(0.6F, 3.6F);
            Vec3 p = at.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), q = p.add(c.rand(-1, 1), 0, c.rand(-1, 1));
            int k = c.random.nextInt(9999);
            c.draw(5, (d, t, age) -> RaiBolt.line(d, arc.heat(1.3F), crawl(g, p, q, 5, 0.18, k + (int) (age / 2)), 0.06F, 0.012F, t * t, CoreCurve.out(t * 3)));
        });
        FxScreen.shake(0.40F, 11, at, 24);
    }
}
