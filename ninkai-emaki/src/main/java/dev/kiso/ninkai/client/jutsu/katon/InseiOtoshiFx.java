package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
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
import dev.kiso.ninkai.client.fx.stage.Sakuga;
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
 * 流れ: 掌の火が天へ昇る(0-9) → 影絵、天が割れる(9-18) → 空の欠片が落ち、岩が覗く(18-34) → 影が広がり、風と石が吸い上げられ、子星が降る(34-79) → 無音 → 一気に落ちる(86-93) → 白金の芯、散る岩板の影、炎の舌、外へ倒れる土と火の冠 → 半ば埋もれて冷えていく星、横へ千切れる煙、降り続く灰(-300)。
 * 見せ場: 三人称は、小さな術者の頭上を覆う岩の腹と、足元いっぱいの影。一人称は、割れた空を背に迫る岩。
 */
final class InseiOtoshiFx {
    private static final int CRACK = InseiOtoshi.CRACK, OPEN = InseiOtoshi.OPEN, DROP = InseiOtoshi.DROP, HIT = InseiOtoshi.HIT;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 星が昼を奪う: 墨紫の天、蘇芳の地平 */
    private static final SkyTone YAMI = SkyTone.of(0x05030B, 0x170B20, 0x6E1E2A).cloud(0.82F, 0x09050F, 0x7C3148).swirl(0.65F).glow(0xFFB870, 0.42F).streak(0x3E1228, 0.30F).land(0xB67C8C, 0.58F, 0.24F).dim(0.60F);
    /** 落ちた後: 灰に煙る空と、かすれた朱の陽 */
    private static final SkyTone HAI = SkyTone.of(0x2A2324, 0x57443C, 0xB4764C).cloud(0.72F, 0x241D1E, 0xC88E62).swirl(0.15F).glow(0xFF9A54, 0.45F).land(0xD2A488, 0.52F, 0.22F).dim(0.30F).haze(0.30F);
    private static final Kage WARE = Kage.of(0x9E1C14, 0x0A0408, 0xFFE3A0, 2).flip(1), OCHI = Kage.of(0xFFF3D8, 0x100608, 0xFF7A2A, 2).then(0x120509, 0xFFC87A, 0xFFFFFF, 1);
    /** 金継ぎの金 */
    private static final FxRamp KIN = FxRamp.stops(0F, 0x4A1408, 0.25F, 0xB4561A, 0.5F, 0xF0A030, 0.75F, 0xFFDC80, 1F, 0xFFFBE8);
    /** 空の穴の向こうの火 */
    private static final FxRamp ANA = FxRamp.stops(0F, 0x1A040A, 0.18F, 0x5A0E10, 0.38F, 0xB82A12, 0.56F, 0xF06A1C, 0.74F, 0xFFAE40, 0.90F, 0xFFE8A6, 1F, 0xFFFDF0);
    /** 漆黒の空の欠片 */
    private static final FxRamp URUSHI = FxRamp.stops(0F, 0x050308, 0.35F, 0x140A16, 0.62F, 0x2C1424, 0.82F, 0x4A1C2E, 1F, 0x7C2E30);
    /** 岩を包む火: 煤 → 蘇芳 → 朱 → 橙 → 金 */
    private static final FxRamp HI = FxRamp.stops(0F, 0x0E0508, 0.16F, 0x3A0A0E, 0.34F, 0x96160F, 0.52F, 0xE0401A, 0.68F, 0xFF7E26, 0.82F, 0xFFBE54, 0.93F, 0xFFEDB0, 1F, 0xFFFFF2);
    /** 黒煙: 底は赤く照り返す */
    private static final FxRamp KEMURI = FxRamp.stops(0F, 0x08060A, 0.22F, 0x17121A, 0.44F, 0x2E2428, 0.64F, 0x54413E, 0.80F, 0x8E5A3E, 0.92F, 0xE07A34, 1F, 0xFFC060);
    private static final FxRamp KAGE = FxRamp.stops(0F, 0x040206, 0.5F, 0x0A0408, 1F, 0x1A080A);
    /** 掘り返された土と煤。底だけ火を映す */
    private static final FxRamp TUTI = FxRamp.stops(0F, 0x0C0709, 0.22F, 0x24171A, 0.42F, 0x4C3322, 0.60F, 0x785030, 0.76F, 0xA06A38, 0.90F, 0xE07A34, 1F, 0xFFC468);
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
        private static final float[] RINGS = {0, 9.5F, 19.5F, 32, 52};
        private static final int S = 13;
        private final float[][][] net = new float[RINGS.length][S][2];
        private final FxStyle skin = InseiIwa.skin(), core = flame(5, 1.6F, 0.05F).heat(1.15F), soot = smoke(5, 1.6F, 0.028F), bow = flame(9, 1.2F, 0.09F).fresnel(0.85F, 0.30F), tongue = Homura.fire(HI, 1.1F, 0.6F, 0.06F).calm(0.60F).glow(0.14F).bloom(0.45F).edge(0.05F, 0).soft(0),
            gold = FxStyle.strip().ramp(KIN).heat(1.0F).glow(0.75F).bloom(0.9F).soft(0), shard = FxStyle.tile("noise").uvA(0.6F, 0.6F).calm(0.45F).ramp(URUSHI).glow(0).bloom(0).lit(0).soft(0),
            hole = FxStyle.tile("flame", "noise").uvA(3, 1.4F).scrollA(0.003F, -0.012F).uvB(4, 2).scrollB(-0.004F, -0.02F).warp(0.5F).calm(0.62F).ramp(ANA).glow(0.35F).bloom(0.7F).edge(0, 0.10F).edgeSoft(0.10F).soft(0),
            bi = FxStyle.tile("wind", "noise").uvA(1.1F, 1).scrollA(-0.05F, 0).uvB(1.6F, 1).scrollB(-0.07F, 0.003F).warp(0.25F).calm(0.45F).ramp(HI).glow(0.25F).bloom(0.5F).edge(0.02F, 0.42F).edgeSoft(0.14F).soft(0),
            halo = FxStyle.glow().ramp(ANA).heat(0.8F).glow(0.8F).bloom(0.5F).soft(0), shadow = FxStyle.sprite("insei_kage").ramp(KAGE).glow(0).bloom(0).lit(0), ware = FxStyle.sprite("insei_ware").ramp(InseiIwa.HADA).glow(0.5F).bloom(0.7F).lit(0),
            ring = FxStyle.brushRing(0.93F, 0.028F).ramp(HI).glow(0.35F).bloom(0.6F), wind = FxStyle.tile("wind", "noise").uvA(7, 1).uvB(5, 2).scrollA(0.012F, 0.02F).scrollB(-0.004F, 0.03F).warp(0.2F).ramp(c.dustRamp(e.position())).matte().edge(0, 0.45F).edgeSoft(0.25F).soft(0.4F);
        /** 割れ目の筋。x z の並びと、中心からの道のり、根元の太さ */
        private record Suji(float[] xz, float from, float wide, boolean inner) {}

