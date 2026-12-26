package dev.kiso.ninkai.client.jutsu.yoton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.yoton.Daifunka;
import dev.kiso.ninkai.jutsu.pack.yoton.Nagare;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 山が産まれる日。赤銅の陽の下、平らな大地が三度うねって一座の火山になり、頂の栓が飛び、火の柱と、風に倒れて空を渡る黒い噴煙の旗が立つ。
 * 流れ: 溜め…小石が踊り、鳥が逃げ、陽が銅に変わる → うねり三つ(4・20・38)で高さ15、裾44の山 → 無音、灰がひとひら顔の前を落ちる(57〜70) → 頂が開く(72)、影絵、版画 → 火の柱、火山弾、谷を下る五筋の川、噴煙の中の雷(〜372) → 冷えて黒くなり、頂から内へ崩れる(396〜) → 灰の雪。
 * 見せ場: 山の頂から見下ろす豆粒の術者、夕空を横切る黒い旗、目の前を掠める火山弾、足元へ押し寄せる熔岩。
 */
final class DaifunkaFx {
    private static final int QUIET = Daifunka.QUIET, ERUPT = Daifunka.ERUPT, COOL = Daifunka.COOL, FALL = Daifunka.FALL;
    private static final int[] HEAVE = Daifunka.HEAVE;
    private static final float R = Daifunka.R, H = Daifunka.H;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 赤銅の陽 */
    private static final SkyTone AKAGANE = SkyTone.of(0x3A2A2C, 0x8A5238, 0xE08A4C).cloud(0.45F, 0x3C2A2A, 0xE89A5C).glow(0xFF8A44, 0.45F).land(0xE09A68, 0.50F, 0.20F).dim(0.22F).haze(0.10F);
    /** 噴火の空: 墨の天に、地平だけが灼けている */
    private static final SkyTone HIBASHIRA = SkyTone.of(0x0C090E, 0x2C1618, 0xA8421C).cloud(0.80F, 0x120D11, 0xC25A2A).swirl(0.10F).glow(0xFF7A2C, 0.70F).land(0xD88458, 0.52F, 0.30F).dim(0.34F).haze(0.16F);
    /** 灰の空 */
    private static final SkyTone HAIZORA = SkyTone.of(0x2C2A2E, 0x5A5552, 0x9A8C80).cloud(0.70F, 0x2A282C, 0xB0A090).land(0xBDB2AA, 0.45F, 0.22F).dim(0.26F).haze(0.34F);
    private static final Kage HIRAKU = Kage.of(0xE24A14, 0x0A0508, 0xFFF0C4, 2).then(0x0C0609, 0xFF8A34, 0xFFF6DC, 1);
    /** 火山雷: 芯は白、縁は紫 */
    private static final FxRamp IKAZUTI = FxRamp.stops(0F, 0x1E0C3C, 0.30F, 0x5A34B8, 0.55F, 0xB08CF8, 0.78F, 0xF0E4FF, 1F, 0xFFFFFF);
    private static final FxRamp TORI = FxRamp.stops(0F, 0x0A080A, 0.5F, 0x1C1618, 1F, 0x3A2E2C);

    private DaifunkaFx() {}

    static void register() {
        FxRegistry.registerEntity("yoton/daifunka/yama", (JutsuZone e) -> new Yama(e));
        FxRegistry.register("yoton/daifunka/dan", DanFx::dan);
        ChargeFx.register("yoton/daifunka", DaifunkaFx::meidou);
    }

    private static float hash(int n) {
        return Yougan.hash(n);
    }

