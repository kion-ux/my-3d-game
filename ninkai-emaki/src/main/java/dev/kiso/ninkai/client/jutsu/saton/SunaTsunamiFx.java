package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.SunaTsunami.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 砂遁・枯山水 砂津波の見た目。時刻は SunaTsunami（サーバー）と同じ定数を読む */
final class SunaTsunamiFx {
    /** 静けさの空: 一色の薄墨 */
    private static final SkyTone USUZUMI = SkyTone.of(0xA9A49C, 0xCFC9BC, 0xEDE6D6).cloud(0.30F, 0x8E8A86, 0xF6F0E2).glow(0xFFF9EA, 0.25F).land(0xE8E0D0, 0.42F, 0.34F).haze(0.35F);
    /** 波の空: 黄土に煙り、低い日が波の向こうで白く燃える */
    private static final SkyTone OUDO = SkyTone.of(0x57616B, 0xA08C74, 0xF0CF98).cloud(0.55F, 0x5E5450, 0xFFE9BE).swirl(0.35F).glow(0xFFF2CE, 0.60F).streak(0xD9B27C, 0.35F).land(0xF2D6A4, 0.45F, 0.32F).dim(0.12F).haze(0.30F);
    private static final Kage HAKU = Kage.of(0xEDE6D6, 0x17151C, 0xFFFFFF, 2).flip(1), KUDAKE = Kage.of(0x17151C, 0xEBD9AE, 0xFFFFFF, 1).then(0xF3E6C6, 0x17151C, 0xFFFFFF, 1);
    static final FxRamp SHIRO = FxRamp.stops(0F, 0x3E3A3A, 0.25F, 0x7C746A, 0.5F, 0xC2B9A6, 0.75F, 0xECE5D4, 1F, 0xFFFDF6);
    private static final FxRamp SUNA = SunaNami.SUNA, KEMURI = FxRamp.stops(0F, 0x4A3E3A, 0.3F, 0x8A755E, 0.6F, 0xCDB48A, 0.85F, 0xF0E0B8, 1F, 0xFFFAEC);
    private static final int HI = 0xFFE6B4;
    private static final double NAGASA = (BACK + 2 + AHEAD + 2) / 2, NAKA = (AHEAD + 2 - BACK - 2) / 2;

    private SunaTsunamiFx() {}

