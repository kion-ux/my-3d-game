package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Hoshinomi.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 夜の巨人・星呑みの見た目。
 * 題: 夜空が人の形に切り抜かれて、昼の空に立つ。
 * 流れ: 星の詰まった影が背後へ伸びる → 剥がれて立つ → 空と灯りの光を吸う → 膝をつき両手ですくう → 胸の中は星の海。敵は柄杓星の升に浮かぶ → 流星 → 掌の下で夜が明ける。
 * 見せ場: 星の海の一枚と、体の中を昇る朝焼け。
 */
final class HoshinomiFx {
    /** 星の無い、褪せた夕空。星はすべて巨人の中にある */
    private static final SkyTone YUU = SkyTone.of(0x33437F, 0x8A80B6, 0xF3BC92).cloud(0.42F, 0x5B5C94, 0xF7CFA8).glow(0xFFD9AE, 0.35F).land(0xB9B4DA, 0.34F, 0.20F).dim(0.22F).haze(0.12F);
    private static final SkyTone ASA = SkyTone.of(0x5E9BD6, 0xA9CDE6, 0xFFE3B0).cloud(0.40F, 0xD79C86, 0xFFF3D2).glow(0xFFE9B4, 0.55F).streak(0xFFF1CC, 0.18F).land(0xFFEAC8, 0.30F, 0.22F);
    private static final dev.kiso.ninkai.client.fx.stage.Kage YORU = dev.kiso.ninkai.client.fx.stage.Kage.of(0xF3E2BE, 0x0B0E2E, 0xFFFFFF, 2).then(0x1A2160, 0xF7E9C6, 0xFFFFFF, 2);
    /** 流星: 藍 → 青白 → 金 → 白 */
    static final FxRamp HOSHI = FxRamp.stops(0F, 0x0C1238, 0.22F, 0x24409C, 0.44F, 0x6FA6F2, 0.64F, 0xF2DDA2, 0.82F, 0xFFF3D0, 1F, 0xFFFFFF);
    /** 夜の布・夜の煙 */
    private static final FxRamp YAMI = FxRamp.stops(0F, 0x03040E, 0.25F, 0x080B24, 0.5F, 0x131A4A, 0.72F, 0x2B3C8A, 0.9F, 0x7F9CE0, 1F, 0xDDE8FF);
    private static final int AO = 0xA9C4FF, KIN = 0xFFDFA0;
    /** 柄杓星: 右, 上（ブロック）。升の四つと柄の三つ */
    private static final float[][] HISHAKU = {{-8.6F, 4.0F}, {-8.0F, -3.4F}, {-1.0F, -4.2F}, {0.4F, 2.4F}, {4.6F, 4.4F}, {8.0F, 4.0F}, {11.6F, 1.0F}};

    private HoshinomiFx() {}

    /** 自分が起こした巨人。一人称で星の海へ寄るために使う */
    @Nullable
    private static Kyojin yoru;