        private final java.util.List<Suji> suji = new java.util.ArrayList<>();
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
            java.util.Random rnd = new java.util.Random(e.seed() * 31L + 7);
            int main = 5;
            for (int i = 0; i < main; i++) {
                float a = (i + (rnd.nextFloat() - 0.5F) * 0.95F) / main * Mth.TWO_PI, reach = RINGS[2] * (0.80F + 0.4F * rnd.nextFloat());
                float[] tip = vein(rnd, 0, 0, a, reach, 0, 1.6F, true, 1);
                vein(rnd, tip[0], tip[1], tip[2], (i % 2 == 0 ? 40 : 20) + 18 * rnd.nextFloat(), reach, 1.7F, false, 0);
                // 穴の口は亀裂の走った向きへ裂け込む
                for (int j = 0; j < S; j++) {
                    float off = Math.abs(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(net[2][j][1], net[2][j][0]) - a)));
                    if (off > 15) continue;
                    net[2][j][0] *= 1.55F;
                    net[2][j][1] *= 1.55F;
                }
            }
            stage(who);
            signal();
        }

        /** 折れながら伸びる一本。途中から細い枝を出す。返り値は先の場所と向き */
        private float[] vein(java.util.Random rnd, float x, float z, float a, float len, float from, float wide, boolean inner, int depth) {
            int n = Math.max(2, Math.round(len / 7F));
            float[] p = new float[(n + 1) * 2];
            p[0] = x;
            p[1] = z;
            float way = a, step = len / n;
            for (int i = 1; i <= n; i++) {
                way = a + (i % 2 == 0 ? 1 : -1) * (0.25F + 0.55F * rnd.nextFloat());
                x += Mth.cos(way) * step;
                z += Mth.sin(way) * step;
                p[i * 2] = x;
                p[i * 2 + 1] = z;
                if (depth < 2 && i < n && rnd.nextFloat() < 0.55F) vein(rnd, x, z, way + (rnd.nextBoolean() ? 0.75F : -0.75F), len * (0.22F + 0.28F * rnd.nextFloat()), from + step * i, wide * 0.38F, inner, depth + 1);
            }
            suji.add(new Suji(p, from, wide, inner));
            return new float[] {x, z, a};
        }

        /** もう地に届いたか */
        private boolean struck() {
            return endAge >= HIT - 4;
        }

        private boolean roofed() {
            return room < 59;
        }

        private void stage(LivingEntity who) {
            sky = Stage.sky(at, 170, YAMI, 9, -1, 6).glowAt(() -> crack);
            if (c.mine()) Stage.quiet(HIT + 56);
            if (who == null) return;
            Bosom.keep(who, HIT + 110);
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
                l.cut(27).from(l.me(-1.1, 0.45, -3.0)).to(l.me(-1.6, 0.35, -4.6)).look(l.me(0, 8.6, 8)).lookTo(l.me(0, 8.8, 9)).fov(0.14F, 0.24F).roll(3, 0).wipe(Sakuga.Wipe.YABURE, 8, 0xFF8A3A);
                // 三: 岩の肩のすぐ脇から、ほぼ真下を見下ろす。豆粒の術者と、広がる影。空は入れない
                l.cut(22).from(() -> pos.add(s.scale(R * 1.22)).add(0, R * 0.08, 0).subtract(f.scale(R * 0.45))).look(() -> at.lerp(o, 0.48).add(s.scale(R * 0.55))).fov(-0.34F, -0.30F).roll(-5, 0).ease(CutList::linear).free();
                // 四: 影の縁の地面すれすれから、覆いかぶさる岩の腹。落ちた瞬間に五の引きへ切り替わる（描画が遅れても、割れ目が先に来ない）
                CutList.Spot low = l.aim(at, lr * 4.5, 0.6, 12.5), low2 = l.aim(at, lr * 5.5, 0.5, 14.5), wide = l.aim(at, lr * 40, 2.0, 10), high = l.aim(at, lr * 27, 12.5, 9);
                l.cut(DROP - 1 - (OPEN - 7) - 49).from(() -> struck() ? wide.get() : low.get()).to(() -> struck() ? wide.get() : low2.get()).look(() -> struck() ? at.add(0, 13, 0) : at.lerp(pos, 0.46)).lookTo(() -> struck() ? at.add(0, 13, 0) : at.lerp(pos, 0.56)).fov(0.10F, 0.18F).roll(4, 0).free().wipe(Sakuga.Wipe.SUMI, 8, 0x8C1E10);
                // 五: 真横からの引き。一気に落ちて、爆ぜる。そのまま昇って、窪地を覗き込む
                l.cut(38).from(wide).to(high).look(CutList.at(at.add(0, 14, 0))).lookTo(CutList.at(at.add(0, 1.5, 0))).fov(0.18F, 0.06F).ease(CutList::inOut).free();
            }
            // 六: 灰の降る中、背を向けて立つ術者
            l.cut(28).from(l.me(-1.5, 3.3, -4.4)).to(l.me(-2.2, 4.5, -5.6)).look(() -> who.position().add(0, 1.4, 0).lerp(at.add(0, 1.6, 0), 0.62)).roll(3, 0).fov(0.04F, 0.10F).wipe(Sakuga.Wipe.HARAI, 9, 0x5A1410);
            l.out(12);
            // 一人称: 割れる空を仰ぐ → 影の中の獲物へ目を落とす → 覆いかぶさる岩 → 落ちるのを追う → 爆風で押される
            Vec3 high = roofed() ? at.add(0, room, 0) : crack;
            l.gaze(CRACK - 2, 7, () -> high, roofed() ? 0.5F : 0.62F, -2, 0).gaze(36, 14, () -> at.add(0, 3.5, 0), 0.60F).gaze(58, 14, () -> roofed() ? at.add(0, room * 0.6, 0) : pos.subtract(0, R * 0.7, 0), 0.62F, 2, 0.2F)
                .gaze(DROP, 7, () -> at.add(0, 4, 0), 0.80F).gaze(HIT, 3, () -> at.add(0, 7, 0), 0.6F, -4, 1.5F).gaze(HIT + 14, 16, () -> at.add(0, 1.5, 0), 0.7F).gaze(HIT + 48, 18, null, 0);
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
            float near = (float) InseiOtoshi.NEAR * (0.55F + 0.45F * R / InseiOtoshi.SIZE), far = (float) InseiOtoshi.FAR;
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
                FxScreen.flash(0xFFC070, 0.12F * FxScreen.near(at, 90), 7);
                Stage.shine(() -> crack, 170, 0xFFB468, 0.60F, 4, DROP - OPEN, 6);
                // 天から降ってくる金の粉と、空の粉
                c.emit(FxStyle.glow()).ramp(KIN).glow(1).bloom(1).at(at.add(axis.scale(34))).box(26, 12, 26).dir(axis.scale(-1), 12).speed(0.15F, 0.45F).drag(0.985F).turbulence(0.008F, 0.4F).life(50, 100).size(0.04F, 0.11F).alpha(Curve.BELL).after(8).burst(60);
            }
            float k = CoreCurve.clamp((age - OPEN - 8) / (float) (DROP - OPEN - 8));
            if (age > OPEN + 8 && age < DROP - 7) {
                // 風が吸い上げる: 塵・草・小石・火の粉が、地を這って岩へ昇る
                java.util.function.Supplier<Vec3> pull = () -> at.add(axis.scale(9));
                if (age % 2 == 0) {
                    c.emit("rock_pebble").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.1, 0)).ring(14 * R / InseiOtoshi.SIZE, 6).inward().speed(0.10F, 0.2F).attract(pull, 0.012F + 0.02F * k, 1.5F).life(26, 40).size(0.06F, 0.20F).spin(-9, 9).playSpeed().randomStart().alpha(Curve.HOLD_FADE).burst(3 + (int) (4 * k));
                    c.emit("kusa").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.2, 0)).ring(15 * R / InseiOtoshi.SIZE, 5).inward().speed(0.15F, 0.3F).attract(pull, 0.014F + 0.02F * k, 1.5F).orbit(UP, 2).life(22, 36).size(0.10F, 0.22F).tumble().spin(-14, 14).alpha(Curve.HOLD_FADE).burst(2);
                }
                c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(at.add(0, 0.3, 0)).ring(10 * R / InseiOtoshi.SIZE, 8).upward(20).speed(0.05F, 0.2F).attract(pull, 0.012F + 0.03F * k, 1.5F).life(16, 30).size(0.03F, 0.07F).streak(1.5F).alpha(Curve.BELL).burst(2 + (int) (5 * k));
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
                    c.after(4, () -> Sakuga.hold(3, 0.05F));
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
            // 近づくほど、焼けた板が剥がれて、火の尾を引きながら上へ流れ去る
            if (t > 44) for (int i = 0; i < 12; i++) {
                float h = hash(i * 19 + 5), q = Mth.frac(t * (0.026F + 0.05F * fall) + i * 0.618F), a = i * 2.39996F + turn * Mth.DEG_TO_RAD, y0 = -0.75F + 0.9F * hash(i * 3 + 2), rad = size * (Mth.sqrt(Math.max(0.15F, 1 - y0 * y0 * 0.8F)) * 0.96F + 0.55F * q), y = size * (y0 + 1.9F * q * q + 0.1F * q), big = size * (0.05F + 0.09F * h) * CoreCurve.smooth(q * 6) * (1 - CoreCurve.smooth((q - 0.8F) / 0.2F)) * CoreCurve.smooth((t - 44) / 12F) * (1 - lost);
                if (big < 0.05F) continue;
                Vec3 side = axis.cross(r).normalize(), p = pos.add(r.scale(Mth.cos(a) * rad)).add(side.scale(Mth.sin(a) * rad)).add(axis.scale(y));
                InseiIwa.draw(d.at(p).standOn(axis).rotX(t * (4 + 5 * h) + i * 60).rotY(t * 5 + i * 33), skin, InseiIwa.KO, big);
                FxPath w = new FxPath();
                for (int j = 0; j <= 8; j++) {
                    float u = j / 8F;
                    w.add(p.add(axis.scale(size * 0.75F * u * (0.4F + q))).add(r.scale(Math.sin(u * 5 + i + t * 0.3F) * big * 0.6F * u)), big * 1.5F * (1 - 0.85F * u));
                }
                d.ribbon(bi.heat(1.15F - 0.4F * q).erode(0.10F + 0.6F * q), w);
            }
            // 腹の縁から巻き上がる火の舌。岩肌は隠さない
            for (int i = 0; i < 30; i++) {
                float h = hash(i * 13 + 7), q = Mth.frac(t * (0.030F + 0.022F * h + 0.05F * fall) + i * 0.618F), y = -0.62F + 0.95F * hash(i * 9 + 4) + 0.35F * q, big = size * (0.55F + 0.75F * h) * CoreCurve.smooth(q / 0.3F) * (1 + 0.9F * fall);
                float burn = Math.max(lost, CoreCurve.smooth((q - 0.50F) / 0.50F));
                if (burn >= 0.98F || big < 0.05F) continue;
                // レンズのすぐ前を平たく塞ぐ舌は描かない
                float an = (i * 137.5F + turn) * Mth.DEG_TO_RAD, out = size * Mth.sqrt(Math.max(0.1F, 1 - y * y * 0.85F));
                // 書きかけ(目の近くの板を描かない): if (d.at(pos).standOn(axis).move(Mth.sin(an) * out, (y + 0.4F) * size, Mth.cos(an) * out).world().distanceToSqr(eye) < size * size * 0.55F) continue;
                d.at(pos).standOn(axis).rotY(i * 137.5F + turn).move(0, y * size, size * 1.0F * Mth.sqrt(Math.max(0.1F, 1 - y * y * 0.85F))).petal(tongue.heat(1.0F + 0.25F * charge + 0.3F * fall), big, big * 0.42F, 84 - 12 * h + 8 * fall, 26 * Mth.sin(t * 0.33F + i * 1.7F) - 12, 0.35F, 0.45F, burn);
            }
            if (fall > 0.02F) {
                // 空気が前で潰れて白く光る
                d.at(pos).standOn(axis).lathe(bow.heat(1.55F).erode(0.18F + 0.25F * (1 - fall)), 36, 8, (u, v, w) -> {
                    w.set(size * 1.38F * (float) Math.sqrt(v), size * (-1.42F + 1.5F * v * v), 1, 1.1F - 0.55F * v);
                    w.erode = 0.7F * v;
                });
            }
            d.light(pos.subtract(0, R * 0.8, 0), R * 1.25F, GLOW, (1.0F + 0.5F * charge + 2.5F * fall) * (1 - lost));
            if (fall > 0) d.light(at.add(0, 3, 0), R * 2.0F, GLOW, 3 * fall * (1 - lost));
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
            float k = CoreCurve.smooth((t - OPEN - 2) / 50F), fall = CoreCurve.clamp((t - DROP) / (float) (HIT - DROP)), a = CoreCurve.clamp((t - OPEN) / 8F) * (1 - lost), s = R / InseiOtoshi.SIZE;
            if (a <= 0) return;
            float now = R * (0.30F + 0.72F * k) * (1 + 0.12F * fall);
            d.decal(shadow.alpha((0.60F + 0.36F * k) * a), at, now * 1.55F, 24 + t * 0.55F, 9);
            // 影の縁へ締まる火の輪。次の輪が外から追いかける
            for (int i = 0; i < 2; i++) {
                float q = Mth.frac((t - OPEN) / 34F + i * 0.5F);
                d.decal(ring.heat(0.65F + 0.5F * q).alpha(a * CoreCurve.smooth(q * 4)).brush(1, i * 0.37F + t * 0.004F).erode(0.10F + 0.5F * CoreCurve.smooth((q - 0.8F) / 0.2F)), at, Mth.lerp(CoreCurve.out(q), 30 * s, 12 * s), t * (i == 0 ? 1 : -1), 9);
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
                for (int i = 0; i < 10; i++) {
                    float h = hash(i * 11 + 2), own = CoreCurve.clamp(lift * 1.5F - 0.5F * h), an = i * 2.39996F, rad = (3.5F + 9 * hash(i * 5 + 4)) * s, big = (0.26F + 0.62F * h * h) * (0.6F + 0.4F * s);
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
            // 岩が抜けた後、空の傷はすぼまって閉じる
            float healed = endAge < 0 ? 0 : CoreCurve.clamp((t - endAge - 1) / 13F), shut = 1 - 0.85F * CoreCurve.smooth(Math.max(gone, healed));
            if (open > 0 && healed < 1) {
                float k = CoreCurve.back(open) * shut;
                d.billboard(halo.heat(0.62F).alpha(0.45F * open * (1 - Math.max(gone, healed))), crack.add(axis.scale(4)), 34 * k, 0);
                d.at(crack).standOn(axis).cloth(hole.heat(1.05F).erode(Math.max(0.03F, Math.max(gone, healed))), S, 4, (u, v, q) -> {
                    int i = Math.round(u * S) % S;
                    float x = v * 2, rr;
                    int j = Math.min(1, (int) x);
                    rr = x - j;
                    float px = Mth.lerp(rr, net[j][i][0], net[j + 1][i][0]), pz = Mth.lerp(rr, net[j][i][1], net[j + 1][i][1]);
                    q.set(px * k, 1, pz * k);
                    q.heat = 1.12F - 0.62F * v;
                });
            }
            // 金の割れ目。根元から先へ走り、開いた後は穴の縁と外の筋だけが残る
            float wide = (0.42F + 0.50F * open) * (1 - 0.5F * gone);
            FxPath p = new FxPath();
            gold.heat(1.0F + 0.35F * Mth.sin(t * 0.7F) * (1 - open) - 0.35F * gone).alpha(0.95F).erode(gone);
            for (Suji q : suji) {
                if (q.inner && open >= 1) continue;
                p.clear();
                float went = q.from;
                int n = q.xz.length / 2;
                for (int i = 0; i < n && went < front; i++) {
                    float w = wide * q.wide * (1 - 0.82F * i / (n - 1F));
                    add(p, q.xz[i * 2], q.xz[i * 2 + 1], w);
                    if (i + 1 == n) break;
                    float dx = q.xz[i * 2 + 2] - q.xz[i * 2], dz = q.xz[i * 2 + 3] - q.xz[i * 2 + 1], l = Mth.sqrt(dx * dx + dz * dz), k = (front - went) / l;
                    went += l;
                    if (k < 1) add(p, q.xz[i * 2] + dx * k, q.xz[i * 2 + 1] + dz * k, 0.03F);
                }
                if (p.size() > 1) d.ribbon(gold, p);
            }
            if (gone <= 0) kobore(d, t);
            // 落ちてくる空の欠片
            for (int j = 0; j < 2; j++) {
                for (int i = 0; i < S; i++) {
                    if (j == 0 && i % 2 == 0) continue;
                    float h = hash(i * 31 + j * 7), a = t - OPEN - j * 1.6F - 3 * h;
                    if (a < 0 || a > 19) continue;
                    int n = (i + (j == 0 ? 2 : 1)) % S;
                    float[] q0 = net[j][i], q1 = net[j][n], q2 = net[j + 1][n], q3 = net[j + 1][i];
                    float cx = (q0[0] + q1[0] + q2[0] + q3[0]) / 4, cz = (q0[1] + q1[1] + q2[1] + q3[1]) / 4, drop = 0.28F * a + 0.030F * a * a, er = CoreCurve.smooth((a - 8) / 11F), out = 1 + 0.010F * a;
                    d.at(crack).standOn(axis).move(cx * out, -drop, cz * out).rotX((h - 0.5F) * 9 * a).rotZ((hash(i * 5 + j) - 0.5F) * 9 * a).scale(0.90F);
                    d.cloth(shard.heat(0.9F + 0.3F * h).erode(er), 2, 2, (u, v, q) -> {
                        q.set(Mth.lerp(v, Mth.lerp(u, q0[0], q1[0]), Mth.lerp(u, q3[0], q2[0])) - cx, 0, Mth.lerp(v, Mth.lerp(u, q0[1], q1[1]), Mth.lerp(u, q3[1], q2[1])) - cz);
                        q.heat = u == 0.5F && v == 0.5F ? 0.45F : 1.25F;
                    });
                }
            }
        }

        /** 穴の縁から、こぼれ続ける小さな欠片 */
        private void kobore(FxDraw d, float t) {
            for (int i = 0; i < 16; i++) {
                float h = hash(i * 23 + 9), life = 26, a = t - OPEN - 5 - i * 3.7F;
                if (a < 0 || a > life) continue;
                float[] m = net[2][i * 5 % S];
                float big = 0.9F + 1.9F * h * h, drop = 0.22F * a + 0.028F * a * a;
                d.at(crack).standOn(axis).move(m[0] * 0.98F, -drop, m[1] * 0.98F).rotX(a * (5 + 9 * h)).rotZ(a * (8 - 12 * h) + i * 70);
                d.cloth(shard.heat(1.1F).erode(CoreCurve.smooth((a - 14) / 12F)), 2, 2, (u, v, q) -> {
                    q.set((u - 0.5F) * big * (1.6F - 0.9F * v), 0, (v - 0.5F) * big * 1.8F + (u - 0.5F) * big * 0.5F);
                    q.heat = u == 0.5F && v == 0.5F ? 0.45F : 1.3F;
                });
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
        FxStyle skin = InseiIwa.skin().heat(1.18F), fire = FxStyle.tile("wind", "noise").uvA(1.1F, 1).scrollA(-0.05F, 0).uvB(1.6F, 1).scrollB(-0.07F, 0.003F).warp(0.25F).calm(0.45F).ramp(HI).glow(0.22F).bloom(0.5F).edgeSoft(0.14F).soft(0), soot = FxStyle.tile("smoke", "noise").uvA(1.3F, 0.5F).scrollA(-0.02F, 0).uvB(1.9F, 0.8F).scrollB(-0.03F, 0).warp(0.4F).calm(0.72F).ramp(KEMURI).glow(0.04F).bloom(0.08F).lit(0).edgeSoft(0.30F).soft(0), glare = FxStyle.glow().ramp(ANA).glow(1).bloom(0.8F).soft(0), ring = FxStyle.brushRing(0.90F, 0.07F).ramp(HI).glow(0.4F).bloom(0.6F),
            dark = FxStyle.glow().ramp(KAGE).glow(0).bloom(0).lit(0), ware = FxStyle.sprite("insei_ware").ramp(InseiIwa.HADA).glow(0.5F).bloom(0.6F).lit(0), burnt = FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.4F).frame(12);
        c.draw(F + 15, (d, t, age) -> {
            float k = CoreCurve.clamp(age / F), q = (float) Math.pow(k, 1.25);
            if (age < F) {
                d.decal(dark.alpha(0.75F * k), at, s * (0.9F + 1.5F * k), 0, 3);
                d.decal(ring.heat(0.8F + 0.6F * k).alpha(CoreCurve.smooth(k * 4)).brush(1, z), at, s * Mth.lerp(CoreCurve.out(k), 4.2F, 1.9F), age * 5, 3);
            }
            // 通った跡: 火の帯に、遅れて太る黒煙の帯が絡む
            float gone = CoreCurve.smooth((age - F) / 14F);
            Vec3 head = from.lerp(at.add(0, 0.3 * s, 0), q);
            float back = Math.min(q, 0.42F) * high * (1 - 0.55F * gone);
            for (int b = 1; b >= 0; b--) {
                FxPath p = new FxPath();
                for (int i = 0; i <= 14; i++) {
                    float u = i / 14F;
                    double tw = u * 7 + z + b * Mth.PI - age * 0.25, off = s * (0.12 + 0.5 * u) * (b == 0 ? 0.5 : 1);
                    Vec3 w = head.add(ax.scale(back * (b == 0 ? 0.62 : 1) * u)).add(side.scale(Math.cos(tw) * off)).add(ax.cross(side).scale(Math.sin(tw) * off));
                    p.add(w.x, w.y, w.z, s * (b == 0 ? 0.95F - 0.75F * u : 0.75F + 0.85F * u), 1);
                }
                if (b == 1) d.ribbon(soot.edge(0.10F, 0.42F).heat(0.72F - 0.3F * gone).erode(0.16F + 1.1F * gone).alpha(0.85F), p);
                else if (gone < 0.6F) d.ribbon(fire.edge(0.02F, 0.42F).heat(1.25F - 0.6F * gone).erode(0.08F + 1.4F * gone), p);
            }
            if (age < F) {
                InseiIwa.draw(d.at(head).standOn(ax).rotY(age * 24).rotX(age * 17), skin, InseiIwa.KO, s * 1.05F);
                d.billboard(glare.heat(0.9F).alpha(0.8F), head, s * 2.6F, 0);
                d.light(head, 7, GLOW, 1.0F);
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
                d.light(at.add(0, 1.0, 0), 6.5F, GLOW, 1.7F * (1 - t) * (1 - t));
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
        float R = c.scale, s = R / InseiOtoshi.SIZE;
        Vec3 at = c.pos;
        FxGround g = c.ground(23);
        if (c.mine()) {
            Stage.kage(OCHI, () -> at.add(0, R * 0.4, 0));
            c.after(4, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 9, 8, 0x16060A, 0xFF9A3C));
        }
        Stage.sky(at, 170, HAI, 3, 96, 90).glowAt(() -> at.add(c.dir.scale(60)).add(0, 26, 0));
        haretsu(c, at, s, g);
        crown(c, at, s);
        tsunami(c, at, s, g);
        shibuki(c, at, s);
        fume(c, at, s);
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
                float h = hash(seed + i * 13), h2 = hash(seed + i * 29 + 5), a = (i + (h - 0.5F) * 0.6F) / n * Mth.TWO_PI, rad = (8.6F + 1.9F * (i % 2) + 1.2F * h2) * s, len0 = (3.0F + 3.6F * h * h) * s, near = CoreCurve.smooth((-(Mth.cos(a) * (float) c.dir.x + Mth.sin(a) * (float) c.dir.z) - 0.35F) / 0.45F), up = CoreCurve.back((age - 0.6F * h2) / 3.2F), sink = CoreCurve.smooth((age - 170 - 34 * h) / 26F);
                if (up <= 0 || sink >= 1) continue;
                // 術者の側は低く。窪地の中が見える
                float len = len0 * (1 - 0.62F * near);
                double x = at.x + Mth.cos(a) * rad, z = at.z + Mth.sin(a) * rad, y = g.height(x, z);
                Vec3 out = new Vec3(Mth.cos(a), 0, Mth.sin(a));
                d.at(new Vec3(x, y - 0.8 * s - (1 - Math.min(up, 1)) * len * 0.8 - sink * (len + 1), z)).litFrom(new Vec3(x, y + 1.5, z)).face(out).rotX(34 + 16 * h2 - 9 * (1 - up)).crag(dirt, (1.15F + 0.7F * h2) * s, len, 6, 0.10F, 0.18F * (h - 0.5F), seed + i);
            }
        });
        c.debris(at.add(0, 1, 0), UP, 62, 1.15F, 34, 0.42F);
    }

    /** 走る土煙の壁。前へ巻き込みながら低くなる */
    private static void tsunami(FxContext c, Vec3 at, float s, FxGround g) {
        FxStyle wall = FxStyle.tile("smoke", "noise").uvA(14, 1.4F).scrollA(0.002F, 0.05F).uvB(9, 2).scrollB(-0.003F, 0.07F).warp(0.4F).calm(0.66F).ramp(TUTI).glow(0.02F).bloom(0.05F).lit(0.5F).edgeSoft(0.30F).soft(1.2F), veil = wall.copy().uvA(9, 1).uvB(13, 1.5F).alpha(0.6F);
        c.draw(2, 40, (d, t, age) -> {
            float k = CoreCurve.out(age / 34F), rad = (8 + 20 * k) * s, h = (4.6F - 2.4F * k) * s, er = 0.26F + 0.74F * CoreCurve.smooth((t - 0.28F) / 0.72F);
            for (int layer = 0; layer < 2; layer++) {
                float q = layer == 0 ? 1 : 1.35F, back = layer * 2.4F * s;
                int no = layer;
                d.at(at).lathe((layer == 0 ? wall : veil).erode(er), 60, 8, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, lump = 1 + 0.24F * Mth.sin(a * 7 + no * 2 + v * 4) + 0.20F * Mth.sin(a * 16 - v * 6 - age * 0.12F) + 0.10F * Mth.sin(a * 29 + v * 9), curl = Mth.PI * 1.15F * v;
                    double hx = at.x + Mth.cos(a) * rad, hz = at.z + Mth.sin(a) * rad;
                    o.set(rad - back + h * 0.55F * lump * (Mth.sin(curl) * 0.9F), (float) (g.height(hx, hz) - at.y) - 0.3F + h * q * 0.5F * lump * (1 - Mth.cos(curl)), 1, 0.70F - 0.22F * v + 0.45F * (lump - 1) - 0.12F * t);
                    o.erode = 0.55F * CoreCurve.smooth((v - 0.55F) / 0.45F);
                });
            }
        });
    }

    /** 大地の飛沫。地が水のように王冠の形へ跳ね上がり、尖った先から千切れて外へ落ちる。内側は火、外側は土 */
    private static void shibuki(FxContext c, Vec3 at, float s) {
        int n = 11;
        float z = c.rand(0, 6);
        float[] tall = new float[n];
        for (int i = 0; i < n; i++) tall[i] = c.rand(0.45F, 1F);
        FxStyle earth = FxStyle.tile("smoke", "noise").uvA(19, 0.55F).scrollA(0, -0.02F).uvB(29, 0.9F).scrollB(0.001F, -0.03F).warp(0.45F).calm(0.40F).ramp(TUTI).glow(0.03F).bloom(0.15F).lit(0).edgeSoft(0.16F).soft(1), fire = flame(13, 1.0F, -0.03F).calm(0.55F).soft(1);
        for (int k = 0; k < 2; k++) {
            int no = k;
            FxStyle st = k == 0 ? earth : fire;
            float push = k == 0 ? 1 : 0.84F;
            c.draw(1, k == 0 ? 52 : 34, (d, t, age) -> {
                float lead = age * (1.12F - 0.004F * age), foot = Math.max(0, age - 15), gone = CoreCurve.smooth((age - (no == 0 ? 24 : 12)) / (no == 0 ? 28F : 22F));
                d.at(at).lathe(st.heat(no == 0 ? 1.12F - 0.010F * age : 1.65F - 0.024F * age).erode(Math.max(0.05F, gone)), 88, 13, (u, v, o) -> {
                    float a = u * n + 0.35F * Mth.sin(u * Mth.TWO_PI * 2 + z), cell = Mth.frac(a), tuft = (float) Math.pow(1 - Math.abs(cell * 2 - 1), 1.7), m = 0.36F + 0.64F * tall[(int) a % n] * tuft, q = Mth.lerp(v, foot, lead) * (0.72F + 0.28F * m);
                    float vh = (0.50F + 0.34F * m) * push * s, vu = (0.46F + 0.92F * m) * push * s, wob = 1 + (0.05F + 0.07F * v) * Mth.sin(u * 37 * Mth.TWO_PI + v * 9) + 0.05F * Mth.sin(u * 23 * Mth.TWO_PI - v * 6);
                    o.set((6.2F * s + vh * q) * wob, vu * q - 0.036F * s * q * q - 0.6F, 1, no == 0 ? 1.02F - 0.42F * v + 0.30F * (m - 0.6F) + 0.10F * Mth.sin(u * 37 * Mth.TWO_PI + v * 9) : 1.15F - 0.55F * v);
                    o.erode = 0.16F + 0.62F * CoreCurve.smooth((v - 0.25F) / 0.5F) * (1 - tuft) + 0.30F * CoreCurve.smooth((v - 0.7F) / 0.3F) + 0.25F * CoreCurve.smooth((age - 14) / 14F) * (1 - v);
                });
            });
        }
        // 先から千切れて飛ぶ、尾を引く土塊
        c.emit("smoke_billow").ramp(TUTI).glow(0.05F).bloom(0.12F).lit(0).soft(1).at(at.add(0, 6 * s, 0)).ring(9 * s, 2 * s).outward().speed(0.35F * s, 0.75F * s).lift(0.44F * s).gravity(0.034F * s).drag(0.965F).life(26, 44).size(0.9F * s, 2.1F * s).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.4F)).heat(Curve.of(0, 1.05F, 0.25F, 0.72F, 1, 0.35F)).erode(Curve.of(0, 0, 0.45F, 0.10F, 1, 1)).rotation(-60, 60).after(4).burst(16);
    }

    /** 星が砕ける一瞬。白金の芯 → 芯を背に散る岩板の影 → 地を舐めて外へ開く炎の舌。丸い火の玉にはしない */
    private static void haretsu(FxContext c, Vec3 at, float s, FxGround g) {
        FxStyle ball = FxStyle.disc().ramp(KIN).heat(2.2F).glow(1).bloom(1.2F).soft(0.8F), glare = FxStyle.glow().ramp(ANA).heat(1.3F).glow(0.9F).bloom(0.8F).soft(0), ray = FxStyle.spokes(17, 0.07F, 0.9F).ramp(KIN).heat(1.3F).glow(1).bloom(0.9F).soft(0);
        FxStyle skin = InseiIwa.skin(), blaze = Homura.fire(HI, 3, 1.0F, 0.06F).calm(0.48F).glow(0.24F).bloom(0.5F).edgeSoft(0.12F).soft(1), bi = FxStyle.tile("smoke", "noise").uvA(1.2F, 0.6F).scrollA(-0.03F, 0).uvB(1.8F, 0.9F).scrollB(-0.05F, 0).warp(0.35F).calm(0.62F).ramp(HI).glow(0.10F).bloom(0.3F).lit(0).edge(0.06F, 0.42F).edgeSoft(0.20F).soft(0);
        FxStyle fast = FxStyle.tile("wind", "noise").uvA(18, 1).uvB(9, 1).scrollA(0.01F, 0).calm(0.6F).ramp(HI).heat(1.05F).glow(0.5F).bloom(0.8F).edge(0, 0.42F).soft(0.3F);
        Vec3 mid = at.add(0, 3 * s, 0);
        float z = c.rand(0, 360);
        c.draw(16, (d, t, age) -> {
            if (age < 6) {
                float k = CoreCurve.out(age / 4), er = CoreCurve.smooth((age - 2.2F) / 3.8F);
                d.at(at).dome(ball.erode(er), 11 * s * (0.5F + 0.5F * k), 7.5F * s * (0.5F + 0.5F * k));
            }
            d.billboard(ray.turn(age * 0.04F).alpha(CoreCurve.clamp(1 - age / 9)), mid, 20 * s * (0.7F + 0.6F * CoreCurve.out(age / 8)), 0);
            d.billboard(glare.alpha(0.8F * (1 - t) * (1 - t)), mid, 24 * s * (1 + 0.4F * t), 0);
            d.light(mid, 34 * s, 0xFFB060, 5 * (1 - t));
            float q = CoreCurve.out(CoreCurve.clamp(age / 13)), rad = (6 + 30 * q) * s;
            d.groundRing(fast.erode(q * q), at, rad * 0.86F, rad, 2.6F * s * (1 - q), g);
            d.warpRing(mid, 36 * s, t, 0.13F, 1.8F * (1 - t));
        });
        // 炎: 外へ寝る火の胴と、内で立ち上がる火の胴。塊が先へ送られ、千切れて消える
        c.draw(46, (d, t, age) -> {
            for (int i = 0; i < 14; i++) {
                boolean low = i < 9;
                float h = hash(i * 17 + 3), h2 = hash(i * 7 + 11), own = age - (low ? 0 : 1.2F) - 2.5F * h;
                if (own <= 0) continue;
                float up = CoreCurve.out(own / 9F), burn = CoreCurve.smooth((own - 7 - 9 * h2) / 26F);
                if (burn >= 0.98F) continue;
                float tall = (low ? 12 + 9 * h : 11 + 8 * h) * s * up, fat = (low ? 2.3F + 1.1F * h2 : 2.6F + 1.0F * h2) * s * (0.6F + 0.4F * up), tilt = low ? 50 + 20 * h2 + 0.25F * own : 8 + 22 * h2;
                d.at(at.add(0, -1.2 * s, 0)).rotY(z + (low ? i * 40F + 22 * (h - 0.5F) : i * 72F + 30 * h)).move(0, 0, (low ? 4.4F : 2.0F) * s).rotX(tilt);
                Homura.body(d, blaze.erode(Math.max(0.04F, burn)), 16, 13, fat, tall, age * 1.5F, i * 1.7F, 0.4F, 1.75F - 0.024F * own, 0.98F - 0.014F * own, 0.75F);
            }
        });
        // 砕けた岩板。芯の光を背負って黒く飛び、火と煤の尾を引いて落ちる
        int n = 20;
        float[] yaw = new float[n], v0 = new float[n], vy = new float[n], big = new float[n];
        for (int i = 0; i < n; i++) {
            yaw[i] = (i + c.rand(-0.4F, 0.4F)) / n * Mth.TWO_PI;
            v0[i] = c.rand(0.30F, 0.72F) * s;
            vy[i] = c.rand(0.45F, 1.15F) * s;
            // 術者の目の前へは大きな板を飛ばさない
            if (Math.cos(yaw[i]) * c.dir.x + Math.sin(yaw[i]) * c.dir.z < -0.72) yaw[i] += i % 2 == 0 ? 1.1F : -1.1F;
            big[i] = (i % 5 == 0 ? c.rand(1.9F, 2.6F) : c.rand(0.6F, 1.5F)) * s;
        }
        c.draw(64, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float out = 4 * s + v0[i] * age * (1 - 0.0045F * age), y = 2.5F * s + vy[i] * age - 0.026F * s * age * age;
                double x = at.x + Mth.cos(yaw[i]) * out, zz = at.z + Mth.sin(yaw[i]) * out, floor = g.height(x, zz) - at.y;
                boolean down = y < floor && age > 6;
                float gone = CoreCurve.smooth((age - 44) / 20F);
                Vec3 p = new Vec3(x, at.y + Math.max(y, floor), zz);
                if (gone < 1 && !(down && y < floor - big[i] * 1.5F)) InseiIwa.draw(d.at(p).rotY(i * 77 + age * 5).rotX(age * (6 + i % 5)).scale(1.15F, 0.42F + 0.1F * (i % 3), 0.85F), skin.heat(1.15F - 0.016F * age).erode(gone), InseiIwa.KO, big[i]);
                if (age < 40 && i % 2 == 0) {
                    FxPath w = new FxPath();
                    for (int j = 0; j <= 10; j++) {
                        float a = Math.max(0, age - j * 1.15F), oo = 4 * s + v0[i] * a * (1 - 0.0045F * a), yy = 2.5F * s + vy[i] * a - 0.026F * s * a * a;
                        w.add(at.x + Mth.cos(yaw[i]) * oo, at.y + Math.max(yy, floor), at.z + Mth.sin(yaw[i]) * oo, big[i] * (0.85F - 0.045F * j), 1);
                    }
                    d.ribbon(bi.heat(1.05F - 0.022F * age).erode(0.12F + 0.88F * CoreCurve.smooth((age - 12) / 28F)), w);
                }
            }
        });
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(at.add(0, 1.5 * s, 0)).ring(4 * s, 2 * s).outward().speed(0.5F * s, 1.3F * s).lift(0.45F * s).gravity(0.03F).drag(0.95F).bounce(0.3F).life(24, 52).size(0.06F, 0.16F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(70);
    }

    /** 風に横へ千切れて流れる煤煙。窪地の縁から低く出て、風下へ長く延び、元から先へほどける。柱も傘も作らない */
    private static void fume(FxContext c, Vec3 at, float s) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x), wind = r.scale(0.94).add(f.scale(0.34)).normalize(), across = new Vec3(-wind.z, 0, wind.x);
        FxStyle st = FxStyle.tile("smoke", "noise").uvA(2.4F, 0.7F).scrollA(-0.012F, 0.001F).uvB(3.6F, 1.1F).scrollB(-0.020F, -0.002F).warp(0.55F).calm(0.66F).ramp(KEMURI).glow(0.03F).bloom(0.08F).lit(0.3F).edge(0.02F, 0.44F).edgeSoft(0.42F).soft(1.8F);
        for (int i = 0; i < 6; i++) {
            float h = hash(i * 41 + 7), h2 = hash(i * 13 + 2), rise = (2.4F + 5.0F * h) * s, z = i * 1.9F, thick = (1.7F + 1.5F * h2) * s, len = (24 + 16 * h2) * s;
            Vec3 from = at.add(across.scale((i - 2.5) * 2.7 * s)).add(wind.scale((h - 0.5) * 7 * s)).add(0, 0.2, 0);
            c.draw(16 + i * 5, 210 - i * 12, (d, t, age) -> {
                float grow = CoreCurve.out(age / 60F), gone = CoreCurve.smooth((t - 0.40F) / 0.60F), leave = 7 * s * CoreCurve.smooth((t - 0.5F) / 0.5F);
                FxPath p = new FxPath();
                for (int j = 0; j <= 18; j++) {
                    float u = j / 18F, x = len * grow * u + leave, y = rise * (1 - (float) Math.exp(-3.4F * u)) + leave * 0.15F + s * 0.8F * u * Mth.sin(u * 7 - age * 0.07F + z), sway = s * 1.6F * u * Mth.sin(u * 5 - age * 0.05F + z);
                    p.add(from.add(wind.scale(x)).add(across.scale(sway)).add(0, y, 0), thick * (0.42F + 0.85F * Mth.sin(Mth.PI * Math.min(0.92F, 0.10F + 0.82F * u)) + 0.16F * Mth.sin(u * 13 + z - age * 0.06F)));
                }
                d.ribbon(st.heat(0.80F - 0.30F * CoreCurve.clamp(age / 70F)).alpha(0.80F * CoreCurve.smooth(age / 10F)).erode(0.26F + 0.74F * gone), p);
            });
        }
        // 縁に沿って這い、風下へ寝る煙
        c.emit("smoke_billow").ramp(KEMURI).glow(0.04F).bloom(0.08F).lit(0.4F).soft(1.5F).at(at.add(0, 0.7, 0)).ring(9 * s, 3 * s).dir(wind, 24).speed(0.05F, 0.14F).lift(0.012F).drag(0.985F).turbulence(0.003F, 0.3F).life(50, 90).size(0.9F * s, 2.0F * s).sizeCurve(Curve.of(0, 0.35F, 0.3F, 0.9F, 1, 1.4F)).heat(Curve.of(0, 0.85F, 0.2F, 0.6F, 1, 0.38F)).erode(Curve.of(0, 0.05F, 0.4F, 0.22F, 1, 1)).rotation(-40, 40).after(16).rate(0.30F, 60);
        // 冷えていく岩から、しゅうと抜ける湯気
        FxRamp yuge = FxRamp.stops(0F, 0x6A5A56, 0.5F, 0xA8978E, 1F, 0xE8DCD0);
        c.emit("smoke_billow").ramp(yuge).glow(0.02F).bloom(0).lit(0.6F).soft(1.2F).alpha(0.55F, Curve.HOLD_FADE).at(at.add(0, 2.6 * s, 0)).ring(3.4F * s, 1.6F * s).dir(new Vec3(wind.x * 0.5, 1, wind.z * 0.5), 14).speed(0.10F, 0.22F).drag(0.95F).life(20, 36).size(0.35F * s, 0.9F * s).sizeCurve(Curve.of(0, 0.3F, 0.4F, 0.9F, 1, 1.5F)).erode(Curve.of(0, 0.05F, 0.4F, 0.25F, 1, 1)).rotation(-40, 40).after(46).rate(0.45F, 130);
    }

    /** 灼けた窪地。放射の割れ目が外へ走り、半ば埋もれた星の芯が脈打ちながら冷え、最後は灰に崩れる */
    private static void crater(FxContext c, Vec3 at, float s) {
        FxStyle ware = FxStyle.sprite("insei_ware").ramp(InseiIwa.HADA).glow(0.5F).bloom(0.9F).lit(0), burnt = FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.4F).frame(12), skin = InseiIwa.skin(), heat = FxStyle.glow().ramp(ANA).glow(0.6F).bloom(0.5F).soft(1.5F), tongue = Homura.fire(HI, 2.2F, 0.9F, 0.07F);
        float yaw = c.rand(0, 360);
        c.decal(burnt, at, 17 * s, yaw, 420);
        c.draw(2, 300, (d, t, age) -> {
            float run = CoreCurve.out(age / 7F), cool = (float) Math.exp(-age * 0.0050F), beat = 0.06F * Mth.sin(age * 0.22F) * cool, gone = CoreCurve.smooth((age - 215) / 80F);
            d.decal(ware.heat(0.62F + 0.66F * cool + beat).erode(Math.max(1 - run, CoreCurve.smooth((age - 170) / 120F))), at, 21 * s * (0.55F + 0.45F * run), yaw, 9);
            d.decal(ware.heat(0.60F + 0.62F * cool + beat).erode(Math.max(1 - run, CoreCurve.smooth((age - 190) / 100F))), at, 13 * s * (0.55F + 0.45F * run), yaw + 73, 9);
            if (gone < 1) {
                InseiIwa.draw(d.at(at.add(0, -1.1 * s, 0)).rotY(yaw).rotZ(24).rotX(-15), skin.heat(0.66F + 0.74F * cool + beat).erode(gone), InseiIwa.OO, 5.7F * s);
                d.billboard(heat.heat(0.7F).alpha(0.55F * cool * (1 - gone)), at.add(0, 0.8 * s, 0), 9 * s, 0);
            }
            // 窪地の縁でくすぶる火の舌
            if (age < 170) for (int i = 0; i < 11; i++) {
                float h = hash(i * 17 + 1), q = Mth.frac(age / (26 + 16 * h) + h), a = i * 2.39996F, rad = (3.6F + 5.2F * hash(i * 7 + 2)) * s, big = (1.5F + 1.7F * h) * s * Mth.sin(Mth.PI * Math.min(1, q * 1.3F)) * (0.35F + 0.65F * cool);
                if (big > 0.1F) d.at(at.add(Mth.cos(a) * rad, -0.9 * s, Mth.sin(a) * rad)).rotY(i * 77 + age).petal(tongue.heat(1.05F), big * 1.7F, big * 0.7F, 86, -14 + 26 * Mth.sin(age * 0.3F + i), 0.5F, 0.5F, CoreCurve.smooth((q - 0.55F) / 0.45F));
            }
            d.light(at.add(0, 2, 0), 19 * s, 0xFF6A28, (3.0F * cool + beat * 4) * (1 - gone));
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
