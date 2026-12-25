package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.katon.InseiOtoshi;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 隕星。漆黒の空に金継ぎのような割れ目が走り、欠けた空の穴から、灼けた継ぎ目を持つ逆さの岩山が押し出される。
 * 流れ: 掌の火が天へ昇る(0-9) → 影絵、天が割れる(9-18) → 空の欠片が落ち、岩が覗く(18-34) → 影が広がり、風と石が吸い上げられ、子星が降る(34-79) → 無音 → 一気に落ちる(86-93) → 五段の爆発、めくれる大地、灰の柱 → 灼けた窪地と降り続く灰(-300)。
 * 見せ場: 三人称は、小さな術者の頭上を覆う岩の腹と、足元いっぱいの影。一人称は、割れた空を背に迫る岩。
 */
final class InseiOtoshiFx {
    private static final int CRACK = InseiOtoshi.CRACK, OPEN = InseiOtoshi.OPEN, DROP = InseiOtoshi.DROP, HIT = InseiOtoshi.HIT;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 星が昼を奪う: 墨紫の天、蘇芳の地平 */
    private static final SkyTone YAMI = SkyTone.of(0x07040C, 0x220C1E, 0x9A3328).cloud(0.80F, 0x0C0610, 0xD0683A).swirl(0.65F).glow(0xFFCF8A, 0.62F).streak(0x6A1C1A, 0.30F).land(0xD88468, 0.55F, 0.26F).dim(0.52F);
    /** 落ちた後: 灰に煙る空と、かすれた朱の陽 */
    private static final SkyTone HAI = SkyTone.of(0x2A2324, 0x57443C, 0xB4764C).cloud(0.72F, 0x241D1E, 0xC88E62).swirl(0.15F).glow(0xFF9A54, 0.45F).land(0xD2A488, 0.52F, 0.22F).dim(0.30F).haze(0.30F);
    private static final Kage WARE = Kage.of(0x9E1C14, 0x0A0408, 0xFFE3A0, 2).flip(1), OCHI = Kage.of(0xFFF3D8, 0x100608, 0xFF7A2A, 2).then(0x120509, 0xFFC87A, 0xFFFFFF, 1);
    /** 金継ぎの金 */
    private static final FxRamp KIN = FxRamp.stops(0F, 0x4A1408, 0.25F, 0xB4561A, 0.5F, 0xF0A030, 0.75F, 0xFFDC80, 1F, 0xFFFBE8);
    /** 空の穴の向こうの火 */
    private static final FxRamp ANA = FxRamp.stops(0F, 0x1A040A, 0.18F, 0x5A0E10, 0.38F, 0xB82A12, 0.56F, 0xF06A1C, 0.74F, 0xFFAE40, 0.90F, 0xFFE8A6, 1F, 0xFFFDF0);
    /** 漆黒の空の欠片 */
    private static final FxRamp URUSHI = FxRamp.stops(0F, 0x050308, 0.35F, 0x140A16, 0.62F, 0x2C1424, 0.82F, 0x5E2430, 1F, 0xC05A34);
    /** 岩を包む火: 煤 → 蘇芳 → 朱 → 橙 → 金 */
    private static final FxRamp HI = FxRamp.stops(0F, 0x0E0508, 0.16F, 0x3A0A0E, 0.34F, 0x96160F, 0.52F, 0xE0401A, 0.68F, 0xFF7E26, 0.82F, 0xFFBE54, 0.93F, 0xFFEDB0, 1F, 0xFFFFF2);
    /** 黒煙: 底は赤く照り返す */
    private static final FxRamp KEMURI = FxRamp.stops(0F, 0x08060A, 0.22F, 0x17121A, 0.44F, 0x2E2428, 0.64F, 0x54413E, 0.80F, 0x8E5A3E, 0.92F, 0xE07A34, 1F, 0xFFC060);
    private static final FxRamp KAGE = FxRamp.stops(0F, 0x040206, 0.5F, 0x0A0408, 1F, 0x1A080A);
    private static final int GLOW = 0xFF7A34;

    private InseiOtoshiFx() {}

    static void register() {
        FxRegistry.registerEntity("katon/insei_otoshi/hoshi", (JutsuZone e) -> new Hoshi(e));
        FxRegistry.register("katon/insei_otoshi/koboshi", InseiOtoshiFx::koboshi);
        FxRegistry.register("katon/insei_otoshi/chakudan", InseiOtoshiFx::chakudan);
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    /** 掘り返された土の肌。草や道は中の土にする */
    private static BlockState soil(FxContext c, Vec3 at) {
        BlockState s = FxDebris.below(c.level, at);
        if (s == null || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)) return Blocks.DIRT.defaultBlockState();
        return s.is(BlockTags.SNOW) ? Blocks.SNOW_BLOCK.defaultBlockState() : s;
    }

    private static FxStyle flame(float u, float v, float speed) {
        return FxStyle.tile("flame", "noise").uvA(u, v).scrollA(0.004F, speed).uvB(u + 1, v * 1.5F).scrollB(-0.007F, speed * 1.6F).warp(0.45F).calm(0.42F).ramp(HI).glow(0.16F).bloom(0.45F).edgeSoft(0.10F).soft(0);
    }

    private static FxStyle smoke(float u, float v, float speed) {
        return FxStyle.tile("smoke", "noise").uvA(u, v).scrollA(0.003F, speed).uvB(u + 1, v * 1.6F).scrollB(-0.005F, speed * 1.5F).warp(0.45F).calm(0.45F).ramp(KEMURI).glow(0.05F).bloom(0.12F).lit(0).edgeSoft(0.22F).soft(0);
    }

    // ------------------------------------------------------------ 天の割れ目・岩・影・風

    private static final class Hoshi extends BodyFx<JutsuZone> {
        /** 割れ目の輪の半径。いちばん内の二つの輪が欠け落ちて穴になる */
        private static final float[] RINGS = {0, 7.5F, 15.5F, 27, 46};
        private static final int S = 13;
        private final float[][][] net = new float[RINGS.length][S][2];
        private final FxStyle skin = InseiIwa.skin(), mantle = flame(7, 1.7F, 0.045F), core = flame(5, 1.6F, 0.05F).heat(1.15F), soot = smoke(5, 1.6F, 0.028F), bow = flame(9, 1.2F, 0.09F),
            gold = FxStyle.strip().ramp(KIN).heat(1.0F).glow(0.75F).bloom(0.9F).soft(0), shard = FxStyle.tile("noise").uvA(0.6F, 0.6F).calm(0.45F).ramp(URUSHI).glow(0).bloom(0).lit(0).soft(0),
            hole = FxStyle.tile("flame", "noise").uvA(3, 1.4F).scrollA(0.003F, -0.012F).uvB(4, 2).scrollB(-0.004F, -0.02F).warp(0.5F).calm(0.62F).ramp(ANA).glow(0.35F).bloom(0.7F).edge(0, 0.10F).edgeSoft(0.10F).soft(0),
            halo = FxStyle.glow().ramp(ANA).heat(0.8F).glow(0.8F).bloom(0.5F).soft(0), shadow = FxStyle.sprite("insei_kage").ramp(KAGE).glow(0).bloom(0).lit(0), ware = FxStyle.sprite("insei_ware").ramp(InseiIwa.HADA).glow(0.5F).bloom(0.7F).lit(0),
            ring = FxStyle.brushRing(0.93F, 0.028F).ramp(HI).glow(0.35F).bloom(0.6F), wind = FxStyle.tile("wind", "noise").uvA(7, 1).uvB(5, 2).scrollA(0.012F, 0.02F).scrollB(-0.004F, 0.03F).warp(0.2F).ramp(c.dustRamp(e.position())).matte().edge(0, 0.45F).edgeSoft(0.25F).soft(0.4F);
        private Vec3 o, f, r, axis, crack, pos = Vec3.ZERO, at;
        private float R = 10, room = 60;
        private FxGround ground;
        private FxStyle dirt;
        private Sky sky;
        private int endAge = -1;