    static void init() {
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, e -> {
            if (yoru != null && (yoru.who.level() != Minecraft.getInstance().level || FxEngine.ticks() - yoru.start > OWARI + 8)) yoru = null;
            if (yoru != null && yoru.hiku > 0.002F && e.usedConfiguredFov()) e.setFOV(e.getFOV() * (1 - 0.46F * yoru.hiku * Minecraft.getInstance().options.fovEffectScale().get().floatValue()));
        });
    }

    static void register() {
        init();
        FxRegistry.register("eiton/hoshinomi/kyojin", HoshinomiFx::kyojin);
    }

    // ------------------------------------------------------------ 巨人

    static final class Kyojin extends YoruGl.Mado {
        final LivingEntity who;
        final Vec3 moto, at, f, ne;
        final float k, start;
        float now, chiru, age, hiku;
        /** 立ち上がる場所は、すくう場所よりどれだけ後ろか */
        static final double USHIRO = 20;

        Kyojin(LivingEntity who, Vec3 moto, Vec3 at, Vec3 f, float k) {
            super("jutsu/yoru_kyojin");
            this.who = who;
            this.moto = moto;
            this.at = at;
            this.f = f;
            this.k = k;
            ne = at.subtract(f.scale(TODOKU * k));
            start = FxEngine.ticks();
            body.animator.play("yoru_kyojin/hoshinomi");
            se = (float) SE * k;
            jiku = new Vec3(f.x * 0.5, 1, f.z * 0.5).normalize();
            muki = f.scale(-1);
            ashi = moto;
        }

        /** 影の長さ（足元から頭まで） */
        static float nobi(float t, float se) {
            return se * 1.02F * (0.03F + 0.97F * CoreCurve.out(t / 13));
        }

        @Override
        boolean ugoku(float t, Vec3 cam) {
            float dt = Mth.clamp(t - start - age, 0, 3);
            age = t - start;
            if (age > OWARI + 6) {
                if (yoru == this) yoru = null;
                return false;
            }
            // 立ち切る前に術者が倒れたら、影は千切れて消える
            boolean gone = who == null || who.isRemoved() || !who.isAlive();
            if (gone && age < SUKUU || chiru > 0) chiru += dt / 14;
            if (chiru >= 1) {
                hiku = 0;
                return false;
            }
            kake = chiru;
            Vec3 me = gone ? moto : who.getPosition(Kage.partial());
            // 立つ: 足元を軸に、仰向けから起きる。足元はすくう所へ手が届く位置へ移る
            float up = CoreCurve.clamp((age - OKIRU) / (TATSU - OKIRU - 2F)), tilt = 90 * (1 - up * up * (3 - 2 * up)), go = CoreCurve.smooth((age - OKIRU) / 26F), back = CoreCurve.smooth((age - HANATSU - 6) / 20F);
            Vec3 last = me.subtract(f.scale(21 * k));
            // 立ち上がるのは影の先。膝をつく時に、一歩踏み込んで覆いかぶさる
            ashi = moto.lerp(ne.subtract(f.scale(USHIRO * k * (1 - CoreCurve.smooth((age - HIZA - 5) / 16F)))), go).lerp(last, back);
            YoruGl.oku(sugata, f, tilt, 8 * k);
            karada = age >= OKIRU;
            float drink = CoreCurve.smooth((age - TATSU) / 20F);
            hoshi = 0.55F + 0.45F * drink;
            ginga = 0.30F + 0.85F * drink;
            nagare = drink;
            uzu = Mth.sin(Mth.PI * CoreCurve.clamp((age - TATSU - 2) / 24F)) * 0.6F + Mth.sin(Mth.PI * CoreCurve.clamp((age - MUNE) / 22F)) * 0.5F;
            nijimi = 0.85F * CoreCurve.smooth((age - OKIRU) / 6F);
            fuchi = 0.55F + 0.45F * drink;
            float dawn = (age - KAZASU - 11) / 27F;
            ake = dawn <= 0 ? 0 : 0.01F + 0.92F * (0.35F * dawn + 0.65F * CoreCurve.smooth(dawn)) + Math.max(0, dawn - 1) * 2;
            // 地の影: はじめに伸び、体が離れるにつれて薄れる。夜が明けると長い影になって戻り、足元まで縮む
            if (age < TATSU) {
                kage(moto);
                nagasa = nobi(age, se);
                kosa = Math.min(1, age / 2F) * (1 - CoreCurve.smooth((age - OKIRU - 6) / 16F));
                haba = 0.12F;
            } else {
                kage(me);
                float r = CoreCurve.smooth((age - KAZASU - 14) / 22F);
                nagasa = Mth.lerp(r, se * 0.9F, 1.9F);
                kosa = CoreCurve.smooth((age - KAZASU - 8) / 8F) * (1 - CoreCurve.smooth((age - OWARI + 4) / 8F));
                haba = 0.12F;
            }
            // 胸の近くにある目は、星の海の中にいる
            nakaR = 21 * k;
            // 自分の目からも、振り仰いだまま星の海へ引き込まれる
            boolean fp = FxAnchor.firstPerson(who);
            hiku = fp && !gone ? CoreCurve.smooth((age - IRERU - 3) / 7F) * (1 - CoreCurve.smooth((age - HANATSU + 3) / 4F)) : 0;
            naka = age > IRERU - 6 && age < HANATSU + 1 ? 1 - CoreCurve.smooth((float) ((cam.distanceTo(mune()) - 28 * k) / (4 * k))) : 0;
            if (fp) {
                naka = hiku;
                if (naka > 0.98F) karada = false;
            }
            return true;
        }

        private void kage(Vec3 p) {
            super.ne = p;
        }

        Vec3 hone(String b, double fw, double up) {
            Vec3 p = body.worldPos(b);
            return p == null ? ashi.add(f.scale(fw * k)).add(0, up * k, 0) : p;
        }

        Vec3 kao() {
            return hone("kao", 6, 56);
        }
    }

    /** p の真下（真上）の地面。無ければ高さ y */
    private static Vec3 chi(FxContext c, Vec3 p, double y) {
        HitResult h = c.level.clip(new ClipContext(new Vec3(p.x, y + 5, p.z), new Vec3(p.x, y - 14, p.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return new Vec3(p.x, h.getType() == HitResult.Type.MISS ? y : h.getLocation().y, p.z);
    }

    // ------------------------------------------------------------ 場面

    private static void kyojin(FxContext c) {
        if (!(c.entity() instanceof LivingEntity me)) return;
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), at = c.target, r = new Vec3(-f.z, 0, f.x);
        float k = Mth.clamp(c.param(0, 1), 0.1F, 1);
        Kyojin g = new Kyojin(me, c.pos, at, f, k);
        boolean mado = YoruGl.usable();
        if (c.mine()) yoru = g;
        if (mado) YoruGl.add(g);
        else KyojinKae.kaku(c, g);
        Stage.sky(at, 300, YUU, 30, KAZASU - 24, 26).glowAt(at.add(f.scale(-200)).add(0, 20, 0));
        c.after(KAZASU + 4, () -> Stage.sky(at, 300, ASA, 16, 22, 36).glowAt(at.add(f.scale(200)).add(0, 26, 0)));
        nobiru(c, g);
        tatsu(c, g);
        suu(c, g);
        sukuu(c, g, r);
        umi(c, g, r);
        hanatsu(c, g);
        ake(c, g, me);
        oto(c, g);
        if (c.mine()) misu(c, g);
        cuts(me, c, g, r);
    }

    private static void misu(FxContext c, Kyojin g) {
        Stage.quiet(OWARI - 6);
        c.after(HANATSU - 7, () -> Stage.hush(6));
        c.after(HANATSU - 5, () -> Sakuga.hold(4, 0.06F));
        c.after(OCHIRU, () -> Stage.kage(YORU, () -> g.at));
        c.after(OCHIRU + 7, () -> Sakuga.look(Sakuga.Look.HANGA, 2, 8, 8, 0x0A0C2C, 0xF6DDA8));
    }

    /** 影が背後へ走る: 縁を伝う塵と、縁からこぼれる星 */
    private static void nobiru(FxContext c, Kyojin g) {
        FxRamp dust = c.dustRamp(c.pos);
        for (int i = 1; i < 13; i++) {
            int n = i;
            c.after(i, () -> {
                float s = Kyojin.nobi(n, g.se);
                Vec3 p = chi(c, c.pos.subtract(g.f.scale(s)), c.pos.y);
                c.emit("dust_kick").ramp(dust).matte().at(p).ring(5 * g.k * (0.3F + s / g.se), 1).dir(g.f.scale(-1).add(0, 0.5, 0), 30).speed(0.10F, 0.30F).drag(0.88F).life(12, 22).size(0.6F, 1.5F).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).burst(7);
                c.emit(FxStyle.flare()).ramp(HOSHI).glow(1).bloom(0.8F).at(p).ring(7 * g.k, 2).upward(20).speed(0.05F, 0.16F).gravity(-0.002F).drag(0.95F).life(14, 30).size(0.10F, 0.24F).alpha(Curve.BELL).burst(4);
            });
        }
    }

    /** 剥がれて立つ: 体から夜がしずくになって落ち、足元の草が外へなびく */
    private static void tatsu(FxContext c, Kyojin g) {
        for (int i = OKIRU + 2; i < TATSU + 4; i += 2) {
            c.after(i, () -> {
                Vec3 a = g.hone("ooi", 0, 48), b = g.hone("kao", 3, 60);
                c.emit("ink_drip").ramp(YAMI).heat(0.5F).glow(0.05F).at(a).sphere(9 * g.k).upward(180).speed(0, 0.06F).gravity(0.035F).life(20, 40).size(0.5F * g.k, 1.4F * g.k).streak(1.4F).alpha(Curve.HOLD_FADE).burst(5);
                c.emit(FxStyle.flare()).ramp(HOSHI).glow(1).bloom(1).at(b).sphere(7 * g.k).upward(180).speed(0, 0.05F).gravity(0.012F).life(24, 50).size(0.12F, 0.34F).alpha(Curve.BELL).burst(6);
            });
        }
        c.after(TATSU - 2, () -> {
            FxRamp dust = c.dustRamp(g.ne);
            Vec3 tatsu = chi(c, g.ne.subtract(g.f.scale(Kyojin.USHIRO * g.k)), g.ne.y);
            c.emit("smoke_sand").ramp(dust).matte().at(tatsu).ring(7 * g.k, 2).outward().speed(0.3F * g.k, 0.8F * g.k).drag(0.90F).life(20, 38).size(1.4F * g.k, 3.4F * g.k).sizeCurve(Curve.POP).erode(Curve.of(0, 0, 0.45F, 0.1F, 1, 1)).burst(26);
            FxScreen.shake(0.30F, 10, g.ne, 90);
        });
        // 踏み込んだ一歩が地を打つ
        c.after(HIZA + 19, () -> {
            FxRamp dust = c.dustRamp(g.ne);
            c.emit("smoke_sand").ramp(dust).matte().at(g.ne).ring(8 * g.k, 2).outward().speed(0.4F * g.k, 1.0F * g.k).drag(0.90F).life(20, 40).size(1.6F * g.k, 3.8F * g.k).sizeCurve(Curve.POP).erode(Curve.of(0, 0, 0.45F, 0.1F, 1, 1)).burst(26);
            FxScreen.shake(0.42F, 10, g.ne, 90);
        });
    }

    /** 空と灯りの光が、胸へ吸い込まれる */
    private static void suu(FxContext c, Kyojin g) {
        // 近くの灯り
        List<Vec3> hi = new ArrayList<>();
        BlockPos o = BlockPos.containing(g.at.lerp(c.pos, 0.5));
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-16, -5, -16), o.offset(16, 7, 16))) {
            BlockState b = c.level.getBlockState(p);
            if (hi.size() < 24 && !b.isAir() && b.getLightEmission(c.level, p) > 6) hi.add(Vec3.atCenterOf(p));
        }
        for (int i = TATSU + 1; i < HIZA + 2; i++) {
            int n = i;
            c.after(i, () -> {
                float w = (n - TATSU) / (float) (HIZA - TATSU);
                Vec3 m = g.mune();
                // 空じゅうから。尾を引く星の筋
                c.emit(FxStyle.spark()).ramp(HOSHI).glow(1).bloom(1.1F).at(m).sphere(62 * g.k, 0.35F).inward().speed(1.0F * g.k, 2.2F * g.k).attract(g::mune, 0.10F * g.k + 0.12F * w, 4 * g.k).drag(0.985F).life(16, 30).size(0.16F * g.k, 0.42F * g.k).streak(3.2F).alpha(Curve.of(0, 0, 0.2F, 1, 1, 1)).burst(16);
                if (n % 2 == 0) for (Vec3 p : hi) {
                    c.emit(FxStyle.glow()).ramp(FxRamp.GOLD).glow(1).bloom(0.8F).at(p).sphere(0.2F).upward(30).speed(0.1F, 0.3F).attract(g::mune, 0.12F, 4).drag(0.97F).life(26, 40).size(0.05F, 0.12F).trail(FxStyle.strip().ramp(FxRamp.GOLD).glow(1), 0.05F, 7).burst(1);
                }
            });
        }
    }

    // ------------------------------------------------------------ すくう

    private static void sukuu(FxContext c, Kyojin g, Vec3 r) {
        FxRamp dust = c.dustRamp(g.at);
        // 掌が近づくと、地に手の影が落ちて寄る
        for (int i = UTSU; i < SUKUU; i++) {
            int n = i;
            c.after(i, () -> {
                float u = (n - UTSU) / (float) (SUKUU - UTSU), out = Mth.lerp(u, 13F, 5F) * g.k;
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 p = chi(c, g.at.add(r.scale(s * out)), g.at.y);
                    c.emit("dust_kick").ramp(dust).matte().at(p).box(1.5F * g.k, 0.2F, 4.5F * g.k).dir(r.scale(-s).add(0, 0.8, 0), 26).speed(0.18F, 0.5F).drag(0.88F).life(14, 26).size(0.9F, 2.4F * Math.max(0.5F, g.k)).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).burst(7);
                    c.emit("rock_chip_" + (1 + n % 4)).ramp(dust).matte().at(p).box(1, 0.2F, 4 * g.k).dir(r.scale(-s).add(0, 1.4, 0), 30).speed(0.25F, 0.7F).gravity(0.045F).life(16, 30).size(0.12F, 0.34F).spin(-20, 20).bounce(0.3F).burst(6);
                }
            });
        }
        c.after(SUKUU, () -> {
            FxScreen.shake(0.9F, 16, g.at, 80);
            float s = Math.max(0.5F, g.k);
            c.emit("smoke_sand").ramp(dust).matte().at(g.at).ring(4 * s, 2).outward().speed(0.25F, 0.8F * s).lift(0.12F).drag(0.89F).life(26, 50).size(1.4F * s, 3.4F * s).sizeCurve(Curve.POP).erode(Curve.of(0, 0, 0.4F, 0.08F, 1, 1)).burst(30);
            c.emit("rock_burst").ramp(dust).matte().at(g.at.add(0, 1, 0)).ring(3 * s, 1).upward(30).speed(0.3F, 0.7F).gravity(0.03F).life(16, 26).size(1.6F * s, 2.8F * s).burst(7);
            FxGround ji = c.with(g.at, g.f, 1).ground(26);
            c.draw(16, (d, t, age) -> d.groundRing(FxStyle.sprite("dust_ring").ramp(dust).matte().erode(t), g.at, 3 * s + 16 * s * CoreCurve.out(t), 7 * s + 18 * s * CoreCurve.out(t), 1.6F * s * (1 - t), ji));
        });
        // 持ち上がる掌の間から、土と小石がこぼれる
        for (int i = SUKUU + 1; i < MUNE + 2; i++) {
            int n = i;
            c.after(i, () -> {
                Vec3 p = michi(g.ne, g.f, g.k, n).add(0, -2.4 * g.k, 0);
                float s = Math.max(0.4F, g.k), left = 1 - (n - SUKUU) / (float) (MUNE - SUKUU + 3);
                c.emit("dust_kick").ramp(dust).matte().at(p).ring(3.0F * s, 2).upward(180).speed(0, 0.10F).gravity(0.020F).drag(0.97F).life(14, 26).size(0.7F * s, 1.7F * s).erode(Curve.of(0, 0.05F, 0.4F, 0.2F, 1, 1)).burst(1 + (int) (4 * left));
                c.emit("sand_grain").ramp(dust).matte().at(p).ring(3.4F * s, 2.4F).upward(180).speed(0.02F, 0.14F).gravity(0.045F).life(20, 36).size(0.10F, 0.24F).streak(0.9F).burst(3 + (int) (12 * left));
                c.emit("rock_chip_" + (1 + n % 4)).ramp(dust).matte().at(p).ring(3.2F * s, 2).upward(180).speed(0, 0.12F).gravity(0.05F).life(24, 44).size(0.16F, 0.5F * s).spin(-16, 16).bounce(0.25F).burst(1 + (int) (4 * left));
            });
        }
        // 胸へ入る: 水面のように夜空が波立つ
        c.after(MUNE + 2, () -> {
            FxStyle nami = FxStyle.brushRing(0.86F, 0.07F).ramp(HOSHI).glow(0.8F).bloom(0.9F).soft(0);
            c.draw(24, (d, t, age) -> {
                Vec3 m = g.hone("mune", 4, 33);
                d.at(m.add(g.f.scale(0.6 * g.k))).face(g.f);
                for (int i = 0; i < 3; i++) {
                    float u = CoreCurve.clamp((age - i * 4) / 15F);
                    if (u > 0 && u < 1) d.quad(nami.heat(1.1F - 0.5F * u).alpha(1 - u * u).brush(1, i * 0.3F), (3 + 12 * CoreCurve.out(u)) * g.k, (2.4F + 9 * CoreCurve.out(u)) * g.k);
                }
            });
        });
    }

    // ------------------------------------------------------------ 星の海

    /** 胸の前に浮いている者 */
    private static List<LivingEntity> toraware(FxContext c, Kyojin g) {
        Vec3 m = michi(g.ne, g.f, g.k, 140);
        List<LivingEntity> l = c.level.getEntitiesOfClass(LivingEntity.class, new AABB(m, m).inflate(13 * g.k + 2));
        l.removeIf(e -> e == g.who || e.getY() < g.at.y + 9 * g.k || !e.isAlive());
        return l;
    }

    private static void umi(FxContext c, Kyojin g, Vec3 r) {
        FxStyle ito = FxStyle.strip().ramp(HOSHI).heat(0.9F).glow(1).bloom(0.7F).soft(0), kira = FxStyle.flare().ramp(HOSHI).glow(1).bloom(1.2F).soft(0), maru = FxStyle.glow().ramp(HOSHI).heat(0.7F).bloom(0.7F).soft(0);
        c.draw(IRERU - 2, HANATSU - IRERU + 3, (d, t, age) -> {
            float a = age + IRERU - 2, off = CoreCurve.smooth((a - HANATSU + 1) / 2);
            Vec3 m = michi(g.ne, g.f, g.k, 140);
            Vec3[] q = new Vec3[HISHAKU.length];
            for (int i = 0; i < q.length; i++) {
                float w = 0.25F * Mth.sin(a * 0.05F + i * 1.7F);
                q[i] = m.add(r.scale(HISHAKU[i][0] * g.k)).add(0, (HISHAKU[i][1] + w) * g.k, 0).subtract(g.f.scale(3.4 * g.k));
                float on = CoreCurve.back((a - IRERU - i * 2) / 5F) * (1 - off), tw = 0.85F + 0.25F * Mth.sin(a * 0.7F + i * 2.3F);
                if (on <= 0) continue;
                d.billboard(maru.alpha(0.5F * on), q[i], 1.5F * g.k * on, 0);
                d.billboard(kira.heat(1.1F).alpha(on), q[i], (1.15F + 0.35F * (i % 3 == 0 ? 1 : 0)) * tw * g.k * on, 12 + i * 9);
            }
            // 星から星へ、線が引かれてゆく
            int[][] sen = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {3, 4}, {4, 5}, {5, 6}};
            for (int i = 0; i < sen.length; i++) {
                float u = CoreCurve.smooth((a - IRERU - 4 - i * 2.4F) / 5F) * (1 - off);
                if (u > 0) d.beam(ito.alpha(0.85F), q[sen[i][0]], q[sen[i][0]].lerp(q[sen[i][1]], u), 0.07F * g.k);
            }
            // 升の中の者も、ひとつの星として結ばれる
            List<LivingEntity> l = toraware(c, g);
            for (int i = 0; i < l.size() && i < 8; i++) {
                Vec3 p = l.get(i).getPosition(d.partial()).add(0, l.get(i).getBbHeight() * 0.55, 0);
                float u = CoreCurve.smooth((a - IRERU - 18 - i * 2) / 6F) * (1 - off);
                if (u <= 0) continue;
                d.beam(ito.alpha(0.45F), q[i % 4], q[i % 4].lerp(p, u), 0.045F * g.k);
                d.billboard(maru.alpha(0.35F * u), p, l.get(i).getBbHeight() * 1.1F, 0);
                d.light(p, 7, AO, 1.4F * u);
            }
            d.light(m, 20 * g.k, AO, 1.0F);
        });
        // ゆっくり流れる星の塵
        c.after(IRERU, () -> c.emit(FxStyle.glow()).ramp(HOSHI).glow(1).bloom(0.7F).at(michi(g.ne, g.f, g.k, 140)).box(15 * g.k, 9 * g.k, 7 * g.k).dir(r, 24).speed(0.02F, 0.07F).drag(1).life(18, 34).size(0.03F, 0.10F).alpha(Curve.BELL).rate(6, HANATSU - IRERU - 6));
    }

    // ------------------------------------------------------------ 流星

    private static void hanatsu(FxContext c, Kyojin g) {
        FxStyle o = FxStyle.tile("flow", "noise").uvA(2, 1).scrollA(-0.12F, 0).ramp(HOSHI).glow(0.8F).bloom(1).soft(0).edge(0.10F, 0.22F), shin = FxStyle.strip().ramp(HOSHI).heat(1.25F).glow(1).bloom(1.1F).soft(0), kira = FxStyle.flare().ramp(HOSHI).heat(1.2F).glow(1).bloom(1.3F).soft(0), maru = FxStyle.glow().ramp(HOSHI).heat(1).bloom(1).soft(0);
        c.after(HANATSU, () -> {
            FxScreen.shake(0.45F, 8, g.at, 90);
            // 捕らえた者が、本物の流星になる
            for (LivingEntity e : toraware(c, g)) {
                List<Vec3> ato = new ArrayList<>();
                boolean[] hit = {false};
                float[] when = {0};
                c.draw(30, (d, t, age) -> {
                    Vec3 p = e.getPosition(d.partial()).add(0, e.getBbHeight() * 0.5, 0);
                    if (!hit[0] && age > 3 && (e.onGround() || e.isRemoved() || p.y < g.at.y + 2.2)) {
                        hit[0] = true;
                        when[0] = age;
                        ochiru(c, chi(c, p, g.at.y), 1.25F * Math.max(0.6F, g.k));
                    }
                    if (!hit[0]) {
                        ato.add(p);
                        while (ato.size() > 40) ato.remove(0);
                    }
                    float gone = hit[0] ? CoreCurve.smooth((age - when[0]) / 7F) : 0;
                    if (gone < 1 && ato.size() > 1) hiku(d, o, shin, ato, 0.9F * Math.max(0.6F, g.k), gone);
                    if (!hit[0]) {
                        d.billboard(maru.alpha(0.9F), p, 2.6F * Math.max(0.6F, g.k), 0);
                        d.billboard(kira.alpha(1), p, 2.4F * Math.max(0.6F, g.k), age * 14);
                        d.light(p, 14, AO, 3);
                    }
                });
            }
        });
        // 誰も入っていない星も、一緒に降る
        for (int i = 0; i < NAGARE; i++) {
            Vec3 q = nagare(g.at, g.k, i), to = chi(c, q, g.at.y);
            int land = nagareToki(i), fly = 8 + i % 3;
            float s = (0.45F + 0.30F * ((i * 7) % 5) / 4F) * Math.max(0.6F, g.k);
            Vec3[] from = {null};
            c.draw(land - fly, fly + 7, (d, t, age) -> {
                if (from[0] == null) from[0] = g.hone("mune", 7, 31).add(tadayou(to.hashCode(), age).scale(g.k * 0.8));
                float u = age / fly, gone = u > 1 ? CoreCurve.smooth((age - fly) / 6F) : 0;
                List<Vec3> l = new ArrayList<>();
                for (int n = 0; n <= 10; n++) {
                    float w = Mth.clamp(u - 0.42F * (1 - n / 10F), 0, 1);
                    l.add(from[0].lerp(to, w * w * (0.35F + 0.65F * w)));
                }
                if (gone < 1) hiku(d, o, shin, l, s, gone);
                if (u < 1) {
                    Vec3 p = l.get(10);
                    d.billboard(maru.alpha(0.8F), p, 1.7F * s, 0);
                    d.billboard(kira.alpha(1), p, 2.3F * s, age * 16);
                }
            });
            c.after(land, () -> ochiru(c, to, s));
        }
    }

    /** 流星の尾 */
    private static void hiku(FxDraw d, FxStyle o, FxStyle shin, List<Vec3> l, float s, float gone) {
        FxPath p = new FxPath(), q = new FxPath();
        int n = l.size();
        for (int i = 0; i < n; i++) {
            float u = i / (float) (n - 1);
            p.add(l.get(i), s * (0.10F + 0.90F * u * u) * (1 - 0.5F * gone));
            q.add(l.get(i), s * 0.22F * u * (1 - gone));
        }
        d.ribbon(o.heat(0.95F).erode(gone), p);
        d.ribbon(shin.alpha(1 - gone), q);
    }

    /** 落ちた所。青白い星の火が咲いて、地に星屑の輪を残す */
    private static void ochiru(FxContext c, Vec3 at, float s) {
        FxRamp dust = c.dustRamp(at);
        NkSounds.play(c.level, at, "eiton.hoshinomi.ryuusei", 1.6F + s, 1.25F - 0.3F * s);
        FxScreen.shake(0.35F + 0.4F * s, 9, at, 50);
        FxStyle spokes = FxStyle.spokes(9, 0.10F, 0.8F).ramp(HOSHI).glow(1).bloom(1.1F).soft(0), ring = FxStyle.brushRing(0.86F, 0.10F).ramp(HOSHI).glow(0.8F).bloom(0.8F), kuzu = FxStyle.sprite("light_sparkle").ramp(HOSHI).glow(0.9F).bloom(0.8F);
        c.draw(12, (d, t, age) -> {
            Vec3 p = at.add(0, 0.6 * s, 0);
            if (t < 0.6F) d.billboard(spokes.heat(1.3F - t).alpha(1 - t / 0.6F), p, (2.2F + 4.4F * CoreCurve.out(t * 1.6F)) * s, at.hashCode() % 90);
            d.decal(ring.heat(1.1F - 0.5F * t).alpha(1 - t * t).brush(1, 0), at, (1.2F + 5.2F * CoreCurve.out(t)) * s, at.hashCode() % 360, 2.5F);
            d.light(p, 11 * s, AO, 3.2F * (1 - t));
        });
        // 焼け跡に残る星屑。ゆっくり瞬いて消える
        c.draw(3, 54, (d, t, age) -> d.decal(kuzu.frame((age * 0.4F) % 8).heat(1 - 0.5F * t).alpha(CoreCurve.clamp(age / 4) * (1 - t * t)), at, 2.4F * s, at.hashCode() % 360, 2));
        c.emit("dust_kick").ramp(dust).matte().at(at).ring(0.8F * s, 0.5F).outward().speed(0.15F, 0.5F * s).lift(0.12F).drag(0.88F).life(14, 30).size(0.8F * s, 2.0F * s).sizeCurve(Curve.POP).erode(Curve.of(0, 0, 0.45F, 0.1F, 1, 1)).burst(12);
        c.emit("rock_chip_2").ramp(dust).matte().at(at).sphere(0.6F * s).upward(48).speed(0.3F, 0.9F * s).gravity(0.05F).life(18, 34).size(0.10F, 0.32F * s).spin(-20, 20).bounce(0.35F).burst(10);
        c.emit(FxStyle.spark()).ramp(HOSHI).glow(1).bloom(1).at(at.add(0, 0.4, 0)).sphere(0.4F).upward(62).speed(0.35F, 1.1F * s).gravity(0.03F).drag(0.95F).life(12, 28).size(0.05F, 0.12F).streak(2.4F).alpha(Curve.FADE).burst(20);
    }

    // ------------------------------------------------------------ 夜明け

    private static void ake(FxContext c, Kyojin g, LivingEntity me) {
        c.after(KAZASU + 8, () -> {
            Stage.shine(() -> g.at.add(g.f.scale(60)).add(0, 22, 0), 60, KIN, 0.6F, 14, 14, 26);
            // 明けた所から、夜が金の塵になってほどける
            for (int i = 0; i < 26; i++) {
                int n = i;
                c.after(i, () -> {
                    float h = Mth.clamp(g.ake, 0, 1) * g.se * 0.62F;
                    Vec3 p = g.ashi.add(g.f.scale(6 * g.k)).add(0, h, 0);
                    c.emit(FxStyle.glow()).ramp(FxRamp.GOLD).glow(1).bloom(0.8F).at(p).box(11 * g.k, 1.5F * g.k, 9 * g.k).upward(60).speed(0.03F, 0.12F).gravity(-0.002F).turbulence(0.01F, 0.3F).drag(0.98F).life(30, 60).size(0.05F, 0.16F).alpha(Curve.BELL).burst(9);
                    if (n % 3 == 0) c.emit("shadow_wisp").ramp(YAMI).heat(0.4F).glow(0.05F).at(p).box(9 * g.k, 1, 7 * g.k).upward(40).speed(0.05F, 0.12F).drag(0.96F).life(18, 32).size(1.2F * g.k, 2.6F * g.k).erode(Curve.of(0, 0, 1, 1)).burst(3);
                });
            }
        });
    }

    // ------------------------------------------------------------ 音

    private static void oto(FxContext c, Kyojin g) {
        NkSounds.play(c.level, c.pos, "eiton.hoshinomi.nobiru", 3F, 1F);
        c.after(OKIRU - 1, () -> NkSounds.play(c.level, g.ne, "eiton.hoshinomi.tatsu", 6F, 1F));
        c.after(TATSU, () -> NkSounds.play(c.level, g.ne, "eiton.hoshinomi.suu", 6F, 1F));
        c.after(HIZA + 8, () -> NkSounds.play(c.level, g.ne, "eiton.hoshinomi.hiza", 6F, 1F));
        c.after(SUKUU - 6, () -> NkSounds.play(c.level, g.at, "eiton.hoshinomi.sukuu", 6F, 1F));
        c.after(IRERU - 4, () -> NkSounds.play(c.level, g.at.add(0, 12, 0), "eiton.hoshinomi.umi", 6F, 1F));
        c.after(HANATSU, () -> NkSounds.play(c.level, g.at.add(0, 10, 0), "eiton.hoshinomi.hanatsu", 6F, 1F));
        c.after(KAZASU + 4, () -> NkSounds.play(c.level, c.pos, "eiton.hoshinomi.akeru", 5F, 1F));
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(LivingEntity e, FxContext c, Kyojin g, Vec3 r) {
        CutList l = CutList.of(e, JutsuRank.S);
        float k = g.k;
        Vec3 at = g.at, f = g.f, mid = g.ne.add(0, 30 * k, 0);
        int lr = l.side(at, 52 * k, 9 * k, 14 * k, mid);
        // 一: 真上から。小さな術者の背から、星の詰まった影が走る
        l.cut(14).from(l.me(5 * k, 15 * k + 3, 7 * k)).to(l.me(9 * k, 36 * k + 3, -8 * k)).look(l.me(0, 0, -5 * k)).lookTo(l.me(0, 0, -27 * k)).roll(-10, -3).fov(-0.02F, 0.10F).free();
        // 二: 的の向こうの低い所から。敵の肩越しに、術者の背後で夜が起き上がる
        Vec3 tatsu = g.ne.subtract(f.scale(Kyojin.USHIRO * k));
        l.cut(28).from(l.aim(at, lr * 2.6, 0.9, -4.6)).to(l.aim(at, lr * 4.4, 0.7, -8.5)).look(() -> e.position().add(0, 7 * k, 0)).lookTo(CutList.at(tatsu.add(0, 29 * k, 0))).roll(5, -1).fov(0.04F, 0.20F).free().wipe(Sakuga.Wipe.SUMI, 7, 0x11163F);
        // 三: 遠い横から全景。木々を足元に、星を吸う
        l.cut(24).from(l.aim(at, lr * 66 * k, 7 * k, 40 * k)).to(l.aim(at, lr * 58 * k, 10 * k, 30 * k)).look(CutList.at(tatsu.add(0, 33 * k, 0))).lookTo(CutList.at(tatsu.add(f.scale(5 * k)).add(0, 32 * k, 0))).fov(0.06F, 0.02F).free().wipe(Sakuga.Wipe.HARAI, 8, 0x2B3C8A);
        // 四: 狙われた者の目の高さから。顔のない頭と両手が降りてくる
        l.cut(26).from(l.aim(at, -lr * 2.4, 1.1, -7)).to(l.aim(at, -lr * 1.6, 0.9, -8.5)).look(() -> g.kao().lerp(at.add(0, 1.5, 0), 0.22)).lookTo(() -> g.kao().lerp(at.add(0, 1.5, 0), 0.52)).roll(-4, 3).fov(0.18F, 0.26F).free().wipe(Sakuga.Wipe.YABURE, 8, 0xF0E4CC);
        // 五: 横から。土ごとすくい、胸まで運ぶ
        l.cut(28).from(l.aim(at, lr * 34 * k, 5 * k, 2 * k)).to(l.aim(at, lr * 31 * k, 30 * k, -6 * k)).look(() -> michi(g.ne, f, k, g.age)).fov(0.02F, 0.10F).ease(CutList::inOut).free();
        // 六: 胸の中。星の海に漂う
        Vec3 umi = michi(g.ne, f, k, 138);
        l.cut(30).from(CutList.at(umi.add(f.scale(12.5 * k)).add(r.scale(6 * k)).add(0, -2.5 * k, 0))).to(CutList.at(umi.add(f.scale(11 * k)).add(r.scale(1.5 * k)).add(0, 0.6 * k, 0))).look(CutList.at(umi.add(r.scale(1.6 * k)))).lookTo(CutList.at(umi.add(r.scale(0.6 * k)))).roll(7, 0).fov(0.04F, -0.05F).free().wipe(Sakuga.Wipe.SUMI, 9, 0x0B0E2E);
        // 七: 開けた側の引き。膝をついた巨人の胸から、地へ星が降る
        int ls = l.side(at, 30 * k, 6 * k, -6 * k, at.add(0, 16 * k, 0));
        l.cut(22).from(l.aim(at, ls * 31 * k, 5 * k + 1, -11 * k)).to(l.aim(at, ls * 34 * k, 6 * k + 1, -13 * k)).look(CutList.at(at.subtract(f.scale(8 * k)).add(0, 17 * k, 0))).lookTo(CutList.at(at.subtract(f.scale(5 * k)).add(0, 12 * k, 0))).fov(0.12F, 0.06F).free();
        // 八: 少し離れた低い所から。小さな術者の頭の上に、大きな掌が屋根のようにかざされる
        l.cut(12).from(l.me(-lr * 9 * k - lr * 2, 1.3, 11 * k + 2)).to(l.me(-lr * 7.6 * k - lr * 2, 1.2, 10 * k + 2)).look(() -> e.position().add(0, 1.2, 0).lerp(g.hone("tanagokoro_r", 21, 15), 0.52)).lookTo(() -> e.position().add(0, 1.2, 0).lerp(g.hone("tanagokoro_r", 21, 15), 0.60)).roll(4, 0).fov(0.20F, 0.24F).free().wipe(Sakuga.Wipe.HIKARI, 6, 0xFFE7B8);
        // 九: 引き。体の中を朝が昇り、影が足元へ帰る
        l.cut(26).from(l.me(lr * 34 * k + lr * 6, 6 * k + 1, 26 * k)).to(l.me(lr * 27 * k + lr * 6, 5 * k + 1, 23 * k)).look(() -> e.position().add(f.scale(-12 * k)).add(0, 17 * k, 0)).lookTo(() -> e.position().add(f.scale(-7 * k)).add(0, 13 * k, 0)).fov(0.10F, 0.04F).free();
        l.out(10);
        // 一人称: 振り仰ぐ → 降りてくる手 → 運ばれる者を追う → 星の海 → 流星 → 掌と夜明け
        l.gaze(13, 10, g::kao, 0.92F, 3, 0).gaze(66, 12, () -> g.hone("hand_r", 20, 18).lerp(g.hone("hand_l", 20, 18), 0.5), 0.92F, -2, 0).gaze(94, 6, () -> michi(g.ne, f, k, g.age), 0.94F, 0, 0.12F).gaze(122, 10, () -> umi, 0.95F).gaze(151, 5, () -> at.add(0, 4 * k, 0), 0.90F, 0, 0.4F)
            .gaze(174, 10, () -> g.hone("tanagokoro_r", 21, 15), 0.75F, 3, 0).gaze(196, 12, null, 0);
        l.play();
    }
}
