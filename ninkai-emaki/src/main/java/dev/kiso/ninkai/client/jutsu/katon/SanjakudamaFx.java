package dev.kiso.ninkai.client.jutsu.katon;

import static dev.kiso.ninkai.client.jutsu.katon.Hanabi.hash;
import static dev.kiso.ninkai.jutsu.pack.katon.Sanjakudama.*;

import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.katon.Sanjakudama;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 大花火。柝(き)の音で夜の幕が下り、箍を締めた大筒が地の底からせり上がり、敵を玉にくくって空へ打つ。
 * 流れ: 柝二つで夜(4・10) → 筒がせり上がる(14-27) → 指の火が導火線を走る(31-45) → 板の隙間から光、無音 → ドン(55) → 笛を引いて昇る → 菊(82) 牡丹(94) 柳(106) 渦と蝶(120) → 間 → 正三尺玉(146) → 金の雨の下、筒がばらけ、術者は見得を切る(-214)。
 * 見せ場: 三人称は、芒の丘から見る豆粒の術者と、空いっぱいの金の花。一人称は、筒の口を仰いだまま天井一面に開く花の下。
 */
final class SanjakudamaFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 柝で下りる夜: 藍の天、縹の地平、星 */
    private static final SkyTone YORU = yoru(0x7C93D8, 0.66F, 0.19F, 0.63F, 0x5C74B8, 0.10F);
    /** 花が開いた瞬間、その色に染まる夜。菊・牡丹・柳・蝶・三尺玉 */
    private static final int[] IRO = {0xFFB45A, 0x7FA8FF, 0xFFC25E, 0xE88AFF, 0xFFD070};
    private static final SkyTone[] HANA_YO = new SkyTone[IRO.length];
    private static final Kage DON = Kage.of(0x141C46, 0x04050C, 0xFFB648, 2).flip(1), HIRAKU = Kage.of(0xFFE9B0, 0x0A0E22, 0xFFFFFF, 1).then(0x101A44, 0x05060E, 0xFFC860, 1);
    private static final FxRamp HI = FxRamp.stops(0F, 0x120608, 0.18F, 0x5A140C, 0.38F, 0xC83A12, 0.58F, 0xFF8420, 0.76F, 0xFFC24E, 0.90F, 0xFFEFB4, 1F, 0xFFFFF4);
    /** 打ち上げの硝煙。夜の藍を含み、火に近い所だけ橙 */
    private static final FxRamp KEMURI = FxRamp.stops(0F, 0x0E1222, 0.25F, 0x222A44, 0.48F, 0x4A5478, 0.68F, 0x8890AE, 0.82F, 0xD8A878, 0.93F, 0xFFC26A, 1F, 0xFFF0C0);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x04050B, 0.6F, 0x080A16, 1F, 0x141A34);
    private static final FxRamp KAMI = FxRamp.stops(0F, 0x4A3018, 0.5F, 0xA87C48, 1F, 0xF0D8A4);
    private static final FxRamp ASA = FxRamp.stops(0F, 0x3A2A16, 0.4F, 0x7E6036, 0.7F, 0xB8945C, 1F, 0xEBD6A0);
    private static final Bakuen.Iro ENSHOU = new Bakuen.Iro(HI, KEMURI, KEMURI, 0xFFB060);

    static {
        for (int i = 0; i < IRO.length; i++) HANA_YO[i] = yoru(IRO[i], i == SAN ? 0.80F : 0.68F, i == SAN ? 0.56F : 0.38F, i == SAN ? 0.14F : 0.36F, IRO[i], i == SAN ? 0.75F : 0.45F);
    }

    private SanjakudamaFx() {}

    private static SkyTone yoru(int land, float dye, float fill, float dim, int glow, float light) {
        return SkyTone.of(0x050819, 0x0E1840, 0x2B4482).cloud(0.30F, 0x080D22, 0x3C5290).stars(1).glow(glow, light).land(land, dye, fill).dim(dim);
    }

    static void register() {
        FxRegistry.registerEntity("katon/sanjakudama/tsutsu", (JutsuZone e) -> new Tsutsu(e));
        FxRegistry.register("katon/sanjakudama/maku", SanjakudamaFx::maku);
        FxRegistry.register("katon/sanjakudama/douka", SanjakudamaFx::douka);
        FxRegistry.register("katon/sanjakudama/uchiage", SanjakudamaFx::uchiage);
        FxRegistry.register("katon/sanjakudama/noboru", SanjakudamaFx::noboru);
        FxRegistry.register("katon/sanjakudama/hana", SanjakudamaFx::hana);
        FxRegistry.register("katon/sanjakudama/ochiru", SanjakudamaFx::ochiru);
    }

    private static Vec3 side(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    // ------------------------------------------------------------ 幕開き: 柝・導火線・カット割り

    /** 導火線の通り道。地を這い、最後に筒の火口へ登る。0=手元 1=火口 */
    private static final class Dousen {
        final Vec3[] p = new Vec3[30];

        Dousen(FxContext c, Vec3 at, Vec3 f, float s) {
            Vec3 a = c.pos.add(f.scale(1.15)).add(side(f).scale(0.35)), b = at.subtract(f.scale((TUTSU_R + 0.95) * s)), r = side(f);
            FxGround g = FxGround.around(c.level, a.lerp(b, 0.5), (float) a.distanceTo(b) * 0.5F + 3);
            for (int i = 0; i < p.length; i++) {
                float u = i / (p.length - 1F), wob = Mth.sin(u * 8.2F) * 0.55F * Mth.sin(Mth.PI * u);
                Vec3 q = a.lerp(b, u).add(r.scale(wob));
                p[i] = new Vec3(q.x, g.height(q.x, q.z) + 0.05 + 0.50 * s * CoreCurve.smooth((u - 0.90F) / 0.10F), q.z);
            }
        }

        Vec3 at(float u) {
            float x = Mth.clamp(u, 0, 1) * (p.length - 1);
            int i = Math.min(p.length - 2, (int) x);
            return p[i].lerp(p[i + 1], x - i);
        }
    }

    /** 導火線の火の進み */
    private static float moe(float t) {
        return (float) Math.pow(Mth.clamp((t - HI_T) / (float) (IRU - HI_T), 0, 1), 1.12);
    }

    private static final int HI_T = Sanjakudama.HI;

    private static void maku(FxContext c) {
        Vec3 me = c.pos, at = c.target, f = c.dir, r = side(f);
        float s = c.scale, tall = c.param(0, 46);
        Dousen line = new Dousen(c, at, f, s);
        hyoushigi(c);
        nawa(c, line);
        if (!(c.entity() instanceof LivingEntity who)) return;
        Bosom.keep(who, END + 20);
        if (c.mine()) Stage.quiet(END - 6);
        // 見上げる顔と胸が、花の開くたびにその色へ染まる
        for (int i = 0; i < HANA.length; i++) {
            int n = i;
            c.draw(HANA[i], i == SAN ? 60 : 24, (d, t, age) -> d.light(who.getPosition(d.partial()).add(f.scale(2.2)).add(0, 2.9, 0), 7, IRO[n], (n == SAN ? 2.4F : 2.0F) * (1 - t) * (1 - t)));
        }
        // 八の画: 空から見下ろす顔に、蝶の紫と柳の金が代わる代わる差し、燃え残りの星が目の前を落ちていく
        c.draw(HANA[CHO] + 9, 17, (d, t, age) -> {
            float on = CoreCurve.smooth(age / 2) * (1 - CoreCurve.smooth((t - 0.75F) / 0.25F)), w = 0.5F + 0.5F * Mth.sin(age * 0.9F);
            Vec3 o = who.getPosition(d.partial());
            d.light(o.add(f.scale(1.3)).add(r.scale(-1.2)).add(0, 3.1, 0), 7, IRO[CHO], 3.4F * on * w);
            d.light(o.add(f.scale(1.5)).add(r.scale(1.3)).add(0, 2.7, 0), 7, 0xFFB648, 3.2F * on * (1 - w));
        });
        for (FxRamp g : new FxRamp[] {Hanabi.FUJI, Hanabi.KIN}) c.emit(FxStyle.spark()).ramp(g).glow(1).bloom(1).at(who.position().add(0, 5.5, 0)).sphere(2.2F).dir(new Vec3(0, -1, 0), 12).speed(0.12F, 0.28F).drag(0.98F).life(14, 26).size(0.02F, 0.05F).streak(1.8F).after(HANA[CHO] + 6).rate(3, 12);
        cuts(c, who, at, f, r, s, tall, line);
    }

    /** 両手の拍子木。打つたびに乾いた輪が走り、夜が一段下りる。役目を終えると木端になって散る */
    private static void hyoushigi(FxContext c) {
        FxModel[] gi = {new FxModel("jutsu/hyoushigi"), new FxModel("jutsu/hyoushigi")};
        FxAnchor[] hand = {c.bone("hand_r"), c.bone("hand_l")};
        FxStyle skin = gi[0].plain().lit(0.6F), skin2 = gi[1].plain().lit(0.6F);
        FxPose p = new FxPose();
        LivingEntity who = c.entity() instanceof LivingEntity e ? e : null;
        c.draw(16, (d, t, age) -> {
            // 打つ瞬間は交わり、割る時は先が外へ開く
            float near = Math.max(1 - Math.abs(age - KAN1) / 2.2F, 1 - Math.abs(age - KAN2) / 2.4F), k = CoreCurve.smooth(near), gone = Math.max(1 - CoreCurve.clamp(age / 1.5F), CoreCurve.smooth((age - 13) / 3));
            for (int i = 0; i < 2; i++) {
                if (!hand[i].resolve(d.partial(), p)) continue;
                float g = i == 0 ? 1 : -1;
                FxDraw o = d.anchor(p);
                boolean fp = p.view;
                o.at(p.pos());
                if (fp) o.face(new Vec3(0, 0, -1));
                else o.face(Vec3.directionFromRotation(0, who == null ? 0 : who.yBodyRot));
                // 局所: +Z 正面、-X 右手
                o.rotZ(g * Mth.lerp(k, -26, 34)).rotX(Mth.lerp(k, 8, 30)).rotY(g * 12);
                gi[i].draw(o, fp ? 0.62F : 0.95F, (i == 0 ? skin : skin2).erode(gone));
            }
        });
        for (int hit : new int[] {KAN1, KAN2}) {
            boolean big = hit == KAN2;
            c.after(hit, () -> {
                FxPose q = new FxPose(), q2 = new FxPose();
                FxStyle ring = FxStyle.brushRing(0.88F, 0.05F).ramp(Hanabi.GIN).glow(0.55F).bloom(0.6F).soft(0), star = FxStyle.flare().ramp(Hanabi.KIN).heat(1.4F).glow(1).bloom(1).soft(0).front();
                c.draw(big ? 13 : 9, (d, t, age) -> {
                    if (!hand[0].resolve(d.partial(), q) || !hand[1].resolve(d.partial(), q2)) return;
                    FxDraw o = d.anchor(q);
                    Vec3 mid = q.pos().lerp(q2.pos(), 0.5).add(0, q.view ? 0.16 : 0.45, 0);
                    float u = q.view ? 0.42F : 1;
                    if (age < 4) o.billboard(star.alpha(1 - age / 4), mid, u * (big ? 1.5F : 1.0F) * (1 - age / 5), 20);
                    for (int i = 0; i < (big ? 3 : 2); i++) {
                        float a = CoreCurve.clamp((age - i * 1.5F) / (big ? 9 : 7));
                        if (a > 0 && a < 1) o.billboard(ring.brush(1, i * 0.37F).heat(1.1F - 0.5F * a).alpha(0.9F - 0.2F * i).erode(0.08F + 0.92F * a * a), mid, u * (0.35F + (big ? 3.4F : 2.0F) * CoreCurve.out(a)), i * 70);
                    }
                    o.light(mid, 7, 0xBFD0FF, 1.4F * (1 - t));
                });
                FxScreen.shake(big ? 0.30F : 0.18F, 5, c.pos, 16);
            });
        }
        // 見得を切る顔に、金の雨の照り返し
        if (c.entity() instanceof LivingEntity w) c.draw(MIE + 2, 44, (d, t, age) -> d.light(w.getPosition(d.partial()).subtract(c.dir.scale(2.2)).add(0, 2.2, 0), 6, 0xFFC060, 1.9F * CoreCurve.smooth(age / 6) * (1 - CoreCurve.smooth((t - 0.7F) / 0.3F)) * (0.85F + 0.15F * Mth.sin(age * 2.1F))));
        // 木端
        c.emit("rock_chip_2").ramp(ASA).matte().at(hand[0]).sphere(0.2F).outward().speed(0.03F, 0.09F).lift(0.05F).gravity(0.02F).life(8, 16).size(0.03F, 0.07F).spin(-20, 20).playSpeed().randomStart().after(13).burst(6);
        // 筒を引き上げる右手に、火の粉がからむ
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(hand[0]).sphere(0.35F).upward(30).speed(0.03F, 0.10F).turbulence(0.02F, 1.5F).life(8, 16).size(0.02F, 0.045F).streak(1.3F).alpha(Curve.BELL).after(SERI).rate(3, 12);
    }

    /** 導火線。筒から手元へ走り出て、火に食われて縮む */
    private static void nawa(FxContext c, Dousen line) {
        FxStyle rope = FxStyle.tile("nuno").uvA(18, 1).calm(0.35F).ramp(ASA).matte().glow(0).bloom(0).lit(0.75F).soft(0).solid(true), ash = FxStyle.strip().ramp(HI).glow(0.7F).bloom(0.6F).soft(0);
        FxAnchor hand = c.bone("hand_r");
        c.draw(SERI_END - 4, IRU - SERI_END + 6, (d, t, a) -> {
            float age = a + SERI_END - 4, out = CoreCurve.out(a / 5), from = Math.max(1 - out, moe(age));
            if (from < 1) {
                FxPath p = new FxPath();
                for (int i = 0; i <= 26; i++) {
                    float u = Mth.lerp(i / 26F, from, 1);
                    Vec3 q = line.at(u);
                    // 投げ出された縄の、走る波
                    p.add(q.x, q.y + 0.30 * Mth.sin(u * 16 - a * 2.2F) * (1 - out) + 0.35 * (1 - out), q.z, 0.055F, 1);
                }
                d.tube(rope, p, 6);
            }
            // 燃えた跡に残る赤い筋
            float m = moe(age);
            if (m > 0) {
                FxPath p = new FxPath();
                for (int i = 0; i <= 20; i++) p.add(line.at(Mth.lerp(i / 20F, Math.max(0, m - 0.35F), m)).add(0, -0.02, 0), 0.05F * i / 20F);
                d.ribbon(ash.heat(0.9F), p);
            }
        });
        // 指先の火
        c.after(HI_T - 5, () -> {
            FxStyle tongue = Homura.fire(HI, 2, 0.8F, 0.08F).front(), halo = FxStyle.glow().ramp(HI).heat(0.9F).glow(0.8F).bloom(0.8F).soft(0).front();
            FxPose p = new FxPose();
            c.draw(9, (d, t, age) -> {
                if (!hand.resolve(d.partial(), p)) return;
                FxDraw o = d.anchor(p);
                float k = CoreCurve.back(age / 2.5F) * (1 - CoreCurve.smooth((age - 6) / 3)), u = p.view ? 0.13F : 0.32F;
                Vec3 q = p.pos().add(p.forward().scale(p.view ? 0.06 : 0.12));
                o.billboard(halo.alpha(0.8F * k), q, u * 2.4F, 0);
                o.at(q);
                for (int i = 0; i < 4; i++) o.push().rotY(i * 90 + age * 14).petal(tongue.heat(1.5F), u * 1.9F * k, u * 0.8F * k, 86, 10 * Mth.sin(age * 1.3F + i), 0.5F, 0.6F, 0).pop();
                o.light(q, 5, 0xFF9A40, 1.6F * k);
            });
        });
    }

    private static void cuts(FxContext c, LivingEntity who, Vec3 at, Vec3 f, Vec3 r, float s, float tall, Dousen line) {
        boolean low = tall < 30;
        Vec3 mouth = at.add(0, TUTSU_H * s, 0), kiku = Sanjakudama.hana(KIKU, at, f, tall), san = Sanjakudama.hana(SAN, at, f, tall), cho = Sanjakudama.hana(CHO, at, f, tall);
        java.util.function.IntFunction<Vec3> shell = t -> tama(at, f, tall, s, t);
        long[] born = {c.level.getGameTime()};
        java.util.function.DoubleSupplier now = () -> c.level.getGameTime() - born[0] + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        java.util.function.Supplier<Vec3> ball = () -> tama(at, f, tall, s, Math.max(0, now.getAsDouble() - UCHI));
        CutList l = CutList.of(who, JutsuRank.S);
        int lr = l.side(at, 11, 1.2, 9, mouth);
        // 一: 柝を打つ役者。背の空が、打つたびに夜へ落ちる
        l.cut(13).from(l.me(1.2, 0.45, 3.2)).to(l.me(0.6, 0.35, 2.5)).look(l.me(0, 1.55, 0)).lookTo(l.me(0, 1.75, 0)).roll(5, 0).fov(0.02F, 0.06F);
        // 二: 地を割ってせり上がる大筒を、根元から仰ぐ
        l.cut(16).from(l.aim(at, lr * 10, 0.7, 7)).to(l.aim(at, lr * 11.5, 0.5, 8.5)).look(CutList.at(at.add(0, 2.5 * s, 0))).lookTo(CutList.at(at.add(0, 8.8 * s, 0))).fov(0.10F, 0.26F).roll(-3, 2).wipe(Sakuga.Wipe.SUMI, 7, 0x1A2A5C);
        // 三: 指先の火から、導火線を走る火を追いかける
        l.cut(17).from(() -> line.at(moe((float) now.getAsDouble()) * 0.86F).add(r.scale(-lr * 1.5)).add(0, 0.55, 0).subtract(f.scale(0.9))).look(() -> line.at(moe((float) now.getAsDouble()) * 0.9F + 0.06F).add(0, 0.25, 0)).fov(0.06F, 0.20F).roll(lr * 6, lr * -4).ease(CutList::linear).free();
        if (low) {
            // 天井の下では、術者の肩越しに筒と花を見せ続ける
            l.cut(35).from(l.me(1.5, 0.6, -3.0)).to(l.me(1.1, 0.4, -4.0)).look(CutList.at(at.add(0, Math.max(tall * 0.6, 4 * s), 0))).fov(0.10F, 0.22F);
            l.cut(51).from(l.me(-1.6, 0.4, -4.2)).to(l.me(-1.2, 0.3, -5.0)).look(CutList.at(at.add(0, tall * 0.7, 0))).fov(0.20F, 0.24F).wipe(Sakuga.Wipe.HARAI, 8, 0xFFB648);
            l.cut(40).from(l.me(1.9, 0.5, -4.0)).to(l.me(1.4, 0.4, -5.4)).look(CutList.at(at.add(0, tall * 0.7, 0))).fov(0.20F, 0.28F);
        } else {
            // 四: 筒の口を真上から覗く。底で火が膨らむ。玉はこちらへ飛んでくる
            l.cut(13).from(CutList.at(mouth.add(r.scale(lr * 4.6 * s)).add(0, 7.5 * s, 0).subtract(f.scale(3.4 * s)))).to(CutList.at(mouth.add(r.scale(lr * 4.0 * s)).add(0, 6.2 * s, 0).subtract(f.scale(3.0 * s)))).look(CutList.at(mouth.subtract(0, 4 * s, 0))).fov(0.04F, 0.16F).roll(lr * 8, lr * 3).free();
            // 五: 筒の根元から、火の尾を引いて夜へ昇る玉を見送る
            l.cut(21).from(l.aim(at, lr * 17, 0.7, 13)).to(l.aim(at, lr * 19, 0.5, 15)).look(() -> at.add(0, 7 * s, 0).lerp(ball.get(), 0.60)).fov(0.14F, 0.26F).roll(5, -3).wipe(Sakuga.Wipe.HIKARI, 4, 0xFFD890);
            // 六: 術者の背中越しに、菊と牡丹
            Vec3 naka = at.add(0, tall * 0.50, 0);
            l.cut(24).from(l.me(-1.5, 0.35, -3.6)).to(l.me(-2.1, 0.30, -4.6)).look(CutList.at(naka)).lookTo(CutList.at(naka.add(r.scale(5)).add(0, 1.5, 0))).fov(0.26F, 0.32F).roll(-2, 2);
            // 七: 空の高さで、垂れる柳と、羽ばたいてこちらへ来る蝶
            l.cut(28).from(l.aim(at, lr * 14, tall * 0.60, 42)).to(l.aim(at, lr * 2, tall * 0.56, 33)).look(CutList.at(at.add(r.scale(-6)).add(0, tall - 7, 0))).lookTo(CutList.at(cho.add(0, -1.5, 0))).fov(0.16F, 0.20F).roll(lr * 5, 0).ease(CutList::inOut).free().wipe(Sakuga.Wipe.HARAI, 8, 0xFFB648);
            // 八: 空の側から見下ろす。花の色に染まった顔と、最後の一発を送り上げる両手
            l.cut(10).from(l.me(-0.5, 4.3, 1.9)).to(l.me(-0.3, 3.7, 1.5)).look(l.me(0, 1.5, -0.1)).fov(0.04F, 0.00F).roll(-9, -3);
            // 九: 芒の丘から。豆粒の術者と、空いっぱいの花
            int hill = l.side(at, 66, 9, 8, san);
            l.cut(32).from(l.aim(at, hill * 62, 8, 8)).to(l.aim(at, hill * 66, 8.6, 10)).look(CutList.at(at.add(0, tall * 0.74, 0))).fov(0.12F, 0.20F).free().wipe(Sakuga.Wipe.YABURE, 8, 0x24407E);
            c.after(HANA[SAN] - 7, () -> susuki(c));
        }
        // 十: 金の雨を背に、見得
        l.cut(36).from(l.me(-1.4, 0.40, -3.7)).to(l.me(-0.7, 0.34, -2.9)).look(l.me(-0.25, 1.95, 0)).fov(0.12F, 0.06F).roll(-7, 0).wipe(Sakuga.Wipe.SUMI, 7, 0x3A1C0A);
        l.out(10);
        // 一人称: せり上がる筒 → 手元の火 → 走る火を追う → 筒の口 → ドン、押されながら玉を見送る → 花を順に → 天井一面の三尺玉 → 落ちてくる敵
        l.gaze(SERI, 8, () -> at.add(0, Math.min(tall * 0.6, 7.5 * s), 0), 0.80F).gaze(HI_T - 6, 5, () -> line.at(0.04F), 0.82F).gaze(HI_T + 1, 12, () -> at.add(0, 2.0 * s, 0), 0.85F).gaze(IRU + 1, 7, () -> mouth.add(0, -1.5 * s, 0), 0.85F)
            .gaze(UCHI, 3, () -> mouth.add(0, 4 * s, 0), 0.9F, -4, 1.4F).gaze(UCHI + 3, 20, ball, 0.92F).gaze(HANA[KIKU] + 1, 10, () -> kiku.add(0, -5, 0), 0.9F).gaze(HANA[YANAGI] - 2, 12, () -> kiku.add(r.scale(-6)).add(0, -7, 0), 0.86F, 3, 0).gaze(HANA[CHO] - 2, 10, () -> cho.add(0, -3, 0), 0.9F, -2, 0)
            .gaze(HANA[SAN] - 14, 12, () -> san.add(0, -8, 0), 0.92F).gaze(HANA[SAN], 3, () -> san.add(0, -6, 0), 0.92F, -4, 1.3F).gaze(HANA[SAN] + 24, 22, () -> at.add(0, 9 * s, 0), 0.75F).gaze(HANA[SAN] + 54, 16, null, 0);
        l.play();
        if (!c.mine()) return;
        // 無音 → 止め絵 → 影絵。開いた花は、しばらく錦絵の刷りになる
        c.after(UCHI - 5, () -> Stage.hush(4));
        c.after(UCHI - 4, () -> Sakuga.hold(3, 0.05F));
        c.after(UCHI, () -> Stage.kage(DON, () -> mouth));
        c.after(HANA[SAN] - 6, () -> Stage.hush(6));
        c.after(HANA[SAN] - 4, () -> Sakuga.hold(3, 0.04F));
        c.after(HANA[SAN], () -> Stage.kage(HIRAKU, () -> san));
        c.after(HANA[SAN] + 5, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 4, 5, 0x0A1236, 0xFFC860));
    }

    /** 引きの一枚の手前: 丘の稜線と、風に揺れる芒の影。カメラのすぐ前に置くので、カットの間だけ描く */
    private static void susuki(FxContext c) {
        FxStyle hill = FxStyle.tile("noise").uvA(3, 1).calm(0.8F).ramp(SUMI).heat(0.5F).glow(0).bloom(0).lit(0).soft(0).front(), grass = FxStyle.sprite("susuki_kage").ramp(SUMI).glow(0).bloom(0).lit(0).soft(0).front();
        c.draw(36, (d, t, age) -> {
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            Vec3 eye = cam.getPosition();
            if (!c.mine() || !CameraCinematic.cutting() || c.entity() == null || eye.distanceToSqr(c.entity().position()) < 30 * 30) return;
            Vec3 f = Vec3.directionFromRotation(0, cam.getYRot()), r = side(f), o = eye.add(f.scale(4.2));
            d.at(o).cloth(hill, 24, 1, (u, v, q) -> {
                double x = (u - 0.5) * 16, y = -0.50 + 0.22 * Math.sin(u * 4.1 + 0.6) + 0.05 * Math.sin(u * 19);
                y = v < 0.5 ? y : -4;
                q.set((float) (r.x * x), (float) y, (float) (r.z * x));
                q.alpha = 1;
            });
            for (int i = 0; i < 9; i++) {
                float h = hash(i * 7 + 3), u = (i + 0.5F * h) / 9F, big = 0.55F + 0.85F * h * h;
                // 真ん中の術者と花を隠さない
                if (Math.abs(u - 0.5F) < 0.20F) big *= 0.5F;
                double x = (u - 0.5) * 9.4, y = -0.56 + 0.22 * Math.sin((x / 16 + 0.5) * 4.1 + 0.6);
                // 花の開く風で、いっせいに外へなびく
                float gust = 9 * (float) Math.exp(-Math.max(0, age - 9) * 0.06F) * CoreCurve.smooth((age - 8) / 3), lean = 3 * Mth.sin(age * 0.16F + i * 0.9F) + (x < 0 ? 1 : -1) * gust * (age > 8 ? 1 : 0);
                d.at(o.add(r.scale(x)).add(0, y, 0).subtract(f.scale(0.5 + 0.6 * h))).face(f.scale(-1)).rotZ(lean).move(0, big, 0).quad(grass.frame(i % 3), big, big);
            }
        });
    }

    /** 導火線を走る火。弾ける火花と、短い煙 */
    private static void douka(FxContext c) {
        // 道筋は幕開きと同じ物を作り直す。火元の場所から術者の足元を逆に求める
        Vec3 f = c.dir, a = c.pos, b = c.target;
        FxGround g = FxGround.around(c.level, a.lerp(b, 0.5), (float) a.distanceTo(b) * 0.5F + 3);
        Vec3 r = side(f);
        float s = c.scale;
        java.util.function.Function<Float, Vec3> way = u -> {
            Vec3 q = a.lerp(b.subtract(f.scale(0.2 * s)), u).add(r.scale(Mth.sin(u * 8.2F) * 0.55F * Mth.sin(Mth.PI * u)));
            return new Vec3(q.x, g.height(q.x, q.z) + 0.07 + 0.50 * s * CoreCurve.smooth((u - 0.90F) / 0.10F), q.z);
        };
        FxStyle star = FxStyle.flare().ramp(HI).heat(1.4F).glow(1).bloom(1.2F).soft(0), halo = FxStyle.glow().ramp(HI).glow(0.8F).bloom(0.8F).soft(0), sen = FxStyle.sprite("hanabi_sen").ramp(Hanabi.KIN).glow(1).bloom(1).soft(0);
        int n = IRU - HI_T;
        c.draw(n + 5, (d, t, age) -> {
            float k = age > n ? 1 - (age - n) / 5 : 1;
            Vec3 p = way.apply(moe(HI_T + age));
            d.billboard(halo.heat(0.95F).alpha(0.8F * k), p, 0.85F, 0);
            d.billboard(star.alpha(k), p, 0.55F + 0.2F * Mth.sin(age * 5), age * 40);
            for (int i = 0; i < 3; i++) d.billboard(sen.frameAt(Mth.frac(age / 4F + i / 3F)).alpha(k), p, 0.55F + 0.25F * hash((int) (age / 4F + i / 3F) * 5 + i), i * 120 + (int) (age / 4F) * 77);
            d.light(p.add(0, 0.3, 0), 7, 0xFFA048, 2.0F * k);
        });
        c.every(n, i -> {
            Vec3 p = way.apply(moe(HI_T + i + 0.5F));
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(p).upward(60).speed(0.08F, 0.26F).gravity(0.03F).drag(0.94F).bounce(0.35F).life(6, 16).size(0.02F, 0.045F).streak(1.3F).burst(7);
            if (i % 2 == 0) c.emit("smoke_poof_small").ramp(KEMURI).matte().glow(0.05F).at(p).upward(20).speed(0.02F, 0.05F).life(14, 26).size(0.16F, 0.34F).sizeCurve(Curve.of(0, 0.4F, 1, 1.5F)).heat(0.6F).alpha(0.5F, Curve.HOLD_FADE).erode(Curve.of(0, 0.1F, 1, 1)).burst(1);
        });
    }

    // ------------------------------------------------------------ 大筒と三尺玉

    private static BlockState soil(FxContext c, Vec3 at) {
        BlockState s = FxDebris.below(c.level, at);
        if (s == null || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)) return Blocks.DIRT.defaultBlockState();
        return s.is(BlockTags.SNOW) ? Blocks.SNOW_BLOCK.defaultBlockState() : s;
    }

    private static final class Tsutsu extends BodyFx<JutsuZone> {
        private final FxModel zutsu = new FxModel("jutsu/sanjaku_zutsu"), tama = new FxModel("jutsu/sanjakudama");
        private final FxStyle wood = zutsu.plain().lit(1), kami = tama.plain().lit(0.7F), seam = FxStyle.strip().ramp(HI).glow(0.9F).bloom(1).soft(0), fire = Homura.fire(HI, 5, 1.2F, 0.06F).glow(0.35F).bloom(0.7F), halo = FxStyle.glow().ramp(HI).glow(0.85F).bloom(0.8F).soft(0),
            rope = FxStyle.tile("nuno").uvA(9, 1).calm(0.35F).ramp(ASA).matte().glow(0).bloom(0).lit(0.8F).soft(0).solid(true), trail = Hanabi.o(Hanabi.KIN), silver = Hanabi.o(Hanabi.GIN), star = FxStyle.flare().ramp(Hanabi.KIN).heat(1.4F).glow(1).bloom(1).soft(0), dirt;
        private final List<LivingEntity> held = new ArrayList<>();
        private Vec3 at, f;
        private float s = 1, tall = 46;
        private FxGround ground;
        private Sky sky;
        private int lost = -1;
        private boolean open;

        Tsutsu(JutsuZone e) {
            super(e);
            at = e.position();
            s = e.fxScale();
            tall = e.fxParam();
            LivingEntity who = e.owner();
            Vec3 h = who == null ? new Vec3(0, 0, 1) : at.subtract(who.position()).multiply(1, 0, 1);
            f = h.lengthSqr() < 1 ? who == null ? new Vec3(0, 0, 1) : Vec3.directionFromRotation(0, who.getYRot()) : h.normalize();
            ground = FxGround.around(c.level, at, 14 * s + 2);
            dirt = FxStyle.block(soil(c, at), BlockPos.containing(at)).lit(1).glow(0).bloom(0).soft(0).solid(true);
            wood.solid(true);
            kami.solid(true);
            sky = Stage.sky(at, 260, YORU, 2, -1, 70).glowAt(() -> at.add(f.scale(90)).add(0, 14, 0));
            sky.power = 0;
        }

        @Override
        protected void update() {
            if (e.ending() && lost < 0) {
                lost = age;
                sky.end();
            }
            // 柝の一打ごとに、夜が一段下りる
            float to = age < KAN1 ? 0.10F : age < KAN2 ? 0.55F : 1;
            sky.power += (to - sky.power) * 0.62F;
            if (lost >= 0) return;
            if (age == SERI - 3) {
                c.draw(26, (d, t, a) -> d.decal(FxStyle.sprite("rock_crack_2").ramp(HI).heat(0.55F + 0.35F * CoreCurve.out(a / 6)).glow(0.4F).bloom(0.6F).erode(Math.max(1 - CoreCurve.out(a / 4), CoreCurve.smooth((t - 0.6F) / 0.4F))), at, 8.5F * s, 30, 3));
                FxScreen.shake(0.25F, 6, at, 40);
            }
            if (age == SERI) {
                FxScreen.shake(0.75F, 16, at, 60);
                c.debris(at.add(0, 0.5, 0), UP, 50, 0.85F, 30, 0.38F);
                FxRamp dust = c.dustRamp(at);
                c.emit("smoke_billow").ramp(dust).matte().soft(1).at(at.add(0, 0.5, 0)).ring(5.4F * s, 1.0F).outward().speed(0.14F * s, 0.36F * s).lift(0.10F).drag(0.90F).life(16, 30).size(1.1F * s, 2.3F * s).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).erode(Curve.of(0, 0, 0.35F, 0.15F, 1, 1)).rotation(-50, 50).burst(18);
                c.emit("dust_kick").ramp(dust).matte().soft(1).at(at.add(0, 0.2, 0)).ring(5.2F * s, 0.6F).upward(24).speed(0.12F, 0.42F).gravity(0.012F).drag(0.93F).life(12, 22).size(0.8F * s, 1.7F * s).rotation(-20, 20).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rate(3, 9);
            }
            // せり上がる間、口の縁と箍から土がこぼれる
            if (age > SERI && age < SERI_END + 8 && age % 2 == 0) c.emit("sand_grain").ramp(c.dustRamp(at)).matte().at(top(age).add(0, -0.6 * s, 0)).ring(4.8F * s, 0.3F).dir(new Vec3(0, -1, 0), 14).speed(0.02F, 0.08F).gravity(0.04F).life(16, 28).size(0.05F, 0.16F).burst(5);
            if (age == SERI_END) {
                FxScreen.shake(0.35F, 7, at, 40);
                c.emit("dust_ring").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.12, 0)).flat().speed(0, 0).life(12, 12).size(9 * s).alpha(0.8F, Curve.HOLD_FADE).burst(1);
            }
            held.clear();
            if (age > SERI_END - 6 && age < HANA[KIKU]) {
                Vec3 q = ball(age);
                double w = 5.2 * s + 1.5;
                for (LivingEntity v : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(q, q).inflate(w, w, w))) if (v != e.owner() && held.size() < 6 && v.isAlive()) held.add(v);
            }
            float in = CoreCurve.clamp((age - IRU) / (float) (UCHI - IRU));
            if (age >= IRU && age < UCHI) {
                if (age == IRU) FxScreen.shake(0.22F, 6, at, 30);
                // 火口と板の隙間から噴く火の粉、口から漏れる煙
                c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(at.add(0, 0.55 * s, 0).subtract(f.scale(4.9 * s))).dir(f.scale(-1).add(0, 0.3, 0), 34).speed(0.15F, 0.45F).gravity(0.03F).drag(0.94F).bounce(0.3F).life(8, 18).size(0.03F, 0.07F).streak(1.3F).burst(5);
                if (age % 2 == 0) c.emit("smoke_billow").ramp(KEMURI).matte().glow(0.05F).soft(1).at(at.add(0, TUTSU_H * s, 0)).ring(2.6F * s, 0.8F).dir(side(f).add(0, 0.6, 0), 24).speed(0.05F, 0.12F).drag(0.97F).life(22, 40).size(0.7F * s, 1.4F * s).heat(Curve.of(0, 0.95F, 0.3F, 0.7F, 1, 0.4F)).erode(Curve.of(0, 0.1F, 1, 1)).rotation(-40, 40).burst(2);
                if (age % 3 == 0) FxScreen.shake(0.10F + 0.22F * in, 4, at, 40);
                if (age == IRU + 2) Bakuen.suu(c, () -> at.add(0, 2.4 * s, 0), 9 * s, UCHI - IRU - 5, ENSHOU);
            }
            int up = age - UCHI;
            if (up > 0 && up < TOP - UCHI + 3) {
                Vec3 p = ball(age);
                c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(p.add(0, -2 * s, 0)).sphere(1.1F * s).dir(new Vec3(0, -1, 0), 30).speed(0.05F, 0.22F).gravity(0.012F).drag(0.95F).life(14, 34).size(0.05F, 0.12F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(9);
                // 昇り小花: 脇の小玉が、昇りながら左右でぽんと開く
                if (up == 7 || up == 14) kobana(p.add(side(f).scale(up == 7 ? 3.4 * s : -3.4 * s)), up == 7 ? Hanabi.BENI : Hanabi.TAKE);
            }
            if (age == CHIRU) {
                zutsu.play("chiru");
                FxScreen.shake(0.2F, 6, at, 26);
            }
            if (age == CHIRU + 27 || age == CHIRU + 31) {
                c.emit("smoke_billow").ramp(c.dustRamp(at)).matte().soft(1).at(at.add(0, 0.4, 0)).ring(9 * s, 5 * s).outward().speed(0.06F, 0.2F).lift(0.05F).drag(0.9F).life(24, 46).size(0.9F * s, 1.9F * s).erode(Curve.of(0, 0.05F, 0.5F, 0.2F, 1, 1)).rotation(-50, 50).burst(10);
                FxScreen.shake(0.3F, 7, at, 34);
            }
        }

        private void kobana(Vec3 o, FxRamp ramp) {
            Hanabi h = Hanabi.tama(o, 16, 3.4F * s, 0.2F, 3).air(0.24F, 0.05F);
            FxStyle o1 = Hanabi.o(ramp), p1 = Hanabi.ten(ramp);
            c.draw(16, (d, t, a) -> {
                for (int i = 0; i < h.n; i++) h.tail(d, o1.heat(1.2F - 0.5F * t).erode(CoreCurve.smooth((t - 0.35F) / 0.65F)), i, a, 5, 0.11F * s, 4);
                if (a < 5) d.billboard(p1.heat(1.3F).alpha(1 - a / 5), o, 2.2F * s, 0);
                d.light(o, 12, 0xFFD0A0, 1.4F * (1 - t));
            });
        }

        /** せり上がり: 重く動きだし、一気に突き出て、少し行き過ぎて沈む */
        private float rise(float t) {
            float u = CoreCurve.clamp((t - SERI) / (float) (SERI_END - SERI));
            return u * u * (3 - 2 * u) * 0.55F + 0.45F * CoreCurve.back(u);
        }

        private Vec3 top(float t) {
            return at.add(0, (rise(t) - 1) * (TUTSU_H + 1.2) * s + TUTSU_H * s, 0);
        }

        private Vec3 ball(float t) {
            return t < UCHI ? at.add(0, (rise(t) - 1) * (TUTSU_H + 1.2) * s + TAMA_Y * s, 0) : Sanjakudama.tama(at, f, tall, s, t - UCHI);
        }

        /** 撃った反動: 根元へ沈んで、戻る */
        private float kick(float t) {
            float k = 0;
            for (int i = 0; i < 5; i++) {
                float a = t - (i == 0 ? UCHI : HANA[i] - (i == SAN ? NOBORI_SAN : NOBORI));
                if (a > 0) k += (i == 0 ? 1 : i == SAN ? 0.9F : 0.55F) * (float) Math.exp(-a * 0.34F) * Mth.cos(a * 0.5F) * Math.min(1, a);
            }
            return k;
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = age - 1 + partial;
            if (t < SERI - 1) return;
            float gone = lost < 0 ? 0 : CoreCurve.clamp((t - lost + 1) / 15F), up = rise(t), kick = kick(t), in = CoreCurve.clamp((t - IRU) / (float) (UCHI - IRU));
            float tremble = t < UCHI ? 0.06F * s * in * in + 0.05F * s * (t < SERI_END ? 1 : 0) : 0;
            Vec3 base = at.add(tremble * (hash((int) (t * 3)) - 0.5F) * 2, (up - 1) * (TUTSU_H + 1.2) * s - 0.55 * s * kick, tremble * (hash((int) (t * 3) + 7) - 0.5F) * 2);
            // 筒。せり上がる間はゆっくり回って正面を向く
            d.at(base).litFrom(at.add(0, 3, 0).subtract(f.scale(6 * s))).face(f.scale(-1)).rotY(-50 * (1 - up)).scale(1 + 0.03F * kick, 1 - 0.05F * kick, 1 + 0.03F * kick);
            zutsu.draw(d, 4 * s, wood.erode(gone));
            mound(d, t, gone);
            // 板の隙間の光: 根元から上へ、火が回る
            if (in > 0 && t < UCHI + 6) {
                float cool = t < UCHI ? 1 : 1 - (t - UCHI) / 6;
                for (int i = 0; i < 12; i++) {
                    double a = Math.toRadians(i * 30) + Math.atan2(-f.x, -f.z);
                    Vec3 o = new Vec3(Math.sin(a), 0, Math.cos(a)).scale(4.78 * s);
                    float h = TUTSU_HF * s * CoreCurve.smooth(in * 1.25F - 0.25F * hash(i * 3)) * 0.92F;
                    if (h > 0.4F) d.beam(seam.heat(0.7F + 0.6F * in).alpha(cool * (0.65F + 0.35F * Mth.sin(t * 1.7F + i * 2))), base.add(o).add(0, 0.3, 0), base.add(o).add(0, h, 0), 0.10F * s);
                }
                // 筒の底で膨らむ火。真上から見える
                for (int i = 0; i < 15; i++) d.at(base.add(0, 0.6 * s, 0)).rotY(i * 24 + t * 9).move(0, 0, (3.4F + 0.5F * (i % 2)) * s).petal(fire.heat(1.1F + 0.6F * in), (2.4F + 11.5F * in * (0.50F + 0.50F * hash(i))) * s, 2.1F * s, 89, 12 * Mth.sin(t * 0.8F + i), 0.4F, 0.5F, 0.1F);
                d.billboard(halo.heat(0.95F).alpha(0.9F * in * cool), base.add(0, (5 + 5 * in) * s, 0), (4.6F + 1.5F * in) * s, 0);
                d.light(at.add(0, 1.2, 0).subtract(f.scale(6 * s)), 13 * s, 0xFF8A34, 2.6F * in * cool);
                d.light(at.add(0, TUTSU_H * s + 1, 0), 15 * s, 0xFF9A44, 2.4F * in * cool);
            }
            if (t < HANA[KIKU] && lost < 0) shell(d, t, partial);
        }

        private static final float TUTSU_HF = (float) TUTSU_H;

        /** 筒の根元で押し退けられた土の板。最後は崩れて沈む */
        private void mound(FxDraw d, float t, float gone) {
            float sink = Math.max(gone, CoreCurve.smooth((t - END + 24) / 22F));
            for (int i = 0; i < 13; i++) {
                float h = hash(i * 13 + 2), h2 = hash(i * 5 + 9), a = (i + 0.6F * (h - 0.5F)) / 13 * Mth.TWO_PI, rad = (5.3F + 0.8F * h2) * s, k = CoreCurve.back((t - SERI - 1.5F * h2) / 4F);
                if (k <= 0 || sink >= 1) continue;
                double x = at.x + Mth.cos(a) * rad, z = at.z + Mth.sin(a) * rad, y = ground.height(x, z);
                float len = (1.3F + 1.5F * h * h) * s;
                d.at(new Vec3(x, y - 0.5 * s - (1 - Math.min(1, k)) * len - sink * (len + 0.6), z)).litFrom(new Vec3(x, y + 1.2, z)).face(new Vec3(Mth.cos(a), 0, Mth.sin(a))).rotX(26 + 22 * h2).crag(dirt, (0.8F + 0.55F * h2) * s, len, 6, 0.1F, 0.16F * (h - 0.5F), i * 7 + 1);
            }
        }

        /** 三尺玉と、くくられた敵 */
        private void shell(FxDraw d, float t, float partial) {
            Vec3 p = ball(t);
            float up = t - UCHI, spin = up > 0 ? up * 15 : 0, big = 2.5F * s, near = CoreCurve.clamp((t - HANA[KIKU] + 3) / 3);
            // 開く寸前、膨らんで震える
            float swell = 1 + 0.10F * near + 0.03F * near * Mth.sin(t * 9);
            d.at(p).litFrom(up > 0 ? p : at.add(0, TUTSU_H * s + 2, 0)).face(f.scale(-1)).rotY(spin).rotZ(up > 0 ? 9 * Mth.sin(t * 0.7F) : 0).scale(swell);
            tama.draw(d, big, kami);
            if (near > 0) d.billboard(halo.heat(1.2F).alpha(near), p, big * (1.6F + 1.2F * near), 0);
            for (LivingEntity v : held) {
                Vec3 o = v.getPosition(partial).add(0, v.getBbHeight() * 0.5, 0), to = p.subtract(o);
                if (to.lengthSqr() > 49 * s * s + 9) continue;
                float w = v.getBbWidth() * 0.62F;
                for (int j = 0; j < 2; j++) {
                    FxPath q = new FxPath();
                    for (int i = 0; i <= 12; i++) {
                        float a = i / 12F * Mth.TWO_PI;
                        q.add(o.x + Mth.cos(a) * w, o.y + (j - 0.5) * 0.34 + 0.05 * Mth.sin(a * 2 + j), o.z + Mth.sin(a) * w, 0.05F, 1);
                    }
                    d.tube(rope, q, 5);
                }
                FxPath q = new FxPath();
                Vec3 n = to.normalize(), end = p.subtract(n.scale(big * 0.98));
                for (int i = 0; i <= 6; i++) q.add(o.add(n.scale(w)).lerp(end, i / 6F).add(0, -0.12 * Mth.sin(Mth.PI * i / 6F), 0), 0.055F);
                d.tube(rope, q, 5);
            }
            if (up <= 0) return;
            // 尾: 太い金の幹と、巻きつく二筋の銀
            float len = 32;
            FxPath q = new FxPath();
            for (int i = 0; i <= 18; i++) {
                float u = i / 18F;
                Vec3 v = Sanjakudama.tama(at, f, tall, s, Math.max(0, up - len * (1 - u) * (1 - u)));
                q.add(v.x, v.y - big * 0.7 * u, v.z, (0.45F + 1.35F * u) * s, 0.25F + 0.75F * u);
            }
            d.ribbon(trail.heat(1.35F).frame(t * 0.8F % 6).erode(0.04F), q);
            d.ribbon(trail.heat(0.95F).frame((t * 0.8F + 3) % 6).erode(0.10F), wider(q, 2.1F));
            for (int j = 0; j < 2; j++) {
                FxPath z = new FxPath();
                for (int i = 0; i <= 22; i++) {
                    float u = i / 22F, b = Math.max(0, up - 20 * (1 - u)), a = b * 0.85F + j * Mth.PI;
                    double w = (1.1 + 1.5 * (1 - u)) * s;
                    z.add(Sanjakudama.tama(at, f, tall, s, b).add(Mth.cos(a) * w, -big * 0.5, Mth.sin(a) * w), 0.34F * s * (0.3F + 0.7F * u));
                }
                d.ribbon(silver.heat(1.15F).frame((t + j * 2) % 6).erode(0.05F), z);
            }
            d.billboard(star.alpha(0.9F), p.add(0, -big * 0.95, 0), (2.2F + 0.6F * Mth.sin(t * 4)) * s, t * 30);
            d.light(p.add(0, -2 * s, 0), 20 * s, 0xFFB45A, 3);
        }

        private static FxPath wider(FxPath p, float k) {
            FxPath q = new FxPath();
            for (int i = 0; i < p.size(); i++) q.add(p.point(i), p.w(i) * k);
            return q;
        }
    }

    // ------------------------------------------------------------ 打ち上げ

    /** 筒の口が吐く火と煙。煙は傘にせず、横へ千切れて流す */
    private static void kuchi(FxContext c, Vec3 top, float s, float power) {
        FxStyle tongue = Homura.fire(HI, 3, 1.2F, 0.10F).glow(0.30F).bloom(0.7F), core = FxStyle.glow().ramp(HI).heat(1.5F).glow(1).bloom(1.1F).soft(0), ray = FxStyle.spokes(13, 0.08F, 0.9F).ramp(HI).heat(1.2F).glow(1).bloom(0.8F).soft(0);
        float yaw = c.rand(0, 360), h = (5 + 9 * power) * s;
        c.draw(13, (d, t, age) -> {
            float k = CoreCurve.out(age / 3), burn = CoreCurve.smooth((age - 4) / 9F);
            d.at(top.add(0, -1.0 * s, 0)).rotY(yaw);
            d.petals(tongue.heat(1.5F - 0.6F * t), 9, 2.4F * s, h * 0.72F * k, 2.4F * s, 78, 14, 0.4F, 0.5F, burn);
            d.petals(tongue.heat(1.8F - 0.6F * t), 6, 0.8F * s, h * k, 2.6F * s, 87, -6, 0.4F, 0.6F, burn);
            if (age < 6) {
                d.billboard(core.alpha(1 - age / 6), top.add(0, 1.5 * s, 0), 7 * s * power * (0.6F + 0.4F * k), 0);
                d.billboard(ray.turn(age * 0.05F).alpha((1 - age / 6) * 0.8F), top.add(0, 1.5 * s, 0), 11 * s * power, 0);
            }
            d.light(top.add(0, 1, 0), 26 * s * power, 0xFFAE58, 4 * (1 - t) * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(top).ring(2.8F * s, 1 * s).upward(26).speed(0.3F * power, 0.95F * power).gravity(0.03F).drag(0.95F).bounce(0.3F).life(18, 40).size(0.05F, 0.12F).sizeCurve(Curve.SHRINK).streak(1.4F).burst((int) (34 * power));
        for (int g = -1; g <= 1; g += 2) {
            c.emit("smoke_billow").ramp(KEMURI).glow(0.05F).bloom(0.1F).lit(0.2F).soft(1.2F).at(top.add(0, 0.4 * s, 0)).sphere(1.8F * s).dir(side(c.dir).scale(g).add(0, 0.12, 0), 20).speed(0.12F * s, 0.42F * s).drag(0.955F).turbulence(0.004F, 0.3F).life(36, 70).size(0.9F * s, 2.0F * s).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.5F))
                .heat(Curve.of(0, 1.0F, 0.12F, 0.78F, 0.4F, 0.55F, 1, 0.30F)).erode(Curve.of(0, 0, 0.35F, 0.16F, 1, 1)).rotation(-50, 50).burst((int) (6 * power + 1));
        }
    }

    private static void uchiage(FxContext c) {
        Vec3 at = c.pos, top = at.add(0, TUTSU_H * c.scale, 0);
        float s = c.scale;
        FxGround g = c.ground(30 * s);
        kuchi(c, top, s, 1);
        FxScreen.shake(1.05F, 18, at, 80);
        FxScreen.flash(0xFFD090, 0.20F * FxScreen.near(at, 60), 6);
        Stage.shine(() -> top, 60, 0xFFB468, 1.1F, 1, 3, 14);
        Stage.bloom(c, () -> top, 90, 0xFFC070, 0.7F, 1, 2, 14);
        FxStyle fast = FxStyle.tile("wind", "noise").uvA(16, 1).uvB(9, 1).scrollA(0.01F, 0).calm(0.6F).ramp(KEMURI).heat(1.0F).glow(0.15F).bloom(0.4F).edge(0, 0.42F).soft(0.4F), wall = FxStyle.tile("smoke", "noise").uvA(13, 1.4F).scrollA(0.002F, 0.05F).uvB(9, 2).scrollB(-0.003F, 0.07F).warp(0.4F).calm(0.62F).ramp(c.dustRamp(at)).matte().edgeSoft(0.30F).soft(1);
        c.draw(18, (d, t, age) -> {
            float q = CoreCurve.out(t), r = (6 + 23 * q) * s;
            d.groundRing(fast.erode(0.1F + 0.9F * q * q), at, r * 0.84F, r, 2.2F * s * (1 - q) + 0.3F, g);
            d.warpRing(top, 26 * s, t, 0.12F, 1.7F * (1 - t));
        });
        c.draw(1, 32, (d, t, age) -> {
            float k = CoreCurve.out(age / 26F), rad = (6 + 13 * k) * s, h = (3.0F - 1.4F * k) * s;
            d.at(at).lathe(wall.erode(0.24F + 0.76F * CoreCurve.smooth((t - 0.25F) / 0.75F)), 48, 6, (u, v, o) -> {
                float a = u * Mth.TWO_PI, lump = 1 + 0.24F * Mth.sin(a * 7 + v * 4) + 0.18F * Mth.sin(a * 13 - v * 6 - age * 0.12F), curl = Mth.PI * 1.1F * v;
                double hx = at.x + Mth.cos(a) * rad, hz = at.z + Mth.sin(a) * rad;
                o.set(rad + h * 0.5F * lump * Mth.sin(curl), (float) (g.height(hx, hz) - at.y) - 0.3F + h * 0.5F * lump * (1 - Mth.cos(curl)), 1, 0.72F - 0.20F * v + 0.4F * (lump - 1));
                o.erode = 0.5F * CoreCurve.smooth((v - 0.5F) / 0.5F);
            });
        });
        // 根元の隙間から横へ噴く火
        FxStyle jet = Homura.fire(HI, 2, 1.2F, 0.12F).glow(0.3F).bloom(0.7F);
        float yaw = c.rand(0, 60);
        c.draw(10, (d, t, age) -> {
            d.at(at.add(0, 0.4 * s, 0)).rotY(yaw).petals(jet.heat(1.5F - 0.6F * t), 11, 4.6F * s, 5.2F * s * CoreCurve.out(age / 3), 1.5F * s, 12, 26, 0.4F, 0.5F, CoreCurve.smooth((t - 0.3F) / 0.7F));
            d.light(at.add(0, 1.5, 0), 22 * s, 0xFF9A48, 4 * (1 - t));
        });
        c.debris(at.add(0, 0.4, 0), UP, 66, 0.7F, 18, 0.30F);
    }

    /** 二発目からの玉。火の尾を引いて、花の芯まで昇る */
    private static void noboru(FxContext c) {
        Vec3 a = c.pos, b = c.target;
        int life = (int) c.param(0, 13), no = (int) c.param(1, 1);
        float s = c.scale, fat = no == SAN ? 1.7F : 1;
        kuchi(c, a, s, no == SAN ? 0.9F : 0.55F);
        FxScreen.shake(no == SAN ? 0.6F : 0.28F, no == SAN ? 12 : 6, a, 60);
        FxStyle trail = Hanabi.o(Hanabi.KIN), side = Hanabi.o(no == SAN ? Hanabi.GIN : no == BOTAN ? Hanabi.RURI : no == CHO ? Hanabi.FUJI : Hanabi.KIN), star = FxStyle.flare().ramp(Hanabi.KIN).heat(1.4F).glow(1).bloom(1).soft(0);
        Vec3 r = side(c.dir);
        java.util.function.Function<Float, Vec3> way = t -> {
            float q = Mth.clamp(t / life, 0, 1), e = 1 - (float) Math.pow(1 - q, 1.9), w = Mth.sin(q * Mth.PI) * Mth.sin(t * 0.8F) * 0.9F * s;
            // 筒を出てから外へ反る
            return new Vec3(Mth.lerp(Math.pow(e, 1.5), a.x, b.x), Mth.lerp(e, a.y, b.y), Mth.lerp(Math.pow(e, 1.5), a.z, b.z)).add(r.scale(w));
        };
        c.draw(life + 7, (d, t, age) -> {
            float over = CoreCurve.clamp((age - life) / 7F), len = no == SAN ? 13 : 8, now = Math.min(age, life);
            FxPath p = new FxPath();
            for (int i = 0; i <= 16; i++) {
                float u = i / 16F;
                p.add(way.apply(Math.max(0, now - len * (1 - u) * (1 - over))), (0.20F + 0.62F * u) * s * fat);
            }
            d.ribbon(trail.heat(1.35F).frame(age * 0.8F % 6).erode(over), p);
            for (int j = 0; j < 2; j++) {
                FxPath z = new FxPath();
                for (int i = 0; i <= 16; i++) {
                    float u = i / 16F, q = Math.max(0, now - len * 0.8F * (1 - u)), an = q * 1.0F + j * Mth.PI;
                    z.add(way.apply(q).add(r.scale(Mth.cos(an) * 0.9 * s * fat * (1.3 - u))).add(c.dir.scale(Mth.sin(an) * 0.9 * s * fat * (1.3 - u))), 0.16F * s * fat * (0.3F + 0.7F * u));
                }
                d.ribbon(side.heat(1.2F).frame((age + j * 2) % 6).erode(over), z);
            }
            if (over <= 0) {
                Vec3 q = way.apply(now);
                d.billboard(star, q, (1.3F + 0.4F * Mth.sin(age * 4)) * s * fat, age * 30);
                d.light(q, 14 * s * fat, 0xFFC070, 2.2F);
            }
        });
    }

    // ------------------------------------------------------------ 花

    /** c.pos=花の芯 c.target=筒の根元 c.scale=空の高さの割合 */
    private static void hana(FxContext c) {
        int i = (int) c.param(0, 0);
        Vec3 o = c.pos, at = c.target;
        float k = c.scale;
        switch (i) {
            case BOTAN -> botan(c, o, k);
            case YANAGI -> yanagi(c, o, k);
            case CHO -> cho(c, o, k);
            case SAN -> san(c, o, k);
            default -> kiku(c, o, k);
        }
        boolean big = i == SAN;
        // 夜空と地面が、花の色に染まって、ゆっくり藍へ戻る
        Stage.sky(at, 260, HANA_YO[i], 1, big ? 12 : 4, big ? 46 : 20).glowAt(() -> o);
        Stage.shine(() -> o, big ? 150 : 110, IRO[i], big ? 1.5F : 1.0F, 1, big ? 14 : 4, big ? 40 : 18);
        Stage.bloom(c, () -> o, 180, IRO[i], big ? 0.95F : 0.45F, 1, big ? 5 : 2, big ? 28 : 14);
        c.draw(big ? 60 : 26, (d, t, age) -> {
            float e = (1 - t) * (1 - t);
            d.light(o, 40 * k, IRO[i], 3 * e);
            d.light(at.add(0, 8 * k, 0), (big ? 40 : 28) * Math.max(0.4F, k), IRO[i], (big ? 3.2F : 1.9F) * e);
        });
        kemuri(c, o, k, big ? 1.7F : 1);
        // 音は、離れているほど遅れて届く
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double far = ear.distanceTo(o);
        String id = switch (i) {
            case BOTAN -> "katon.sanjakudama.botan";
            case YANAGI -> "katon.sanjakudama.yanagi";
            case CHO -> "katon.sanjakudama.cho";
            case SAN -> "katon.sanjakudama.sanjaku";
            default -> "katon.sanjakudama.kiku";
        };
        Vec3 from = ear.add(o.subtract(ear).normalize().scale(Math.min(far, 12)));
        c.after(1 + (int) Math.min(9, far / 11), () -> c.level.playLocalSound(from.x, from.y, from.z, NkSounds.of(id), SoundSource.PLAYERS, big ? 3 : 2, 1, false));
        c.after(1 + (int) Math.min(9, far / 11), () -> FxScreen.shake((big ? 0.8F : 0.24F) * FxScreen.near(o, 170), big ? 16 : 6));
    }

    /** 花の後に残る煙。次の花に照らされながら、風下へ薄くほどける */
    private static void kemuri(FxContext c, Vec3 o, float k, float big) {
        c.emit("smoke_billow").ramp(KEMURI).glow(0.02F).bloom(0).lit(0).soft(0).at(o).sphere(4.5F * k * big).dir(side(c.dir).add(0, -0.08, 0), 26).speed(0.03F, 0.10F).drag(0.99F).life(50, 90).size(2.0F * k * big, 4.2F * k * big).sizeCurve(Curve.of(0, 0.5F, 1, 1.4F)).heat(0.42F).alpha(0.30F, Curve.HOLD_FADE).erode(Curve.of(0, 0.25F, 0.4F, 0.35F, 1, 1)).rotation(-60, 60).after(3).burst((int) (6 * big));
    }

    /** 菊: 芯から先まで、すべての星がまっすぐ金の尾を引く。先だけ、最後に紅へ変わる */
    private static void kiku(FxContext c, Vec3 o, float k) {
        Hanabi h = Hanabi.tama(o, 140, 19.5F * k, 0.10F, 1).air(0.17F, 0.045F * k);
        FxStyle o1 = Hanabi.o(Hanabi.KIN), kin = Hanabi.ten(Hanabi.KIN), beni = Hanabi.ten(Hanabi.BENI), glow = Hanabi.ten(Hanabi.KIN), ray = FxStyle.spokes(19, 0.05F, 0.8F).ramp(Hanabi.KIN).glow(1).bloom(0.8F).soft(0);
        c.draw(46, (d, t, age) -> {
            Hanabi.shin(d, o, glow, ray, 8 * k, age, 0);
            float gone = CoreCurve.smooth((age - 24) / 18F), red = CoreCurve.smooth((age - 13) / 4F);
            for (int i = 0; i < h.n; i++) {
                float q = hash(i * 5), own = CoreCurve.clamp(gone * 1.25F - 0.25F * q);
                if (own < 1) h.tail(d, o1.heat(1.30F - 0.75F * CoreCurve.clamp(age / 40)).alpha(1).erode(0.02F + 0.98F * own), i, age, 20 - 9 * CoreCurve.smooth((age - 16) / 20F), 0.36F * k, 7);
                float tw = age < 26 ? 1 : (hash((int) (age * 1.3F) * 31 + i) > 0.45F ? 1 : 0.15F), a = (1 - CoreCurve.smooth((age - 34 - 8 * q) / 6F)) * tw;
                if (a > 0.02F) {
                    Vec3 p = h.at(i, age);
                    if (red < 1) d.billboard(kin.heat(1.2F).alpha(a * (1 - red)), p, 0.75F * k, 0);
                    if (red > 0) d.billboard(beni.heat(1.05F).alpha(a * red), p, 1.10F * k, 0);
                }
            }
        });
        // 玉皮: 破れた紙が、焦げながら舞い落ちる
        c.emit("item_scrap").ramp(KAMI).matte().lit(0.6F).at(o).sphere(2 * k).outward().speed(0.2F, 0.7F).gravity(0.012F).drag(0.93F).turbulence(0.01F, 0.5F).tumble().spin(-16, 16).life(70, 120).size(0.18F, 0.42F).alpha(Curve.HOLD_FADE).burst(18);
    }

    /** 牡丹: 尾を引かない丸い光の粒だけの花。瑠璃から桃へ、上から順に色が変わる。芯は銀 */
    private static void botan(FxContext c, Vec3 o, float k) {
        Hanabi h = Hanabi.tama(o, 170, 17.5F * k, 0.04F, 2).air(0.20F, 0.06F * k), core = Hanabi.tama(o, 54, 7.6F * k, 0.06F, 5).air(0.20F, 0.06F * k);
        FxStyle ao = Hanabi.ten(Hanabi.RURI), momo = Hanabi.ten(Hanabi.MOMO), gin = Hanabi.ten(Hanabi.GIN), ot = Hanabi.o(Hanabi.RURI), glow = Hanabi.ten(Hanabi.RURI), ray = FxStyle.spokes(23, 0.05F, 0.5F).ramp(Hanabi.RURI).glow(1).bloom(0.8F).soft(0);
        c.draw(40, (d, t, age) -> {
            Hanabi.shin(d, o, glow, ray, 7 * k, age, 0.3F);
            for (int i = 0; i < h.n; i++) {
                float q = hash(i * 9 + 4), turn = CoreCurve.smooth((age - 11 - 5 * (0.5F - h.y[i] / (35 * k))) / 2.5F), a = 1 - CoreCurve.smooth((age - 24 - 9 * q) / 5F);
                if (age > 23) a *= hash((int) (age * 1.5F) * 17 + i) > 0.4F ? 1 : 0.1F;
                if (age < 8) h.tail(d, ot.heat(1.1F).erode(CoreCurve.smooth((age - 3) / 5F)), i, age, 3.5F, 0.20F * k, 3);
                if (a < 0.02F) continue;
                Vec3 p = h.at(i, age);
                float size = (0.80F + 0.40F * CoreCurve.smooth(age / 8)) * k;
                if (turn < 1) d.billboard(ao.heat(1.15F).alpha(a * (1 - turn)), p, size, 0);
                if (turn > 0) d.billboard(momo.heat(1.15F + 0.5F * turn * (1 - turn) * 4).alpha(a * turn), p, size * (1 + 0.5F * turn * (1 - turn) * 4), 0);
            }
            for (int i = 0; i < core.n; i++) {
                float a = 1 - CoreCurve.smooth((age - 18 - 7 * hash(i)) / 5F);
                if (a > 0.02F) d.billboard(gin.heat(1.1F).alpha(a), core.at(i, age), 0.75F * k, 0);
            }
        });
    }

    /** 柳: 火が冷めずに、長い枝となって地の近くまで垂れる */
    private static void yanagi(FxContext c, Vec3 o, float k) {
        Hanabi h = Hanabi.tama(o, 116, 20 * k, 0.35F, 3).air(0.12F, 0.56F * k);
        for (int i = 0; i < h.n; i++) h.y[i] = Math.abs(h.y[i]) * 0.75F + 1.5F * k * hash(i * 3);
        FxStyle o1 = Hanabi.o(Hanabi.KIN), glow = Hanabi.ten(Hanabi.KIN), ray = FxStyle.spokes(11, 0.05F, 0.8F).ramp(Hanabi.KIN).glow(1).bloom(0.8F).soft(0), sen = FxStyle.sprite("hanabi_sen").ramp(Hanabi.KIN).glow(1).bloom(1).soft(0);
        c.draw(74, (d, t, age) -> {
            Hanabi.shin(d, o, glow, ray, 6 * k, age, 0.7F);
            for (int i = 0; i < h.n; i++) {
                float q = hash(i * 5 + 2), own = CoreCurve.clamp(CoreCurve.smooth((age - 30) / 40F) * 1.3F - 0.3F * q);
                if (own >= 1) continue;
                // 上の端から消えていき、枝の先だけが残って落ちる
                h.tail(d, o1.heat(1.15F - 0.55F * CoreCurve.clamp(age / 60)).erode(0.03F + 0.97F * own), i, age, 34 - 16 * CoreCurve.smooth((age - 26) / 30F), (0.26F + 0.14F * q) * k, 10);
                if ((int) (age * 0.5F + i * 7) % 9 == 0) d.billboard(sen.frameAt(Mth.frac(age * 0.25F)), h.at(i, age), 0.9F * k, i * 40);
            }
        });
        Vec3 at = c.target;
        ame(c, at, k, 16, 30, 13);
    }

    /** 型物: 小さな渦が二つ、続いて大きな蝶。点を結んだ蝶は二度羽ばたき、こちらへ舞って金の粉になる */
    private static void cho(FxContext c, Vec3 o, float k) {
        Vec3 back = c.dir.scale(-1), r = side(c.dir), face = back.scale(0.78).add(0, -0.62, 0), up = new Vec3(0, 0.78, 0).add(back.scale(0.62));
        List<float[]> pts = chou();
        FxStyle[] ten = {Hanabi.ten(Hanabi.FUJI), Hanabi.ten(Hanabi.KIN), Hanabi.ten(Hanabi.MOMO)}, tail = {Hanabi.o(Hanabi.FUJI), Hanabi.o(Hanabi.KIN), Hanabi.o(Hanabi.MOMO)};
        FxStyle take = Hanabi.ten(Hanabi.TAKE), glow = Hanabi.ten(Hanabi.FUJI), ray = FxStyle.spokes(17, 0.05F, 0.6F).ramp(Hanabi.FUJI).glow(1).bloom(0.8F).soft(0);
        interface Way {
            Vec3 at(float[] p, float t);
        }
        Way way = (p, t) -> {
            float open = 1 - (float) Math.exp(-0.34F * t), fly = Math.max(0, t - 11), flap = 62 * Mth.sin(fly * 0.62F) * CoreCurve.smooth(fly / 3) * Mth.DEG_TO_RAD, x = p[0] * open * k * 1.25F, y = p[1] * open * k * 1.25F;
            double go = 0.030 * Math.pow(fly, 1.75) * k;
            float w = Mth.cos(flap), z = Math.abs(x) * Mth.sin(flap);
            // 羽ばたくたびに体が浮く
            return o.add(r.scale(x * w + go * 0.10)).add(up.scale(y)).add(0, go * 0.45 - 0.02 * t * k + 0.9 * k * Mth.sin(fly * 0.62F - 1.2F) * CoreCurve.smooth(fly / 3), 0).add(face.scale(z)).add(back.scale(go));
        };
        c.draw(44, (d, t, age) -> {
            Hanabi.shin(d, o, glow, ray, 7 * k, age, 0.5F);
            FxPath q = new FxPath();
            for (int i = 0; i < pts.size(); i++) {
                float[] p = pts.get(i);
                int col = (int) p[2];
                float h = hash(i * 3 + 1), gone = CoreCurve.smooth((age - 28 - 9 * h) / 6F);
                if (gone >= 1) continue;
                float tw = age > 26 && hash((int) (age * 1.4F) * 13 + i) < 0.35F ? 0.2F : 1;
                Vec3 a = way.at(p, age);
                d.billboard(ten[col].heat(1.15F).alpha((1 - gone) * tw), a, (col == 1 ? 0.95F : 0.82F) * k, 0);
                // 羽ばたきの残像
                if (age > 1) {
                    q.clear();
                    for (int j = 0; j <= 4; j++) q.add(way.at(p, Math.max(0, age - 2.6F * (1 - j / 4F))), 0.24F * k * (0.3F + 0.7F * j / 4F));
                    d.ribbon(tail[col].frame((age + i) % 6).heat(0.95F).erode(0.05F + 0.95F * gone), q);
                }
            }
            // 渦
            for (int g = -1; g <= 1; g += 2) {
                Vec3 e = o.add(r.scale(17 * g * k)).add(0, (g > 0 ? 6 : -7) * k, 0);
                float open = 1 - (float) Math.exp(-0.36F * age), gone = CoreCurve.smooth((age - 17) / 10F);
                for (int i = 0; i < 38 && gone < 1; i++) {
                    float u = i / 37F, a = g * (u * 13.5F - age * 0.16F), rad = 5.0F * (0.10F + 0.90F * u) * open * k;
                    if (hash(i * 7 + g) < gone) continue;
                    d.billboard(take.heat(1.1F).alpha(1 - gone * 0.6F), e.add(r.scale(Mth.cos(a) * rad)).add(up.scale(Mth.sin(a) * rad)).add(0, -0.03 * age * k, 0), (0.58F + 0.26F * u) * k, 0);
                }
            }
        });
        c.after(26, () -> c.emit(FxStyle.glow()).ramp(Hanabi.FUJI).glow(1).bloom(1).at(o.add(back.scale(5 * k)).add(0, 3 * k, 0)).box(11 * k, 6 * k, 3 * k).dir(new Vec3(0, -1, 0), 50).speed(0.02F, 0.10F).gravity(0.004F).drag(0.97F).turbulence(0.012F, 0.4F).life(24, 50).size(0.08F, 0.20F).alpha(Curve.BELL).burst(40));
    }

    /** 蝶の点。x 右 y 上 色（0 藤 1 山吹 2 桃） */
    private static List<float[]> chou() {
        List<float[]> all = new ArrayList<>();
        float[][] ue = {{0.6F, 0.8F}, {2.6F, 4.6F}, {6.2F, 8.6F}, {10.2F, 10.4F}, {12.6F, 9.2F}, {12.2F, 6.0F}, {10.2F, 3.0F}, {6.6F, 1.0F}, {0.8F, 0.1F}},
            shita = {{0.8F, -0.4F}, {5.0F, -0.8F}, {8.6F, -2.2F}, {9.6F, -5.0F}, {8.0F, -7.4F}, {6.4F, -10.6F}, {5.4F, -7.8F}, {3.0F, -5.2F}, {0.6F, -1.6F}}, hige = {{0.3F, 3.4F}, {1.4F, 6.2F}, {3.4F, 8.4F}, {5.0F, 8.8F}, {5.4F, 7.6F}, {4.4F, 7.4F}};
        for (int g = -1; g <= 1; g += 2) {
            nui(all, ue, 26, g, 0);
            nui(all, shita, 22, g, 2);
            nui(all, hige, 9, g, 1);
            maru(all, 9.0F * g, 7.0F, 1.7F, 9, 1);
            maru(all, 6.6F * g, -4.6F, 1.3F, 7, 1);
            // 翅の脈
            for (int i = 1; i < 6; i++) all.add(new float[] {g * i * 1.35F, 0.7F + i * 1.05F, 2});
            for (int i = 1; i < 5; i++) all.add(new float[] {g * i * 1.3F, -0.9F - i * 0.65F, 0});
        }
        for (int i = 0; i < 9; i++) all.add(new float[] {0, 3.2F - i * 0.85F, 1});
        return all;
    }

    private static void nui(List<float[]> all, float[][] p, int n, int g, int col) {
        for (int i = 0; i < n; i++) {
            float x = i / (n - 1F) * (p.length - 1);
            int a = Math.min(p.length - 2, (int) x);
            float u = x - a;
            float[] b = p[Math.max(0, a - 1)], q = p[a], w = p[a + 1], z = p[Math.min(p.length - 1, a + 2)];
            all.add(new float[] {g * cat(b[0], q[0], w[0], z[0], u), cat(b[1], q[1], w[1], z[1], u), col});
        }
    }

    private static float cat(float a, float b, float c, float d, float t) {
        return 0.5F * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
    }

    private static void maru(List<float[]> all, float x, float y, float r, int n, int col) {
        for (int i = 0; i < n; i++) all.add(new float[] {x + r * Mth.cos(i * Mth.TWO_PI / n), y + r * Mth.sin(i * Mth.TWO_PI / n), col});
    }

    /** 正三尺玉: 空を覆う錦の冠。瑠璃の芯、紅の中輪、金の外輪。先が割れて弾け、金の雨になって降りる */
    private static void san(FxContext c, Vec3 o, float k) {
        Hanabi soto = Hanabi.tama(o, 270, 45 * k, 0.08F, 7).air(0.115F, 0.36F * k), naka = Hanabi.tama(o, 104, 25 * k, 0.05F, 11).air(0.15F, 0.10F * k), shin = Hanabi.tama(o, 60, 11.5F * k, 0.05F, 13).air(0.17F, 0.08F * k);
        FxStyle kin = Hanabi.o(Hanabi.KIN), ben = Hanabi.o(Hanabi.BENI), t0 = Hanabi.ten(Hanabi.KIN), t1 = Hanabi.ten(Hanabi.BENI), t2 = Hanabi.ten(Hanabi.RURI), glow = Hanabi.ten(Hanabi.KIN), ray = FxStyle.spokes(29, 0.04F, 0.9F).ramp(Hanabi.KIN).glow(1).bloom(1).soft(0), sen = FxStyle.sprite("hanabi_sen").ramp(Hanabi.GIN).glow(1).bloom(1.1F).soft(0), ring = FxStyle.brushRing(0.95F, 0.018F).ramp(Hanabi.KIN).glow(0.8F).bloom(0.8F).soft(0);
        c.draw(82, (d, t, age) -> {
            Hanabi.shin(d, o, glow, ray, 20 * k, age * 0.75F, 0.2F);
            if (age < 9) {
                float a = age / 9;
                d.billboard(ring.brush(1, 0).heat(1.2F - 0.6F * a).erode(0.05F + 0.95F * a * a), o, 60 * k * CoreCurve.out(a), 0);
                d.warpRing(o, 60 * k, a, 0.10F, 1.6F * (1 - a));
            }
            float cool = CoreCurve.clamp(age / 66);
            for (int i = 0; i < soto.n; i++) {
                float q = hash(i * 5 + 9), own = CoreCurve.clamp(CoreCurve.smooth((age - 40) / 40F) * 1.35F - 0.35F * q);
                if (own >= 1) continue;
                soto.tail(d, kin.heat(1.40F - 0.72F * cool).erode(0.02F + 0.98F * own), i, age, 27 - 10 * CoreCurve.smooth((age - 30) / 34F), (0.66F - 0.20F * cool) * k, 9);
                if (age < 30) d.billboard(t0.heat(1.2F).alpha(1 - CoreCurve.smooth((age - 22) / 8F)), soto.at(i, age), 1.25F * k, 0);
                // 先割れ
                float w = age - 23 - 11 * hash(i * 13 + 5);
                if (w > 0 && w < 9) d.billboard(sen.frameAt(w / 9), soto.at(i, age), (2.8F + 1.6F * q) * k, i * 53);
            }
            float g1 = CoreCurve.smooth((age - 24) / 16F), g2 = CoreCurve.smooth((age - 19) / 12F);
            for (int i = 0; i < naka.n && g1 < 1; i++) {
                float own = CoreCurve.clamp(g1 * 1.3F - 0.3F * hash(i * 3)), tw = age > 22 && hash((int) (age * 1.4F) * 19 + i) < 0.4F ? 0.2F : 1;
                naka.tail(d, ben.heat(1.15F - 0.3F * cool).erode(0.02F + 0.98F * own), i, age, 9, 0.42F * k, 5);
                d.billboard(t1.heat(1.1F).alpha((1 - own) * tw), naka.at(i, age), 1.55F * k, 0);
            }
            for (int i = 0; i < shin.n && g2 < 1; i++) {
                float own = CoreCurve.clamp(g2 * 1.3F - 0.3F * hash(i * 7));
                d.billboard(t2.heat(1.15F).alpha(1 - own), shin.at(i, age), 1.40F * k, 0);
            }
        });
        ame(c, c.target, k, 18, 44, 20);
    }

    /** 火の雨。地に落ちて跳ねる */
    private static void ame(FxContext c, Vec3 at, float k, int from, int ticks, float r) {
        FxStyle sen = FxStyle.sprite("hanabi_sen").ramp(Hanabi.KIN).glow(1).bloom(1).soft(0);
        float s = Math.max(0.45F, k);
        c.emit(FxStyle.spark()).ramp(Hanabi.KIN).glow(1).bloom(1).at(at.add(0, 25 * k, 0)).box(r * s, 5 * k, r * s).dir(new Vec3(0, -1, 0), 8).speed(0.30F, 0.60F).gravity(0.008F).drag(0.985F).life(34, 60).size(0.05F, 0.11F).streak(2.4F).dieOnHit().alpha(Curve.HOLD_FADE)
            .onHit(new FxContext(c.raw).emit(sen).life(5, 9).size(0.35F, 0.7F).speed(0, 0), 1).after(from).rate(3.4F * s, ticks);
    }

    /** 敵が火の雨とともに落ちてくる */
    private static void ochiru(FxContext c) {
        Vec3 at = c.pos;
        c.emit("smoke_billow").ramp(c.dustRamp(at)).matte().soft(1).at(at.add(0, 0.3, 0)).ring(0.7F, 0.4F).outward().speed(0.10F, 0.24F).lift(0.04F).drag(0.88F).life(18, 32).size(0.6F, 1.1F).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-50, 50).burst(8);
        c.emit(FxStyle.spark()).ramp(Hanabi.KIN).glow(1).bloom(1).at(at.add(0, 0.3, 0)).upward(62).speed(0.15F, 0.5F).gravity(0.03F).drag(0.95F).bounce(0.4F).life(14, 30).size(0.03F, 0.07F).streak(1.3F).burst(18);
        FxStyle star = FxStyle.sprite("hanabi_sen").ramp(Hanabi.KIN).glow(1).bloom(1).soft(0);
        c.draw(9, (d, t, age) -> {
            for (int i = 0; i < 4; i++) d.billboard(star.frameAt(t), at.add(Mth.cos(i * 1.7F) * 0.9, 0.5 + 0.3 * (i % 2), Mth.sin(i * 1.7F) * 0.9), 1.1F, i * 70);
            d.light(at.add(0, 0.8, 0), 7, 0xFFC060, 2 * (1 - t));
        });
        c.debris(at.add(0, 0.2, 0), UP, 60, 0.35F, 8, 0.22F);
        c.decal(FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.5F).frame(8), at, 1.8F, c.rand(0, 360), 160);
        FxScreen.shake(0.25F, 6, at, 18);
    }
}
