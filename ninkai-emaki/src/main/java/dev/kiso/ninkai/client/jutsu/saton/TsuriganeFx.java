package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Tsurigane.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.saton.Tsurigane;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 砂遁・釣鐘落としの見た目。時刻と撞木の振れは Tsurigane（サーバー）と同じ物を読む */
final class TsuriganeFx {
    /** 夕暮れ前の寺の空。鉛色に、低く黄ばんだ地平 */
    private static final SkyTone TASOGARE = SkyTone.of(0x23262E, 0x535663, 0xC9B48A).cloud(0.55F, 0x2A2C34, 0xE8D9B4).glow(0xFFE9BC, 0.30F).land(0xC8C0B4, 0.40F, 0.26F).dim(0.30F).haze(0.30F);
    /** 鐘の中。カメラが中にある間だけ、目の前が闇になる */
    private static final SkyTone YAMI = SkyTone.of(0x000000, 0x020203, 0x060607).cloud(0, 0, 0).land(0x6A5A44, 0.7F, 0.10F).dim(0.92F).haze(0);
    private static final Kage WARERU = Kage.of(0xE9E2D2, 0x0B0B10, 0xFFFFFF, 2).then(0x0B0B10, 0xD9CBA8, 0xFFFFFF, 1);
    private static final FxRamp KANE = FxRamp.stops(0F, 0x07070B, 0.28F, 0x1B1D26, 0.48F, 0x3D414D, 0.68F, 0x7C828F, 0.86F, 0xC9CFD8, 1F, 0xF6F8FA);
    private static final FxRamp KI = FxRamp.stops(0F, 0x1A100A, 0.3F, 0x4E3420, 0.55F, 0x8E6A42, 0.8F, 0xC7A472, 1F, 0xF2E0B8);
    private static final FxRamp NAWA = FxRamp.stops(0F, 0x15100C, 0.35F, 0x5A4730, 0.7F, 0xB59A6C, 1F, 0xEAD8AC);
    private static final FxRamp SATETSU = KuroganeFx.SATETSU;
    private static final FxRamp HIKARI = FxRamp.stops(0F, 0x6A5428, 0.4F, 0xD8B468, 0.8F, 0xFFF0C8, 1F, 0xFFFFFF);
    private static final FxRamp OTO = FxRamp.stops(0F, 0x4A4F5C, 0.5F, 0xBFC6D0, 1F, 0xFFFFFF);
    /** 模型の口の半径（ブロック） */
    private static final float KUCHI = 2.56F;

    private TsuriganeFx() {}