    private static BlockState soil(FxContext c, Vec3 at) {
        BlockState s = FxDebris.below(c.level, at);
        return s == null || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.DIRT_PATH) ? Blocks.DIRT.defaultBlockState() : s;
    }

    // ------------------------------------------------------------ 溜め: 地の底が応える

    /** 小石と足元の土が踊り、鳥が逃げ、陽が銅に変わる */
    private static void meidou(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Vec3 o = who.position(), f = Vec3.directionFromRotation(0, who.getYRot()), r = new Vec3(-f.z, 0, f.x);
        FxGround ground = FxGround.around(c.level, o, 14);
        // 終わりは溜めの終わりで決まる。空は node が消える時に戻す
        Sky sky = Stage.sky(o, 150, AKAGANE, 6, 2, 10).glowAt(() -> o.add(f.scale(60)).add(0, 14, 0));
        sky.power = 0;
        Sky[] keep = {sky};
        nodes.add(c.every(-1, a -> {
            float k = CoreCurve.smooth(level.at(0));
            if (a % 8 == 7) keep[0] = Stage.sky(o, 150, AKAGANE, 1, 12, 14).glowAt(() -> o.add(f.scale(60)).add(0, 14, 0));
            keep[0].power = 0.15F + 0.75F * k;
            if (a % 5 == 0) FxScreen.shake(0.05F + 0.26F * k, 7, o, 30);
            if (a % 4 == 0 && k > 0.25F) {
                float an = c.rand(0, 6.28F), q = c.rand(2, 9);
                Vec3 p = o.add(Mth.cos(an) * q, 0, Mth.sin(an) * q);
                Vec3 g = new Vec3(p.x, ground.height(p.x, p.z) + 0.05, p.z);
                c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.25, 0)).speed(0, 0.02F).life(10, 14).size(0.35F, 0.7F).alpha(0.7F, Curve.HOLD_FADE).burst(1);
            }
        }));
        // 土の塊が、その場で跳ねる
        BlockState[] kind = new BlockState[14];
        Vec3[] spot = new Vec3[14];
        for (int i = 0; i < 14; i++) {
            float a = i * 2.39996F, q = 1.8F + 0.62F * i * 0.85F;
            BlockPos p = BlockPos.containing(o.x + Mth.cos(a) * q, o.y, o.z + Mth.sin(a) * q);
            spot[i] = new Vec3(p.getX() + 0.5, ground.height(p.getX() + 0.5, p.getZ() + 0.5), p.getZ() + 0.5);
            kind[i] = soil(c, spot[i].add(0, 0.1, 0));
        }
        FxStyle[] skin = new FxStyle[14];
        for (int i = 0; i < 14; i++) skin[i] = FxStyle.block(kind[i], BlockPos.containing(spot[i])).lit(1).glow(0).bloom(0).soft(0).solid(true);
        FxStyle stone = FxStyle.tile("you_hada").uvA(0.3F, 0.3F).ramp(Yougan.KEMURI).heat(1.5F).lit(1).glow(0).soft(0).solid(true);
        nodes.add(c.draw(-1, (d, t, age) -> {
            float k = CoreCurve.smooth(level.at(d.partial()));
            for (int i = 0; i < 14; i++) {
                float hop = Math.abs(Mth.sin(age * (0.55F + 0.25F * hash(i)) + i * 1.7F)), up = k * (0.05F + 0.30F * hop * hash(i * 3 + 1));
                if (k < 0.08F) continue;
                d.at(spot[i].add(0, up - 0.485, 0)).litFrom(spot[i].add(0, 1, 0)).rotX(7 * k * Mth.sin(age * 0.9F + i)).rotZ(7 * k * Mth.cos(age * 0.8F + i * 2)).box(skin[i], 0.496F, 0.496F, 0.496F);
            }
            for (int i = 0; i < 34; i++) {
                float a = i * 2.39996F + 1, q = 0.9F + 0.21F * i, p = age * (0.42F + 0.22F * hash(i * 7)) + i, hop = Math.abs(Mth.sin(p)) * k * (0.25F + 0.9F * hash(i * 5));
                double x = o.x + Mth.cos(a) * q, z = o.z + Mth.sin(a) * q;
                float s = 0.05F + 0.09F * hash(i * 9);
                d.at(x, ground.height(x, z) + s * 0.6 + hop, z).rotX(p * 60 * k + i * 40).rotY(i * 70 + p * 30 * k).crystal(stone, s, s * 1.5F, 5);
            }
        }));
        // 逃げる鳥の群れ
        float side = who.getRandom().nextBoolean() ? 1 : -1;
        FxStyle wing = FxStyle.tile("noise").uvA(0.2F, 0.2F).calm(0.5F).ramp(TORI).glow(0).bloom(0).lit(0).soft(0);
        float[] from = {-1};
        nodes.add(c.draw(-1, (d, t, age) -> {
            if (level.at(d.partial()) < 0.22F) return;
            if (from[0] < 0) from[0] = age;
            float q = age - from[0];
            for (int i = 0; i < 13; i++) {
                float late = q - 1.1F * hash(i * 5) * 8, go = Math.max(0, late), h1 = hash(i * 11 + 2), h2 = hash(i * 13 + 4);
                if (late < 0) continue;
                Vec3 p = o.add(f.scale(19 + 9 * h1 - go * 0.10)).add(r.scale(side * (-15 + 10 * h2 + go * (0.42 + 0.14 * h1)))).add(0, 0.6 + Math.pow(go, 0.85) * (0.42 + 0.16 * h2) + 0.5 * Mth.sin(go * 0.3F + i), 0);
                float flap = Mth.sin(go * 1.5F + i * 2) * 0.75F, s = 0.42F + 0.22F * h1;
                Vec3 way = r.scale(side).add(0, 0.25, 0).normalize();
                for (int w = -1; w <= 1; w += 2) {
                    int g = w;
                    d.at(p).face(way).scale(s).cloth(wing, 3, 2, (u, v, n) -> n.set(g * u * 1.25F, u * u * flap * 1.2F + u * flap * 0.5F, (v - 0.5F) * (0.62F - 0.40F * u) - 0.34F * u * u));
                }
                d.at(p).face(way).scale(s).crystal(wing, 0.13F, 0.95F, 4);
            }
        }));
        if (c.entity() instanceof LivingEntity e) {
            boolean[] on = {true};
            nodes.add(c.every(-1, a -> on[0] = true));
            FxNode life = nodes.getLast();
            LoopSound.follow(e, "yoton.daifunka.meidou", 1.6F, life::alive).fade(12, 6);
        }
    }

    // ------------------------------------------------------------ 山

    private static final class Yama extends BodyFx<JutsuZone> {
        private final FxStyle top = Yougan.hada(), side = Yougan.kuti(), core = FxStyle.tile("you_hada", "noise").uvA(9, 3).scrollA(0, -0.004F).uvB(7, 3).scrollB(0.002F, -0.006F).warp(0.10F).calm(0).ramp(Yougan.KARA).glow(0.42F).bloom(0.7F).lit(0.2F).soft(0).solid(true),
            river = FxStyle.tile("you_nagare", "noise").uvA(3, 1).uvB(4, 1).warp(0.10F).calm(0.06F).ramp(Yougan.MITSU).glow(0.35F).bloom(0.75F).lit(0.10F).soft(0).edge(0, 0.06F).edgeSoft(0.05F), hasira = FxStyle.tile("you_nagare", "noise").uvA(1.6F, 2).scrollA(0.075F, 0).uvB(2, 2).scrollB(0.10F, 0.003F).warp(0.14F).calm(0.12F).ramp(Yougan.MITSU).glow(0.35F).bloom(0.8F).lit(0).soft(0).edge(0.02F, 0).edgeSoft(0.10F),
            himo = FxStyle.tile("you_nagare", "noise").uvA(0.7F, 1).uvB(1, 1).warp(0.1F).calm(0.2F).ramp(Yougan.MITSU).glow(0.35F).bloom(0.75F).lit(0).soft(0).edge(0.10F, 0.10F).edgeSoft(0.04F), clot = FxStyle.sprite("lava_blob").ramp(Yougan.KARA).glow(0.3F).bloom(0.5F).lit(0.1F).soft(0),
            hata = FxStyle.tile("you_funen", "noise").uvA(3.2F, 1).scrollA(0.0065F, 0).uvB(2.2F, 1).scrollB(0.0045F, 0.0004F).warp(0.12F).calm(0.10F).ramp(Yougan.KEMURI).glow(0).bloom(0).lit(0.25F).soft(0).edge(0.05F, 0.24F).edgeSoft(0.20F), hara = hata.copy().uvA(4, 1).scrollA(0.009F, 0.001F).ramp(Yougan.HARA).glow(0.10F).bloom(0.30F).lit(0),
            kumo = FxStyle.sprite("smoke_billow").ramp(Yougan.KEMURI).glow(0).bloom(0).lit(0.2F).soft(1), kumoHi = FxStyle.sprite("smoke_billow").ramp(Yougan.HARA).glow(0.12F).bloom(0.35F).lit(0).soft(1), rai = FxStyle.strip().ramp(IKAZUTI).heat(1.5F).glow(0.85F).bloom(1).soft(0), halo = FxStyle.glow().ramp(Yougan.HINOKO).glow(0.9F).bloom(0.6F).soft(0), haiStyle = FxStyle.sprite("hai").ramp(Yougan.HAI).glow(0).bloom(0).lit(0.6F).soft(0);
        private FxStyle dirt;
        private Vec3 o, f, r, at, back, wind;
        private float s = 1, room = 60, yaw;
        private Yougan.Hori yama;
        /** 地形に沿わせた面、土のままの面、板の向き */
        private float[][][] faces;
        private float[][] turf;
        private NagareFx foot;
        private FxGround ground;
        private Sky sky;
        private int endAge = -1, flashAge = -99, flashSeed;
        private float flashAt = 0.2F;

        Yama(JutsuZone e) {
            super(e);
        }

        private void begin() {
            LivingEntity who = e.owner();
            at = e.position();
            s = e.fxScale();
            room = e.fxParam();
            o = who != null ? who.position() : at.subtract(R * s + 2, 0, 0);
            Vec3 h = at.subtract(o).multiply(1, 0, 1);
            f = h.lengthSqr() < 0.6 ? new Vec3(1, 0, 0) : h.normalize();
            r = new Vec3(-f.z, 0, f.x);
            back = f.scale(-1);
            yaw = (float) Math.toDegrees(Math.atan2(back.x, back.z));
            ground = FxGround.around(c.level, at, 24);
            dirt = FxStyle.block(soil(c, at), BlockPos.containing(at)).lit(1).glow(0).bloom(0).soft(0).solid(true);
            yama = Yougan.hori("kazan");
            shape();
            foot = new NagareFx(c, Daifunka.field(c.level, at, o, s), at.y, 120);
            wind = r.scale(0.80).add(back.scale(0.60)).normalize();
            stage(who);
        }

        /** 裾を実際の地面の起伏へ馴染ませ、土のままの面の貼り方を作る */
        private void shape() {
            faces = new float[yama.size()][3][];
            turf = new float[yama.size()][];
            float cs = Mth.cos(yaw * Mth.DEG_TO_RAD), sn = Mth.sin(yaw * Mth.DEG_TO_RAD);
            for (int i = 0; i < faces.length; i++) {
                for (int m = 0; m < 3; m++) {
                    float[] v = yama.faces[i][m];
                    if (v == null) continue;
                    v = v.clone();
                    for (int k = 0; k < v.length; k += 6) {
                        float q = Mth.sqrt(v[k] * v[k] + v[k + 2] * v[k + 2]), w = CoreCurve.smooth((q - 7) / 10);
                        if (w <= 0) continue;
                        double x = at.x + (v[k] * cs + v[k + 2] * sn) * s, z = at.z + (v[k + 2] * cs - v[k] * sn) * s;
                        v[k + 1] += (float) (Mth.clamp((ground.height(x, z) - at.y) / s, -7, 7) * w);
                    }
                    faces[i][m] = v;
                    if (m == 0) {
                        float[] u = v.clone();
                        for (int k = 0; k < u.length; k += 6) {
                            int a = k / 6 & 3;
                            u[k + 3] = a == 1 || a == 2 ? 1 : 0;
                            u[k + 4] = a >= 2 ? 1 : 0;
                        }
                        turf[i] = u;
                    }
                }
            }
        }

        private Vec3 summit() {
            return at.add(0, H * s * (float) Daifunka.grow(age), 0);
        }

        // -------------------------------------------------------- 舞台

        private void stage(LivingEntity who) {
            sky = Stage.sky(at, 190, AKAGANE, 1, -1, 5).glowAt(() -> o.add(f.scale(60)).add(0, 16, 0));
            if (c.mine()) Stage.quiet(ERUPT + 118);
            if (who == null) return;
            Bosom.keep(who, ERUPT + 120);
            CutList l = CutList.of(who, JutsuRank.S);
            Vec3 crown = at.add(0, H * s, 0);
            int lr = l.side(at, 40 * s, 3, 8, crown);
            Vec3 w = r.scale(lr);
            // 一: 掌の脇、地面すれすれ。目の前の野が膨れ上がる
            l.cut(17).from(l.me(1.35, 0.34, -0.2)).to(l.me(1.05, 0.30, 0.55)).look(() -> at.add(0, 2.5 * s, 0)).lookTo(() -> at.add(0, 4 * s, 0)).fov(0.10F, 0.20F).roll(-7, -2);
            // 二: 横の低みから。二度目のうねり
            l.cut(18).from(l.aim(at, lr * 25 * s, 1.0, 11 * s)).to(l.aim(at, lr * 27 * s, 1.6, 13 * s)).look(() -> at.add(0, 4 * s, 0)).lookTo(() -> at.add(0, 6.5 * s, 0)).fov(0.14F, 0.18F).roll(4, 0).free().wipe(Sakuga.Wipe.YABURE, 6, 0xC2481C);
            // 三: せり上がる頂に乗って、豆粒の術者を見下ろす
            l.cut(21).from(() -> summit().add(0, 2.6 * s, 0).add(back.scale(2.6 * s)).add(w.scale(1.2))).to(() -> summit().add(0, 7.5 * s, 0).add(f.scale(3.2 * s)).add(w.scale(2.4))).look(() -> o.lerp(at, 0.12).add(0, 1, 0)).lookTo(() -> o.lerp(at, 0.26).add(0, 1, 0)).fov(-0.14F, 0.04F).roll(6, -2).free().ease(CutList::linear);
            // 四: 無音。灰がひとひら、顔の前を落ちる
            l.cut(ERUPT - 2 - 56).from(l.me(0.55, 0.95, 1.95)).to(l.me(0.30, 1.52, 1.50)).look(l.me(0, 0.98, 0.1)).lookTo(l.me(0, 1.62, 0)).fov(-0.12F, -0.20F).ease(u -> CoreCurve.out((float) u));
            // 五: 真横からの引き。夕空の版画
            l.cut(30).from(l.aim(at, lr * 38 * s, 2.2 * s, 8 * s)).to(l.aim(at, lr * 47 * s, 3.0 * s, 13 * s)).look(CutList.at(at.add(0, 16 * s, 0).add(back.scale(3 * s)))).lookTo(CutList.at(at.add(0, 25 * s, 0).add(back.scale(9 * s)))).fov(0.14F, 0.26F).ease(CutList::linear).free();
            // 六: 火山弾が目の前を掠める
            Vec3 land = Daifunka.show(at, back, s), mid = Daifunka.arc(crown, land, 0.66), past = mid.add(w.scale(-1.4)).add(back.scale(1.6)).add(0, -1.0, 0);
            l.cut(27).from(CutList.at(past.add(back.scale(2.2)))).to(CutList.at(past)).look(() -> {
                double k = Mth.clamp((age - ERUPT - Daifunka.SHOW) / (double) Daifunka.FLY, 0, 1);
                return crown.lerp(Daifunka.arc(crown, land, Math.min(k, 0.60)), k > 0 ? 0.75 : 0).add(0, 2, 0);
            }).fov(0.12F, 0.20F).roll(-5, 3).free().wipe(Sakuga.Wipe.KIRI, 6, 0xFFB060);
            // 七: 谷を下って押し寄せる川の正面
            int g = lr > 0 == Math.sin(Daifunka.gully(0, 10)) * 1 > 0 ? 0 : 1;
            Vec3 low = Daifunka.gullyAt(at, back, g, 27, s), low2 = Daifunka.gullyAt(at, back, g, 32, s), bed = Daifunka.gullyAt(at, back, g, 13, s);
            l.cut(25).from(CutList.at(new Vec3(low.x, Math.max(low.y, ground.height(low.x, low.z)) + 1.5, low.z))).to(CutList.at(new Vec3(low2.x, Math.max(low2.y, ground.height(low2.x, low2.z)) + 2.6, low2.z))).look(CutList.at(bed.add(0, 5.5 * s, 0))).fov(0.16F, 0.20F).roll(3, 0).free().wipe(Sakuga.Wipe.HARAI, 6, 0x1A0C0A);
            // 八: 火の幕を背負う、小さな背中
            l.cut(28).from(l.me(-1.3, 0.75, -3.4)).to(l.me(-1.9, 1.0, -5.4)).look(() -> at.add(0, 11 * s, 0)).fov(0.20F, 0.26F).roll(-3, 0).wipe(Sakuga.Wipe.SUMI, 8, 0x140A0C);
            l.out(12);
            // 一人称: 膨れる野 → 育つ頂を仰ぐ → 空から落ちる灰 → 開く頂、押される → 飛んでくる弾 → 麓へ来る川 → 噴煙の旗
            l.gaze(0, 5, () -> at.add(0, 2, 0), 0.75F).gaze(HEAVE[1], 9, () -> at.add(0, 6 * s, 0), 0.75F, 2, 0).gaze(HEAVE[2], 10, () -> summit().subtract(0, 3 * s, 0), 0.80F, -2, 0.3F).gaze(QUIET + 1, 9, () -> o.add(f.scale(2)).add(0, 2.2, 0), 0.6F)
                .gaze(ERUPT - 1, 3, () -> at.add(0, (H + 4) * s, 0), 0.75F, -4, 1.5F).gaze(ERUPT + 32, 10, () -> Daifunka.arc(crown, land, Mth.clamp((age - ERUPT - Daifunka.SHOW) / (double) Daifunka.FLY, 0.05, 1)), 0.62F, 3, 0)
                .gaze(ERUPT + 66, 12, () -> Daifunka.gullyAt(at, back, 0, 19, s).add(0, 2, 0), 0.55F).gaze(ERUPT + 88, 14, () -> at.add(wind.scale(16 * s)).add(0, 26 * s, 0), 0.5F, -2, 0).gaze(ERUPT + 112, 16, null, 0);
            l.play();
        }

        // -------------------------------------------------------- 毎 tick

        @Override
        protected void update() {
            if (o == null) begin();
            if (e.ending() && endAge < 0) {
                endAge = age;
                sky.end();
            }
            // 早く終わった時は、その場から崩れへ
            int t = age;
            if (endAge >= 0 && endAge < FALL) return;
            for (int i = 0; i < 3; i++) if (t == HEAVE[i]) heave(i);
            if (t > 2 && t < ERUPT && t % 3 == 0) {
                // 盛り上がる斜面を、土と石が転がり落ちる
                float k = (float) Daifunka.grow(t), a = c.rand(0, 6.28F), q = c.rand(4, 15) * s;
                Vec3 p = at.add(Mth.cos(a) * q, Daifunka.cone(q / s) * k * s + 0.5, Mth.sin(a) * q), out = new Vec3(Mth.cos(a), 0.25, Mth.sin(a));
                Yougan.tuti(c, p, 0.6F, 0.24F, 2, 0.20F);
                c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(p).dir(out, 20).speed(0.10F, 0.24F).drag(0.9F).life(16, 26).size(0.7F, 1.5F).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(2);
            }
            if (t == QUIET - 1 && c.mine()) Stage.hush(ERUPT - QUIET - 2);
            if (t == ERUPT - 4 && c.mine()) Sakuga.hold(3, 0.04F);
            if (t == ERUPT) erupt();
            if (t > ERUPT && t < COOL) fume(t - ERUPT);
            if (t == COOL - 12) {
                sky.end();
                sky = Stage.sky(at, 190, HAIZORA, 30, -1, 40);
            }
            if (t >= COOL && t < FALL && t % 4 == 0) {
                // 冷えて鳴る。蒸気と、欠けて転がる殻
                float a = c.rand(0, 6.28F), q = c.rand(2, 14) * s;
                Vec3 p = at.add(Mth.cos(a) * q, Daifunka.cone(q / s) * s + 0.4, Mth.sin(a) * q);
                c.emit("smoke_steam").ramp(Yougan.YUGE).matte().at(p).speed(0.02F, 0.06F).upward(20).drag(0.97F).life(34, 54).size(1.1F, 2.4F).sizeCurve(Curve.of(0, 0.4F, 1, 1.5F)).alpha(0.55F, Curve.BELL).burst(1);
                Yougan.tuti(c, p, 0.4F, 0.14F, 1, 0.22F);
            }
            if (t == FALL) {
                FxScreen.shake(0.7F, 34, at, 90);
                for (int i = 0; i < 4; i++) {
                    int n = i;
                    c.after(4 + i * 8, () -> Yougan.doen(c, at, (6 + 5 * n) * s, 0.42F + 0.05F * n, 14 + 3 * n, Yougan.KEMURI));
                }
            }
            if (t >= FALL && t < FALL + 34 && t % 2 == 0) {
                float q = (t - FALL) / 34F * 16 * s, a = c.rand(0, 6.28F);
                Yougan.tuti(c, at.add(Mth.cos(a) * q, 1.5 + Daifunka.cone(q / s) * s * 0.3, Mth.sin(a) * q), 1.4F, 0.35F, 3, 0.30F);
            }
            // 灰。初めはひとひら、噴くほどに濃く、最後は雪になる
            LivingEntity who = e.owner();
            Vec3 me = who != null ? who.position() : o;
            if (t > ERUPT + 26 && t % 3 == 0) {
                Yougan.hai(c, me.add(f.scale(5)).add(0, 7, 0), 11, 4, t < FALL ? 2 : 3);
                Yougan.hai(c, at.add(0, (t < FALL ? 9 : 7) * s, 0), 20 * s, 5, 2);
            }
            Daifunka.flow(foot.f, at, back, s, t);
            foot.busy = t < COOL - 30 ? 1 : 0;
            foot.tick();
        }

        private void heave(int n) {
            FxScreen.shake(0.75F + 0.12F * n, 14, o, 70);
            if (c.mine()) FxScreen.speedLines(0.22F + 0.08F * n, 5, 0xE8B088);
            float wide = (12 + 4 * n) * s;
            Yougan.doen(c, at, wide, 0.34F + 0.08F * n, 18, c.dustRamp(at));
            for (int i = 0; i < 9; i++) {
                float a = i / 9F * 6.28F + n, q = (4 + 9 * hash(i * 7 + n)) * s;
                Yougan.tuti(c, at.add(Mth.cos(a) * q, Daifunka.cone(q / s) * Daifunka.LEVEL[n + 1] * s, Mth.sin(a) * q), 1.4F, 0.55F + 0.1F * n, 5, 0.34F);
            }
            // 裂け目から、千切れた熔岩がひと吹き
            if (n > 0) for (int i = 0; i < 5 + 3 * n; i++) {
                float a = i * 2.39996F + n, q = (3 + 9 * hash(i * 3 + n)) * s;
                Yougan.hinoko(c, at.add(Mth.cos(a) * q, Daifunka.cone(q / s) * Daifunka.LEVEL[n + 1] * s + 0.4, Mth.sin(a) * q), 0.5F, 0.42F, 5);
            }
            FxStyle ring = FxStyle.tile("wind", "noise").uvA(9, 1).uvB(5, 2).scrollA(0.012F, 0.02F).scrollB(-0.004F, 0.03F).warp(0.2F).ramp(c.dustRamp(at)).matte().edge(0, 0.45F).edgeSoft(0.25F).soft(0.4F);
            c.draw(20, (d, t, age) -> {
                float q = (13 + 5 * n + 20 * CoreCurve.out(t)) * s;
                d.groundRing(ring.erode(0.1F + 0.9F * t).alpha(1), at, q - 3.5F, q, 1.6F * (1 - t), ground);
            });
        }

        private void erupt() {
            Vec3 top = at.add(0, H * s, 0);
            LoopSound.follow(e, "yoton.daifunka.hasira", 2.4F, () -> e.isAlive() && !e.ending() && age < COOL - 24).fade(16, 44);
            sky.end();
            sky = Stage.sky(at, 200, HIBASHIRA, 3, -1, 10).glowAt(() -> top.add(0, 4, 0));
            if (c.mine()) {
                Stage.kage(HIRAKU, () -> top);
                c.after(6, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 9, 7, 0x160A10, 0xFFB45A));
            }
            Stage.bloom(c, () -> top, 170, 0xFF9A48, 0.8F, 1, 6, 22);
            Stage.shine(() -> top.add(0, 5, 0), 170, 0xFF8038, 0.70F, 1, 8, 16);
            Stage.shine(() -> top.add(0, 9, 0), 170, 0xFF7030, 0.22F, 10, COOL - ERUPT - 30, 26);
            FxScreen.shake(1.0F, 30, o, 140);
            FxScreen.flash(0xFFB468, 0.22F * FxScreen.near(at, 110), 6);
            for (int i = 0; i < 3; i++) {
                int n = i;
                c.after(2 + 5 * i, () -> Yougan.doen(c, at.add(0, Daifunka.cone(7 + 5 * n) * s, 0), (7 + 5 * n) * s, 0.55F, 16, Yougan.KEMURI));
            }
            // 斜面を駆け下りる衝撃
            FxStyle ring = FxStyle.tile("smoke", "noise").uvA(9, 1).uvB(6, 2).scrollA(0.01F, 0.03F).scrollB(-0.006F, 0.05F).warp(0.35F).calm(0.3F).ramp(Yougan.HARA).glow(0.10F).bloom(0.3F).lit(0).edge(0, 0.35F).edgeSoft(0.20F).soft(0.4F);
            c.draw(24, (d, t, age) -> {
                float q = (4 + 40 * CoreCurve.out(t)) * s;
                d.at(at).lathe(ring.heat(1.0F - 0.6F * t).erode(0.05F + 0.95F * t), 48, 3, (turn, v, m) -> {
                    float rr = q + (v - 0.5F) * 5 * s;
                    m.set(rr, (float) Daifunka.cone(rr / s) * s + 0.4F + Mth.sin(v * Mth.PI) * 3.6F * (1 - t) * s, 1, 1);
                });
            });
            Yougan.hinoko(c, top, 2 * s, 1.3F, 70);
        }

        /** 噴いている間: 火の粉・煙の塊・雷 */
        private void fume(int t) {
            Vec3 top = at.add(0, H * s, 0);
            if (t % 2 == 0) Yougan.hinoko(c, top.add(0, 1, 0), 1.8F * s, 0.9F + 0.35F * surge(t), 4);
            if (t % 26 == 13) FxScreen.shake(0.32F, 9, at, 70);
            if (t % 5 == 0) {
                // 斜面を転がり落ちる灼けた石
                float a = c.rand(0, 6.28F);
                Vec3 out = new Vec3(Mth.cos(a), 0, Mth.sin(a));
                c.emit("rock_pebble").ramp(Yougan.KARA).heat(Curve.of(0, 1.6F, 1, 0.6F)).glow(0.3F).bloom(0.4F).at(top.add(out.scale(3.4 * s))).dir(out.add(0, 0.5, 0), 20).speed(0.2F, 0.45F).gravity(0.045F).bounce(0.5F).life(40, 70).size(0.14F, 0.36F).playSpeed().randomStart().burst(2);
            }
            int gap = 13 + (int) (15 * hash(flashSeed * 7 + 3));
            if (age - flashAge > gap) {
                flashAge = age;
                flashSeed++;
                flashAt = 0.04F + 0.24F * hash(flashSeed * 5);
                Vec3 p = plume(flashAt, t);
                Stage.shine(() -> p, 120, 0xC8B0FF, 0.35F, 1, 2, 4);
                if (hash(flashSeed * 3) < 0.4F) FxScreen.flash(0xD8C8FF, 0.05F * FxScreen.near(at, 110), 3);
            }
        }

        // -------------------------------------------------------- 描く

        /** 噴く勢いの脈 0..1 */
        private static float surge(float t) {
            float start = CoreCurve.back(t / 9), end = 1 - CoreCurve.smooth((t - (COOL - ERUPT) + 34) / 34);
            return start * end * (0.80F + 0.16F * Mth.sin(t * 0.21F) + 0.10F * Mth.sin(t * 0.47F + 1));
        }

        private float reach(float t) {
            return CoreCurve.out(t / 78F);
        }

        /** 噴煙の芯。昇り切る前に風へ倒れ、横へ長く流れる */
        private Vec3 plume(float u, float t) {
            float x = 132 * (float) Math.pow(u, 1.55), y = 36 * (1 - (float) Math.exp(-6.2 * u)) + 8 * u + 1.4F * Mth.sin(u * 13 - t * 0.05F) * u;
            Vec3 side = new Vec3(-wind.z, 0, wind.x);
            return at.add(0, (H + 1.5) * s + y * s, 0).add(wind.scale(x * s)).add(side.scale(5 * s * Mth.sin(u * 5 + 0.6F) * u));
        }

        private float wide(float u) {
            return (2.9F + 15.5F * (float) Math.pow(u, 0.60)) * s;
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (o == null) return;
            float t = age - 1 + partial;
            if (t < 0) return;
            float cut = endAge >= 0 && endAge < FALL ? t - endAge + 1 : -1;
            float fall = cut >= 0 ? cut * 6 : t - FALL;
            yama(d, t, fall);
            if (cut >= 0) return;
            if (t > QUIET - 1 && t < ERUPT + 2) hitohira(d, t);
            if (t > ERUPT + Daifunka.KAWA - 1) {
                foot.gone = CoreCurve.smooth((t - FALL - 8) / 44F);
                foot.draw(d, partial);
                for (int i = 0; i < Daifunka.gullies(); i++) kawa(d, i, t);
            }
            if (t < ERUPT) return;
            float q = t - ERUPT, power = surge(q);
            if (power > 0.02F) hasira(d, q, power);
            funen(d, q);
        }

        private void yama(FxDraw d, float t, float fall) {
            if (fall > 58) return;
            float k = (float) Daifunka.grow(t), jolt = 0;
            for (int n = 0; n < 3; n++) if (t > HEAVE[n]) jolt = Math.max(jolt, Mth.sin(Math.min(1, (t - HEAVE[n]) / 2.5F) * Mth.HALF_PI) * (float) Math.exp(-(t - HEAVE[n]) / 9F) * (0.8F + 0.2F * n));
            float blast = t > ERUPT ? (float) Math.exp(-(t - ERUPT) / 14F) : 0, cold = CoreCurve.smooth((t - COOL + 30) / 50F), warm = CoreCurve.smooth((t - HEAVE[1]) / 40F);
            float rest = t < ERUPT ? 0.05F + 0.05F * warm : 0.10F * (1 - 0.7F * cold), quake = (jolt * 0.10F + blast * 0.14F + (t > ERUPT && t < COOL ? 0.025F : 0)) * s;
            Vec3 lit = at.add(back.scale(R * s)).add(0, 2, 0);
            // 殻の下の熔岩
            if (fall < 40) {
                float sink = fall > 0 ? fall * fall * 0.016F : 0;
                d.at(at).litFrom(lit).rotY(yaw).lathe(core.heat((0.9F + 0.9F * Math.max(jolt, blast) + 0.25F * warm) * (1 - 0.62F * cold)), 40, 9, (turn, v, m) -> {
                    float rr = 2.4F + (R - 4) * v * v * 0.4F + (R - 4) * v * 0.6F - 1.2F;
                    m.set(rr * s, (((float) Daifunka.cone(rr) - 1.35F) * k - 0.35F - sink) * s, 1, 1);
                });
            }
            for (int i = 0; i < yama.size(); i++) {
                float[] h = yama.heart[i];
                float q = Mth.sqrt(h[0] * h[0] + h[2] * h[2]), h1 = hash(i * 7 + 3), h2 = hash(i * 13 + 5), h3 = hash(i * 17 + 1);
                boolean plug = q < 2 && faces[i][2] == null, wall = faces[i][2] != null;
                if (wall && t < ERUPT) continue;
                float nx = q < 0.1F ? 0 : h[0] / q * 0.62F, nz = q < 0.1F ? 0 : h[2] / q * 0.62F, edge = CoreCurve.clamp((21.5F - q) / 5);
                float open = (rest + jolt * (0.35F + 0.75F * h1) + blast * (0.30F + 0.5F * h2)) * edge * (wall ? 0 : 1), tilt = (jolt * 13 + blast * 9) * (h2 - 0.5F) * edge, x = 0, y = 0, z = 0, spin = 0;
                if (plug && t > ERUPT) {
                    // 頂の栓: 吹き飛ぶ
                    float g = t - ERUPT;
                    if (g > 70) continue;
                    x = (h1 - 0.5F) * 0.9F * g;
                    z = (h2 - 0.5F) * 0.9F * g;
                    y = (1.35F + 0.35F * h3) * g - 0.030F * g * g;
                    spin = g * (9 + 9 * h3);
                }
                if (fall > 0) {
                    // 頂から順に、内へ傾いて呑まれていく
                    float g = Math.max(0, fall - q * 1.25F - 5 * h1);
                    y -= g * g * 0.022F + g * 0.05F;
                    x -= nx * g * 0.10F;
                    z -= nz * g * 0.10F;
                    spin += g * 1.5F * (h2 - 0.5F) * 2;
                    if (y + h[1] < -3.5F) continue;
                }
                float shake = quake * (hash((int) (t * 2) + i * 31) - 0.5F) * 2;
                float cy = h[1] * k;
                d.at(at).litFrom(lit).rotY(yaw).scale(s).move(h[0] + nx * open + x + shake, cy + open * 0.8F + y + shake, h[2] + nz * open + z).rotX(-tilt * nz * 2 + spin).rotZ(tilt * nx * 2 + spin * 0.6F).scale(1, Math.max(0.03F, k), 1).move(-h[0], -h[1], -h[2]);
                // 土の野が、裂けながら黒い岩へ変わる
                float bake = wall ? 1 : CoreCurve.clamp((t - HEAVE[1] - 1 - q * 0.35F - 5 * h3) / 4F), hot = (0.92F + 0.10F * Mth.sin(t * 0.10F + i) + 0.55F * Math.max(jolt * 0.6F, blast) + (plug ? 0.5F * warm : 0)) * (1 - 0.52F * cold);
                if (bake < 1 && turf[i] != null) d.mesh(dirt, turf[i]);
                if (bake >= 1 && faces[i][0] != null) d.mesh(top.heat(hot), faces[i][0]);
                if (faces[i][1] != null) d.mesh(side.heat((0.80F + 0.45F * Math.max(jolt, blast)) * (1 - 0.55F * cold)), faces[i][1]);
                if (wall) d.mesh(side.heat(1.5F * (1 - 0.6F * cold)), faces[i][2]);
            }
            if (t < COOL) {
                float glow = jolt * 0.7F + (t > ERUPT ? 1 : 0.15F * warm);
                d.light(at.add(0, (H * k + 3) * s, 0), 24 * s, Yougan.GLOW, 2.4F * glow);
            }
        }

        /** 無音のなか、顔の前を落ちる最初の灰 */
        private void hitohira(FxDraw d, float t) {
            float k = (t - QUIET + 1) / (ERUPT - QUIET + 1);
            Vec3 p = o.add(f.scale(0.72)).add(r.scale(0.10 + 0.10 * Math.sin(k * 7))).add(0, 2.35 - 1.05 * k, 0);
            d.at(p).faceCamera().rotZ(40 * Mth.sin(k * 7 + 1)).rotX(55 * Mth.sin(k * 9)).quad(haiStyle.heat(1.25F).frame(2), 0.085F, 0.085F);
            for (int i = 0; i < 5; i++) {
                float kk = k * 1.2F - 0.28F - 0.13F * i;
                if (kk < 0) continue;
                Vec3 q = o.add(f.scale(1.3 + 0.8 * i)).add(r.scale(0.8 * (i % 2 == 0 ? 1 : -1) * (0.5 + 0.35 * i) + 0.1 * Math.sin(kk * 8 + i))).add(0, 2.9 + 0.2 * i - 1.2 * kk, 0);
                d.at(q).faceCamera().rotZ(50 * Mth.sin(kk * 6 + i)).rotX(50 * Mth.sin(kk * 8 + i)).quad(haiStyle.frame(i + 3), 0.05F, 0.05F);
            }
        }

        /** 谷を下る川。黒い土手の間を、灼けた流れが走る */
        private void kawa(FxDraw d, int i, float t) {
            float a = t - Daifunka.kawa(i);
            if (a < 0 || t > FALL + 12) return;
            float head = CoreCurve.clamp(a / Daifunka.FOOT), cool = CoreCurve.smooth((t - COOL + 44) / 56F), sink = t > FALL ? CoreCurve.smooth((t - FALL) / 12F) : 0;
            float reach = (float) Math.pow(head, 0.85) * 1.06F;
            river.scrollA(0.028F, 0).scrollB(0.021F, 0.001F);
            float[] bed = yama.kawa;
            int o0 = i * 135;
            double base = Math.atan2(back.x, back.z);
            d.at(at).litFrom(at.add(back.scale(R * s)).add(0, 2, 0)).cloth(river.heat(1).erode(sink), 30, 6, (u, v, n) -> {
                float rr = 2.7F + 17.2F * u, w = v * 2 - 1, half = (1.05F + 0.085F * rr) * (1 + 0.20F * Mth.sin(u * 19 + i * 3)) * (0.55F + 0.45F * CoreCurve.clamp((reach - u) * 9));
                double an = Daifunka.gully(i, rr) + base;
                float across = w * half, fy = u * 26, fx = Mth.clamp(across / (1.05F + 0.085F * rr), -1, 1) * 2 + 2;
                int y0 = Math.min(25, (int) fy), x0 = Math.min(3, (int) fx);
                float ty = fy - y0, tx = fx - x0, h = Mth.lerp(ty, Mth.lerp(tx, bed[o0 + y0 * 5 + x0], bed[o0 + y0 * 5 + x0 + 1]), Mth.lerp(tx, bed[o0 + y0 * 5 + 5 + x0], bed[o0 + y0 * 5 + 6 + x0]));
                double px = Math.sin(an) * rr + Math.cos(an) * across, pz = Math.cos(an) * rr - Math.sin(an) * across;
                float lie = CoreCurve.smooth((rr - 7) / 10);
                float land = lie <= 0 ? 0 : (float) (Mth.clamp((ground.height(at.x + px * s, at.z + pz * s) - at.y) / s, -7, 7) * lie);
                n.set((float) px * s, (h + land + 0.34F + 0.46F * Mth.sqrt(Math.max(0, 1 - w * w)) + 0.05F * Mth.sin(u * 40 - t * 0.25F)) * s, (float) pz * s);
                float front = CoreCurve.clamp(1 - Math.abs(reach - u) * 7), bank = Mth.square(Math.abs(w));
                n.heat = (1.55F + 0.50F * front - 1.05F * bank * bank - 0.30F * u + 0.16F * Mth.sin(u * 9 - t * 0.16F + i)) * (1 - 0.70F * cool);
                n.erode = u > reach ? 1 : CoreCurve.clamp((u - reach + 0.05F) * 12);
                n.alpha = u > reach + 0.04F ? 0 : 1;
            });
            if (cool < 1 && i < 2) {
                Vec3 tip = Daifunka.gullyAt(at, back, i, 3 + 16 * Math.min(1, reach), s).add(0, 2.5, 0);
                d.light(tip, 9 * s, Yougan.GLOW, 1.7F * (1 - cool));
            }
        }

        /** 火の柱: 太い芯と、千切れて弧を描く紐、黒い塊 */
        private void hasira(FxDraw d, float t, float power) {
            Vec3 top = at.add(0, (H - 1.2) * s, 0);
            float high = 23 * power * s, lean = 0.14F;
            d.billboard(halo.heat(0.55F).alpha(0.55F * power), top.add(0, 4 * s, 0), 19 * s * power, 0);
            for (int k = 0; k < 2; k++) {
                float in = k == 0 ? 1 : 0.55F, tall = k == 0 ? high : high * 1.22F, burn = k == 0 ? 0.85F : 1.15F;
                d.at(top).cloth(hasira.heat(1).erode(0), 12, 16, (u, v, n) -> {
                    float a = v * Mth.TWO_PI, rough = 1 + 0.20F * Mth.sin(a * 3 + t * 0.4F - u * 6) + 0.14F * Mth.sin(a * 5 - t * 0.6F - u * 9), q = (2.7F - 0.75F * Mth.sin(Math.min(1, u * 1.5F) * Mth.PI) + 1.7F * u * u) * in * rough * s;
                    float bend = lean * u * u * tall;
                    n.set(Mth.sin(a) * q + (float) wind.x * bend, u * tall, Mth.cos(a) * q + (float) wind.z * bend);
                    n.heat = (1.75F - 0.95F * u) * burn;
                    n.erode = CoreCurve.clamp((u - 0.50F) * 1.9F + 0.16F * Mth.sin(a * 4 + t * 0.7F));
                });
            }
            FxPath p = new FxPath();
            for (int i = 0; i < 34; i++) {
                float h1 = hash(i * 7 + 1), h2 = hash(i * 11 + 5), h3 = hash(i * 17 + 9), span = 24 + 18 * h1, x = (t + i * 13.7F) / span;
                int turn = (int) x;
                float q = (x - turn) * span;
                // まだ噴いていない頃の輪は飛ばす
                if (t - q < 0) continue;
                float a = (hash(i * 5 + turn * 13) + i * 0.618F) * Mth.TWO_PI, vy = (0.95F + 0.75F * h2) * (0.7F + 0.3F * power), vr = 0.14F + 0.42F * h3 * h3 + 0.05F, g = 0.040F;
                float tail = Math.min(q, 5 + 5 * h1);
                p.clear();
                Vec3 tip = top;
                for (int k = 0; k <= 7; k++) {
                    float u = k / 7F, z = q - tail * (1 - u), rr = 0.9F + vr * z;
                    tip = top.add((Mth.sin(a) * rr + wind.x * 0.004 * z * z) * s, (1.0F + vy * z - g * z * z * 0.5F * 1.6F) * s, (Mth.cos(a) * rr + wind.z * 0.004 * z * z) * s);
                    p.add(tip.x, tip.y, tip.z, (0.16F + 0.42F * h3) * s * (0.30F + 1.0F * u), 1);
                }
                float age = q / span;
                d.ribbon(himo.heat(1.75F - 1.05F * age).scrollA(0, 0).erode(CoreCurve.smooth((age - 0.72F) / 0.28F)), p);
                if (i % 2 == 0) d.billboard(clot.frame((t * 0.5F + i * 3) % 24).heat(1.15F - 0.55F * age).erode(CoreCurve.smooth((age - 0.8F) / 0.2F)), tip, (0.34F + 0.55F * h3) * s, i * 47 + t * 6);
            }
            d.warpHeat(top.add(0, 6 * s, 0), 11 * s, 0.35F * power);
        }

        /** 噴煙の旗と、その中の雷 */
        private void funen(FxDraw d, float t) {
            float far = reach(t), thin = CoreCurve.smooth((t - (COOL - ERUPT) + 20) / 90F);
            if (thin >= 1) return;
            // 根元から順に途切れ、旗だけが流れ去る
            float root = thin * 0.8F;
            FxPath p = new FxPath(), q = new FxPath();
            for (int layer = 0; layer < 2; layer++) {
                if (far < 0.24F) break;
                p.clear();
                q.clear();
                for (int i = 0; i <= 22; i++) {
                    float from = Math.max(root, 0.20F), u = from + (far - from) * i / 22F, w = wide(u) * (layer == 0 ? 1.25F : 0.95F) * (0.55F + 0.45F * CoreCurve.clamp((far - u) * 8));
                    Vec3 c = plume(u, t).add(0, layer == 0 ? w * 0.30 : -w * 0.10, 0);
                    p.add(c.x, c.y, c.z, w, CoreCurve.smooth((u - 0.20F) / 0.16F));
                    u = root + (Math.min(far, 0.5F) - root) * i / 22F;
                    Vec3 b = plume(u, t).add(0, -wide(u) * 0.52, 0);
                    q.add(b.x, b.y, b.z, wide(u) * 0.62F, CoreCurve.clamp(1.15F - u * 2.6F));
                }
                d.ribbon(hata.heat(layer == 0 ? 0.50F : 0.70F).uvA(layer == 0 ? 1.5F : 2.1F, 1).erode(0.22F + 0.72F * thin), p);
            }
            float flash = t + ERUPT - flashAge;
            // 塊。芯に沿って湧き、膨らみながら風下へ運ばれる
            for (int i = 0; i < 96; i++) {
                float h1 = hash(i * 7 + 2), h2 = hash(i * 11 + 7), h3 = hash(i * 19 + 3), u = Mth.frac(i * 0.618034F + t * 0.0042F * (0.8F + 0.4F * h1));
                u = u * u * 0.45F + u * 0.55F;
                if (u > far || u < root) continue;
                float w = wide(u), a = h1 * Mth.TWO_PI, off = w * (0.12F + 0.72F * h2);
                Vec3 side = new Vec3(-wind.z, 0, wind.x), c = plume(u, t).add(side.scale(Mth.cos(a) * off)).add(0, Mth.sin(a) * off * 0.80, 0);
                boolean under = Mth.sin(a) < -0.15F && u < 0.42F;
                float near = CoreCurve.clamp(1 - Math.abs(u - flashAt) * 9) * CoreCurve.clamp(1 - flash / 4), size = w * (0.55F + 0.45F * h3) * CoreCurve.smooth((far - u) * 14);
                FxStyle st = under ? kumoHi.heat(0.92F - 1.2F * u + 0.6F * near) : kumo.heat(0.46F + 0.34F * h3 + 0.9F * near);
                d.billboard(st.frame(Mth.clamp(3 + u * 9 + h2 * 4, 0, 15)).erode(CoreCurve.clamp(0.10F + 0.75F * u * u + 0.8F * thin)), c, size, h1 * 360 + t * (h2 - 0.5F) * 0.5F);
            }
            d.ribbon(hara.heat(0.80F + 0.10F * Mth.sin(t * 0.13F)).erode(0.10F + 0.9F * thin), q);
            if (flash >= 0 && flash < 5 && thin < 0.4F && flashSeed > 0) {
                int seed = flashSeed * 37 + (int) (flash / 1.5F);
                Vec3 a = plume(flashAt, t).add(0, wide(flashAt) * 0.35, 0), b = plume(flashAt + 0.10F + 0.10F * hash(flashSeed), t).add(0, -wide(flashAt) * 0.4, 0);
                float k = flash < 3.2F ? 1 : 1 - (flash - 3.2F) / 1.8F;
                d.bolt(rai.alpha(1).erode(1 - k), a, b, 0.34F * s * k, 0.30F, 5, seed);
                if (flashSeed % 3 == 0) d.bolt(rai, plume(0.05F, t), at.add(0, H * s, 0).add(r.scale(2.4 * (hash(flashSeed * 9) - 0.5))), 0.26F * s * k, 0.34F, 3, seed + 5);
                d.light(a, 40, 0xC8B0FF, 2.2F * k);
            }
        }
    }
}