        Hoshi(JutsuZone e) {
            super(e);
        }

        private void begin() {
            LivingEntity who = e.owner();
            at = e.position();
            o = who != null ? who.position() : at.subtract(16, 0, 0);
            Vec3 h = at.subtract(o).multiply(1, 0, 1);
            f = h.lengthSqr() < 0.6 ? who == null ? new Vec3(1, 0, 0) : Vec3.directionFromRotation(0, who.getYRot()) : h.normalize();
            r = new Vec3(-f.z, 0, f.x);
            axis = InseiOtoshi.axis(f);
            crack = at.add(axis.scale(InseiOtoshi.FAR + 3));
            R = e.fxScale();
            room = e.fxParam();
            ground = FxGround.around(c.level, at, 22);
            dirt = FxStyle.block(soil(c, at), BlockPos.containing(at)).lit(1).glow(0).bloom(0).soft(0).solid(true);
            for (int j = 0; j < RINGS.length; j++) {
                for (int i = 0; i < S; i++) {
                    float a = (i + (hash(i * 7 + j * 31) - 0.5F) * 0.75F) / S * Mth.TWO_PI, q = RINGS[j] * (1 + (hash(i * 13 + j * 17 + 5) - 0.5F) * 0.42F);
                    net[j][i][0] = Mth.cos(a) * q;
                    net[j][i][1] = Mth.sin(a) * q;
                }
            }
            stage(who);
            signal();
        }

        private boolean roofed() {
            return room < 59;
        }

        private void stage(LivingEntity who) {
            sky = Stage.sky(at, 170, YAMI, 9, -1, 6).glowAt(() -> crack);
            if (c.mine()) Stage.quiet(HIT + 56);
            if (who == null) return;
            CutList l = CutList.of(who, JutsuRank.S);
            // 一: 掌の火を天へ放つ術者を、足元から
            l.cut(OPEN - 7).from(l.me(1.5, 0.35, 3.3)).to(l.me(1.0, 0.3, 2.5)).look(l.me(0, 1.9, 0)).lookTo(l.me(0, 2.3, 0)).roll(-6, -1).fov(0.04F, 0);
            if (roofed()) {
                // 屋根の下では、術者の肩越しに、灼ける天井と影を見せ続ける
                l.cut(DROP - 2 - (OPEN - 7)).from(l.me(1.5, 0.5, -2.6)).to(l.me(1.0, 0.35, -3.6)).look(() -> at.add(0, Math.min(5, room * 0.55), 0)).fov(0.08F, 0.20F);
                l.cut(34).from(l.me(1.2, 0.5, -3.2)).to(l.me(1.8, 0.7, -4.4)).look(() -> at.add(0, 2.5, 0)).fov(0.16F, 0.10F);
            } else {
                int lr = l.side(at, 26, 5, 6, at.add(axis.scale(InseiOtoshi.NEAR)));
                Vec3 s = r.scale(lr);
                // 二: 背中越しに見上げる。割れて欠け落ちる空と、覗く岩
                l.cut(27).from(l.me(-1.1, 0.45, -3.0)).to(l.me(-1.6, 0.35, -4.6)).look(l.me(0, 11, 7)).lookTo(l.me(0, 9.0, 9)).fov(0.14F, 0.26F).roll(3, 0);
                // 三: 岩の肩越しに見下ろす。豆粒の術者と、広がる影
                l.cut(22).from(() -> pos.add(s.scale(R * 1.75)).add(0, R * 0.95, 0).subtract(f.scale(R * 0.9))).look(() -> pos.lerp(at.lerp(o, 0.3), 0.55)).fov(0.20F, 0.12F).roll(-9, -3).ease(CutList::linear).free();
                // 四: 影の縁の地面すれすれから、覆いかぶさる岩の腹
                l.cut(DROP - 1 - (OPEN - 7) - 49).from(l.aim(at, lr * 5.5, 0.6, 15)).to(l.aim(at, lr * 6.8, 0.5, 17.5)).look(() -> at.lerp(pos, 0.42)).lookTo(() -> at.lerp(pos, 0.50)).fov(0.16F, 0.28F).roll(4, 0).free();
                // 五: 真横からの引き。一気に落ちて、爆ぜる
                l.cut(38).from(l.aim(at, lr * 34, 2.2, 9)).to(l.aim(at, lr * 39, 3.4, 11)).look(CutList.at(at.add(0, 15, 0))).lookTo(CutList.at(at.add(0, 12.5, 0))).fov(0.14F, 0.20F).free();
            }
            // 六: 灰の降る中、背を向けて立つ術者
            l.cut(26).from(l.me(-1.7, 0.45, -3.4)).to(l.me(-2.3, 0.6, -4.6)).look(() -> who.position().add(0, 1.9, 0).lerp(at.add(0, 7, 0), 0.30)).roll(3, 0).fov(0.04F, 0.12F);
            l.out(12);
            // 一人称: 割れる空を仰ぐ → 影の中の獲物へ目を落とす → 覆いかぶさる岩 → 落ちるのを追う → 爆風で押される
            Vec3 high = roofed() ? at.add(0, room, 0) : crack;
            l.gaze(CRACK - 2, 7, () -> high, roofed() ? 0.5F : 0.62F, -2, 0).gaze(36, 14, () -> at.add(0, 3.5, 0), 0.60F).gaze(58, 14, () -> roofed() ? at.add(0, room * 0.6, 0) : pos.subtract(0, R * 0.7, 0), 0.62F, 2, 0.2F)
                .gaze(DROP, 7, () -> at.add(0, 4, 0), 0.80F).gaze(HIT, 3, () -> at.add(0, 7, 0), 0.6F, -4, 1.5F).gaze(HIT + 16, 20, null, 0);
            l.play();
        }