    static void register() {
        FxRegistry.register("saton/tsurigane/kane", TsuriganeFx::kane);
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    private static final class Ba {
        /** f=術者から鐘へ back=鐘から撞木へ（術者の横手） */
        final Vec3 at, f, r, back, foot;
        final float hang;
        final int side;
        final FxGround g;

        Ba(FxContext c) {
            at = c.pos;
            Vec3 w = c.dir.multiply(1, 0, 1);
            f = w.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : w.normalize();
            r = new Vec3(-f.z, 0, f.x);
            foot = c.entity() != null ? c.entity().position() : at.subtract(f.scale(8));
            // 撞木は、開けた側に下がる
            side = open(c, 1) >= open(c, -1) ? 1 : -1;
            back = r.scale(side * 0.80).add(f.scale(-0.60)).normalize();
            Vec3 up = at.add(0, 7.5, 0);
            HitResult h = c.level.clip(new ClipContext(up, up.add(0, 11, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
            hang = h.getType() == HitResult.Type.MISS ? 8.5F : (float) Mth.clamp(h.getLocation().y - up.y - 1, 2, 8.5);
            g = FxGround.around(c.level, at, 9);
        }

        private double open(FxContext c, int s) {
            Vec3 a = at.add(0, 2.4, 0), b = a.add(r.scale(s * 0.8 * 11)).add(f.scale(-0.6 * 11));
            return c.level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getLocation().distanceTo(a);
        }

        /** 鐘の口の高さ（地面から） */
        float taka(float t) {
            if (t < KIRU) return hang + 0.10F * Mth.sin(t * 0.5F);
            float u = Math.min(1, (t - KIRU) / (OCHI - KIRU));
            return hang * (1 - u * u);
        }

        /** 撞木の中心 */
        Vec3 ki(float t) {
            float x = hikari(t), swing = x - 1.5F;
            return at.add(back.scale(2.25 + 3.2 + x)).add(0, 1.95 + 0.045 * swing * swing, 0);
        }

        /** 撞かれる所 */
        Vec3 tsukiza() {
            return at.add(back.scale(2.3)).add(0, 1.8, 0);
        }
    }

    private static void kane(FxContext c) {
        Ba b = new Ba(c);
        if (c.mine()) {
            Stage.quiet(OWARI);
            c.after(OCHI - 3, () -> Stage.hush(3));
            c.after(TSUKU[2] - 7, () -> Stage.hush(7));
            c.after(TSUKU[2], () -> Stage.kage(WARERU, b::tsukiza));
        }
        Stage.sky(b.at, 80, TASOGARE, 8, OWARI - 26, 20).glowAt(b.at.add(b.f.scale(60)).add(0, 6, 0));
        Stage.shine(() -> b.at.add(b.f.scale(12)).add(0, 9, 0), 40, 0xFFE2B0, 0.55F, 10, OWARI - 30, 18);
        // 中にいる者（撮っているカメラも）だけが、闇を見る
        c.after(OCHI, () -> Stage.sky(b.at.add(0, 1.4, 0), 3.6F, YAMI, 1, TSUKU[2] - OCHI - 1, 1));
        uzu(c, b);
        tsurigane(c, b);
        nawa(c, b);
        naka(c, b);
        shumoku(c, b);
        c.after(OCHI, () -> ochiru(c, b));
        for (int i = 0; i < 3; i++) {
            int n = i;
            c.after(TSUKU[i], () -> tsuku(c, b, n));
        }
        c.after(TSUKU[2], () -> wareru(c, b));
        NkSounds.play(c.level, b.at.add(0, b.hang, 0), "saton.kane.katamaru", 4F, 1);
        c.after(KIRU, () -> NkSounds.play(c.level, b.at.add(0, b.hang + 7, 0), "saton.kane.tsuna", 4F, 1));
        c.after(OCHI + 6, () -> NkSounds.play(c.level, b.at.add(0, 1, 0), "saton.kane.tataku", 2.4F, 1));
        c.after(OCHI + 22, () -> NkSounds.play(c.level, b.at.add(0, 1, 0), "saton.kane.tataku", 1.6F, 1.06F));
        c.after(TSUKU[0] - 10, () -> NkSounds.play(c.level, b.ki(30), "saton.kane.kishimu", 3F, 1));
        c.after(TSUKU[2] - 13, () -> NkSounds.play(c.level, b.ki(50), "saton.kane.kishimu", 3.5F, 0.84F));
        if (c.entity() instanceof LivingEntity e) cuts(e, c, b);
    }

    // ------------------------------------------------------------ 砂鉄の渦と鐘

    /** 地面から抜けた砂鉄が、頭上で太い渦になる */
    private static void uzu(FxContext c, Ba b) {
        FxStyle obi = FxStyle.tile("flow", "noise").uvA(4, 1).uvB(2, 1).scrollA(-0.12F, 0).warp(0.35F).ramp(SATETSU).heat(1.0F).glow(0).bloom(0).lit(0.4F).soft(0.4F).edge(0.14F, 0.28F).edgeSoft(0.2F);
        FxPath path = new FxPath();
        c.draw(24, (d, t, age) -> {
            for (int i = 0; i < 5; i++) {
                float head = CoreCurve.out((age - i * 0.5F) / 10F), tail = smooth((age - 5 - i * 0.7F) / 11F);
                if (head <= 0 || tail >= 1) continue;
                path.clear();
                for (int k = 0; k <= 26; k++) {
                    float u = Mth.lerp(k / 26F, tail, head), a = Mth.TWO_PI * (i / 5F + 1.35F * u) + age * 0.05F, q = 1.2F + 5.6F * (1 - u) * (1 - 0.4F * u) + 2.6F * Mth.sin(u * Mth.PI);
                    path.add(b.at.x + Mth.cos(a) * q, b.at.y + 0.2 + (b.hang + 6.5) * u * (0.35 + 0.65 * u), b.at.z + Mth.sin(a) * q, (0.75F - 0.25F * u) * Math.min(1, Math.min(k, 26 - k) / 5F + 0.05F), 1);
                }
                d.ribbon(obi, path);
            }
        });
        // 綱の付け根。空に残る小さな砂鉄の雲
        FxStyle kumo = FxStyle.tile("noise", "flow").uvA(3, 1).scrollA(0.03F, 0).warp(0.4F).ramp(SATETSU).glow(0).bloom(0).lit(0.5F).soft(0.3F).edge(0, 0.30F);
        c.draw(KIRU + 14, (d, t, age) -> {
            float on = smooth((age - 3) / 6F), off = smooth((age - KIRU - 3) / 10F);
            if (on <= 0) return;
            for (int i = 0; i < 3; i++) d.at(b.at.add(0, b.hang + 13.4 + 0.35 * i, 0)).rotY(age * (9 - 3 * i)).rotX(6 * i - 6).ring(kumo.erode(Math.max(1 - on, off)), 0.3F, 2.6F - 0.6F * i + off * 2);
        });
        c.emit("sand_grain").ramp(SATETSU).lit(0.7F).at(b.at.add(0, 0.2, 0)).ring(5.5F, 2.5F).upward(12).speed(0.1F, 0.3F).attract(() -> b.at.add(0, b.hang + 4, 0), 0.09F, 1.4F).life(10, 18).size(0.05F, 0.12F).streak(1.4F).pickFrame().rate(18, 9);
        FxAnchor h = c.bone("hand_r");
        c.emit("sand_grain").ramp(SATETSU).lit(0.6F).at(h).sphere(0.15F).upward(24).speed(0.06F, 0.18F).life(8, 14).size(0.02F, 0.05F).pickFrame().rate(4, 10);
        // 敵の足を先に捕まえる、黒い輪
        FxStyle wa = FxStyle.tile("flow", "noise").uvA(5, 1).scrollA(0.10F, 0).ramp(SATETSU).glow(0).bloom(0).lit(0.5F).soft(0.2F).edge(0, 0.25F);
        c.draw(3, OCHI - 3, (d, t, age) -> {
            float in = CoreCurve.out(age / 6F);
            d.groundRing(wa.erode(0.15F + 0.5F * smooth((t - 0.8F) * 5)), b.at, Mth.lerp(in, 4.2F, 1.1F), Mth.lerp(in, 5.2F, 1.55F), 0.45F, b.g);
        });
    }

    private static void tsurigane(FxContext c, Ba b) {
        FxModel m = new FxModel("jutsu/tsurigane");
        FxStyle hada = m.skin(KANE).lit(0.75F).glow(0).bloom(0.1F).fresnel(0.12F, 0.3F), kuzu = m.skin(SATETSU).flow("noise", 0.5F).lit(0.6F).glow(0).bloom(0);
        int from = 2;
        c.after(from, () -> {
            m.play("tsurigane/katamaru", 1.35F);
            c.after(OCHI - from, () -> m.play("tsurigane/ochiru"));
            c.after(TSUKU[0] - from, () -> m.play("tsurigane/naru"));
            c.after(TSUKU[1] - from, () -> m.play("tsurigane/naru_b"));
            c.after(TSUKU[2] - from, () -> m.play("tsurigane/wareru"));
            c.draw(OWARI - from - 2, (d, t, a) -> {
                float age = a + from, gone = smooth((age - TSUKU[2] - 7) / 15F);
                // 着地で縁が土へ沈む
                d.at(b.at.add(0, b.taka(age) - 0.16F * smooth((age - OCHI) / 2F), 0)).face(b.back);
                if (age > KIRU && age < OCHI) d.rotZ(2.2F * Mth.sin((age - KIRU) * 1.1F));
                if (gone < 1) m.draw(d, 1, hada.erode(Math.max(gone, 1 - smooth(a / 3F))));
                if (age > TSUKU[2] + 5) {
                    // 欠片は砂鉄に戻って、粒のまま形だけ残る
                    d.at(b.at.add(0, -0.16, 0)).face(b.back);
                    m.draw(d, 1.01F, kuzu.erode(Math.max(1 - smooth((age - TSUKU[2] - 5) / 8F), smooth((age - TSUKU[2] - 13) / 10F))));
                }
            });
        });
        // 固まる欠片から零れる粒
        c.every(KIRU, t -> {
            if (t < 4) return;
            c.emit("sand_grain").ramp(SATETSU).lit(0.7F).at(b.at.add(0, b.hang + 0.4 * t, 0)).ring(2.6F, 0.4F).upward(180).speed(0.02F, 0.08F).gravity(0.03F).life(12, 24).size(0.04F, 0.10F).pickFrame().burst(5);
        });
    }

    private static FxStyle nawaStyle(float repeat) {
        return FxStyle.ghost(NkId.of("textures/jutsu/saton/kane_nawa.png")).ramp(NAWA).glow(0).bloom(0).lit(0.8F).soft(0).solid(true).window(0, 0, repeat, 1);
    }

    /** 鐘を吊る綱。斬られると、上は跳ね上がり、下は鐘に付いて落ちる */
    private static void nawa(FxContext c, Ba b) {
        FxStyle s = nawaStyle(9), s2 = nawaStyle(4);
        FxPath p = new FxPath();
        c.draw(3, KIRU + 12, (d, t, a) -> {
            float age = a + 3, on = smooth(a / 6F), cut = age - KIRU, off = smooth((cut - 4) / 7F);
            Vec3 top = b.at.add(0, b.hang + 13.6, 0), low = b.at.add(0, b.taka(age) + 6.9, 0), mid = b.at.add(0, b.hang + 9.6, 0);
            p.clear();
            for (int i = 0; i <= 12; i++) {
                float u = i / 12F;
                Vec3 q = top.lerp(cut < 0 ? low : mid, u);
                if (cut > 0) q = q.add(b.r.scale(1.5 * u * u * Mth.sin(cut * 0.9F - u * 2) * Math.exp(-cut * 0.12))).add(0, 2.4 * u * u * CoreCurve.out(cut / 4F), 0);
                p.add(q, 0.20F);
            }
            d.tube(s.erode(Math.max(1 - on, off)), p, 7);
            if (cut > 0 && off < 1) {
                p.clear();
                for (int i = 0; i <= 8; i++) {
                    float u = i / 8F;
                    p.add(low.add(b.r.scale(0.7 * u * Mth.sin(cut * 0.8F + u * 3))).add(0, 2.5 * u * (1 - 0.8 * smooth((age - OCHI) / 3F)), 0), 0.20F - 0.03F * u);
                }
                d.tube(s2.erode(off), p, 7);
            }
        });
        // 指の一閃が綱に届く
        FxStyle ha = FxStyle.strip().ramp(FxRamp.WHITE).heat(1.6F).glow(1).bloom(1.4F).soft(0), flare = FxStyle.flare().ramp(FxRamp.WHITE).glow(1).bloom(1.2F);
        c.draw(KIRU - 1, 5, (d, t, age) -> {
            Vec3 m = b.at.add(0, b.hang + 9.4, 0), v = b.r.scale(3.4).add(0, 1.3, 0);
            float o = CoreCurve.out(t * 1.8F), z = smooth(t * 1.5F - 0.5F);
            d.beam(ha.alpha(1 - t * t), m.add(v.scale(1 - 2 * o)), m.add(v.scale(1 - 2 * z)), 0.09F).billboard(flare.alpha(1 - t), m, 1.8F * (1 - 0.5F * t), 20);
        });
        c.after(KIRU, () -> c.emit("sand_grain").ramp(NAWA).matte().at(b.at.add(0, b.hang + 9.4, 0)).sphere(0.2F).outward().speed(0.06F, 0.24F).gravity(0.02F).life(14, 26).size(0.03F, 0.08F).streak(1.5F).pickFrame().burst(26));
    }

    // ------------------------------------------------------------ 鐘の中

    private static boolean inside(Ba b) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return cam.subtract(b.at).horizontalDistance() < UCHI + 0.1 && cam.y > b.at.y - 1 && cam.y < b.at.y + 6;
    }

    /** 暗闇。縁の下から光が差し、撞かれるたびに壁が白く震える */
    private static void naka(FxContext c, Ba b) {
        FxStyle kabe = FxStyle.tile("noise").uvA(7, 3).calm(0.72F).ramp(FxRamp.stops(0F, 0x000001, 0.25F, 0x0A090B, 0.5F, 0x33241A, 0.75F, 0x8C6334, 1F, 0xE0B06C)).glow(0).bloom(0).lit(0).soft(0).solid(true);
        FxStyle fuchi = FxStyle.tile("noise", "flow").uvA(9, 1).uvB(4, 1).scrollB(0.01F, 0).ramp(HIKARI).glow(1).bloom(1.1F).soft(0).edge(0, 0.42F), suji = FxStyle.strip().ramp(HIKARI).glow(1).bloom(0.4F).soft(0.3F).edge(0.42F, 0.30F).edgeSoft(0.8F), yuka = FxStyle.ring(0.95F, 0.16F).ramp(HIKARI).glow(1).bloom(0.4F);
        FxStyle yami = FxStyle.disc().ramp(FxRamp.stops(0F, 0x050304, 1F, 0x050304)).glow(0).bloom(0).lit(0).alpha(0.66F);
        FxStyle furue = FxStyle.tile("flow", "noise").uvA(12, 1).uvB(5, 1).ramp(OTO).glow(1).bloom(0.8F).soft(0).edge(0, 0.4F);
        c.draw(OCHI + 1, TSUKU[2] - OCHI - 1, (d, t, a) -> {
            if (!inside(b)) return;
            float age = a + OCHI + 1, gata = 0;
            Vec3 q = b.at.add(0, -0.05, 0);
            for (int n = 0; n < 2; n++) {
                float u = age - TSUKU[n];
                if (u < 0 || u > 14) continue;
                gata = Math.max(gata, (float) Math.exp(-u * 0.25F));
                for (int k = 0; k < 4; k++) {
                    float y = 1.4F + ((k % 2 == 0 ? 1 : -1) * (0.3F + k * 0.45F)) + u * 0.16F * (k % 2 == 0 ? 1 : -0.6F);
                    if (y > 0.1F) d.at(q.add(0, y, 0)).cylinder(furue.alpha(0.7F * gata), 2.13F - y * 0.125F, 2.11F - y * 0.125F, 0.16F);
                }
            }
            float iki = 0.85F + 0.15F * Mth.sin(age * 0.3F) + gata * 0.6F;
            // 裾は縁の光でぼうっと明るみ、囚われた影が黒く浮く。上は闇
            float hono = 0.78F * iki;
            d.at(q.add(0, -1, 0)).lathe(kabe, 36, 12, (u, v, m) -> {
                float y = 7.2F * v * v;
                m.set(2.17F - 0.125F * Math.max(0, y - 1), y, 1, Math.min(0.92F, 0.10F + hono * (float) Math.exp(-Math.max(0, y - 1) * 0.95F)));
            });
            d.at(q).cylinder(fuchi.alpha(0.95F * iki), 2.14F, 2.12F, 0.08F + 0.10F * gata);
            // 床は井戸の底のように暗く、光の輪だけが残る
            d.decal(yami, q, 2.5F, 0, 2.4F);
            d.decal(yuka.alpha(0.45F * iki), q, 2.25F, 0, 2);
            // 縁の隙から床を這う光の筋
            for (int i = 0; i < 9; i++) {
                float h = SunaNami.hash(i + 71), w = Mth.TWO_PI * (i + 0.6F * h) / 9;
                Vec3 o = new Vec3(Mth.cos(w), 0, Mth.sin(w)), e = q.add(o.scale(2.10)).add(0, 0.09, 0);
                d.beam(suji.alpha((0.18F + 0.30F * h) * iki), e, q.add(o.yRot(0.35F * (h - 0.5F)).scale(0.7 + 0.6 * h)).add(0, 0.55 + 0.7 * h, 0), 0.05F + 0.10F * h);
            }
            d.light(b.at.add(b.back.scale(-1.2)).add(0, 0.3, 0), 4.5F, 0xFFDDA0, 0.9F * iki);
        });
        c.every(TSUKU[2] - 2, t -> {
            if (t < OCHI + 1 || !inside(b)) return;
            boolean hit = t == TSUKU[0] || t == TSUKU[1];
            c.emit("sand_grain").ramp(HIKARI).at(b.at.add(0, hit ? 3 : 0.7, 0)).ring(1.6F, 1.2F).upward(180).speed(0.005F, 0.03F).gravity(0.001F).life(16, 30).size(0.010F, 0.026F).pickFrame().alpha(Curve.BELL).burst(hit ? 60 : 3);
        });
    }

    // ------------------------------------------------------------ 撞木

    private static void shumoku(FxContext c, Ba b) {
        FxModel m = new FxModel("jutsu/shumoku");
        FxStyle ki = m.skin(KI).lit(0.8F).glow(0).bloom(0), tsuna = nawaStyle(7), hiki = nawaStyle(12);
        FxStyle kumo = FxStyle.tile("noise", "flow").uvA(3, 1).scrollA(0.03F, 0).warp(0.4F).ramp(SATETSU).glow(0).bloom(0).lit(0.5F).soft(0.3F).edge(0, 0.30F);
        FxAnchor right = c.bone("hand_r"), left = c.bone("hand_l");
        FxPose pr = new FxPose(), pl = new FxPose();
        FxPath p = new FxPath();
        Vec3 dir = b.back.scale(-1);
        c.draw(SHUMOKU, OWARI - SHUMOKU, (d, t, a) -> {
            float age = a + SHUMOKU, off = smooth((age - TSUKU[2] - 9) / 11F), er = Math.max(1 - smooth(a / 7F), off);
            Vec3 at = b.ki(age);
            float tilt = (hikari(age + 0.6F) - hikari(age - 0.6F)) * 2.2F;
            d.at(at).face(dir).rotX(tilt);
            m.draw(d, 1, ki.erode(er));
            // 吊り綱は、空の二つの小さな渦から
            for (int i = 0; i < 2; i++) {
                Vec3 e = m.at(i == 0 ? "fr" : "bk"), top = b.at.add(b.back.scale(2.25 + 3.2 + 1.5 + (i == 0 ? -1.45 : 1.55))).add(0, 9.2, 0);
                if (e == null) continue;
                p.clear();
                for (int k = 0; k <= 8; k++) p.add(top.lerp(e, k / 8F), 0.09F);
                d.tube(tsuna.erode(er), p, 6);
                for (int k = 0; k < 2; k++) d.at(top.add(0, 0.2 * k, 0)).rotY(age * (12 - 5 * k)).ring(kumo.erode(Math.max(er, 0.1F)), 0.1F, 1.25F - 0.3F * k + off);
            }
            // 引き綱。術者の両手へ。三つ目を撞いたら手を離す
            Vec3 e = m.at("ushiro");
            if (e == null || !right.resolve(d.partial(), pr) || !left.resolve(d.partial(), pl)) return;
            float free = smooth((age - TSUKU[2] + 1) / 8F), grab = smooth((age - 27) / 4F);
            Vec3 h = te(pr).lerp(te(pl), 0.4), floor = b.foot.add(e.subtract(b.foot).scale(0.5)).add(0, 0.15, 0), z = floor.lerp(h, grab * (1 - free));
            // 引く間は張り、放すとたるむ
            float pull = hikari(age + 0.5F) - hikari(age - 0.5F), sag = (pull > 0.02F ? 0.25F : 1.1F) + 0.8F * free;
            p.clear();
            for (int k = 0; k <= 16; k++) {
                float u = k / 16F;
                p.add(e.lerp(z, u).add(0, -sag * 4 * u * (1 - u), 0), 0.075F);
            }
            d.tube(hiki.erode(er), p, 6);
        });
        c.emit("sand_grain").ramp(SATETSU).lit(0.7F).at(b.ki(SHUMOKU)).box(2.6F, 0.6F, 2.6F).inward().speed(0.03F, 0.10F).life(8, 14).size(0.04F, 0.10F).pickFrame().after(SHUMOKU - 3).rate(10, 7);
    }

    /** 手の場所を世界の座標で（一人称の手は視点の座標なので直す） */
    private static Vec3 te(FxPose a) {
        if (!a.view) return a.pos();
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        var u = cam.getUpVector();
        var l = cam.getLeftVector();
        var n = cam.getLookVector();
        Vec3 v = a.pos();
        return cam.getPosition().add(-l.x * v.x + u.x * v.y - n.x * v.z, -l.y * v.x + u.y * v.y - n.y * v.z, -l.z * v.x + u.z * v.y - n.z * v.z);
    }

    // ------------------------------------------------------------ 当たり

    private static void ochiru(FxContext c, Ba b) {
        NkSounds.play(c.level, b.at, "saton.kane.ochiru", 5F, 1);
        FxScreen.shake(0.75F, 12, b.at, 48);
        FxRamp dust = c.dustRamp(b.at);
        FxStyle wa = FxStyle.tile("noise", "flow").uvA(9, 1).uvB(4, 1).ramp(dust).matte().soft(0.4F).edge(0, 0.45F), hibi = FxStyle.sprite("rock_crack_2").ramp(FxRamp.stops(0F, 0x0A0806, 1F, 0x3A3026)).glow(0).bloom(0);
        c.draw(16, (d, t, age) -> {
            float q = KUCHI + 6.5F * CoreCurve.out(t);
            d.groundRing(wa.alpha(0.9F).erode(t * t), b.at, q - 0.6F, q + 1.0F, 2.0F * (1 - t) + 0.2F, b.g);
            d.warpRing(b.at.add(0, 0.6, 0), 8, CoreCurve.out(t), 0.16F, 0.7F * (1 - t));
        });
        c.decal(hibi, b.at, 4.6F, 30, 160);
        for (int i = 0; i < 18; i++) {
            float a = Mth.TWO_PI * i / 18;
            Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
            c.emit("smoke_poof").ramp(dust).matte().at(b.at.add(o.scale(KUCHI + 0.7)).add(0, 0.2, 0)).sphere(0.2F).dir(o.add(0, 0.35, 0), 14).speed(0.18F, 0.42F).drag(0.88F).life(16, 30).size(0.5F, 1.1F).sizeCurve(Curve.POP).alpha(0.75F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.4F, 0.1F, 1, 1)).burst(2);
        }
        c.debris(b.at.add(0, 0.2, 0), new Vec3(0, 1, 0), 70, 0.5F, 26, 0.24F);
    }

    /** 一撞き。音が目に見える: 空気の輪と、地面で踊る砂鉄の紋様 */
    private static void tsuku(FxContext c, Ba b, int n) {
        float s = 1 + 0.35F * n;
        Vec3 at = b.tsukiza();
        NkSounds.play(c.level, at, "saton.kane.tsuku" + (n + 1), 6F, 1);
        FxScreen.shake(0.35F + 0.25F * n, 9 + 4 * n, b.at, 56);
        if (c.mine()) FxScreen.radialBlur(0.10F + 0.08F * n, 5);
        FxStyle flare = FxStyle.flare().ramp(OTO).glow(1).bloom(1), hit = FxStyle.brushRing(0.86F, 0.10F).ramp(OTO).glow(0.8F).bloom(0.7F);
        c.draw(7, (d, t, age) -> {
            d.billboard(flare.alpha(1 - t), at, 1.6F * s * (1 - 0.6F * t), 20 * n);
            d.at(at.add(b.back.scale(0.1))).face(b.back).quad(hit.brush(1, 0.2F * n).alpha(1 - t), (0.5F + 2.0F * CoreCurve.out(t)) * s, (0.5F + 2.0F * CoreCurve.out(t)) * s);
        });
        // 鐘の胴から水平に広がる音の輪。高さを変えて三つ、間をおいて
        FxStyle wa = FxStyle.tile("noise", "flow").uvA(16, 1).uvB(7, 1).scrollA(0.01F, 0).calm(0.55F).ramp(OTO).glow(0.55F).bloom(0.5F).soft(0.4F).edge(0, 0.40F);
        for (int k = 0; k < 3; k++) {
            float y = 1.0F + 1.9F * k, reach = (9 + 3 * n) * (1 - 0.12F * k);
            c.draw(2 * k, 17, (d, t, age) -> {
                float q = 2.3F + reach * CoreCurve.out(t * 0.9F), up = 0.12F * Mth.sin(age * 1.3F);
                d.at(b.at.add(0, y + up, 0)).cylinder(wa.alpha(0.70F * (1 - t)).erode(0.15F + 0.6F * t), q, q + 0.10F, 0.30F * s);
                if (age < 12) d.warpRing(b.at.add(0, y, 0), reach, 0.2F + 0.8F * age / 12F, 0.10F, 0.45F * s * (1 - age / 12F));
            });
        }
        // 紋様: 砂鉄が跳ねて、揺れない線に集まる
        FxStyle mon = FxStyle.sprite("kane_mon").frame(n).ramp(SATETSU).glow(0).bloom(0).lit(0.3F);
        float big = 6.5F + 1.6F * n;
        c.draw(n == 2 ? 30 : 22, (d, t, age) -> d.decal(mon.alpha(0.92F).erode(Math.max(1 - smooth(age / 4F), smooth((t - 0.55F) / 0.45F))), b.at, big * (0.9F + 0.1F * CoreCurve.out(age / 5F)), 0, 2));
        c.every(n == 1 ? 9 : 5, t -> c.emit("sand_grain").ramp(SATETSU).lit(0.6F).at(b.at.add(0, 0.1, 0)).ring(3.2F + 1.2F * n, 2.4F + n).upward(14).speed(0.05F, 0.16F * s).gravity(0.03F).bounce(0.4F).life(8, 16).size(0.03F, 0.08F).pickFrame().burst(18 + 10 * n));
        // 二つ目は、地面そのものが波打って粉を噴く
        if (n == 1) {
            FxRamp dust = c.dustRamp(b.at);
            FxStyle nami = FxStyle.tile("noise", "flow").uvA(12, 1).ramp(dust).matte().soft(0.3F).edge(0, 0.4F);
            c.draw(16, (d, t, age) -> {
                for (int k = 0; k < 3; k++) {
                    float u = CoreCurve.clamp(t * 1.4F - 0.2F * k), q = KUCHI + 6.5F * u;
                    if (u > 0 && u < 1) d.groundRing(nami.alpha(0.8F).erode(0.1F + 0.9F * u * u), b.at, q, q + 0.7F, 0.9F * (1 - u), b.g);
                }
            });
            c.debris(b.at.add(b.back.scale(-3)).add(0, 0.2, 0), new Vec3(0, 1, 0), 60, 0.4F, 18, 0.20F);
        }
    }

    /** 鐘が割れる。破片は砂鉄に戻って渦を巻き、風にほどける */
    private static void wareru(FxContext c, Ba b) {
        Vec3 way = b.back.scale(-1), mid = b.at.add(0, 3, 0);
        FxRamp dust = c.dustRamp(b.at);
        FxScreen.flash(0xF4ECD8, 0.35F * FxScreen.near(b.at, 40), 4);
        FxStyle hibi = FxStyle.sprite("hari_hibi").ramp(FxRamp.WHITE).glow(1).bloom(1);
        c.draw(5, (d, t, age) -> d.at(b.tsukiza().add(b.back.scale(0.2))).face(b.back).quad(hibi.alpha(1 - t), 4.4F, 4.4F));
        c.emit("rock_chip_2").ramp(KANE).lit(0.7F).at(mid).box(1.6F, 2.6F, 1.6F).dir(way.add(0, 0.35, 0), 55).speed(0.2F, 0.75F).gravity(0.035F).bounce(0.3F).life(18, 34).size(0.10F, 0.32F).pickFrame().tumble().burst(46);
        c.emit(FxStyle.spark()).ramp(KuroganeFx.AKA).heat(1.6F).glow(1).bloom(1).at(b.tsukiza()).sphere(0.4F).dir(way.add(0, 0.3, 0), 70).speed(0.25F, 0.7F).gravity(0.03F).drag(0.96F).life(8, 18).size(0.03F, 0.06F).streak(3).burst(50);
        c.emit("smoke_poof").ramp(dust).matte().at(b.at.add(0, 0.6, 0)).ring(2.6F, 1).outward().lift(0.06F).speed(0.12F, 0.34F).drag(0.90F).life(20, 38).size(0.7F, 1.5F).sizeCurve(Curve.POP).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.4F, 0.1F, 1, 1)).burst(26);
        c.debris(b.at.add(0, 0.3, 0), way.add(0, 0.8, 0), 60, 0.7F, 40, 0.28F);
        FxStyle obi = FxStyle.tile("flow", "noise").uvA(5, 1).uvB(2, 1).scrollA(-0.12F, 0).warp(0.4F).ramp(SATETSU).glow(0).bloom(0).lit(0.45F).soft(0.4F).edge(0.16F, 0.30F).edgeSoft(0.25F);
        FxPath path = new FxPath();
        c.draw(4, 26, (d, t, age) -> {
            for (int i = 0; i < 6; i++) {
                float head = CoreCurve.out((age - i * 0.6F) / 12F), tail = smooth((age - 6 - i * 0.8F) / 14F);
                if (head <= 0 || tail >= 1) continue;
                path.clear();
                for (int k = 0; k <= 24; k++) {
                    float u = Mth.lerp(k / 24F, tail, head), a = Mth.TWO_PI * (i / 6F + 1.1F * u) + 0.4F, q = 1.6F + 5.2F * u;
                    Vec3 o = way.scale(4.5 * u * u);
                    path.add(b.at.x + o.x + Mth.cos(a) * q, b.at.y + 0.7 + 7.5 * u * (0.4 + 0.12 * i), b.at.z + o.z + Mth.sin(a) * q, (0.8F - 0.4F * u) * Math.min(1, Math.min(k, 24 - k) / 5F + 0.05F), 1);
                }
                d.ribbon(obi.erode(0.5F * t * t), path);
            }
        });
        c.emit("sand_grain").ramp(SATETSU).lit(0.7F).at(mid).ring(3, 2).tangent().lift(0.10F).speed(0.2F, 0.45F).orbit(7).gravity(-0.002F).drag(0.95F).life(18, 34).size(0.05F, 0.14F).streak(1.4F).pickFrame().alpha(Curve.HOLD_FADE).rate(26, 8);
        // しんと残る、砂鉄の降る音のない間
        c.emit("sand_grain").ramp(SATETSU).lit(0.7F).at(b.at.add(0, 7, 0)).box(6, 1.4F, 6).upward(180).speed(0.02F, 0.06F).gravity(0.012F).drag(0.98F).life(24, 40).size(0.03F, 0.08F).pickFrame().after(10).rate(8, 14);
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(LivingEntity e, FxContext c, Ba b) {
        CutList l = CutList.of(e, JutsuRank.A);
        int s = -b.side;
        Vec3 k = b.at, side = b.r.scale(s);
        // 一: 敵の足もとから見上げる。頭の真上で、鐘が組み上がり、綱が切れ、落ちてくる
        l.cut(OCHI + 3).from(CutList.at(k.add(side.scale(5.8)).add(b.f.scale(-3.4)).add(0, 0.5, 0))).to(CutList.at(k.add(side.scale(6.6)).add(b.f.scale(-4.4)).add(0, 0.7, 0))).look(CutList.at(k.add(0, b.hang * 0.62 + 1.6, 0))).lookTo(CutList.at(k.add(0, 3.0, 0))).ease(CutList::in).roll(5, 0).fov(0.18F, 0.10F).free();
        // 二: 鐘の中を、天井から見下ろす。縁から漏れる光の輪の真ん中に、囚われた影が一つ。外で綱が軋み、一撞き目が壁を駆け下りる
        l.cut(TSUKU[0] + 5 - OCHI - 3).from(CutList.at(k.add(b.back.scale(-0.85)).add(0, 4.9, 0))).to(CutList.at(k.add(b.back.scale(-0.55)).add(0, 4.1, 0))).look(CutList.at(k.add(b.back.scale(0.10)).add(0, -0.4, 0))).ease(CutList::linear).roll(-16, 10).fov(0.02F, -0.04F).free().wipe(Sakuga.Wipe.SUMI, 5, 0x08080A);
        // 三: 外。綱を引く術者と、鐘と撞木を横から。二撞き目
        Vec3 mid = b.foot.lerp(k, 0.55);
        double wide = Mth.clamp(b.foot.distanceTo(k), 7, 14);
        l.cut(TSUKU[1] + 4 - TSUKU[0] - 5).from(CutList.at(mid.add(side.scale(wide * 0.95)).add(0, 1.6, 0))).to(CutList.at(mid.add(side.scale(wide * 0.85)).add(0, 1.3, 0))).look(CutList.at(mid.add(0, 2.8, 0))).fov(0.10F, 0.06F).ease(CutList::linear).free();
        // 四: 術者の肩ごしに、大きく引いた撞木が走っていく。三撞き目
        l.cut(OWARI - TSUKU[1] - 4).from(l.me(-1.0 * b.side, 1.9, -2.3)).to(l.me(-1.7 * b.side, 1.5, -3.4)).look(CutList.at(k.add(0, 2.6, 0))).lookTo(CutList.at(k.add(0, 3.2, 0))).fov(0.10F, 0.16F).roll(-3 * b.side, 0);
        l.out(8);
        // 一人称: 固まる鐘 → 落ちる → 静かな鐘 → 撞木 → 撞座 → 割れる
        l.gaze(1, 6, () -> k.add(0, b.hang + 3, 0), 0.85F, 2, 0).gaze(KIRU + 1, 4, () -> k.add(0, 2, 0), 0.95F, -2, 0.15F).gaze(SHUMOKU, 6, () -> b.ki(28), 0.6F).gaze(TSUKU[0] - 4, 5, b::tsukiza, 0.8F).gaze(TSUKU[1] + 4, 7, () -> b.ki(58), 0.6F, 3, 0).gaze(TSUKU[2] - 3, 4, () -> k.add(0, 2.6, 0), 0.9F, -3, 0.2F).gaze(OWARI - 14, 10, null, 0);
        l.play();
    }
}