    static void register() {
        ChargeFx.register("saton/sunatsunami", SunaTsunamiFx::tame);
        FxRegistry.register("saton/sunatsunami/niwa", SunaTsunamiFx::niwa);
        FxRegistry.register("saton/sunatsunami/kudakeru", SunaTsunamiFx::kudakeru);
        FxRegistry.register("saton/sunatsunami/kaesu", SunaTsunamiFx::kaesu);
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    // ------------------------------------------------------------ 場所

    /** 庭の座標。右・前・地面の高さ */
    private static final class Ba {
        private static final int N = 30, M = 48;
        final Vec3 at, f, r;
        final float reach, size, high;
        private final float[] y = new float[N * M];

        Ba(FxContext c) {
            at = c.pos;
            Vec3 w = c.dir.multiply(1, 0, 1);
            f = w.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : w.normalize();
            r = new Vec3(-f.z, 0, f.x);
            reach = c.param(0, 20);
            size = c.scale;
            high = (float) Mth.clamp((sora(c.level, on(0, -3, 1.5)) - 1) / (16.5 * size), 0.22, 1);
            for (int j = 0; j < M; j++) {
                for (int i = 0; i < N; i++) {
                    Vec3 p = on(-29 + i * 2, -24 + j * 2, 0.6);
                    double g = Targets.groundY(c.level, p.x, p.y, p.z, 3, 7);
                    y[j * N + i] = Double.isNaN(g) ? 0 : (float) (g - at.y);
                }
            }
        }

        Vec3 on(double side, double ahead, double up) {
            return at.add(r.scale(side)).add(f.scale(ahead)).add(0, up, 0);
        }

        /** 地面に載せた点 */
        Vec3 yuka(double side, double ahead, double up) {
            return on(side, ahead, up + ground((float) side, (float) ahead));
        }

        float ground(float side, float ahead) {
            float a = Mth.clamp((side + 29) / 2, 0, N - 1.001F), b = Mth.clamp((ahead + 24) / 2, 0, M - 1.001F);
            int i = (int) a, j = (int) b;
            float u = a - i, v = b - j;
            return Mth.lerp(v, Mth.lerp(u, y[j * N + i], y[j * N + i + 1]), Mth.lerp(u, y[(j + 1) * N + i], y[(j + 1) * N + i + 1]));
        }

        /** FxDraw.face(f) の局所座標は +X が左 */
        SunaNami.Jimen jimen() {
            return (x, z) -> ground(-x, z);
        }

        Vec3 world(Vec3 local) {
            return on(-local.x, local.z, local.y);
        }

        float yaw() {
            return (float) (Mth.atan2(-f.x, -f.z) * Mth.RAD_TO_DEG);
        }
    }

    /** 頭上の空き */
    private static double sora(Level l, Vec3 p) {
        HitResult h = l.clip(new ClipContext(p, p.add(0, 24, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return h.getType() == HitResult.Type.MISS || l.getBlockState(BlockPos.containing(h.getLocation().add(0, 0.1, 0))).is(BlockTags.LEAVES) ? 24 : h.getLocation().y - p.y + 1.5;
    }

    // ------------------------------------------------------------ 溜め

    /** 足もとに砂の輪が一本ずつ引かれていく。色が抜け、塵がまっすぐ落ちる */
    private static void tame(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        if (e == null) return;
        FxStyle line = FxStyle.brushRing(0.90F, 0.05F).ramp(SHIRO).glow(0).bloom(0).lit(0.5F);
        nodes.add(c.draw(-1, (d, t, age) -> {
            float k = level.at(d.partial());
            Vec3 p = e.getPosition(d.partial());
            for (int i = 0; i < 6; i++) {
                float on = CoreCurve.clamp(k * 6.4F - i);
                if (on > 0) d.decal(line.brush(on, i * 0.37F + 0.1F).heat(1).alpha(0.9F), p, 1.1F + i * 0.78F, 0, 2);
            }
        }));
        nodes.add(c.emit("sand_grain").ramp(SHIRO).matte().at(e.position().add(0, 2.6, 0)).box(4, 1.4F, 4).upward(4).speed(0, 0.01F).gravity(0.004F).drag(0.98F).life(24, 40).size(0.03F, 0.07F).pickFrame().alpha(Curve.BELL).rate(1.4F, -1));
    }

    // ------------------------------------------------------------ 本番

    private static void niwa(FxContext c) {
        Ba b = new Ba(c);
        Vec3 crest = b.on(0, -SEDO + 4, 13 * b.size * b.high), mark = b.yuka(0, b.reach, 0);
        if (c.mine()) {
            Stage.quiet(172);
            Stage.kage(HAKU, () -> b.on(0, 0, 1.3));
            // 柏手のあと、音がいったん全部消える。熊手の音だけが戻り、鹿威しの前にもう一度消える
            c.after(2, () -> Stage.hush(9));
            c.after(NIWA + 2, () -> Stage.hush(SHISHI - NIWA - 4));
            FxScreen.Mode ink = FxScreen.mode(FxScreen.Grade.SUMIE, 5, FUMU - 8, 8);
            ink.power = 0.55F;
            c.after(UCHI - 3, () -> {
                Stage.hush(3);
                Sakuga.hold(4, 0.05F);
            });
            c.after(UCHI, () -> Stage.kage(KUDAKE, () -> mark));
        }
        Stage.sky(b.at, 160, USUZUMI, 6, FUMU - 8, 16);
        c.after(FUMU, () -> {
            Stage.sky(b.at, 160, OUDO, 10, 84, 40).glowAt(b.on(-14, -70, 22));
            Stage.shine(() -> b.on(-10, -26, 20), 90, HI, 0.55F, 10, 56, 24);
        });
        c.after(HASHIRU, () -> Stage.bloom(c, () -> crest, 110, HI, 0.25F, 8, 34, 14));

        samon(c, b);
        sasagani(c, b);
        shishi(c, b);
        sazanami(c, b);
        nami(c, b);
        oto(c, b, mark);
        if (c.entity() instanceof LivingEntity e) cuts(e, c, b, mark);
    }

    private static void oto(FxContext c, Ba b, Vec3 mark) {
        c.after(KUMADE + 7, () -> NkSounds.play(c.level, b.on(0, 4, 0), "saton.sunatsunami.kumade", 4F, 1));
        c.after(FUMU, () -> {
            NkSounds.play(c.level, b.at, "saton.sunatsunami.ippo", 3F, 1);
            FxScreen.shake(0.22F, 6, b.at, 40);
        });
        c.after(FUMU + 3, () -> NkSounds.play(c.level, b.on(0, 8, 0), "saton.sunatsunami.hiku", 4F, 1));
        c.after(FUMU + 12, () -> {
            NkSounds.play(c.level, b.on(0, -6, 6), "saton.sunatsunami.tatsu", 4F, 1);
            FxScreen.shake(0.35F, 20, b.at, 60);
        });
        c.after(HASHIRU + 2, () -> NkSounds.play(c.level, b.on(0, 4, 5), "saton.sunatsunami.hashiru", 4F, 1));
        c.after(HASHIRU + 2, () -> FxScreen.shake(0.42F, 26, b.at, 60));
    }

    /** 地面の砂紋。熊手の進みに合わせて現れ、砂が引くと消え、最後に奥から引き直される */
    private static void samon(FxContext c, Ba b) {
        FxStyle go = FxStyle.sprite("karesansui").ramp(SHIRO).glow(0).bloom(0).lit(0.55F).heat(1.06F), back = FxStyle.sprite("karesansui_b").ramp(SHIRO).glow(0).bloom(0).lit(0.55F).heat(1.06F);
        Vec3 mid = b.on(0, NAKA, 0);
        int end = MODORU + 44;
        c.draw(end, (d, t, age) -> {
            float front = (float) ((rake(age) + BACK) / (AHEAD + BACK));
            FxStyle s = go;
            float er;
            if (age < NIWA) er = (1 - (0.06F + 0.88F * front)) / 1.06F;
            else if (age < FUMU + 4) er = 0;
            else if (age < FUMU + 15) {
                // 描かれた砂が浮き上がって、奥から手前へ剥がれる
                er = smooth((age - FUMU - 4) / 11F);
            } else if (age < UCHI + 14) return;
            else if (age < MODORU) {
                s = back;
                er = 1 - CoreCurve.clamp((age - UCHI - 14) / 22F);
            } else er = 0.94F * CoreCurve.clamp((age - MODORU) / (float) ((AHEAD + BACK) * 0.75));
            if (er >= 1) return;
            d.decal(s.erode(er).alpha(age < NIWA ? 1 : 0.96F), mid, new Vec3(0, 1, 0), (float) NAGASA, (float) NAGASA, b.yaw(), 4);
        });
    }

    /** 見えない熊手の歯の前に、砂の小さな峰が立って走る。帰りも同じ */
    private static void sasagani(FxContext c, Ba b) {
        c.every(NIWA + 1, t -> haku(c, b, rake(t), rake(t + 1), 7));
        c.every(MODORU + 42, t -> {
            if (t >= UCHI + 14 && t < UCHI + 36) haku(c, b, AHEAD - (t - UCHI - 14) * (AHEAD + BACK) / 22, 0, 9);
            if (t >= MODORU) haku(c, b, AHEAD - (t - MODORU) / 0.75, 0, 3);
        });
    }

    private static void haku(FxContext c, Ba b, double z, double to, int n) {
        for (int i = 0; i < n; i++) {
            Vec3 p = b.yuka(c.rand(-1, 1) * HALF, z, 0.08);
            c.emit("sand_grain").ramp(SHIRO).matte().at(p).box(2, 0.05F, 0.3F).dir(b.f.scale(to == 0 ? -1 : 1).add(0, 0.8, 0), 30).speed(0.05F, 0.16F).gravity(0.018F).drag(0.95F).life(6, 14).size(0.04F, 0.10F).pickFrame().alpha(Curve.HOLD_FADE).burst(3);
            if (i % 2 == 0) c.emit("smoke_poof_small").ramp(SHIRO).matte().at(p).box(2.4F, 0.05F, 0.3F).upward(40).speed(0.01F, 0.04F).drag(0.92F).life(8, 16).size(0.25F, 0.5F).alpha(0.45F, Curve.BELL).burst(1);
        }
    }

    /** 鹿威し。静けさの中で一度だけ石を打つ。水ではなく砂が流れる */
    private static void shishi(FxContext c, Ba b) {
        FxModel m = new FxModel("jutsu/shishi");
        FxStyle skin = m.plain().lit(0.8F).glow(0).bloom(0);
        Vec3 p = b.yuka(-4.3, 0.6, 0);
        int in = NIWA - 6, life = FUMU + 8 - in;
        FxStyle suna = FxStyle.tile("flow", "noise").uvA(1, 2).scrollA(0, -0.08F).ramp(SHIRO).glow(0).bloom(0).lit(0.6F).soft(0).edge(0.2F, 0.2F);
        c.after(in, () -> {
            m.play("shishi/utsu", 24F / (SHISHI - in));
            c.draw(life, (d, t, age) -> {
                float er = Math.max(1 - age / 5F, (age - life + 6) / 6F);
                // 枠は術者の側へ、筒の口は庭の外へ
                m.draw(d.at(p.add(0, -0.6 * smooth(1 - age / 6F), 0)).face(b.r.scale(-0.5).subtract(b.f.scale(0.86))), 1.25F, skin.erode(CoreCurve.clamp(er)));
                Vec3 mouth = m.at("kuchi");
                if (mouth == null) return;
                // 筧から落ちる砂の糸
                float over = (age - 12) / 8F;
                d.beam(suna.alpha(0.9F * (1 - CoreCurve.clamp(er))), mouth.add(0, 0.95, 0), mouth.add(0, over > 0 && over < 1 ? -1.1 : 0.02, 0), 0.06F);
            });
        });
        c.after(SHISHI, () -> {
            Vec3 u = m.at("utsu");
            NkSounds.play(c.level, p, "saton.sunatsunami.shishi", 4F, 1);
            if (c.mine()) FxScreen.shake(0.10F, 3);
            if (u != null) c.emit("sand_grain").ramp(SHIRO).matte().at(u).sphere(0.12F).outward().lift(0.05F).speed(0.03F, 0.10F).gravity(0.02F).life(8, 16).size(0.03F, 0.06F).pickFrame().burst(16);
            // 音の輪が砂紋を撫でて広がる
            FxStyle ring = FxStyle.ring(0.94F, 0.05F).ramp(SHIRO).glow(0).bloom(0).lit(0.5F).heat(1.4F);
            c.draw(16, (d, t, age) -> d.decal(ring.alpha(0.7F * (1 - t)), p, 1 + 17 * CoreCurve.out(t), 0, 3));
        });
    }

    /** 一歩。描かれた波が砂のまま浮き上がり、うねりながら術者の後ろへ引いていく */
    private static void sazanami(FxContext c, Ba b) {
        FxStyle s = FxStyle.ghost(NkId.of("textures/jutsu/saton/niwa.png")).ramp(SunaNami.SUNA).glow(0).bloom(0).lit(0.30F).soft(0).solid(true).edgeSoft(0.1F);
        int cols = 40, rows = 58;
        float w = (float) HALF + 2, near = (float) -BACK - 2, far = (float) AHEAD + 2;
        c.draw(FUMU, 22, (d, t, age) -> {
            float up = smooth(age / 6F), pull = age < 3 ? 0 : (age - 3) * (age - 3) * 0.13F, end = smooth((age - 13) / 9F);
            d.at(b.at).face(b.f).cloth(s, cols, rows, (u, v, n) -> {
                float x = Mth.lerp(u, w, -w), z0 = Mth.lerp(v, far, near), z = Math.max(z0 - pull * (0.5F + 0.5F * smooth((z0 + 14) / 40)), -(float) SEDO - 9 + z0 * 0.10F);
                float r = Mth.sqrt(x * x + z * z), ph = z0 * 0.92F + 0.5F * Mth.sin(x * 0.4F), a = (0.22F + 0.62F * smooth((age - 2) / 9F)) * up * smooth((r - 1.2F) / 3) * smooth((w - Math.abs(x)) / 4) * (1 - end * smooth((z + 4) / 14));
                float wave = (float) Math.pow(0.5 + 0.5 * Math.sin(ph + age * 0.55F), 1.6), slope = Mth.cos(ph + age * 0.55F);
                n.set(x, b.ground(-x, z) + 0.05F + a * 1.5F * wave, z);
                n.heat = 1.12F + 0.55F * slope * Math.min(1, a * 1.8F);
                n.erode = Math.max(CoreCurve.clamp(end * 1.5F - 0.5F * smooth((-z + 10) / 20)), Math.max(smooth((Math.abs(x) - w + 2.5F) / 2.5F), smooth((1.5F - r) / 0.9F)) * 0.98F);
            });
        });
        // 地を這って後ろへ吸われる砂の筋
        for (int i = 0; i < 3; i++) {
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(b.yuka(0, 14 + i * 8, 0.4)).box((float) HALF, 0.3F, 5).dir(b.f.scale(-1), 6).speed(0.5F, 1.2F).drag(1).life(12, 22).size(0.05F, 0.12F).streak(3).pickFrame().alpha(Curve.BELL).after(FUMU + 2).rate(9, 16);
        }
    }

    // ------------------------------------------------------------ 大波

    /** 時刻 → 波の形 0..4 */
    private static float kata(float age) {
        float a = age - FUMU - 4;
        if (a <= 0) return 0;
        if (a < 9) return CoreCurve.out(a / 9) * 1.0F;
        if (a < 23) return 1 + smooth((a - 9) / 14);
        if (age < UCHI - 10) return 2 + 0.12F * Mth.sin((a - 23) * 0.16F);
        if (age < UCHI) {
            float k = (age - UCHI + 10) / 10;
            return Mth.lerp(k * k, 2.1F, 3);
        }
        return 3 + CoreCurve.out((age - UCHI) / 9);
    }

    private static void nami(FxContext c, Ba b) {
        SunaNami n = new SunaNami();
        SunaNami.Jimen g = b.jimen();
        Entity e = c.entity();
        FxStyle kage = FxStyle.glow().ramp(FxRamp.INK).heat(0).glow(0).bloom(0);
        int from = FUMU + 4;
        c.draw(from, UCHI + 26 - from, (d, t, a) -> {
            float age = a + from, form = kata(age), gone = smooth((age - UCHI - 8) / 16F), z = (float) wave(age, b.reach);
            if (e != null) {
                Vec3 p = e.getPosition(d.partial()).subtract(b.at);
                n.hitoX = (float) -p.dot(b.r);
                n.hitoZ = (float) p.dot(b.f);
            }
            // 影が先に地面を走る
            float s = smooth((age - FUMU - 12) / 12F) * (1 - smooth((age - UCHI) / 6F));
            if (s > 0) d.decal(kage.alpha(0.62F * s), b.yuka(0, z + 9 * b.size, 0), new Vec3(0, 1, 0), 27 * b.size, 12 * b.size, b.yaw(), 5);
            n.draw(d.at(b.at).face(b.f), g, z, form, b.size, b.high, gone, age, 1);
        });
        c.every(UCHI + 4, t -> {
            if (t < from + 4) return;
            boolean run = t >= HASHIRU, over = t > UCHI - 8;
            float grow = Math.min(1, (t - from) / 20F);
            // 峰から後ろへ吹き流れる砂
            for (int i = 0; i < (over ? 0 : 3); i++) {
                Vec3 p = b.world(n.mine(c.rand(0.12F, 0.88F)));
                c.emit("smoke_sand").ramp(KEMURI).matte().at(p).box(1.6F, 0.4F, 0.8F).dir(b.f.scale(run ? -0.4 : -1).add(0, 0.35, 0), 24).speed(0.08F, 0.26F).drag(0.95F).turbulence(0.01F, 0.3F).life(9, 17).size(0.7F * grow, 1.5F * grow).alpha(0.45F, Curve.BELL).erode(Curve.of(0, 0, 0.3F, 0.1F, 1, 1)).burst(1);
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.7F).at(p).box(1.6F, 0.4F, 0.8F).dir(b.f.scale(0.6).add(0, 0.5, 0), 40).speed(0.1F, 0.35F).gravity(0.03F).life(16, 34).size(0.06F, 0.15F).pickFrame().burst(4);
            }
            if (over) return;
            // 先から零れる粒
            for (int i = 0; i < 4; i++) c.emit("sand_grain").ramp(SUNA).matte().heat(1.6F).at(b.world(n.saki(c.rand(0.06F, 0.94F)))).sphere(0.6F).dir(b.f.add(0, -0.4, 0), 20).speed(0.05F, 0.25F).gravity(0.045F).life(14, 26).size(0.06F, 0.16F).streak(1.6F).pickFrame().burst(3);
            // 裾の砂煙
            for (int i = 0; i < (run ? 4 : 2); i++) {
                Vec3 p = b.world(n.suso(c.rand(0.04F, 0.96F))).add(0, 0.4, 0);
                c.emit("smoke_billow").ramp(KEMURI).matte().at(p).box(1.4F, 0.3F, 0.8F).dir(b.f.scale(run ? 1 : 0.3).add(0, 0.12, 0), 16).speed(run ? 0.25F : 0.05F, run ? 0.6F : 0.16F).gravity(0.006F).drag(0.88F).life(10, 18).size(0.8F * grow, 2.0F * grow).sizeCurve(Curve.POP).alpha(0.75F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.4F, 0.1F, 1, 1)).burst(1);
            }
        });
    }

    // ------------------------------------------------------------ 砕ける

    /** c.pos=的の地面 c.dir=波の向き */
    private static void kudakeru(FxContext c) {
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
        float s = c.scale;
        NkSounds.play(c.level, at.add(0, 2, 0), "saton.sunatsunami.kudakeru", 4F, 1);
        FxScreen.shake(1.0F, 24, at, 70);
        FxScreen.flash(0xFFF2D4, 0.35F * FxScreen.near(at, 90), 5);
        if (c.mine()) FxScreen.radialBlur(0.5F, 8);
        FxGround g = FxGround.around(c.level, at, 24);
        // 低く広い砂の壁が前へ押し出される
        for (int i = 0; i < 34; i++) {
            float u = (i + 0.5F) / 34 * 2 - 1;
            Vec3 p = at.add(r.scale(u * 20 * s)).add(f.scale(4 - 5 * u * u));
            p = new Vec3(p.x, g.height(p.x, p.z) + 0.6, p.z);
            c.emit("smoke_billow").ramp(KEMURI).matte().at(p).box(1.2F, 0.5F, 1.2F).dir(f.add(r.scale(u * 0.7)).add(0, 0.10, 0), 12).speed(0.30F, 0.85F).gravity(0.006F).drag(0.86F).life(20, 38).size(1.7F * s, 3.4F * s).sizeCurve(Curve.POP).heat(Curve.of(0, 1.25F, 0.3F, 0.95F, 1, 0.7F)).alpha(0.9F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.35F, 0.08F, 1, 1)).rotation(-60, 60).burst(2);
            c.emit("sand_burst").ramp(SUNA).matte().heat(1.5F).at(p).upward(16).speed(0.05F, 0.2F).life(9, 15).size(1.6F * s, 3.0F * s).burst(1);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.7F).at(p).sphere(0.8F).dir(f.scale(0.6).add(r.scale(u * 0.5)).add(0, 1, 0), 28).speed(0.3F, 0.95F).gravity(0.05F).drag(0.98F).life(18, 42).size(0.07F, 0.2F).streak(0.8F).pickFrame().burst(8);
        }
        // 叩きつけられた砂が、扇の柱になって次々に立ち、天から簾になって落ちる
        FxStyle ougi = FxStyle.tile("flow", "noise").uvA(1.1F, 3.4F).uvB(2, 2.5F).scrollA(-0.10F, 0).warp(0.18F).calm(0.25F).ramp(SUNA).glow(0).bloom(0).lit(0.30F).soft(0.5F).edgeSoft(0.35F);
        for (int i = 0; i < 17; i++) {
            float q = SunaNami.hash(i + 3), q2 = SunaNami.hash(i + 41), u = ((i * 7 % 17) + 0.5F) / 17 * 2 - 1, mid = 1 - 0.55F * u * u;
            float tall = (i % 3 == 0 ? 17 : 10 + 4 * q) * mid * s, wide = (3.0F + 2.6F * q2) * s, lean = u * 0.34F + (q - 0.5F) * 0.2F, on = Math.abs(u) * 3.5F + (i % 3) * 1.5F, front = i % 2 == 0 ? 1.8F : -1.6F;
            Vec3 w = at.add(r.scale(u * 19 * s)).add(f.scale(3 - 5 * u * u + front));
            Vec3 foot = new Vec3(w.x, g.height(w.x, w.z) - 0.5, w.z);
            float heat = 0.95F + 0.35F * q2 + 0.12F * front, seed = q * 5;
            c.draw(Math.round(on), 32, (d, t, age) -> {
                float up = CoreCurve.out(age / 9F), fall = Math.max(0, age - 8), gone = smooth((age - 9) / 21F);
                d.at(foot).face(f).cloth(ougi.erode(0), 14, 14, (a, v, o) -> {
                    float b = a * 2 - 1, open = wide * (0.30F + 0.95F * (float) Math.pow(v, 0.8)) * (0.6F + 0.4F * up);
                    // 扇の先は指のように割れる
                    float yubi = 0.80F + 0.20F * Mth.sin(a * 17 + seed) * Mth.sin(a * 7.3F + seed * 2), h = tall * up * (1 - 0.30F * b * b) * yubi;
                    o.set(-lean * v * tall * 0.55F * up - b * open, v * h - 0.028F * fall * fall * v * (0.6F + 0.4F * v), (0.55F * v * v * tall * 0.30F + 0.05F * age * v) * (front > 0 ? 1 : 0.2F) + 0.9F * b * b);
                    o.heat = heat * (0.55F + 0.65F * v) + 0.18F * Mth.sin(a * 17 + seed);
                    o.erode = Mth.clamp(0.10F + smooth((Math.abs(b) - 0.62F) / 0.38F) * 0.8F + 0.55F * smooth((v - 0.72F) / 0.28F) + gone * (0.75F + 0.35F * v) + smooth((0.10F - v) / 0.10F) * 0.2F, 0, 1);
                });
            });
            c.after(Math.round(on), () -> {
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.7F).at(foot).sphere(1.0F).dir(new Vec3(0, 1, 0).add(r.scale(lean)), 14).speed(tall * 0.045F, tall * 0.115F).gravity(0.055F).drag(0.985F).life(26, 52).size(0.08F, 0.24F).streak(1.4F).pickFrame().burst(26);
                c.emit("sand_burst").ramp(SUNA).matte().heat(1.4F).at(foot.add(0, tall * 0.25, 0)).upward(10).speed(0.1F, 0.3F).life(10, 16).size(tall * 0.30F, tall * 0.42F).burst(1);
            });
        }
        // 波の体が割れた塊。背に砂紋の筋を残したまま、回りながら落ちて、地面で砂に戻る
        for (int i = 0; i < 26; i++) {
            float q = SunaNami.hash(i + 71), q2 = SunaNami.hash(i + 97), q3 = SunaNami.hash(i + 131), u = ((i * 11 % 26) + 0.5F) / 26 * 2 - 1;
            boolean big = i % 4 == 0;
            Vec3 from = at.add(r.scale(u * 17 * s)).add(f.scale(1.5 + 2.5 * q - 4 * u * u)).add(0, (3.5 + 5.5 * q2) * s, 0);
            Vec3 v = f.scale(0.16 + 0.34 * q3).add(r.scale(u * 0.12 + (q - 0.5) * 0.14)).add(0, 0.12 + 0.42 * q, 0);
            katamari(c, from, v, (big ? 2.3F + 1.1F * q3 : 0.8F + 0.9F * q3) * s, i % 5, i, g);
        }
        // 砂の雫。太く尾を引いて降る
        for (int i = 0; i < 15; i++) {
            float u = i / 14F * 2 - 1;
            c.emit("water_droplet").ramp(SUNA).matte().heat(1.15F).at(at.add(r.scale(u * 17 * s)).add(f.scale(2)).add(0, 4.5 * s, 0)).box(1.4F, 2.5F * s, 1).dir(f.scale(0.55).add(r.scale(u * 0.3)).add(0, 1, 0), 26).speed(0.25F, 0.75F).gravity(0.05F).drag(0.99F).life(26, 46).size(0.12F, 0.42F).streak(1.1F).core().after(i % 4).burst(7);
        }
        moku(c, at, f, r, g, s);
        // 砂の波紋が三重に広がる
        FxStyle ring = FxStyle.tile("flow", "noise").uvA(14, 1).ramp(SUNA).heat(1.25F).glow(0).bloom(0).lit(0.4F).soft(0.4F).edge(0, 0.35F);
        for (int i = 0; i < 3; i++) {
            int k = i;
            c.draw(i * 4, 26, (d, t, age) -> {
                float q = CoreCurve.out(t) * (21 - k * 4);
                d.groundRing(ring.alpha(0.85F).erode(t * t), at, q, q + 2.4F * (1 - 0.5F * t), 1.5F * (1 - t), g);
            });
        }
        c.debris(at, new Vec3(0, 1, 0), 60, 0.8F, 26, 0.35F);
    }

    /** 割れた波の一塊。反った殻で、外の面に砂紋が走る */
    private static void katamari(FxContext c, Vec3 from, Vec3 v, float size, int delay, int seed, FxGround g) {
        FxStyle hada = FxStyle.ghost(NkId.of("textures/jutsu/saton/sunanami.png")).window(0, 0, 0.22F, 0.30F).ramp(SUNA).glow(0).bloom(0).lit(0.35F).soft(0).solid(true).edgeSoft(0.12F);
        float a0 = 360 * SunaNami.hash(seed + 7), spin = (SunaNami.hash(seed + 17) < 0.5F ? -1 : 1) * (4 + 7 * SunaNami.hash(seed + 27)), warp = 1.5F + SunaNami.hash(seed + 37), grav = 0.034F;
        // 落ちる時刻を先に求めておく
        int hit = 6;
        while (hit < 60 && from.y + v.y * hit - grav / 2 * hit * hit > g.height(from.x + v.x * hit, from.z + v.z * hit) + size * 0.25) hit++;
        int land = hit;
        c.draw(delay, land + 12, (d, t, age) -> {
            float k = Math.min(age, land), gone = smooth((age - land) / 11F), sink = Math.max(0, age - land) * 0.05F * size;
            Vec3 p = from.add(v.scale(k)).add(0, -grav / 2 * k * k - sink, 0);
            float turn = a0 + spin * k;
            d.at(p).rotY(a0).rotX(turn).rotZ(0.6F * turn);
            for (int side = 0; side < 2; side++) {
                float thick = side == 0 ? 1 : 0.70F, dark = side == 0 ? 1.12F : 0.62F;
                d.cloth(hada.erode(gone), 9, 9, (x, y, o) -> {
                    // 厚みのある三日月形の殻。縁は欠けて不揃い
                    float b = x * 2 - 1, e = y * 2 - 1, kire = 1 - 0.22F * SunaNami.hash(seed + (int) (x * 8) * 13) * Math.abs(e) - 0.18F * SunaNami.hash(seed + (int) (y * 8) * 29) * Math.abs(b);
                    float ang = b * warp * 0.62F * kire, edge = 1 - 0.55F * (float) Math.pow(Math.max(Math.abs(b), Math.abs(e)), 4), rad = size * (0.72F + (thick - 0.72F) * edge);
                    o.set(rad * Mth.sin(ang) * 1.25F, rad * Mth.cos(ang) - 0.72F * size, e * size * 0.72F * kire * (1 - 0.25F * b * b));
                    o.heat = dark * (0.86F + 0.22F * Mth.cos(ang) + 0.14F * Mth.sin(b * 9 + e * 2.5F));
                });
            }
        });
        c.after(delay + land, () -> {
            Vec3 p = from.add(v.scale(land)).add(0, -grav / 2 * land * land, 0);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(p).sphere(size * 0.5F).upward(55).speed(0.08F, 0.28F).gravity(0.035F).life(12, 24).size(0.06F, 0.16F).pickFrame().burst(Math.round(8 * size));
            c.emit("smoke_billow").ramp(KEMURI).matte().at(p).sphere(size * 0.4F).outward().lift(0.02F).speed(0.05F, 0.18F).drag(0.88F).life(14, 26).size(0.6F * size, 1.1F * size).alpha(0.8F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.35F, 0.1F, 1, 1)).burst(2);
        });
    }

    /** 通り道に木があれば、波がさらって目の前へ転がす（本物の木は残る） */
    private static void moku(FxContext c, Vec3 at, Vec3 f, Vec3 r, FxGround g, float s) {
        BlockPos miki = null;
        for (int z = 4; z > -16 && miki == null; z -= 2) {
            for (int x = -15; x <= 15 && miki == null; x += 1) {
                BlockPos p = BlockPos.containing(at.add(f.scale(z)).add(r.scale(x)).add(0, 1.5, 0));
                if (c.level.getBlockState(p).is(BlockTags.LOGS)) miki = p;
            }
        }
        if (miki == null) return;
        BlockState leaf = null;
        for (BlockPos p : BlockPos.betweenClosed(miki.offset(-2, 0, -2), miki.offset(2, 7, 2))) if (c.level.getBlockState(p).is(BlockTags.LEAVES)) leaf = c.level.getBlockState(p);
        BlockPos root = miki;
        FxStyle log = FxStyle.block(c.level.getBlockState(root), root).lit(1).glow(0).bloom(0), ha = FxStyle.block(leaf == null ? c.level.getBlockState(root) : leaf, root).lit(1).glow(0).bloom(0);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 4.2F : -7.5F, spin = i == 0 ? 7.5F : -6;
            Vec3 from = at.add(r.scale(side * s)).add(f.scale(1)).add(0, 6.5 * s, 0), v = f.scale(0.30 + 0.05 * i).add(r.scale(i == 0 ? 0.05 : 0.10)).add(0, 0.20, 0);
            boolean leaves = leaf != null;
            c.draw(i * 3, 58, (d, t, age) -> {
                Vec3 p = from.add(v.scale(age)).add(0, -0.015 * age * age, 0);
                double y = g.height(p.x, p.z) + 0.6;
                float gone = smooth((age - 40) / 18F);
                p = new Vec3(p.x, Math.max(p.y, y) - 2.4 * gone, p.z);
                d.at(p).face(f).rotX(20 + spin * Math.min(age, 30)).rotZ(26);
                d.box(log, 0.32F, 2.1F, 0.32F);
                // 根
                for (int k = 0; k < 4; k++) d.push().move(0, -2.1, 0).rotY(k * 90 + 20).rotX(62).box(log, 0.13F, 0.75F, 0.13F).pop();
                if (!leaves) return;
                d.push().move(0, 1.3, 0).box(ha, 1.5F, 0.45F, 1.5F).pop();
                d.push().move(0.1, 2.1, 0).box(ha, 1.05F, 0.45F, 1.05F).pop();
                d.push().move(0, 2.8, 0.1).box(ha, 0.55F, 0.35F, 0.55F).pop();
            });
        }
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(LivingEntity e, FxContext c, Ba b, Vec3 mark) {
        CutList l = CutList.of(e, JutsuRank.S);
        float h = b.size * b.high;
        CutList.Spot body = l.me(0, 1.35, 0);
        // 一: 柏手。正面の低い所
        l.cut(10).from(l.me(1.0, 0.35, 3.1)).to(l.me(0.6, 0.55, 2.4)).look(body).roll(-5, -1).fov(-0.05F, -0.14F);
        // 二: 鳥の目。見えない熊手が庭を描く
        if (b.high > 0.9F) l.cut(29).from(CutList.at(b.on(3, 7, 25))).to(CutList.at(b.on(-1, 10, 41))).look(CutList.at(b.on(1, 9, 0))).lookTo(CutList.at(b.on(0, 14.5, 0))).roll(-16, 4).fov(0.05F, 0.12F).free().wipe(Sakuga.Wipe.SUMI, 8, 0x17151C);
        else l.cut(29).from(l.me(1.6, 2.6, -4.6)).to(l.me(2.2, 3.0, -5.6)).look(CutList.at(b.on(0, 7, 0.5))).fov(0.08F, 0.14F).wipe(Sakuga.Wipe.SUMI, 8, 0x17151C);
        // 三: 静けさ。鹿威しが傾いて砂をこぼし、ひとつ鳴る。奥に合掌の背
        l.cut(12).from(l.me(-6.9, 0.85, -0.7)).to(l.me(-6.4, 0.80, -0.45)).look(l.me(-2.5, 1.05, 0.35)).fov(-0.04F, -0.10F).ease(CutList::linear).wipe(Sakuga.Wipe.HARAI, 7, 0xEDE6D6);
        // 三の二: 的の背ごしに。音の輪が砂紋を撫でて、こちらの足もとまで届く
        l.cut(7).from(CutList.at(b.yuka(1.7, b.reach + 2.9, 0.42))).to(CutList.at(b.yuka(1.5, b.reach + 2.5, 0.38))).look(CutList.at(b.on(-0.3, 1, 1.5))).fov(-0.10F, -0.14F).roll(-3, -2).free();
        // 四: 一歩
        l.cut(8).from(l.me(1.7, 0.28, 1.7)).to(l.me(1.45, 0.22, 1.5)).look(l.me(0.1, 0.25, -0.1)).roll(7, 3).fov(-0.12F, -0.18F);
        // 五: 正面から、巻き上がる波頭を見上げる
        l.cut(24).from(l.me(-1.7, 0.40, 3.0)).to(l.me(-2.6, 0.38, 4.9)).look(l.me(0.5, 2.6, -2)).lookTo(CutList.at(b.on(1.6, -2, 9.0 * h))).roll(6, -5).fov(0.12F, 0.30F).wipe(Sakuga.Wipe.YABURE, 7, 0xF1E7D0);
        // 六: 真横。版画の一枚
        int lr = l.side(b.on(0, 3, 0), 27, 5, 0, b.on(0, 0, 9 * h));
        l.cut(18).from(() -> b.on(lr * 26, wave(HASHIRU, b.reach) + 6, 3.2)).to(() -> b.on(lr * 24, wave(HASHIRU + 18, b.reach) + 7, 3.6)).look(CutList.at(b.on(0, -1, 6.6 * h))).lookTo(CutList.at(b.on(0, 3.6, 6.2 * h))).fov(0.10F, 0.06F).ease(CutList::linear).free().paint(Sakuga.Look.HANGA, 0x1B2436, 0xF4E6C2).wipe(Sakuga.Wipe.HARAI, 6, 0xF4E6C2);
        // 七: 的の側から。頭の上へ折れてくる波頭（ここで一枚止まる）
        l.cut(UCHI - 108).from(CutList.at(b.yuka(-3.2, b.reach + 7.5, 0.7))).to(CutList.at(b.yuka(-3.8, b.reach + 8.6, 0.6))).look(CutList.at(b.on(0.6, b.reach - 4, 6.6 * h))).lookTo(CutList.at(b.on(0.6, b.reach - 1, 5.6 * h))).roll(-6, -2).fov(0.18F, 0.26F).free();
        // 八: 砕ける。割れた波の塊と、呑まれた木が、目の前へ転がり落ちてくる
        l.cut(22).from(CutList.at(b.yuka(8.5, b.reach + 14.5, 1.1))).to(CutList.at(b.yuka(9.5, b.reach + 17.5, 1.5))).look(CutList.at(b.on(-1.5, b.reach + 1, 5.2 * h))).lookTo(CutList.at(b.on(0, b.reach + 4, 3.0))).fov(0.12F, 0.20F).roll(5, -2).free();
        // 九: 足もとへ、砂紋が引き直されてくる
        l.cut(16).from(l.me(-0.95, 0.34, -1.75)).to(l.me(-0.70, 0.26, -1.35)).look(l.me(0.35, 0.10, 2.2)).fov(-0.02F, -0.08F).roll(-4, -1).ease(CutList::linear).wipe(Sakuga.Wipe.HARAI, 6, 0xF6E6C0);
        // 十: 残心。一枚の葉
        l.cut(10).from(l.me(3.4, 0.6, 4.6)).to(l.me(2.3, 0.8, 3.0)).look(l.me(-0.5, 1.2, 0)).ease(CutList::linear).fov(-0.02F, -0.08F);
        l.out(10);
        c.after(UCHI + 27, () -> {
            Stage.shine(() -> e.position().add(b.f.scale(-6)).add(0, 4, 0), 14, HI, 0.6F, 6, 30, 26);
            // 葉が一枚
            c.emit("leaf_1").ramp(FxRamp.stops(0F, 0x4A1610, 0.4F, 0xA63A1E, 0.8F, 0xE88A3C, 1F, 0xFFD890)).matte().at(e.position().add(b.r.scale(1.5)).add(b.f.scale(2.4)).add(0, 2.6, 0)).upward(180).speed(0.012F, 0.012F).gravity(0.0006F).turbulence(0.003F, 0.4F).drag(0.985F).tumble().life(50, 50).size(0.13F).core().alpha(Curve.HOLD_FADE).burst(1);
        });
        // 一人称: 描かれる線を追う → 庭の奥 → 鹿威し → 足もと → 頭の上を越える波頭 → 走る波の背 → 折れる所 → 戻る
        l.gaze(3, 8, () -> b.on(0, Math.max(3, rake(KUMADE + 12)), 0), 0.8F).gaze(18, 16, () -> b.on(0, 28, 0), 0.9F).gaze(41, 7, () -> b.on(-3.0, 2.6, 0.9), 0.75F, -2, 0).gaze(51, 6, () -> b.on(0, 9, 1), 0.8F)
            .gaze(FUMU, 4, () -> b.on(0.4, 3.0, 0), 0.7F, 2, 0).gaze(FUMU + 8, 14, () -> b.on(1, 2.6, 11 * h), 0.95F, -4, 0.15F).gaze(HASHIRU + 4, 16, () -> b.on(0, b.reach * 0.6, 8 * h), 0.95F, 3, 0).gaze(UCHI - 8, 8, () -> b.on(0, b.reach, 2.5), 0.9F, 0, 0)
            .gaze(UCHI + 1, 4, () -> b.on(0, b.reach, 4), 0.6F, -3, 0.9F).gaze(UCHI + 20, 20, null, 0);
        l.play();
    }

    // ------------------------------------------------------------ 追撃: 砂時計

    private static void kaesu(FxContext c) {
        Ba b = new Ba(c);
        SunaNami n = new SunaNami();
        SunaNami.Jimen g = b.jimen();
        Entity e = c.entity();
        float k = Math.min(1, b.high * 1.1F), size = 3.7F * k;
        Vec3 sky = b.on(0, Math.min(b.reach * 0.6, 15), (b.high > 0.9F ? 15 : 9 * k) + 0.5);
        if (c.mine()) {
            Stage.quiet(92);
            c.after(KAERU, () -> Sakuga.hold(2, 0.04F));
        }
        Stage.sky(b.at, 160, OUDO, 6, 66, 30).glowAt(sky);
        Stage.shine(() -> sky, 90, HI, 0.4F, 6, 60, 16);
        new Sunadokei(c, b.f, sky, size).draw();
        NkSounds.play(c.level, sky, "saton.sunatsunami.tokei", 4F, 1);
        c.after(KAERU, () -> {
            NkSounds.play(c.level, b.on(0, b.reach, 3), "saton.sunatsunami.kaeru", 4F, 1);
            FxScreen.shake(0.3F, 6, b.at, 60);
        });
        // 砕けた砂が、時を戻って立ち上がる
        int life = SHIZUMU + 14 - KAERU;
        c.draw(KAERU, life, (d, t, a) -> {
            float age = a + KAERU, form = age < HIKIKAERU + 4 ? 3.9F - 1.8F * smooth((age - KAERU) / (HIKIKAERU + 4F - KAERU)) : age < SHIZUMU - 8 ? 2.1F : 2.1F + 1.8F * smooth((age - SHIZUMU + 8) / 14F);
            float gone = Math.max(1 - smooth((age - KAERU) / 5F), smooth((age - SHIZUMU + 1) / 12F));
            if (e != null) {
                Vec3 p = e.getPosition(d.partial()).subtract(b.at);
                n.hitoX = (float) -p.dot(b.r);
                n.hitoZ = (float) p.dot(b.f);
            }
            n.draw(d.at(b.at).face(b.f), g, -(float) back(age, b.reach) , form, b.size * 0.92F, b.high, gone, -age, -1);
        });
        c.every(SHIZUMU, t -> {
            if (t < HIKIKAERU) {
                // 散った粒が吸い戻される
                Vec3 to = b.on(0, b.reach + 4, 5);
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.6F).at(b.on(0, b.reach + 2, 4)).box(20, 4, 9).inward().attract(() -> to, 0.03F, 1).life(8, 16).size(0.07F, 0.17F).streak(1.5F).pickFrame().burst(16);
                return;
            }
            for (int i = 0; i < 4; i++) {
                Vec3 p = b.world(n.suso(c.rand(0.04F, 0.96F))).add(0, 0.4, 0);
                c.emit("smoke_billow").ramp(KEMURI).matte().at(p).box(1.4F, 0.3F, 0.8F).dir(b.f.scale(-1).add(0, 0.12, 0), 16).speed(0.2F, 0.5F).gravity(0.006F).drag(0.88F).life(10, 18).size(0.8F, 2.0F).sizeCurve(Curve.POP).alpha(0.75F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.4F, 0.1F, 1, 1)).burst(1);
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.7F).at(b.world(n.mine(c.rand(0.1F, 0.9F)))).box(1.6F, 0.4F, 0.8F).dir(b.f.add(0, 0.5, 0), 40).speed(0.1F, 0.35F).gravity(0.03F).life(16, 34).size(0.06F, 0.15F).pickFrame().burst(4);
            }
        });
        c.after(SHIZUMU, () -> {
            NkSounds.play(c.level, b.at, "saton.sunatsunami.shizumu", 4F, 1);
            FxScreen.shake(0.7F, 14, b.at, 60);
        });
        if (!(e instanceof LivingEntity who)) return;
        CutList l = CutList.of(who, JutsuRank.S);
        l.cut(KAERU + 9).from(l.me(1.4, 0.4, -3.2)).to(l.me(1.9, 0.35, -4.2)).look(CutList.at(sky.add(0, -5 * k, 0))).lookTo(CutList.at(sky.add(0, -3 * k, 0))).roll(-3, 3).fov(0.10F, 0.16F);
        l.cut(20).from(l.me(-7.5, 1.0, -2.5)).to(l.me(-8.5, 1.6, -3.5)).look(CutList.at(b.on(1, b.reach * 0.6, 6 * b.high))).lookTo(CutList.at(b.on(1, 4, 6 * b.high))).fov(0.08F, 0.16F).wipe(Sakuga.Wipe.KIRI, 6, 0xFFF2D4);
        l.cut(28).from(l.me(1.3, 0.5, 2.9)).to(l.me(1.8, 0.7, 4.6)).look(l.me(0, 1.4, 0)).fov(0.02F, 0.08F).roll(4, 0);
        l.out(8);
        l.gaze(2, 8, () -> sky, 0.85F, 3, 0).gaze(KAERU + 6, 8, () -> b.on(0, b.reach, 6), 0.9F, -3, 0).gaze(SHIZUMU - 10, 8, () -> b.on(0, 9, 5), 0.8F, 0, 0.4F).gaze(SHIZUMU + 8, 12, null, 0);
        l.play();
    }

    /** 天に浮く砂時計。降りてきて止まり、天地が返り、砂に還る */
    private static final class Sunadokei {
        private final FxContext c;
        private final Vec3 f, at;
        private final float size;
        private final FxModel frame = new FxModel("jutsu/sunadokei");
        private final FxStyle wood = frame.plain().lit(0.35F).glow(0.05F).bloom(0.1F);
        private final FxStyle glass = FxStyle.tile("water", "noise").uvA(2, 1).ramp(FxRamp.stops(0F, 0x6E8C8C, 0.5F, 0xC8DAD2, 1F, 0xFFFFFF)).calm(0.8F).glow(0.2F).bloom(0.2F).lit(0).soft(0).alpha(0.30F).fresnel(0.8F, 0.35F).refract();
        private final FxStyle suna = FxStyle.tile("noise", "flow").uvA(6, 2).uvB(3, 1).calm(0.45F).ramp(SUNA).heat(1.15F).glow(0).bloom(0).lit(0).soft(0).solid(true);
        private final FxStyle ito = FxStyle.tile("flow", "noise").uvA(1, 3).scrollA(0, -0.12F).ramp(SUNA).heat(1.5F).glow(0.1F).bloom(0.2F).lit(0).soft(0);

        Sunadokei(FxContext c, Vec3 f, Vec3 at, float size) {
            this.c = c;
            this.f = f;
            this.at = at;
            this.size = size;
        }

        /** 硝子の太さ。y=-1..1 */
        private static float kubi(float y) {
            float a = Math.abs(y);
            return 0.045F + 0.60F * (float) Math.pow(Mth.sin(Math.min(1, a * 1.12F) * Mth.HALF_PI * 1.28F) / 1.0F, 1.5);
        }

        void draw() {
            int end = SHIZUMU - 4;
            float tall = 22.2F / 16 * size;
            c.draw(end + 14, (d, t, age) -> {
                float in = CoreCurve.out(age / 9F), gone = smooth((age - end) / 12F), turn = 180 * CoreCurve.smooth((age - KAERU + 6) / 8F) + 9 * (float) Math.exp(-Math.max(0, age - KAERU - 2) * 0.28F) * Mth.sin(Math.max(0, age - KAERU - 2) * 0.9F);
                Vec3 p = at.add(0, 9 * (1 - in), 0);
                float er = Math.max(1 - age / 6F, gone);
                er = CoreCurve.clamp(er);
                d.at(p).face(f.scale(-1)).rotZ(turn);
                frame.draw(d, size, wood.erode(er));
                d.at(p).face(f.scale(-1)).rotZ(turn);
                // 砂: 返るまでは下が満ち、返ると上から落ちる
                float drop = CoreCurve.clamp((age - KAERU - 1) / (end - KAERU));
                float full = 0.62F, up = full * (1 - drop), low = full * drop;
                // 局所 -Y の側（返る前は下、返った後は上）
                float a = age < KAERU ? full : up, bq = age < KAERU ? 0 : low;
                suna.erode(er);
                heap(d, -1, a, tall, age >= KAERU);
                heap(d, 1, bq, tall, false);
                if (age > KAERU && drop < 1) d.beam(ito.erode(er), p, p.add(0, -tall * (0.95 - low * 0.9), 0), 0.07F * size);
                d.at(p).face(f.scale(-1)).rotZ(turn);
                d.lathe(glass.erode(er), 24, 22, (u, v, o) -> {
                    float y = v * 2 - 1;
                    o.set(kubi(y) * size * 1.0F, y * tall, 1, 1);
                });
                d.light(p, size * 5, HI, 1.2F * (1 - gone));
            });
            // 砂に還って流れる
            c.after(end, () -> c.emit("sand_grain").ramp(SUNA).matte().heat(1.6F).at(at).box(size, tall, size).dir(f.scale(-0.5).add(0, -0.4, 0), 40).speed(0.05F, 0.25F).gravity(0.02F).turbulence(0.01F, 0.3F).life(20, 44).size(0.08F, 0.2F).pickFrame().burst(160));
        }

        /** 片側の砂。side=-1 は局所の下、sag=真ん中が窪む（落ちている側） */
        private void heap(FxDraw d, int side, float fill, float tall, boolean sag) {
            if (fill <= 0.02F) return;
            d.lathe(suna, 18, 12, (u, v, o) -> {
                // v 0..0.6 = 硝子沿いの側面、0.6..1 = 上の面
                float y0 = sag ? 0.05F : 1 - 0.02F, y1 = sag ? 0.05F + fill * 1.35F : 1 - fill * 1.05F;
                float y, r;
                if (v < 0.6F) {
                    y = Mth.lerp(v / 0.6F, y0, y1);
                    r = kubi(y) * 0.94F;
                } else {
                    float q = (v - 0.6F) / 0.4F;
                    r = kubi(y1) * 0.94F * (1 - q);
                    y = y1 + (sag ? -0.12F : -0.10F) * q;
                }
                o.set(r * size, y * tall * side, 1, v < 0.6F ? 0.75F + 0.25F * u : 1.25F);
            });
        }
    }
}