        /** 合図: 掌に火が灯り、一筋の火が天へ昇る */
        private void signal() {
            boolean fp = FxAnchor.firstPerson(c.entity());
            FxAnchor palm = c.bone("hand_r");
            FxStyle seed = FxStyle.sprite("fire_ball_small").ramp(HI).heat(1.2F).glow(0.6F).bloom(0.9F).soft(0).front(), glare = FxStyle.glow().ramp(KIN).glow(1).bloom(0.9F).soft(0);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(palm).sphere(fp ? 0.5F : 1.3F, 0.5F).inward().speed(0.06F, 0.14F).life(5, 8).size(0.012F, 0.03F).streak(1.2F).rate(6, 4);
            c.draw(CRACK + 1, (d, t, age) -> {
                float k = CoreCurve.clamp((age - 2.5F) / (CRACK - 2.5F)), z = k * k;
                Vec3 from = o.add(r.scale(0.35)).add(0, 2.15, 0), p = from.lerp(crack, z * 0.96);
                if (age < 4) d.at(from).billboard(seed.frame(age * 1.5F % 8), (fp ? 0.12F : 0.30F) * CoreCurve.back(age / 3), 0);
                else {
                    FxPath q = new FxPath();
                    for (int i = 0; i <= 14; i++) {
                        float u = i / 14F, zz = (float) Math.pow(Math.max(0, k - 0.34F * (1 - u)), 2) * 0.96F;
                        Vec3 a = from.lerp(crack, zz), side = r.scale(Math.sin(u * 9 + age) * 0.35 * (1 - u) * (1 + 6 * zz)).add(f.scale(Math.cos(u * 9 + age) * 0.35 * (1 - u) * (1 + 6 * zz)));
                        q.add(a.x + side.x, a.y + side.y, a.z + side.z, (0.07F + 1.1F * z) * u, u);
                    }
                    d.ribbon(gold.heat(1.3F).alpha(1).erode(0), q);
                    d.billboard(glare.alpha(1), p, 0.5F + 5.5F * z, 0);
                }
                d.light(p, 9 + 8 * z, GLOW, 2.2F);
            });
            c.after(3, () -> {
                c.emit("dust_ring").ramp(c.dustRamp(o)).matte().at(o.add(0, 0.08, 0)).flat().speed(0, 0).life(10, 10).size(1.8F).alpha(0.7F, Curve.HOLD_FADE).burst(1);
                FxScreen.shake(0.22F, 5, o, 14);
            });
        }

        /** 割れ目の口から地までの、岩の中心の距離 */
        private float along(float t) {
            float near = (float) InseiOtoshi.NEAR * (0.55F + 0.045F * R), far = (float) InseiOtoshi.FAR;
            if (t < DROP) {
                float u = CoreCurve.clamp((t - OPEN) / (float) (DROP - 5 - OPEN)), rise = CoreCurve.smooth((t - DROP + 6) / 6) * 2.2F;
                return near + (far - near) * (float) Math.pow(1 - u, 1.75) + rise;
            }
            float k = CoreCurve.clamp((t - DROP) / (float) (HIT - DROP));
            return Mth.lerp((float) Math.pow(k, 2.1), near + 2.2F, -R * 0.05F);
        }

        @Override
        protected void update() {
            if (o == null) begin();
            if (e.ending() && endAge < 0) {
                endAge = age;
                sky.end();
            }
            if (age >= HIT || endAge >= 0) return;
            if (age == CRACK) {
                if (c.mine()) Stage.kage(WARE, () -> crack);
                FxScreen.shake(0.55F, 10, o, 60);
                Stage.bloom(c, () -> crack, 160, 0xFFD890, 0.5F, 2, 4, 14);
            }
            if (age == OPEN) {
                FxScreen.shake(0.8F, 16, o, 70);
                FxScreen.flash(0xFFC070, 0.28F * FxScreen.near(at, 90), 7);
                Stage.shine(() -> crack, 170, 0xFFB468, 1.0F, 4, DROP - OPEN, 6);
                // 天から降ってくる金の粉と、空の粉
                c.emit(FxStyle.glow()).ramp(KIN).glow(1).bloom(1).at(at.add(axis.scale(34))).box(26, 12, 26).dir(axis.scale(-1), 12).speed(0.15F, 0.45F).drag(0.985F).turbulence(0.008F, 0.4F).life(50, 100).size(0.04F, 0.11F).alpha(Curve.BELL).after(8).burst(60);
            }
            float k = CoreCurve.clamp((age - OPEN - 8) / (float) (DROP - OPEN - 8));
            if (age > OPEN + 8 && age < DROP - 7) {
                // 風が吸い上げる: 塵・草・小石・火の粉が、地を這って岩へ昇る
                java.util.function.Supplier<Vec3> pull = () -> at.add(axis.scale(9));
                if (age % 2 == 0) {
                    c.emit("rock_pebble").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.1, 0)).ring(14 * R / 10, 6).inward().speed(0.10F, 0.2F).attract(pull, 0.012F + 0.02F * k, 1.5F).life(26, 40).size(0.06F, 0.20F).spin(-9, 9).playSpeed().randomStart().alpha(Curve.HOLD_FADE).burst(3 + (int) (4 * k));
                    c.emit("kusa").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.2, 0)).ring(15 * R / 10, 5).inward().speed(0.15F, 0.3F).attract(pull, 0.014F + 0.02F * k, 1.5F).orbit(UP, 2).life(22, 36).size(0.10F, 0.22F).tumble().spin(-14, 14).alpha(Curve.HOLD_FADE).burst(2);
                }
                c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(at.add(0, 0.3, 0)).ring(10 * R / 10, 8).upward(20).speed(0.05F, 0.2F).attract(pull, 0.012F + 0.03F * k, 1.5F).life(16, 30).size(0.03F, 0.07F).streak(1.5F).alpha(Curve.BELL).burst(2 + (int) (5 * k));
                if (age % 6 == 0) FxScreen.shake(0.10F + 0.22F * k, 8, at, 60);
            }
            if (roofed() && age > OPEN + 14 && age < HIT && age % 2 == 0) {
                Vec3 top = at.add(axis.scale(1 / axis.y * (room - 0.1)));
                c.emit("rock_pebble").ramp(c.dustRamp(at)).matte().at(top).sphere(3.5F).dir(new Vec3(0, -1, 0), 10).speed(0.02F, 0.1F).gravity(0.03F).life(14, 26).size(0.05F, 0.18F).bounce(0.2F).playSpeed().randomStart().burst(4);
            }
            if (age == DROP - 7) {
                // 溜め: 光と塵が岩へ吸い尽くされ、音が消える
                Bakuen.suu(c, () -> pos.subtract(0, R * 0.6, 0), R * 2.3F, 8, Bakuen.KAEN);
                if (c.mine()) {
                    Stage.hush(5);
                    FxScreen.vignette(0x08020A, 0.55F, 6, 4);
                }
            }
            if (age == DROP) {
                FxScreen.shake(1.0F, 9, at, 80);
                if (c.mine()) FxScreen.speedLines(0.55F, 7, 0xFFD8A0);
                Vec3 p = pos;
                // 蹴り出した跡に、空気の輪
                FxStyle puff = FxStyle.ring(0.84F, 0.12F).ramp(KEMURI).heat(0.85F).glow(0.2F).bloom(0.3F).soft(0);
                c.draw(12, (d, t, a) -> {
                    float q = R * (1.0F + 1.7F * CoreCurve.out(t));
                    d.at(p.add(axis.scale(R * 0.7))).standOn(axis).rotX(90).quad(puff.erode(0.15F + 0.85F * t), q, q);
                });
            }
            // 岩の腹からこぼれる火の粉と石
            if (age > OPEN + 6 && pos != Vec3.ZERO) c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(pos).sphere(R * 0.95F, 0.1F).dir(axis, 40).speed(0.05F, 0.25F).gravity(0.004F).drag(0.96F).life(18, 40).size(0.06F, 0.16F).sizeCurve(Curve.SHRINK).streak(0.9F).burst(5);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (o == null) return;
            float now = age - 1 + partial;
            if (now < 0) return;
            float end = endAge < 0 ? 0 : now - endAge + 1, lost = endAge >= 0 && endAge < HIT - 2 ? CoreCurve.clamp(end / 16F) : 0, over = endAge < 0 ? 0 : CoreCurve.clamp((end - 24) / 40F);
            if (room > 20) sky(d, now, lost > 0 ? lost : over);
            if (endAge >= 0 && lost == 0 || lost >= 1 || now > HIT + 1) return;
            float t = Math.min(now, HIT);
            shade(d, t, lost);
            if (t < OPEN) return;
            float born = CoreCurve.out((t - OPEN) / 13F), fall = CoreCurve.clamp((t - DROP) / (float) (HIT - DROP)), charge = CoreCurve.smooth((t - DROP + 22) / 20F) * (1 - fall * 0.4F), size = R * (0.35F + 0.65F * born), tremble = 0.02F * R * charge * (1 - fall);
            pos = at.add(axis.scale(along(t))).add(tremble * (hash((int) (t * 3)) - 0.5F), 0, tremble * (hash((int) (t * 3) + 9) - 0.5F));
            float turn = 24 + t * 0.55F + fall * 26;
            // 腹の照り返し。岩の後ろに置いて、輪郭を浮かせる
            d.billboard(halo.heat(0.85F).alpha((0.30F + 0.35F * charge) * (1 - lost)), pos.add(axis.scale(R * 0.5)), size * (2.1F + 0.5F * fall), 0);
            tail(d, t, size, fall, charge, Math.max(1 - born, lost));
            InseiIwa.draw(d.at(pos).standOn(axis).rotY(turn).rotX(6 * Mth.sin(t * 0.05F)), skin.heat(0.92F + 0.10F * Mth.sin(t * 0.35F) * charge + 0.22F * charge + 0.35F * fall).erode(Math.max(CoreCurve.clamp(1 - (t - OPEN) / 5F), lost)), InseiIwa.OO, size);
            // 剥がれて従う石。大岩のまわりを遅れて巡る
            for (int i = 0; i < 11; i++) {
                float h = hash(i * 7 + 3), a = i * 2.39996F + t * (0.012F + 0.014F * h), q = size * (1.25F + 0.75F * hash(i * 5 + 1)), y = size * (-0.35F + 2.3F * hash(i * 3 + 8)) + fall * size * (0.9F + 1.4F * h);
                InseiIwa.draw(d.at(pos).standOn(axis).move(Mth.cos(a) * q, y, Mth.sin(a) * q).rotX(t * (1.5F + 3 * h) + i * 50).rotY(t * 2 + i * 80), skin, InseiIwa.KO, size * (0.07F + 0.13F * h * h));
            }
            // 腹を舐めて上へ流れる火
            float open = (0.42F - 0.20F * charge - 0.18F * fall);
            d.at(pos).standOn(axis).rotY(turn * 0.6F).lathe(mantle.heat(0.95F + 0.2F * charge + 0.25F * fall).erode(Math.max(lost, open)), 40, 14, (u, v, w) -> {
                float lump = 1 + 0.07F * Mth.sin(u * 5 * Mth.TWO_PI + v * 8 - t * 0.5F) + 0.05F * Mth.sin(u * 9 * Mth.TWO_PI - v * 5 + t * 0.35F), y = -1.24F + (2.5F + 1.1F * fall) * v;
                w.set(size * lump * (v < 0.45F ? 1.16F * Mth.sin(Mth.HALF_PI * (float) Math.pow(v / 0.45F, 0.62)) : 1.16F - 0.35F * (v - 0.45F)), size * y, 1, 1.15F - 0.75F * v);
                w.erode = CoreCurve.smooth((v - 0.35F) / 0.6F) * 0.9F;
                w.du = 0.25F * v;
            });
            if (fall > 0.02F) {
                // 空気が前で潰れて白く光る
                d.at(pos).standOn(axis).lathe(bow.heat(1.55F).erode(0.18F + 0.25F * (1 - fall)), 36, 8, (u, v, w) -> {
                    w.set(size * 1.38F * (float) Math.sqrt(v), size * (-1.42F + 1.5F * v * v), 1, 1.1F - 0.55F * v);
                    w.erode = 0.7F * v;
                });
            }
            d.light(pos.subtract(0, R * 1.2, 0), R * 3.2F, GLOW, (1.2F + 1.6F * charge + 2.5F * fall) * (1 - lost));
            d.light(at.add(0, 3, 0), R * 2.0F, GLOW, (0.5F * CoreCurve.smooth((t - 30) / 30F) + 0.9F * charge + 3 * fall) * (1 - lost));
            if (fall > 0) d.warpHeat(pos, size * 1.8F, 0.6F);
        }

        /** 火と黒煙の尾。まっすぐ昇る二重の柱と、巻きつく二本の帯 */
        private void tail(FxDraw d, float t, float size, float fall, float charge, float gone) {
            float L = size * (2.4F + 0.7F * Mth.sin(t * 0.05F) + 3.6F * fall), sway = size * 0.22F * (1 - fall);
            FxDraw.Profile shape = (u, v, w) -> {
                float lump = 1 + 0.10F * Mth.sin(u * 3 * Mth.TWO_PI + v * 9 - t * 0.45F) + 0.07F * Mth.sin(u * 5 * Mth.TWO_PI - v * 13 + t * 0.3F);
                w.set(size * (0.98F - 0.40F * v + 0.35F * v * v) * lump, size * 0.15F + L * v, 1, 1.12F - 0.85F * v);
                w.dx = Mth.sin(v * 3.6F - t * 0.10F) * sway * v;
                w.dz = Mth.cos(v * 3.1F - t * 0.08F) * sway * v;
                w.du = 0.35F * v;
                w.erode = 0.12F + 0.88F * CoreCurve.smooth((v - 0.25F) / 0.75F);
            };
            d.at(pos).standOn(axis).push().scale(1.12F, 1.35F, 1.12F).lathe(soot.heat(0.95F).alpha(0.95F).erode(Math.max(0.10F, gone)), 30, 16, shape).pop();
            d.at(pos).standOn(axis).push().scale(0.86F, 0.90F, 0.86F).lathe(core.heat(1.0F + 0.15F * charge + 0.3F * fall).erode(Math.max(0.05F, gone)), 26, 14, shape).pop();
            for (int k = 0; k < 2; k++) {
                int no = k;
                FxStyle s = k == 0 ? core.heat(1.15F) : soot.heat(0.7F);
                d.at(pos).standOn(axis).cloth(s.erode(Math.max(0.05F, gone)), 26, 3, (u, v, q) -> {
                    float a = no * Mth.PI + u * 5.2F + t * 0.07F, rad = size * (1.12F - 0.15F * u) * (1 + 0.12F * Mth.sin(u * 7 - t * 0.2F)), w = size * 0.30F * Mth.sin(Mth.PI * (float) Math.pow(u, 0.6)) * (v - 0.5F) * 2;
                    q.set(Mth.cos(a) * (rad + w * 0.25F), size * (-0.45F) + L * 1.25F * u + w, Mth.sin(a) * (rad + w * 0.25F));
                    q.heat = 1.15F - 0.7F * u;
                    q.erode = 0.9F * CoreCurve.smooth((u - 0.4F) / 0.6F) + 0.3F * Math.abs(v - 0.5F);
                });
            }
        }

        /** 地の影。はじめは小さく薄く、岩が迫るほど大きく濃くなり、縁の輪が締まっていく */
        private void shade(FxDraw d, float t, float lost) {
            float k = CoreCurve.smooth((t - OPEN - 2) / 50F), fall = CoreCurve.clamp((t - DROP) / (float) (HIT - DROP)), a = CoreCurve.clamp((t - OPEN) / 8F) * (1 - lost), s = R / 10;
            if (a <= 0) return;
            float now = R * (0.35F + 0.95F * k) * (1 + 0.12F * fall);
            d.decal(shadow.alpha((0.42F + 0.44F * k) * a), at, now * 1.35F, 24 + t * 0.55F, 9);
            // 影の縁へ締まる火の輪。次の輪が外から追いかける
            for (int i = 0; i < 2; i++) {
                float q = Mth.frac((t - OPEN) / 34F + i * 0.5F);
                d.decal(ring.heat(0.65F + 0.5F * q).alpha(a * CoreCurve.smooth(q * 4)).brush(1, i * 0.37F + t * 0.004F).erode(0.10F + 0.5F * CoreCurve.smooth((q - 0.8F) / 0.2F)), at, Mth.lerp(CoreCurve.out(q), 19 * s, now * 1.08F), t * (i == 0 ? 1 : -1), 9);
            }
            // 重みで地が割れ始める
            float split = CoreCurve.smooth((t - 58) / 26F);
            if (split > 0) d.decal(ware.heat(0.55F + 0.35F * split + 0.3F * fall).alpha(a).erode(0.96F - 0.62F * split), at, 12.5F * s, 40, 8);
            // 地を這って内へ流れる風の筋
            if (t > OPEN + 8 && t < DROP) {
                for (int i = 0; i < 3; i++) {
                    float q = Mth.frac(t / 17F + i / 3F), rad = Mth.lerp(q * q * 0.4F + q * 0.6F, 20, 5) * s, w = 4.2F * s * (1 - 0.6F * q);
                    d.groundRing(wind.alpha(a * 0.75F * Mth.sin(Mth.PI * q)).erode(0.42F + 0.25F * (1 - k)), at, rad, rad + w, 0.25F + 1.3F * q * q * k, ground);
                }
            }
            // 重さを失って浮く土塊
            float lift = CoreCurve.smooth((t - 48) / 30F);
            if (lift > 0) {
                for (int i = 0; i < 12; i++) {
                    float h = hash(i * 11 + 2), own = CoreCurve.clamp(lift * 1.5F - 0.5F * h), an = i * 2.39996F, rad = (3.5F + 9 * hash(i * 5 + 4)) * s, big = (0.22F + 0.42F * h) * (0.6F + 0.4F * s);
                    if (own <= 0) continue;
                    double x = at.x + Math.cos(an) * rad * (1 - 0.15F * own), z = at.z + Math.sin(an) * rad * (1 - 0.15F * own), y = ground.height(x, z);
                    d.at(new Vec3(x, y - big + (0.4F + 3.4F * hash(i * 9 + 6)) * own * s + 0.12F * Mth.sin(t * 0.2F + i), z)).litFrom(new Vec3(x, y + 1.2, z)).rotY(i * 40 + t * 1.2F * own).rotX(t * (1 + 2 * h) * own).box(dirt, big, big * 0.8F, big);
                }
            }
        }

        /** 空の割れ目。金の筋が走り、内側の欠片が落ちて、燃える穴が開く */
        private void sky(FxDraw d, float t, float gone) {
            float front = 48 * CoreCurve.out((t - CRACK + 1) / 6.5F), open = CoreCurve.clamp((t - OPEN) / 5F);
            if (front <= 0 || gone >= 1) return;
            if (open > 0) {
                float k = CoreCurve.back(open);
                d.billboard(halo.heat(0.7F).alpha(0.55F * open * (1 - gone)), crack.add(axis.scale(4)), 40 * k, 0);
                d.at(crack).standOn(axis).cloth(hole.heat(1.05F - 0.4F * gone).erode(Math.max(0.03F, gone)), S, 4, (u, v, q) -> {
                    int i = Math.round(u * S) % S;
                    float x = v * 2.35F, rr;
                    int j = Math.min(2, (int) x);
                    rr = x - j;
                    float px = Mth.lerp(rr, net[j][i][0], net[j + 1][i][0]), pz = Mth.lerp(rr, net[j][i][1], net[j + 1][i][1]);
                    q.set(px * k, 1, pz * k);
                    q.heat = 1.12F - 0.62F * v;
                });
            }
            // 金の割れ目
            float wide = (0.34F + 0.40F * open) * (1 - 0.3F * gone);
            FxPath p = new FxPath();
            gold.heat(1.0F + 0.35F * Mth.sin(t * 0.7F) * (1 - open) - 0.35F * gone).alpha(0.95F).erode(gone);
            for (int i = 0; i < S; i++) {
                p.clear();
                for (int j = 0; j < RINGS.length; j++) {
                    float at = RINGS[j], next = j + 1 < RINGS.length ? RINGS[j + 1] : at;
                    if (open >= 1 && j < 2) continue;
                    add(p, net[j][i][0], net[j][i][1], wide * (1.25F - at / 46));
                    if (next > front) {
                        float q = CoreCurve.clamp((front - at) / Math.max(1, next - at));
                        if (j + 1 < RINGS.length && q > 0) add(p, Mth.lerp(q, net[j][i][0], net[j + 1][i][0]), Mth.lerp(q, net[j][i][1], net[j + 1][i][1]), 0.03F);
                        break;
                    }
                    if (j + 1 < RINGS.length) {
                        // 途中で一度折れる
                        float m = (hash(i * 3 + j * 41) - 0.5F) * 0.28F, dx = net[j + 1][i][0] - net[j][i][0], dz = net[j + 1][i][1] - net[j][i][1];
                        add(p, net[j][i][0] + dx * 0.5F - dz * m, net[j][i][1] + dz * 0.5F + dx * m, wide * (1.15F - at / 46));
                    }
                }
                if (p.size() > 1) d.ribbon(gold, p);
                for (int j = 1; j < RINGS.length; j++) {
                    if (RINGS[j] > front || hash(i * 19 + j * 5) > (j == 4 ? 0.35F : 0.82F) || open >= 1 && j < 2) continue;
                    p.clear();
                    int n = (i + 1) % S;
                    add(p, net[j][i][0], net[j][i][1], wide * 0.8F);
                    float m = (hash(i * 23 + j * 3) - 0.5F) * 0.4F, dx = net[j][n][0] - net[j][i][0], dz = net[j][n][1] - net[j][i][1];
                    add(p, net[j][i][0] + dx * 0.5F - dz * m, net[j][i][1] + dz * 0.5F + dx * m, wide * 0.6F);
                    add(p, net[j][n][0], net[j][n][1], wide * 0.8F);
                    d.ribbon(gold, p);
                }
            }
            // 落ちてくる空の欠片
            for (int j = 0; j < 3; j++) {
                for (int i = 0; i < S; i++) {
                    if (j == 0 && i % 2 == 0) continue;
                    float h = hash(i * 31 + j * 7), a = t - OPEN - j * 1.6F - 3 * h;
                    if (a < 0 || a > 40) continue;
                    int n = (i + (j == 0 ? 2 : 1)) % S;
                    float[] q0 = net[j][i], q1 = net[j][n], q2 = net[j + 1][n], q3 = net[j + 1][i];
                    float cx = (q0[0] + q1[0] + q2[0] + q3[0]) / 4, cz = (q0[1] + q1[1] + q2[1] + q3[1]) / 4, drop = 0.28F * a + 0.030F * a * a, er = CoreCurve.smooth((a - 18) / 20F), out = 1 + 0.010F * a;
                    d.at(crack).standOn(axis).move(cx * out, -drop, cz * out).rotX((h - 0.5F) * 9 * a).rotZ((hash(i * 5 + j) - 0.5F) * 9 * a).scale(0.90F);
                    d.cloth(shard.heat(0.9F + 0.3F * h).erode(er), 2, 2, (u, v, q) -> {
                        q.set(Mth.lerp(v, Mth.lerp(u, q0[0], q1[0]), Mth.lerp(u, q3[0], q2[0])) - cx, 0, Mth.lerp(v, Mth.lerp(u, q0[1], q1[1]), Mth.lerp(u, q3[1], q2[1])) - cz);
                        q.heat = u == 0.5F && v == 0.5F ? 0.55F : 1.45F;
                    });
                }
            }
        }

        /** 割れ目の板の上の点をワールドへ */
        private void add(FxPath p, float x, float z, float w) {
            Vec3 side = axis.cross(r).normalize();
            Vec3 q = crack.add(r.scale(x)).add(side.scale(z));
            p.add(q.x, q.y, q.z, w, 1);
        }
    }

    // ------------------------------------------------------------ 子星

    /** c.pos=落ちる所 c.dir=来る向き c.scale=大きさ params=[高さ] */
    private static void koboshi(FxContext c) {
        int F = InseiOtoshi.KO_FALL;
        float s = c.scale, high = c.param(0, 44), z = c.rand(0, 6);
        Vec3 at = c.pos, side = new Vec3(-c.dir.z, 0, c.dir.x), from = at.add(c.dir.add(side.scale(c.rand(-0.35F, 0.35F))).normalize().scale(high));
        Vec3 ax = from.subtract(at).normalize();
        FxStyle skin = InseiIwa.skin().heat(1.18F), fire = flame(1.6F, 0.8F, 0.06F).scrollA(-0.07F, 0.004F).scrollB(-0.11F, -0.004F).glow(0.22F), soot = smoke(1.5F, 0.9F, 0.01F).scrollA(-0.03F, 0), glare = FxStyle.glow().ramp(ANA).glow(1).bloom(0.8F).soft(0), ring = FxStyle.brushRing(0.90F, 0.07F).ramp(HI).glow(0.4F).bloom(0.6F),
            dark = FxStyle.glow().ramp(KAGE).glow(0).bloom(0).lit(0), ware = FxStyle.sprite("insei_ware").ramp(InseiIwa.HADA).glow(0.5F).bloom(0.6F).lit(0), burnt = FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.4F).frame(12);
        c.draw(F + 20, (d, t, age) -> {
            float k = CoreCurve.clamp(age / F), q = (float) Math.pow(k, 1.25);
            if (age < F) {
                d.decal(dark.alpha(0.75F * k), at, s * (0.9F + 1.5F * k), 0, 3);
                d.decal(ring.heat(0.8F + 0.6F * k).alpha(CoreCurve.smooth(k * 4)).brush(1, z), at, s * Mth.lerp(CoreCurve.out(k), 4.2F, 1.9F), age * 5, 3);
            }
            // 通った跡: 火の帯に、遅れて太る黒煙の帯が絡む
            float gone = CoreCurve.smooth((age - F) / 20F);
            Vec3 head = from.lerp(at.add(0, 0.3 * s, 0), q);
            float back = Math.min(q, 0.55F) * high;
            for (int b = 1; b >= 0; b--) {
                FxPath p = new FxPath();
                for (int i = 0; i <= 14; i++) {
                    float u = i / 14F;
                    double tw = u * 7 + z + b * Mth.PI - age * 0.25, off = s * (0.12 + 0.5 * u) * (b == 0 ? 0.5 : 1);
                    Vec3 w = head.add(ax.scale(back * (b == 0 ? 0.62 : 1) * u)).add(side.scale(Math.cos(tw) * off)).add(ax.cross(side).scale(Math.sin(tw) * off));
                    p.add(w.x, w.y, w.z, s * (b == 0 ? 0.95F - 0.75F * u : 0.75F + 0.85F * u), 1);
                }
                if (b == 1) d.ribbon(soot.edge(0.02F, 0.40F).heat(0.9F - 0.4F * gone).erode(0.12F + 0.88F * gone).alpha(0.9F), p);
                else if (gone < 0.6F) d.ribbon(fire.edge(0.02F, 0.42F).heat(1.25F - 0.6F * gone).erode(0.08F + 1.4F * gone), p);
            }
            if (age < F) {
                InseiIwa.draw(d.at(head).standOn(ax).rotY(age * 24).rotX(age * 17), skin, InseiIwa.KO, s * 1.05F);
                d.billboard(glare.heat(0.9F).alpha(0.8F), head, s * 2.6F, 0);
                d.light(head, 11, GLOW, 1.8F);
            }
        });
        c.after(F, () -> {
            FxStyle tongue = Homura.fire(HI, 2.2F, 0.9F, 0.09F).heat(1.1F);
            float sd = c.rand(0, 7);
            c.draw(13, (d, t, age) -> {
                float up = CoreCurve.back(age / 3.5F), burn = CoreCurve.smooth((t - 0.35F) / 0.65F);
                // 着いた瞬間、火が王冠のように外へ跳ねる
                d.at(at).rotY(sd * 50).petals(tongue.heat(1.25F - 0.5F * t), 9, 0.5F * s, 3.0F * s * up, 1.25F * s, 66 - 26 * t, -60 - 50 * t, 0.4F, 0.5F, burn);
                d.at(at).rotY(sd * 90).petals(tongue.heat(1.45F - 0.5F * t), 6, 0.1F * s, 3.9F * s * up, 1.0F * s, 82, -30 - 40 * t, 0.5F, 0.6F, burn);
                if (age < 4) d.billboard(glare.heat(1.1F).alpha(1 - age / 4), at.add(0, 0.8 * s, 0), 4.4F * s, 0);
                d.light(at.add(0, 1.4, 0), 12, GLOW, 3.4F * (1 - t));
            });
            c.decal(burnt, at, 2.5F * s, sd * 50, 240);
            c.draw(110, (d, t, age) -> d.decal(ware.heat(1.15F - 0.85F * CoreCurve.out(t)).erode(CoreCurve.smooth((t - 0.6F) / 0.4F)), at, 3.0F * s * CoreCurve.out(age / 3), sd * 60, 2.5F));
            c.debris(at.add(0, 0.3, 0), UP, 55, 0.5F, 9, 0.22F);
            c.emit("smoke_billow").ramp(KEMURI).glow(0.05F).bloom(0.1F).lit(0.4F).soft(0.8F).at(at.add(0, 0.4, 0)).ring(0.7F * s, 0.5F).outward().speed(0.06F, 0.14F).lift(0.09F).drag(0.88F).life(24, 42).size(0.8F * s, 1.5F * s).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.5F)).heat(Curve.of(0, 1.0F, 0.2F, 0.62F, 1, 0.35F)).erode(Curve.of(0, 0, 0.4F, 0.08F, 1, 1)).rotation(-50, 50).burst(4);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(at.add(0, 0.4, 0)).upward(62).speed(0.2F, 0.55F).gravity(0.035F).drag(0.95F).bounce(0.35F).life(12, 26).size(0.035F, 0.08F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(14);
            FxScreen.shake(0.26F, 6, at, 24);
        });
    }

    // ------------------------------------------------------------ 着弾

    /** c.pos=的の地面 c.dir=進む向き c.scale=岩の半径 4..10 */
    private static void chakudan(FxContext c) {
        float R = c.scale, s = R / 10;
        Vec3 at = c.pos;
        FxGround g = c.ground(23);
        if (c.mine()) Stage.kage(OCHI, () -> at.add(0, R * 0.4, 0));
        Stage.sky(at, 170, HAI, 3, 96, 90).glowAt(() -> at.add(c.dir.scale(60)).add(0, 26, 0));
        Bakuen.saku(c, at, R * 1.15F, Bakuen.KAEN);
        crown(c, at, s);
        tsunami(c, at, s, g);
        pillar(c, at, s);
        crater(c, at, s);
        ash(c, at, s);
        c.after(9, () -> FxScreen.shake(0.7F, 26, at, 90));
        c.after(20, () -> FxScreen.shake(0.35F, 40, at, 90));
    }

    /** めくれ上がる大地。本物の土の板が外へ反って立ち、しばらく残って崩れ沈む */
    private static void crown(FxContext c, Vec3 at, float s) {
        BlockState soil = soil(c, at);
        int n = 17, seed = c.raw.seed() & 1023;
        FxStyle dirt = FxStyle.block(soil, BlockPos.containing(at)).lit(0.85F).glow(0).bloom(0).soft(0).solid(true);
        FxGround g = c.ground(23);
        c.draw(1, 230, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float h = hash(seed + i * 13), h2 = hash(seed + i * 29 + 5), a = (i + (h - 0.5F) * 0.6F) / n * Mth.TWO_PI, rad = (8.6F + 1.9F * (i % 2) + 1.2F * h2) * s, len = (3.0F + 3.6F * h * h) * s, up = CoreCurve.back((age - 0.6F * h2) / 3.2F), sink = CoreCurve.smooth((age - 170 - 34 * h) / 26F);
                if (up <= 0 || sink >= 1) continue;
                double x = at.x + Mth.cos(a) * rad, z = at.z + Mth.sin(a) * rad, y = g.height(x, z);
                Vec3 out = new Vec3(Mth.cos(a), 0, Mth.sin(a));
                d.at(new Vec3(x, y - 0.8 * s - (1 - Math.min(up, 1)) * len * 0.8 - sink * (len + 1), z)).litFrom(new Vec3(x, y + 1.5, z)).face(out).rotX(34 + 16 * h2 - 9 * (1 - up)).crag(dirt, (1.15F + 0.7F * h2) * s, len, 6, 0.10F, 0.18F * (h - 0.5F), seed + i);
            }
        });
        c.debris(at.add(0, 1, 0), UP, 62, 1.15F, 34, 0.42F);
    }

    /** 走る土煙の壁。前へ巻き込みながら低くなる */
    private static void tsunami(FxContext c, Vec3 at, float s, FxGround g) {
        FxStyle wall = FxStyle.tile("smoke", "noise").uvA(14, 1.4F).scrollA(0.002F, 0.05F).uvB(9, 2).scrollB(-0.003F, 0.07F).warp(0.4F).calm(0.35F).ramp(c.dustRamp(at)).glow(0).bloom(0).lit(0.75F).edgeSoft(0.24F).soft(1.2F), veil = wall.copy().uvA(9, 1).uvB(13, 1.5F).alpha(0.6F);
        c.draw(2, 40, (d, t, age) -> {
            float k = CoreCurve.out(age / 34F), rad = (8 + 26 * k) * s, h = (5.6F - 3.2F * k) * s, er = 0.10F + 0.90F * CoreCurve.smooth((t - 0.35F) / 0.65F);
            for (int layer = 0; layer < 2; layer++) {
                float q = layer == 0 ? 1 : 1.35F, back = layer * 2.4F * s;
                int no = layer;
                d.at(at).lathe((layer == 0 ? wall : veil).erode(er), 60, 8, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, lump = 1 + 0.16F * Mth.sin(a * 7 + no * 2 + v * 4) + 0.12F * Mth.sin(a * 13 - v * 6 - age * 0.12F), curl = Mth.PI * 1.15F * v;
                    double hx = at.x + Mth.cos(a) * rad, hz = at.z + Mth.sin(a) * rad;
                    o.set(rad - back + h * 0.55F * lump * (Mth.sin(curl) * 0.9F), (float) (g.height(hx, hz) - at.y) - 0.3F + h * q * 0.5F * lump * (1 - Mth.cos(curl)), 1, 0.62F + 0.42F * v);
                    o.erode = 0.25F * CoreCurve.smooth((v - 0.7F) / 0.3F);
                });
            }
        });
        c.emit("smoke_billow").ramp(c.dustRamp(at)).matte().soft(1).at(at.add(0, 0.6, 0)).ring(9 * s, 1.5F).outward().speed(0.55F * s, 1.1F * s).lift(0.03F).drag(0.90F).life(30, 52).size(1.4F * s, 2.8F * s).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.5F)).erode(Curve.of(0, 0, 0.45F, 0.08F, 1, 1)).rotation(-40, 40).after(3).burst(16);
    }

    /** 灰の柱。太い幹が噴き上がり、笠が内から外へ巻き返りながら広がる */
    private static void pillar(FxContext c, Vec3 at, float s) {
        float H = 34 * s, z = c.rand(0, 6);
        FxStyle trunk = smoke(5, 2.4F, 0.030F).lit(0.35F).soft(2), hot = flame(4, 2, 0.05F).soft(1.5F), cap = smoke(9, 2.4F, 0.036F).lit(0.35F), under = smoke(7, 2, 0.05F).lit(0.25F);
        c.draw(6, 210, (d, t, age) -> {
            float up = CoreCurve.out(age / 46F), y = H * (0.16F + 0.84F * up) + age * 0.035F * s, gone = CoreCurve.smooth((age - 96) / 112F), cool = CoreCurve.clamp(1.12F - age * 0.0125F), wide = s * (3.6F + 0.9F * up + age * 0.010F), lean = age * 0.020F * s;
            // 幹: 裾が広く、くびれて笠へ入る
            d.at(at).lathe(trunk.heat(0.55F + 0.62F * cool).erode(Math.max(0.04F, gone)), 34, 22, (u, v, o) -> {
                float a = u * Mth.TWO_PI, lump = 1 + 0.14F * Mth.sin(a * 3 + v * 11 - age * 0.16F + z) + 0.10F * Mth.sin(a * 5 - v * 17 + age * 0.12F);
                o.set(wide * lump * (0.80F + 1.35F * (float) Math.exp(-v * 7) + 0.35F * v * v), y * v, 1, 1.15F - 0.50F * v);
                o.dx = lean * v + Mth.sin(v * 4 + age * 0.03F) * 0.8F * s * v;
                o.dz = Mth.cos(v * 3.3F + age * 0.026F) * 0.8F * s * v;
                o.du = 0.5F * v;
            });
            if (age < 46) d.at(at).lathe(hot.heat(1.3F - age * 0.018F).erode(0.18F + 0.82F * CoreCurve.smooth((age - 8) / 38F)), 28, 16, (u, v, o) -> {
                float a = u * Mth.TWO_PI, lump = 1 + 0.18F * Mth.sin(a * 4 + v * 12 - age * 0.3F);
                o.set(wide * 1.07F * lump * (0.80F + 1.2F * (float) Math.exp(-v * 7)), y * 0.92F * v, 1, 1.1F - 0.75F * v);
                o.erode = CoreCurve.smooth((v - 0.15F) / 0.6F);
                o.du = 0.6F * v;
            });
            // 笠: 三つ重ねた輪。断面が回り、縁から煙が巻き込まれる
            float open = CoreCurve.out((age - 3) / 60F);
            if (age > 3) for (int i = 0; i < 3; i++) {
                int no = i;
                float rc = s * (3.0F + 7.4F * open + age * 0.022F) * (1 - 0.24F * i), thick = s * (2.2F + 3.0F * open + age * 0.008F) * (1 - 0.10F * i), yc = y + s * (0.3F + 2.5F * i);
                d.at(at.add(lean, 0, 0)).rotY(i * 47).lathe((i == 1 ? under : cap).heat(0.62F + 0.58F * cool - 0.04F * i).erode(Math.max(0.05F, CoreCurve.clamp(gone * 1.15F - 0.08F * i))), 44, 14, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, b = v * Mth.TWO_PI - 1.2F, lump = 1 + 0.17F * Mth.sin(a * 5 + z + no * 2 + b) + 0.12F * Mth.sin(a * 8 - b * 2 - age * 0.05F) + 0.06F * Mth.sin(a * 13 + b * 3);
                    o.set(Math.max(0.02F, rc + Mth.cos(b) * thick * lump), yc + Mth.sin(b) * thick * 0.80F * lump + 0.5F * s * Mth.sin(a * 3 + z), 1, 1.0F - 0.30F * Mth.sin(b) + 0.18F * Mth.cos(b) * (1 - open));
                });
            }
            if (age < 70) d.light(at.add(0, y * 0.5, 0), 24 * s, GLOW, 2.6F * (1 - age / 70));
        });
        // 縁をほぐす大きな煙の塊
        for (int i = 0; i < 4; i++) {
            c.emit("smoke_billow").ramp(KEMURI).glow(0.05F).bloom(0.1F).lit(0.3F).soft(1.5F).at(at.add(0, (7 + 8 * i) * s, 0)).ring((3 + i * 1.2F) * s, 2 * s).outward().speed(0.03F, 0.11F).lift(0.08F * s).drag(0.96F).turbulence(0.003F, 0.3F).life(70, 130).size((1.9F + 0.6F * i) * s, (3.0F + 0.9F * i) * s).sizeCurve(Curve.of(0, 0.35F, 0.25F, 0.9F, 1, 1.5F))
                .heat(Curve.of(0, 0.95F, 0.15F, 0.72F, 0.5F, 0.5F, 1, 0.38F)).erode(Curve.of(0, 0, 0.45F, 0.06F, 1, 1)).rotation(-40, 40).after(12 + i * 7).burst(5);
        }
    }

    /** 灼けた窪地。放射の割れ目が外へ走り、半ば埋もれた星の芯が脈打ちながら冷え、最後は灰に崩れる */
    private static void crater(FxContext c, Vec3 at, float s) {
        FxStyle ware = FxStyle.sprite("insei_ware").ramp(InseiIwa.HADA).glow(0.5F).bloom(0.9F).lit(0), burnt = FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.4F).frame(12), skin = InseiIwa.skin(), heat = FxStyle.glow().ramp(ANA).glow(0.6F).bloom(0.5F).soft(1.5F), tongue = Homura.fire(HI, 2.2F, 0.9F, 0.07F);
        float yaw = c.rand(0, 360);
        c.decal(burnt, at, 17 * s, yaw, 420);
        c.draw(2, 300, (d, t, age) -> {
            float run = CoreCurve.out(age / 7F), cool = (float) Math.exp(-age * 0.010F), beat = 0.06F * Mth.sin(age * 0.22F) * cool, gone = CoreCurve.smooth((age - 215) / 80F);
            d.decal(ware.heat(0.42F + 0.78F * cool + beat).erode(Math.max(1 - run, CoreCurve.smooth((age - 170) / 120F))), at, 21 * s * (0.55F + 0.45F * run), yaw, 9);
            d.decal(ware.heat(0.40F + 0.70F * cool + beat).erode(Math.max(1 - run, CoreCurve.smooth((age - 190) / 100F))), at, 13 * s * (0.55F + 0.45F * run), yaw + 73, 9);
            if (gone < 1) {
                InseiIwa.draw(d.at(at.add(0, -1.5 * s, 0)).rotY(yaw).rotZ(24).rotX(-15), skin.heat(0.62F + 0.62F * cool + beat).erode(gone), InseiIwa.OO, 4.9F * s);
                d.billboard(heat.heat(0.7F).alpha(0.55F * cool * (1 - gone)), at.add(0, 0.8 * s, 0), 9 * s, 0);
            }
            // 窪地の縁でくすぶる火の舌
            if (age < 170) for (int i = 0; i < 11; i++) {
                float h = hash(i * 17 + 1), q = Mth.frac(age / (26 + 16 * h) + h), a = i * 2.39996F, rad = (3.6F + 5.2F * hash(i * 7 + 2)) * s, big = (1.5F + 1.7F * h) * s * Mth.sin(Mth.PI * Math.min(1, q * 1.3F)) * (0.35F + 0.65F * cool);
                if (big > 0.1F) d.at(at.add(Mth.cos(a) * rad, -0.9 * s, Mth.sin(a) * rad)).rotY(i * 77 + age).petal(tongue.heat(1.05F), big * 1.7F, big * 0.7F, 86, -14 + 26 * Mth.sin(age * 0.3F + i), 0.5F, 0.5F, CoreCurve.smooth((q - 0.55F) / 0.45F));
            }
            d.light(at.add(0, 2, 0), 17 * s, 0xFF6A28, (2.6F * cool + beat * 4) * (1 - gone));
            if (age < 200) d.warpHeat(at.add(0, 3 * s, 0), 9 * s, 0.35F * cool);
        });
    }

    /** 降り続く灰。大きな灰の片がゆっくり揺れ落ち、まだ赤い片が混じる */
    private static void ash(FxContext c, Vec3 at, float s) {
        FxRamp hai = FxRamp.stops(0F, 0x2A2526, 0.5F, 0x6A5F5C, 0.85F, 0xA89C94, 1F, 0xD8CEC4);
        c.emit("leaf_3").ramp(hai).matte().at(at.add(0, 17 * s, 0)).box(26 * s, 9 * s, 26 * s).dir(new Vec3(0, -1, 0), 30).speed(0.03F, 0.09F).gravity(0.0011F).drag(0.985F).turbulence(0.010F, 0.4F).tumble().spin(-6, 6).life(110, 190).size(0.07F, 0.20F).heat(0.75F).alpha(Curve.HOLD_FADE).after(26).rate(2.6F, 170);
        c.emit(FxStyle.glow()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(at.add(0, 12 * s, 0)).box(20 * s, 8 * s, 20 * s).dir(new Vec3(0, -1, 0), 50).speed(0.02F, 0.08F).gravity(0.0010F).drag(0.985F).turbulence(0.012F, 0.5F).life(70, 140).size(0.03F, 0.075F).alpha(Curve.BELL).after(16).rate(1.6F, 150);
    }
}
