package dev.kiso.ninkai.client.jutsu.suiton;

import static dev.kiso.ninkai.jutsu.pack.suiton.Umiwari.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 題: 二つに割れた海と、その底の一本道。朝の光が果てから差し、左右の壁の中を魚の群れと海亀が泳ぎ、鯨が壁から壁へ、頭の上を渡る。
 * 流れ: 空を引き裂く(4) → 光の筋が果てへ走る(2-14) → 海が裂け目から立って左右へ退く(8-40) → 底を歩く(38-90)。鯨が回廊を渡る(48-98) → 立ち止まる → 柏手。何もかもが止まる(101-110) → 果てから海が閉じて来る(110-122)。目の前で水が分かれる → 白い水の屏風 → 鯨の尾が沈み、海は雨になる → 鯛が一匹、落ちてきて跳ねる(168)
 * 見せ場: 回廊の一点透視。真ん中に小さな背中、両側に翡翠の壁、奥に光、上を渡る畝のある白い腹。一人称は同じ絵をその場で見上げる。
 */
final class UmiwariFx {
    /** 日の透る海: 底の紺青 → 翡翠 → 泡 */
    static final FxRamp UMI = FxRamp.stops(0F, 0x021726, 0.16F, 0x05384F, 0.34F, 0x0C6A7C, 0.52F, 0x2AA39F, 0.70F, 0x84D8C4, 0.86F, 0xE0F7E8, 1F, 0xFFFFFF);
    /** 壁の奥 */
    private static final FxRamp OKU = FxRamp.stops(0F, 0x010C18, 0.25F, 0x042C44, 0.50F, 0x0B6177, 0.72F, 0x2BA3A2, 0.90F, 0x9FE6D2, 1F, 0xEFFFF0);
    /** 砕けた水の白。影だけ翡翠 */
    private static final FxRamp SHIRO = FxRamp.stops(0F, 0x0F6474, 0.22F, 0x4FB3B4, 0.45F, 0xA9E2DA, 0.68F, 0xE6F8F0, 1F, 0xFFFFFF);
    private static final FxRamp HI = FxRamp.stops(0F, 0x4FBFAE, 0.35F, 0xA6EBCF, 0.65F, 0xF2FBD2, 1F, 0xFFFFF2);
    private static final FxRamp KUJIRA = FxRamp.stops(0F, 0x020A14, 0.16F, 0x06202F, 0.30F, 0x0E4356, 0.42F, 0x23758A, 0.52F, 0x6CB6B8, 0.62F, 0xC6E6DC, 0.74F, 0xF2FAEE, 1F, 0xFFFFFF);
    private static final FxRamp KAME = FxRamp.stops(0F, 0x07140F, 0.2F, 0x1F3A26, 0.4F, 0x5E6A30, 0.58F, 0xB0A25A, 0.78F, 0xE8DCA2, 1F, 0xFFFCE6);
    private static final FxRamp UO = FxRamp.stops(0F, 0x06222E, 0.25F, 0x1B5A68, 0.5F, 0x6FB4B4, 0.75F, 0xD8EFE4, 1F, 0xFFFFFF);
    /** 朝の海の空。果ての一点が金色に明るい */
    private static final SkyTone ASA = SkyTone.of(0x0A4562, 0x3E9CA4, 0xEBCF94).glow(0xFFE9B4, 0.55F).streak(0xFFF1CC, 0.16F).cloud(0.34F, 0x2F7888, 0xF6E2BC).land(0xA9DDD2, 0.46F, 0.16F).dim(0.14F).haze(0.12F);
    private static final Kage HIRAKU = Kage.of(0xE9F7E6, 0x03202E, 0x2FA7A0, 2).flip(1);

    private static final List<Umi> SEAS = new ArrayList<>();

    private UmiwariFx() {}

    static void register() {
        FxRegistry.register("suiton/umiwari/call", UmiwariFx::call);
        FxRegistry.register("suiton/umiwari/te", UmiwariFx::te);
        FxRegistry.registerEntity("suiton/umiwari/umi", (JutsuZone e) -> new Umi(e));
        // 海の底では、術者の足は自分では急がない。カットを抜ければすぐに自由になる
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, e -> {
            if (SEAS.isEmpty() || !(e.getEntity() instanceof LocalPlayer p) || !Stage.isQuiet()) return;
            for (Umi u : SEAS) {
                if (u.gone() || u.now() > CLOSE + 26 || !Suimen.mine(u.owner(), p)) continue;
                var in = e.getInput();
                in.forwardImpulse = in.leftImpulse = 0;
                in.jumping = false;
                boolean walk = u.now() >= WALK && u.now() < STOP;
                p.setDeltaMovement(walk ? u.f.x * PACE : 0, p.getDeltaMovement().y, walk ? u.f.z * PACE : 0);
                return;
            }
        });
    }

    // ------------------------------------------------------------ 舞台とカット

    private static Vec3 side(Vec3 f) {
        return new Vec3(f.z, 0, -f.x);
    }

    private static void call(FxContext c) {
        float high = c.param(0, HIGH);
        Vec3 at = c.pos, f = c.dir, s = side(f), end = at.add(f.scale(95)).add(0, 16, 0);
        boolean open = high > HIGH * 0.7F;
        if (open) {
            Stage.sky(at, 160, ASA, 10, 150, 44).glowAt(end);
            Stage.shine(() -> end, 150, 0xFFF0C8, 0.7F, 10, 140, 40);
        }
        // 手の間から空が裂ける: 縦に走る一本の光
        Vec3 hands = at.add(0, 1.35, 0).add(f.scale(0.55));
        FxStyle core = FxStyle.strip().ramp(HI).glow(1).bloom(0.5F).edge(0.3F, 0).soft(0), leaf = FxStyle.tile("umi_kabe").uvA(0.35F, 0.8F).scrollA(0, 0.05F).ramp(UMI).heat(1.3F).glow(0.10F).bloom(0.1F).lit(0).edge(0.30F, 0.12F).edgeSoft(0.25F).soft(0.05F);
        c.draw(2, 16, (d, t, age) -> {
            float gap = 2.4F * CoreCurve.out(age / 7F), tall = 2.6F * CoreCurve.out((age + 1) / 4F), er = CoreCurve.smooth((age - 6) / 9F);
            d.beam(core.alpha(1 - er).erode(er), hands.add(0, -tall * 0.5, 0), hands.add(0, tall * 0.9, 0), 0.16F * (1 - er) + 0.02F);
            // 引き裂かれた水の幕が、両の手に付いて開く
            for (int q = -1; q <= 1; q += 2) {
                int k = q;
                d.at(hands).face(f).cloth(leaf.erode(er), 8, 8, (u, v, o) -> {
                    float y = (v - 0.42F) * tall * 1.5F, w = 1 - 0.8F * Math.abs(v * 2 - 1);
                    o.set(k * gap * (0.35F + 0.65F * u) * (0.55F + 0.45F * w), y, 0.25F * Mth.sin(u * 4 + v * 5 - age * 0.5F));
                    o.heat = 0.55F + 0.55F * (1 - u);
                });
            }
        });
        c.after(3, () -> {
            Mizu.drops(c, 0.05F).at(hands).ring(0.1F, 0.05F).dir(s, 40).speed(0.2F, 0.5F).life(10, 18).streak(0.8F).burst(16);
            Mizu.drops(c, 0.05F).at(hands).ring(0.1F, 0.05F).dir(s.scale(-1), 40).speed(0.2F, 0.5F).life(10, 18).streak(0.8F).burst(16);
            c.draw(10, (d, t, age) -> d.warpRing(hands, 8, t, 0.2F, 1.4F * (1 - t)));
            FxScreen.shake(0.4F, 8, at, 30);
            if (c.mine() && open) Stage.kage(HIRAKU, () -> hands);
        });
        if (!(c.entity() instanceof LivingEntity e)) return;
        Bosom.keep(e, END + 10);
        if (!open) return;
        L l = (x, y, z) -> CutList.at(at.add(s.x * x + f.x * z, y, s.z * x + f.z * z));
        CutList cuts = CutList.of(e, JutsuRank.S);
        // 一: 正面の低い所。裂けた光が、手前へ走ってくる
        cuts.cut(16).from(l.p(1.7, 0.5, 5.6)).to(l.p(1.1, 0.35, 4.4)).look(l.p(0, 1.5, 0)).lookTo(l.p(0, 1.7, 0)).roll(-5, -1).fov(0.02F, 0.14F);
        // 二: 後ろの空。地が裂け、海が果てまで立ち上がっていく
        cuts.cut(25).from(l.p(6, 21, -5)).to(l.p(1.5, 32, -11)).look(l.p(0, 1, 13)).lookTo(l.p(0, 5, 20)).fov(0.16F, 0.08F).roll(5, 0).free().wipe(Sakuga.Wipe.HIKARI, 6, 0xF2FBD2);
        // 三: 決めの一枚。回廊の一点透視、真ん中を歩く背中
        cuts.cut(21).from(l.p(0.55, 1.0, -5.6)).to(l.p(0.15, 1.5, -4.6)).look(l.p(0, 6.2, 16)).lookTo(l.p(0, 6.9, 16)).fov(0.20F, 0.26F).ease(CutList::linear).free().wipe(Sakuga.Wipe.SUMI, 8, 0x0C6A7C);
        // 四: 底から仰ぐ。壁から壁へ、鯨が頭の上を渡る
        cuts.cut(22).from(l.p(-2.4, 0.45, -1.6)).to(l.p(-1.6, 0.35, -2.6)).look(l.p(0.6, 11, 8.5)).lookTo(l.p(-0.4, 12.5, 7)).fov(0.30F, 0.36F).roll(-7, 5).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 6, 0x2AA39F);
        // 五: 真横。壁いっぱいに泳ぐ海亀と魚を背に、歩みが止まる
        cuts.cut(11).from(cuts.me(3.1, 0.75, 0.2)).to(cuts.me(2.7, 0.85, 0.5)).look(cuts.me(-1.6, 2.2, 1.7)).fov(0.10F, 0.06F).ease(CutList::linear);
        // 六: 柏手。寄って、止まる
        cuts.cut(15).from(cuts.me(-0.7, 1.15, 3.1)).to(cuts.me(-0.25, 1.35, 2.1)).look(cuts.me(0, 1.45, 0)).roll(2, 0).fov(-0.04F, -0.10F);
        // 七: 果てから閉じて来る海を、肩越しに
        cuts.cut(18).from(cuts.me(1.0, 1.9, -3.4)).to(cuts.me(0.6, 1.6, -2.6)).look(l.p(0, 6.4, 26)).lookTo(l.p(0, 5.4, 16)).fov(0.18F, 0.36F).ease(CutList::in).wipe(Sakuga.Wipe.KIRI, 5, 0xF6FFF0);
        // 八: 引き。端から端まで走りきった白い屏風が崩れ、鯨の尾が沈む
        cuts.cut(30).from(l.p(-26, 21, 0)).to(l.p(-33, 25, -6)).look(l.p(0, 15, 15)).lookTo(l.p(0, 10, 16)).fov(0.16F, 0.08F).roll(-3, 0).free().wipe(Sakuga.Wipe.YABURE, 7, 0xE6F8F0);
        // 九: 雨の中の術者。鯛が落ちてくる
        cuts.cut(42).from(cuts.me(-2.9, 0.55, 6.6)).to(cuts.me(-2.4, 0.5, 5.9)).look(cuts.me(-0.5, 1.5, 1.2)).lookTo(cuts.me(-0.6, 1.0, 1.4)).fov(-0.02F, 0.0F).roll(1.5F, 0).wipe(Sakuga.Wipe.SUMI, 9, 0x84D8C4);
        cuts.gaze(4, 7, l.p(0, 1.2, 14), 0.5F, 0, -0.1F).gaze(14, 9, l.p(0, 13, 14), 0.55F, 0, 0.25F).gaze(34, 12, l.p(0, 6, 22), 0.6F).gaze(60, 12, () -> {
            Umi u = sea(at);
            return u == null ? end : u.whale;
        }, 0.62F, 4, 0).gaze(88, 8, l.p(0, 2.2, 24), 0.75F, 0, 0).gaze(CLOSE, 5, l.p(0, 6, 24), 0.8F, 0, -0.15F).gaze(CLOSE + 11, 5, l.p(0, 10, 14), 0.6F, 3, 0.9F).gaze(CLOSE + 28, 12, null, 0).gaze(TAI - 12, 8, () -> {
            Umi u = sea(at);
            return u == null ? end : u.fish(u.now());
        }, 0.7F, 0, 0).gaze(TAI + 28, 12, null, 0);
        cuts.out(12).play();
    }

    private interface L {
        CutList.Spot p(double x, double y, double z);
    }

    @Nullable
    private static Umi sea(Vec3 p) {
        SEAS.removeIf(Umi::gone);
        for (Umi u : SEAS) if (u.at.distanceToSqr(p) < 4) return u;
        return null;
    }

    // ------------------------------------------------------------ 波の手

    /** 壁から伸びて足をつかむ、爪のある波の腕 */
    private static void te(FxContext c) {
        Entity t = c.entity();
        if (t == null) return;
        Vec3 from = c.pos, in = c.dir;
        float seed = c.rand(0, 6.28F);
        FxStyle arm = Mizu.lines(2.2F, 1, -0.09F, 0.02F).ramp(UMI).heat(1.25F).lit(0.25F).edge(0.02F, 0), claw = Mizu.claws(3, 0.03F).ramp(SHIRO), cuff = Mizu.claws(4, -0.02F).ramp(SHIRO);
        c.draw(30, (d, tt, age) -> {
            if (t.isRemoved()) return;
            float reach = CoreCurve.back(age / 4.5F), er = CoreCurve.smooth((age - 20) / 10F);
            Vec3 foot = t.getPosition(d.partial()).add(0, 0.42, 0), d0 = foot.subtract(from);
            double len = d0.length();
            FxPath p = new FxPath();
            int n = 12;
            for (int i = 0; i <= n; i++) {
                float u = i / (float) n * Math.min(1, reach);
                double lift = Mth.sin(u * Mth.PI) * (1.0 + 0.25 * len) * (0.65 + 0.2 * Mth.sin(age * 0.35F + seed));
                Vec3 q = from.add(in.scale(-1.2 * (1 - u))).add(d0.scale(u)).add(0, lift + 0.10 * Mth.sin(u * 9 - age * 0.7F + seed), 0);
                float w = Mth.lerp(CoreCurve.out(u * 1.3F), 0.62F, 0.17F) * (1 + 0.14F * Mth.sin(u * 14 - age * 0.9F));
                p.add(q, w);
            }
            d.tube(arm.erode(er), p, 9);
            if (reach > 0.8F) {
                // 握る爪: 足を輪に囲み、先が内へ巻く
                float grip = CoreCurve.out((age - 3) / 4F);
                for (int k = 0; k < 2; k++) {
                    int kk = k;
                    d.at(foot.add(0, -0.30 + 0.26 * k, 0)).rotY(age * (k == 0 ? 3 : -4) + seed * 57).lathe((k == 0 ? claw : cuff).erode(er), 24, 5, (u, v, o) -> o.set(Mth.lerp(grip, 1.3F, 0.72F) + (0.42F * v - 0.72F * v * v), 0.62F * v * (kk == 0 ? 1 : -0.6F), 1, 1));
                }
            }
        });
        c.after(3, () -> Mizu.crown(c, t.position().add(0, 0.05, 0), Mizu.UP, 0.7F, 4, false));
        Mizu.drops(c, 0.05F).at(from).sphere(0.5F).dir(in, 40).speed(0.15F, 0.35F).burst(12);
        c.after(20, () -> {
            if (!t.isRemoved()) Mizu.drops(c, 0.05F).at(t.position().add(0, 0.6, 0)).sphere(0.5F).upward(60).speed(0.05F, 0.2F).burst(12);
        });
    }

    // ------------------------------------------------------------ 海の底の高さ

    /** 回廊に沿った座標で測った地面。葉と幹は数えない */
    private static final class Soko {
        private static final int STEP = 3, NX = 45, NZ = 38;
        private static final float X0 = -66, Z0 = -38;
        private final float[] y = new float[NX * NZ];

        Soko(Level level, Vec3 at, Vec3 s, Vec3 f) {
            var p = new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int j = 0; j < NZ; j++)
                for (int i = 0; i < NX; i++) {
                    double lx = X0 + i * STEP, lz = Z0 + j * STEP;
                    int x = Mth.floor(at.x + s.x * lx + f.x * lz), z = Mth.floor(at.z + s.z * lx + f.z * lz);
                    if (!level.hasChunk(x >> 4, z >> 4)) continue;
                    int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
                    // 屋根の下で放った時は、足元の高さから探す
                    if (top > at.y + 6 && Math.abs(lx) < 8) top = Mth.floor(at.y) + 4;
                    for (int n = 0; n < 24; n++) {
                        var b = level.getBlockState(p.set(x, top - 1, z));
                        if (!b.isAir() && !b.is(net.minecraft.tags.BlockTags.LEAVES) && !b.is(net.minecraft.tags.BlockTags.LOGS) && !b.canBeReplaced()) break;
                        top--;
                    }
                    y[j * NX + i] = Mth.clamp((float) (top - at.y), -9, 14);
                }
        }

        float at(float x, float z) {
            float a = Mth.clamp((x - X0) / STEP, 0, NX - 1.001F), b = Mth.clamp((z - Z0) / STEP, 0, NZ - 1.001F);
            int i = (int) a, j = (int) b;
            return Mth.lerp(b - j, Mth.lerp(a - i, y[j * NX + i], y[j * NX + i + 1]), Mth.lerp(a - i, y[(j + 1) * NX + i], y[(j + 1) * NX + i + 1]));
        }
    }

    // ------------------------------------------------------------ 海

    /** 底に沈んでいた物 */
    private record Mono(FxModel m, FxStyle s, float x, float z, float yaw, float lean, float size) {}

    private static final class Umi extends BodyFx<JutsuZone> {
        /** 裾の遠さ（沖へ下りきる所） */
        private static final float WIDE = 54, OVER = 20;
        private static final float Z0 = NEAR - OVER, Z1 = FAR + OVER;
        final Vec3 at, f, s;
        private final float high;
        private final Soko soko;
        private final FxStyle oku = FxStyle.tile("umi_kabe", "noise").uvA(4, 0.7F).scrollA(0.0006F, 0.002F).uvB(2, 1).scrollB(0.002F, 0).warp(0.25F).calm(0.72F).ramp(OKU).glow(0).bloom(0).lit(0.10F).edgeSoft(0).soft(0);
        private final FxStyle face = FxStyle.tile("umi_kabe").uvA(10, 1.5F).scrollA(0.0008F, 0.011F).calm(0.25F).ramp(UMI).glow(0).bloom(0).alpha(0.44F).lit(0.12F).edgeSoft(0).soft(0.25F);
        private final FxStyle suji = FxStyle.tile("umi_kabe").uvA(13, 1.1F).scrollA(-0.0006F, 0.019F).ramp(SHIRO).heat(1.2F).glow(0.10F).bloom(0.05F).lit(0.10F).edgeSoft(0.05F).soft(0.10F);
        private final FxStyle ami = FxStyle.tile("umi_ami", "noise").uvA(7, 2.2F).scrollA(0.0016F, 0.0030F).uvB(3, 1).scrollB(-0.002F, 0.003F).warp(0.16F).ramp(HI).glow(0.85F).bloom(0.10F).lit(0).edgeSoft(0.1F).soft(0.05F);
        private final FxStyle amiYuka = FxStyle.tile("umi_ami", "noise").uvA(1.5F, 8).scrollA(0.0030F, 0.0024F).uvB(1, 4).scrollB(-0.003F, 0.002F).warp(0.20F).ramp(HI).glow(0.75F).bloom(0.12F).lit(0).edgeSoft(0.1F).soft(0.0F);
        private final FxStyle top = FxStyle.tile("nami", "noise").uvA(6, 8).scrollA(-0.004F, 0.0015F).uvB(4, 6).scrollB(-0.003F, 0.002F).warp(0.22F).calm(0.42F).ramp(UMI).glow(0).bloom(0).alpha(0.985F).lit(0.35F).edgeSoft(0).soft(0.10F);
        private final FxStyle topFoam = FxStyle.tile("nami").uvA(6, 8).scrollA(-0.004F, 0.0015F).ramp(SHIRO).heat(1.3F).glow(0).bloom(0).lit(0.35F).edgeSoft(0).soft(0.03F);
        private final FxStyle tsume = Mizu.claws(36, 0.0012F).ramp(SHIRO), tsume2 = Mizu.claws(57, -0.0016F).ramp(SHIRO).heat(0.92F), kiwa = Mizu.claws(40, 0.0024F).ramp(SHIRO).lit(0.35F), suso = Mizu.claws(42, -0.002F).ramp(SHIRO).lit(0.4F);
        private final FxStyle hizashi = FxStyle.sprite("umi_hizashi").ramp(HI).glow(1).bloom(0.05F).lit(0).soft(0.6F);
        private final FxStyle uo = FxStyle.sprite("umi_uo").ramp(UO).glow(0.12F).bloom(0).lit(0.15F).edgeSoft(0).soft(0);
        private final FxStyle hashira = FxStyle.tile("umi_kabe", "foam").uvA(6, 0.9F).scrollA(0.001F, -0.075F).uvB(9, 2).scrollB(0.002F, -0.05F).warp(0.18F).calm(0.30F).ramp(SHIRO).glow(0.06F).bloom(0.05F).lit(0.12F).edgeSoft(0.08F).soft(0.3F);
        private final FxStyle hashiraTsume = Mizu.claws(22, 0.004F).ramp(SHIRO).glow(0.08F), hikari = FxStyle.strip().ramp(HI).glow(1).bloom(0.7F).edge(0.12F, 0).soft(0);
        private final FxStyle utsuwa = Mizu.body(4, 1.6F, 0.010F, -0.03F).ramp(UMI).alpha(0.5F).fresnel(0.75F, 0.45F), utsuwaFuchi = Mizu.claws(9, 0.010F).ramp(SHIRO);
        private final FxModel kujira = new FxModel("jutsu/umi_kujira").wind(0.25F).play("wataru"), kame = new FxModel("jutsu/umi_kame").play("oyogu"), kame2 = new FxModel("jutsu/umi_kame").play("oyogu"), tai = new FxModel("jutsu/umi_tai").play("haneru");
        private final FxStyle kujiraSkin = kujira.skin(KUJIRA).flow("umi_ami", 0.10F).uvB(1.4F, 1.4F).scrollB(0.004F, 0.003F).heat(1.62F).glow(0.14F).bloom(0.02F).lit(0.10F).soft(0), kameSkin = kame.skin(KAME).flow("umi_ami", 0.16F).uvB(1, 1).scrollB(0.005F, 0.004F).glow(0.12F).lit(0.15F).soft(0), taiSkin = tai.plain().lit(0.65F);
        private final List<Mono> mono = new ArrayList<>();
        private final float[][] school;
        private float a, w, me, wO;
        private boolean met;
        Vec3 whale;

        Umi(JutsuZone e) {
            super(e);
            at = e.position();
            float yaw = e.fxParam();
            f = new Vec3(Mth.sin(yaw), 0, Mth.cos(yaw));
            s = side(f);
            high = e.fxColor() / 100F;
            soko = new Soko(c.level, at, s, f);
            whale = p(20, 8, 40);
            Random r = new Random(e.seed());
            String[] kind = {"umi_sango_a", "umi_sango_b", "umi_sango_a", "umi_tsubo", "umi_sango_b", "umi_tourou", "umi_sango_a", "umi_sango_b", "umi_tsubo", "umi_sango_a", "umi_sango_b", "umi_sango_a"};
            for (int i = 0; i < kind.length; i++) {
                FxModel m = new FxModel("jutsu/" + kind[i]);
                boolean pot = kind[i].equals("umi_tsubo"), lamp = kind[i].equals("umi_tourou");
                int q = i % 2 == 0 ? 1 : -1;
                mono.add(new Mono(m, m.plain().lit(0.55F), q * (pot ? 2.9F : lamp ? 3.6F : 3.3F + r.nextFloat() * 0.8F), 3.4F + i * 2.9F + r.nextFloat() * 1.2F, r.nextFloat() * 360, pot ? 58 : lamp ? 13 : (r.nextFloat() - 0.5F) * 14, pot ? 1.0F : lamp ? 1.45F : 1.0F + r.nextFloat() * 0.7F));
            }
            // 群れ: 左右の壁に三つずつ。{側, 奥行き, 高さ, 前後の中心, 巡る半径z, 半径y, 速さ, 位相}
            school = new float[6][];
            for (int i = 0; i < 6; i++) school[i] = new float[]{i % 2 == 0 ? 1 : -1, 1.8F + 1.9F * (i / 2) + r.nextFloat(), 4.2F + 3.4F * ((i * 2 + 1) % 3) + r.nextFloat(), 5 + 7.5F * i * 0.8F, 7 + 4 * r.nextFloat(), 1.4F + 1.3F * r.nextFloat(), (0.030F + 0.016F * r.nextFloat()) * (i % 3 == 0 ? -1 : 1), r.nextFloat() * 6.28F};
            SEAS.removeIf(Umi::gone);
            SEAS.add(this);
            LoopSound.follow(e, "suiton.umiwari.loop", 1.9F, () -> !e.ending() && age < CLOSE - 7).fade(18, 5);
        }

        boolean gone() {
            return e.isRemoved();
        }

        int now() {
            return age;
        }

        @Nullable
        Entity owner() {
            return e.getOwner();
        }

        Vec3 p(double x, double y, double z) {
            return at.add(s.x * x + f.x * z, y, s.z * x + f.z * z);
        }

        private float lz(Vec3 q) {
            return (float) ((q.x - at.x) * f.x + (q.z - at.z) * f.z);
        }

        private float lx(Vec3 q) {
            return (float) ((q.x - at.x) * s.x + (q.z - at.z) * s.z);
        }

        // ---- 時間

        private void calc(float partial) {
            a = age + partial;
            w = still(a);
        }

        /** 柏手のあと、海の時は止まる */
        private static float still(float a) {
            return a < CLAP + 1 ? a : a < CLOSE ? CLAP + 1 : a - (CLOSE - CLAP - 1);
        }

        private float rise(float z) {
            float k = (a - riseAt(z)) / GROW;
            if (k <= 0) return 0;
            if (k >= 1) return 1;
            float q = k - 1;
            return 1 + 2.1F * q * q * q + 1.1F * q * q;
        }

        /** 閉じ具合 0..1 と、ぶつかってからの tick（負なら、まだ） */
        private float shut(float z) {
            return CoreCurve.clamp((a - shutAt(z, me)) / MEET);
        }

        private float since(float z) {
            return a - shutAt(z, me) - MEET;
        }

        private float ends(float z) {
            return CoreCurve.smooth((z - Z0) / (OVER + 5)) * CoreCurve.smooth((Z1 - z) / (OVER + 3));
        }

        /** 海が雨にほどける割合 */
        private float melt() {
            return CoreCurve.smooth((a - CLOSE - 26) / 26F);
        }

        /** 海面の高さ（at から） */
        private float tall(float z) {
            float q = since(z), sink = q <= 0 ? 0.10F * shut(z) : 0.10F + 0.20F * CoreCurve.out(q / 8F) + 0.60F * CoreCurve.smooth((q - 8) / 26F);
            float h = high * rise(z) * ends(z) * (1 - sink) * (1 + 0.045F * Mth.sin(z * 0.43F - w * 0.06F) + 0.03F * Mth.sin(z * 1.1F + w * 0.09F));
            return h + soko.at(0, z) * 0.7F * Math.min(1, h / 4);
        }

        /** 回廊に向いた面の、中心からの距離。v=0 底 → 1 縁 */
        private float in(float z, float v, int side) {
            float k = CoreCurve.out((a - riseAt(z)) / 18F), wob = 0.36F * Mth.sin(z * 0.52F + v * 2.6F - w * 0.075F + side) + 0.18F * Mth.sin(z * 1.27F + v * 5 + w * 0.06F - side * 2);
            float x = (HALF + wob) * (0.10F + 0.90F * k) - 1.0F * v * v * v + 0.35F * (1 - v) * (1 - v) * (1 - v);
            float q = shut(z);
            if (q > 0) {
                // 縁から先に覆いかぶさり、底が最後に合わさる
                float g = CoreCurve.clamp(q * 1.55F - 0.55F * (1 - v));
                x = Mth.lerp(g * g, x, -0.05F);
                // 術者の前では水が二つに分かれる
                float dz = z - me, y = v * Math.max(1, tall(z)), r = SPARE * SPARE - dz * dz;
                if (r > 0 && y < 5) x = Math.max(x, Mth.sqrt(r * Math.max(0, 1 - y * y / 25)));
            }
            return x;
        }

        // ---- 鯨

        private static final float[][] MICHI = {{26, 21, 7.0F, 52}, {42, 18, 8.6F, 38}, {54, 11.5F, 11.0F, 26}, {66, 4.5F, 13.2F, 15.5F}, {78, -3.5F, 13.8F, 5}, {90, -11.5F, 12.0F, -6}, {104, -19, 9.0F, -20}, {112, -23, 7.5F, -28}};

        private Vec3 way(float t) {
            int n = MICHI.length, i = 0;
            while (i < n - 2 && t > MICHI[i + 1][0]) i++;
            float[] p1 = MICHI[i], p2 = MICHI[i + 1], p0 = MICHI[Math.max(0, i - 1)], p3 = MICHI[Math.min(n - 1, i + 2)];
            float q = (t - p1[0]) / (p2[0] - p1[0]);
            float[] r = new float[3];
            for (int k = 0; k < 3; k++) {
                float m1 = (p2[k + 1] - p0[k + 1]) / Math.max(1, p2[0] - p0[0]) * (p2[0] - p1[0]), m2 = (p3[k + 1] - p1[k + 1]) / Math.max(1, p3[0] - p1[0]) * (p2[0] - p1[0]);
                float q2 = q * q, q3 = q2 * q;
                r[k] = (2 * q3 - 3 * q2 + 1) * p1[k + 1] + (q3 - 2 * q2 + q) * m1 + (-2 * q3 + 3 * q2) * p2[k + 1] + (q3 - q2) * m2;
            }
            return new Vec3(r[0], r[1] * high / HIGH, r[2]);
        }

        private float whaleSize() {
            return 6.3F * high / HIGH;
        }

        private void kujira(FxDraw d) {
            if (high < 9) return;
            float dive = a - CLOSE - 12;
            if (dive > 0) {
                // 幕切れ: 尾だけが海から立ち、反って、沈む
                if (dive > 46) return;
                float up = CoreCurve.out(dive / 12F), down = CoreCurve.in((dive - 16) / 26F), y = -15 + 9.0F * up - 22 * down;
                Vec3 q = p(-5, y, 25);
                Vec3 n = f.scale(0.18 + 0.35 * down).add(s.scale(0.12)).add(0, -1, 0).normalize();
                kujira.play("oyogu", 0.9F);
                kujira.draw(d.at(q).face(n), whaleSize(), kujiraSkin.erode(0).alpha(1));
                return;
            }
            float t = w;
            if (t < 26 || t > 111) return;
            Vec3 q = way(t), n = way(t + 0.8F).subtract(way(t - 0.8F)).normalize();
            whale = p(q.x, q.y, q.z);
            Vec3 dir = s.scale(n.x).add(f.scale(n.z)).add(0, n.y, 0);
            float roll = 13 * Mth.sin((t - 40) * 0.075F);
            if (a >= 46) kujira.play("wataru", a > CLAP && a < CLOSE ? 0 : 1);
            else kujira.play("oyogu");
            kujira.draw(d.at(whale).face(dir).rotZ(roll), whaleSize(), kujiraSkin.erode(CoreCurve.clamp(1 - (t - 26) / 8F) * 0.8F).alpha(1));
            d.light(whale.add(0, -6, 0), 14, 0x9FE6D2, 0.5F);
        }

        // ---- 生き物と底の物

        private void sakana(FxDraw d) {
            for (int i = 0; i < school.length; i++) {
                float[] g = school[i];
                int n = 13;
                for (int j = 0; j < n; j++) {
                    float h1 = hash(i * 31 + j), h2 = hash(i * 17 + j * 7 + 3), h3 = hash(i * 5 + j * 13 + 9);
                    float ph = g[7] + w * g[6] - (0.07F + 0.055F * j) * Math.signum(g[6]) + 0.05F * h1, z = g[3] + g[4] * Mth.cos(ph) + 1.1F * (h2 - 0.5F), y = g[2] + g[5] * Mth.sin(ph * 2) * 0.6F + g[5] * Mth.sin(ph) + 1.5F * (h3 - 0.5F);
                    float tall = tall(z);
                    if (y > tall - 1.4F || rise(z) < 0.5F || shut(z) > 0.6F) continue;
                    float dz = -g[4] * Mth.sin(ph) * Math.signum(g[6]), dy = (g[5] * Mth.cos(ph * 2) * 1.2F + g[5] * Mth.cos(ph)) * Math.signum(g[6]);
                    float x = g[0] * (HALF + g[1] + 1.6F * h1), len = 0.62F + 0.42F * h2, m = Mth.sqrt(dz * dz + dy * dy) + 1.0E-3F, uz = dz / m, uy = dy / m, beat = w * 0.9F + j * 1.7F;
                    d.at(at).face(f).cloth(uo, 5, 1, (u, v, o) -> {
                        // 頭が u=0。尾へ向かって左右に振れる
                        float l = (0.5F - u) * 2 * len, k = (0.5F - v) * len, sway = 0.22F * len * u * u * Mth.sin(beat - u * 3.2F);
                        o.set(x + sway, y + uy * l + uz * k * Math.signum(uz), z + uz * l - uy * k * Math.signum(uz));
                    });
                }
            }
            float k = CoreCurve.clamp((w - 40) / 62F), z = 26 - 25 * k, y = 4.9F + 1.4F * Mth.sin(k * 5), x = HALF + 2.6F;
            if (w > 38 && shut(z) < 0.5F) kame.draw(d.at(p(x, y, z)).face(f.scale(-1).add(0, 0.32 * Mth.cos(k * 5), 0)).rotZ(34), 1.35F, kameSkin);
            float z2 = 6 + 20 * k, y2 = 9.4F - 2.0F * Mth.sin(k * 4);
            if (w > 38 && shut(z2) < 0.5F) kame2.draw(d.at(p(-HALF - 3.4F, y2, z2)).face(f.add(0, -0.3 * Mth.cos(k * 4), 0)).rotZ(28), 1.0F, kameSkin);
        }

        private static float hash(int n) {
            int h = n * 374761393 + 668265263;
            h = (h ^ h >>> 13) * 1274126177;
            return ((h ^ h >>> 16) & 0xFFFF) / 65535F;
        }

        private void soko(FxDraw d) {
            for (Mono m : mono) {
                float k = (a - riseAt(m.z) - 7) / 9F;
                if (k <= 0) continue;
                float er = CoreCurve.smooth((a - CLOSE - 24) / 14F);
                if (er >= 1) continue;
                float g = CoreCurve.back(k);
                Vec3 q = p(m.x, soko.at(m.x, m.z) - 0.12F - 1.4F * (1 - Math.min(1, g)), m.z);
                m.m.draw(d.at(q).litFrom(q.add(0, 1.2, 0)).rotY(m.yaw).rotX(m.lean), m.size * (0.3F + 0.7F * g), m.s.erode(er));
            }
        }

        // ---- 光

        private void hikari(FxDraw d) {
            // 足元から果てへ走る裂け目の光
            float run = Math.min(FAR, (a - 2) * 5.2F), out = CoreCurve.smooth((a - 13) / 16F);
            if (a > 2 && out < 1) {
                FxPath p = new FxPath();
                for (int i = 0; i <= 26; i++) {
                    float z = run * i / 26F;
                    p.add(p(0.10F * Mth.sin(z * 0.9F), soko.at(0, z) + 0.12F, z), 0.16F + 0.30F * (i / 26F));
                }
                d.ribbon(hikari.alpha(1 - out).erode(0.7F * out), p);
                // 裂け目から漏れ立つ光の幕
                d.at(at).face(f).cloth(ami.alpha((1 - out) * 0.9F), 40, 3, (u, v, o) -> {
                    float z = run * u, q = Math.max(0, 1 - (run - z) / 22F);
                    o.set(0.2F * v * Mth.sin(z * 1.7F + a), soko.at(0, z) + (0.5F + 2.6F * q) * v, z);
                    o.alpha = (1 - v) * (0.35F + 0.65F * q);
                    o.heat = 1.2F - 0.4F * v;
                });
                d.light(p(0, 0.8, run), 9, 0xFFF6D0, 2.0F * (1 - out));
            }
            float show = CoreCurve.smooth((a - 22) / 20F) * (1 - CoreCurve.smooth((a - CLOSE + 2) / 8F));
            if (show <= 0.01F) return;
            // 底に揺れる光の網
            d.at(at).face(f).cloth(amiYuka, 10, 56, (u, v, o) -> {
                float x = (u * 2 - 1) * (HALF + 0.6F), z = NEAR + (FAR - NEAR) * v, k = rise(z);
                o.set(x, soko.at(x, z) + 0.07F, z);
                o.alpha = show * k * (0.30F + 0.34F * (0.5F + 0.5F * Mth.sin(z * 0.6F + w * 0.05F + x))) * (1 - shut(z)) * (1 - 0.75F * (float) Math.pow(Math.abs(u * 2 - 1), 4));
                o.heat = 0.85F;
            });
            // 上から差す日の筋
            for (int i = 0; i < 5; i++) {
                float z = 5 + i * 8.5F, sw = 1.2F * Mth.sin(w * 0.03F + i * 2), h = tall(z), wd = 5.2F + 1.2F * Mth.sin(i * 4);
                d.at(at).face(f).cloth(hizashi.alpha(show * (0.17F + 0.05F * Mth.sin(w * 0.07F + i * 3))), 2, 6, (u, v, o) -> o.set((u * 2 - 1) * wd * 0.8F + sw - 2.6F * v + 1.3F, h * (1.06F - 1.02F * v) + soko.at(0, z), z + (u * 2 - 1) * wd * 0.55F - 3.5F * v));
            }
        }

        // ---- 海

        private void kabe(FxDraw d, float er, boolean below) {
            for (int q = -1; q <= 1; q += 2) {
                int sd = q;
                // 奥: 深い水。上ほど日が透り、果てほど明るい
                d.at(at).face(f).cloth(oku.erode(er), 34, 11, (u, v, o) -> {
                    float z = Mth.lerp(u, Z0 + 1, Z1 - 1), h = tall(z);
                    float x = in(z, v, sd), deep = x + (13 + 2 * Mth.sin(z * 0.2F + sd)) * CoreCurve.out(rise(z)) * ends(z);
                    o.set(sd * deep, Math.min(soko.at(sd * deep, z), h * 0.2F) * (1 - v) + (h * 0.985F - 0.25F) * v, z);
                    float ray = 0.10F * Mth.sin(z * 0.8F - v * 2.2F + w * 0.03F) + 0.07F * Mth.sin(z * 1.9F - v * 3.1F - w * 0.02F);
                    o.alpha = 1 - 0.96F * CoreCurve.smooth((v - 0.52F) / 0.46F);
                    o.heat = 0.16F + 0.66F * v * v + ray * v + 0.26F * CoreCurve.smooth((z - 16) / 30F) * (0.4F + 0.6F * v);
                });
                // 面: 落ち続ける襞。向こうの魚が透ける
                d.at(at).face(f).cloth(face.erode(er), 70, 10, (u, v, o) -> {
                    float z = Mth.lerp(u, Z0, Z1), h = tall(z), x = in(z, v, sd);
                    o.set(sd * x, soko.at(sd * x, z) * (1 - v) + h * v, z);
                    float bulge = Mth.sin(z * 0.52F + v * 2.6F - w * 0.075F + sd);
                    o.heat = 0.62F + 0.42F * v * v - 0.14F * bulge + 0.24F * shut(z) + 0.22F * CoreCurve.smooth((z - 18) / 28F);
                    o.alpha = 0.80F + 0.65F * (float) Math.pow(Math.abs(v * 2 - 1), 3) + 0.5F * shut(z);
                });
                // 白い筋: 縁から落ち、途中で消える
                d.at(at).face(f).cloth(suji, 70, 8, (u, v, o) -> {
                    float z = Mth.lerp(u, Z0, Z1), h = tall(z), x = in(z, v, sd) - 0.05F;
                    o.set(sd * x, soko.at(sd * x, z) * (1 - v) + h * v, z);
                    float n = Mth.sin(z * 0.83F + 2 * Mth.sin(z * 0.31F + sd)) * Mth.sin(z * 0.27F - sd);
                    o.erode = Mth.clamp(0.90F - 0.34F * v * v - 0.16F * n - 0.40F * shut(z) - 0.22F * (1 - Math.min(1, rise(z))) - 0.16F * (float) Math.pow(1 - v, 6), 0.05F, 1) + er;
                });
                // 面を這う光の網
                if (a > 24 && a < CLOSE + 8) d.at(at).face(f).cloth(ami, 34, 6, (u, v, o) -> {
                    float z = Mth.lerp(u, NEAR, FAR), h = tall(z), x = in(z, v, sd) - 0.02F;
                    o.set(sd * x, h * v, z);
                    o.alpha = 0.26F * CoreCurve.smooth((a - 24) / 14F) * rise(z) * (1 - shut(z)) * CoreCurve.smooth(v / 0.3F) * CoreCurve.smooth((1.02F - v) / 0.3F) * (0.6F + 0.4F * Mth.sin(z * 0.35F + w * 0.04F + sd));
                    o.heat = 0.8F;
                });
                // 縁: 回廊へ垂れる大きな爪と、上に跳ねる細かな爪
                for (int k = 0; k < 2; k++) {
                    int n = k;
                    d.at(at).face(f).cloth((k == 0 ? tsume : tsume2).erode(Math.max(er, 0.02F)), 104, 4, (u, v, o) -> {
                        float z = Mth.lerp(u, Z0 + 2, Z1 - 2), h = tall(z), x = in(z, 1, sd), size = (n == 0 ? 2.1F : 1.15F) * Math.min(1, h / 6) * (0.80F + 0.30F * Mth.sin(z * 0.9F + n * 2 + sd) + 0.14F * Mth.sin(z * 2.3F - w * 0.1F)) * (1 + 0.9F * shut(z));
                        float out = n == 0 ? size * (0.78F * v - 0.34F * v * v) : size * 0.45F * v * v, up = n == 0 ? size * (0.42F * v - 1.30F * v * v) : size * (1.2F * v - 0.6F * v * v);
                        o.set(sd * (x + 0.35F - out), h - 0.12F + up, z);
                    });
                }
                // 根: 砂を噛む泡
                d.at(at).face(f).cloth(kiwa.erode(Math.max(er, 0.10F)), 90, 3, (u, v, o) -> {
                    float z = Mth.lerp(u, NEAR - 6, FAR + 10), x = in(z, 0, sd), size = (0.75F + 0.30F * Mth.sin(z * 1.1F + w * 0.12F + sd) + 1.3F * (1 - Math.min(1, rise(z)))) * Math.min(1, rise(z) * 4);
                    float px = x + 0.25F - size * (1.5F * v - 0.25F * v * v);
                    o.set(sd * px, soko.at(sd * px, z) + 0.06F + size * (0.85F * v - 0.95F * v * v), z);
                });
                if (below) continue;
                // 海原と、沖へ下りる背
                for (int k = 0; k < 2; k++) {
                    boolean white = k == 1;
                    d.at(at).face(f).cloth(white ? topFoam : top.erode(er), 12, 48, (v, u, o) -> {
                        float z = Mth.lerp(u, Z0, Z1), h = tall(z), r = WIDE * rise(z) * (0.45F + 0.55F * ends(z)) * (1 + 0.10F * Mth.sin(z * 0.33F + sd)) * (float) Math.pow(v, 1.25), x = in(z, 1, sd) + r, g = soko.at(sd * x, z), fall = CoreCurve.smooth((v - 0.62F) / 0.38F);
                        float swell = 0.42F * Mth.sin(x * 0.42F + z * 0.16F - w * 0.10F) + 0.28F * Mth.sin(z * 0.47F - x * 0.23F + w * 0.08F);
                        o.set(sd * x, Mth.lerp(fall, h + swell * Math.min(1, v * 6), Math.min(h, g + 0.08F)) + (white ? 0.05F : 0), z);
                        if (white) o.erode = Mth.clamp(0.86F - 0.24F * swell - 0.30F * (float) Math.exp(-v * 9) - 0.22F * fall * (0.6F + 0.4F * Mth.sin(z * 0.9F + v * 7 - w * 0.12F)), 0.2F, 1) + er;
                        else o.heat = 0.50F + 0.18F * swell + 0.24F * (1 - fall) - 0.10F * Mth.sin(v * 9 - w * 0.10F) * fall;
                    });
                }
                d.at(at).face(f).cloth(suso.erode(Math.max(er, 0.08F)), 90, 3, (u, v, o) -> {
                    float z = Mth.lerp(u, Z0, Z1), r = WIDE * rise(z) * (0.45F + 0.55F * ends(z)) * (1 + 0.10F * Mth.sin(z * 0.33F + sd)), x = in(z, 1, sd) + r - 1.2F + (2.6F + 0.8F * Mth.sin(z * 1.3F + w * 0.1F)) * v;
                    o.set(sd * x, soko.at(sd * x, z) + 0.10F + 1.0F * (v - v * v) * Math.min(1, rise(z) * 2), z);
                });
            }
        }

        /** 激突の屏風: 果てから手前へ、白い水が次々に噴き上がる */
        private void byoubu(FxDraw d) {
            if (a < CLOSE + MEET - 1 || a > CLOSE + 62) return;
            for (int q = 0; q < 3; q++) {
                int k = q;
                float lay = (q - 1) * 1.0F;
                d.at(at).face(f).cloth(hashira, 72, 9, (u, v, o) -> {
                    float z = Mth.lerp(u, me - 3, FAR + 1), t = since(z) - k * 0.7F;
                    float h = spout(z, t, k), fat = (0.7F + 3.0F * CoreCurve.out(t / 10F)) * (1 - 0.55F * v) + 0.6F * v * v * CoreCurve.smooth(t / 14F);
                    o.set(lay * fat + 0.35F * Mth.sin(z * 1.1F + v * 4 + k * 2 - a * 0.2F), soko.at(0, z) + h * v, z + 0.6F * Mth.sin(v * 5 + z + k));
                    o.heat = 0.72F + 0.34F * v - 0.16F * Mth.sin(z * 0.9F + k * 2) + (k == 1 ? 0.12F : -0.06F);
                    o.erode = t < 0 ? 1 : Mth.clamp(CoreCurve.smooth((t - 14) / 18F) + 0.36F * v * v * CoreCurve.smooth(t / 16F), 0, 1);
                });
                d.at(at).face(f).cloth(hashiraTsume, 110, 4, (u, v, o) -> {
                    float z = Mth.lerp(u, me - 3, FAR + 1), t = since(z) - k * 0.7F, h = spout(z, t, k), big = Math.min(4.2F, 0.6F + h * 0.17F), lean = (k - 1) * 0.8F + 0.3F * Mth.sin(z * 0.7F);
                    o.set(lay * 0.9F + 0.35F * Mth.sin(z * 1.1F + 4 + k * 2 - a * 0.2F) + lean * big * v * v, soko.at(0, z) + h * 0.94F + big * (1.1F * v - 0.55F * v * v * (1 + CoreCurve.smooth(t / 12F))), z + 0.6F * Mth.sin(5 + z + k));
                    o.erode = t < 0 ? 1 : CoreCurve.smooth((t - 12) / 14F);
                });
            }
        }

        private float spout(float z, float t, int k) {
            if (t <= 0) return 0.01F;
            float e1 = CoreCurve.smooth((z - me + 1) / 6F), peak = (31 + 5 * Mth.sin(z * 0.8F + k) + 3.5F * Mth.sin(z * 1.9F - k * 2)) * high / HIGH * (0.45F + 0.55F * e1) * (k == 1 ? 1 : 0.78F);
            return Math.max(0.01F, peak * CoreCurve.out((t + 0.6F) / 8F) * (1 - 0.86F * CoreCurve.in((t - 9) / 24F)));
        }

        /** 術者のまわりだけに残る、息のできる空 */
        private void utsuwa(FxDraw d, float er) {
            float t = a - shutAt(me + SPARE, me);
            if (!met || t < 0 || t > 40) return;
            float in = CoreCurve.back(t / 6F), out = CoreCurve.smooth((t - 18) / 16F);
            Vec3 q = p(0, soko.at(0, me), me);
            d.at(q).face(f).dome(utsuwa.erode(Math.max(er, out)), SPARE * (0.8F + 0.2F * in), 5.0F * in);
            for (int k = 0; k < 2; k++) {
                int n = k;
                d.at(q).rotY(a * (k == 0 ? 2 : -3)).lathe(utsuwaFuchi.erode(Math.max(0.05F, out)), 40, 4, (u, v, o) -> o.set(SPARE + (n == 0 ? 1.9F : 1.1F) * v, 0.05F + (n == 0 ? 1.7F : 2.6F) * (v - 0.75F * v * v) * in, 1, 1));
            }
        }

        // ---- 鯛

        Vec3 fish(float t) {
            float x = -1.4F, z = me + 3.2F, g = soko.at(x, z);
            if (t < TAI) {
                float k = (TAI - t) / 15F;
                return p(x + 0.5F * k, g + 0.25F + 17 * k * k, z + 0.6F * k);
            }
            for (int i = 0; i < 3; i++) {
                if (t >= TAI + HOP[i + 1]) continue;
                float q = (t - TAI - HOP[i]) / (HOP[i + 1] - HOP[i]);
                return p(x - 0.45F * (i + q), g + 0.22F + (1.5F - 0.5F * i) * 4 * q * (1 - q), z + 0.25F * (i + q));
            }
            float k = Math.min(1, (t - TAI - HOP[3]) / 6F);
            return p(x - 1.35F - 0.3F * k, g + 0.22F - 0.9F * k * k, z + 0.75F);
        }

        private void tai(FxDraw d) {
            if (a < TAI - 15 || a > TAI + HOP[3] + 6) return;
            Vec3 q = fish(a);
            float spin = a < TAI ? (a - TAI) * 23 : 90;
            tai.play("haneru", 1);
            tai.draw(d.at(q).litFrom(q.add(0, 0.8, 0)).face(s.scale(-1).add(f.scale(0.25))).rotX(a < TAI ? spin : 14 * Mth.sin(a * 0.9F)).rotZ(a < TAI ? spin * 0.4F : 78), 0.95F, taiSkin);
        }

        // ---- 毎tick

        @Override
        protected void update() {
            calc(1);
            if (e.getOwner() instanceof LivingEntity who && who.isAlive()) {
                if (age < CLOSE) {
                    float z = lz(who.position());
                    met = Math.abs(lx(who.position())) < HALF + 2 && z > NEAR && z < FAR - 8;
                    me = met ? z : 0;
                }
            }
            if (e.ending()) return;
            boolean busy = age >= RISE && age < 40;
            if (busy) {
                // 立ち上がる先の飛沫
                float z = Math.min(FAR, (age - RISE) * RUN);
                for (int q = -1; q <= 1; q += 2) {
                    Mizu.drops(c, 0.09F).ramp(SHIRO).at(p(q * 1.6, soko.at(0, z) + 1, z)).box(1.2F, 1.2F, 3).dir(s.scale(q * 0.6).add(0, 1, 0), 22).speed(0.5F, 1.1F).life(18, 30).streak(0.5F).burst(7);
                    float back = c.rand(-6, 10), h = tall(z - back);
                    if (h > 3) Mizu.drops(c, 0.10F).ramp(SHIRO).at(p(q * HALF, h, z - back)).sphere(1.2F).dir(s.scale(-q).add(0, 0.8, 0), 40).speed(0.15F, 0.4F).life(20, 34).burst(4);
                }
                if (age % 2 == 0) Mizu.haze(c, 2.4F).at(p(0, soko.at(0, z) + 1.4, z)).sphere(1.6F).upward(50).speed(0.1F, 0.35F).burst(3);
                if (age % 3 == 0) c.debris(p(0, soko.at(0, z) + 0.4, z), new Vec3(0, 1, 0), 0.8F, 0.5F, 5, 0.32F);
                if (age % 4 == 0) FxScreen.shake(0.45F, 8, p(0, 0, 10), 44);
            }
            if (age >= 34 && age < CLAP) {
                // 縁からこぼれる雫と、底にたゆたう光の塵
                int q = age % 2 == 0 ? 1 : -1;
                float z = c.rand(-4, 30);
                Mizu.drops(c, 0.045F).ramp(SHIRO).at(p(q * (HALF - 1.2F), tall(z) - 0.8, z)).box(0.3F, 0.2F, 3).dir(s.scale(-q), 30).speed(0.02F, 0.08F).life(26, 40).burst(3);
                if (age % 3 == 0) c.emit(FxStyle.glow()).ramp(HI).glow(0.8F).at(p(c.rand(-3.5F, 3.5F), c.rand(0.6F, 6), c.rand(1, 22))).speed(0.005F, 0.02F).turbulence(0.004F, 0.4F).life(40, 60).size(0.03F, 0.07F).alpha(0.7F, Curve.BELL).burst(2);
                // 鯨の腹から落ちる水
                if (age > 54 && age < 92) {
                    Vec3 b = kujira.at("hara");
                    if (b != null && Math.abs(lx(b)) < HALF + 4) Mizu.drops(c, 0.055F).ramp(SHIRO).at(b).box(3.2F, 0.6F, 5).dir(new Vec3(0, -1, 0), 20).speed(0.02F, 0.12F).life(20, 32).streak(0.5F).burst(9);
                    Vec3 fin = kujira.at(age % 2 == 0 ? "hire_r" : "hire_l");
                    if (fin != null) Mizu.drops(c, 0.055F).ramp(SHIRO).at(fin).sphere(1.4F).upward(80).speed(0.06F, 0.22F).life(16, 28).burst(5);
                }
            }
            if (age == CLAP) {
                Entity who = e.getOwner();
                Vec3 h = (who == null ? p(0, 0, me) : who.position()).add(0, 1.4, 0).add(f.scale(0.4));
                c.draw(16, (d, t, y) -> {
                    d.warpRing(h, 16, t, 0.12F, 1.6F * (1 - t));
                    d.at(h).faceCamera().quad(FxStyle.ring(0.2F + 0.75F * CoreCurve.out(t), 0.02F + 0.05F * (1 - t)).ramp(HI).glow(0.9F).bloom(0.3F).erode(0.9F * t).soft(0), 7, 7);
                });
                Mizu.ripple(c, p(0, soko.at(0, me) + 0.06, me), 6, 0, 16);
                Mizu.ripple(c, p(0, soko.at(0, me) + 0.06, me), 10, 2, 20);
                FxScreen.shake(0.25F, 5, h, 20);
                if (c.mine()) Stage.hush(8);
            }
            if (age == CLOSE) FxScreen.shake(0.7F, 14, p(0, 0, 14), 60);
            if (age == CLOSE + 9 && c.mine()) Sakuga.hold(3, 0.05F);
            if (age == CLOSE + 13 && c.mine()) Sakuga.look(Sakuga.Look.HANGA, 1, 4, 3, 0x05384F, 0xF2FBE6);
            if (age >= CLOSE + MEET - 1 && age < CLOSE + 24) {
                float z = Math.max(me, FAR - (age - CLOSE - MEET + 1) * SHUT);
                for (int i = 0; i < 2; i++) {
                    float zz = z + c.rand(0, 5);
                    Mizu.drops(c, 0.20F).ramp(SHIRO).at(p(0, soko.at(0, zz) + 2, zz)).box(1.4F, 2, 2).upward(20).speed(0.9F, 1.9F).life(22, 38).streak(0.45F).burst(11);
                }
                Mizu.haze(c, 3.4F).ramp(SHIRO).at(p(0, soko.at(0, z) + 2.5, z)).box(2.4F, 1.5F, 2).upward(50).speed(0.2F, 0.6F).lift(0.1F).burst(4);
                if (age % 3 == 0) FxScreen.shake(1.0F, 10, p(0, 0, z), 60);
            }
            if (age == CLOSE + 12 && met) {
                // 目の前で分かれた水が、両脇を抜ける
                for (int q = -1; q <= 1; q += 2) Mizu.drops(c, 0.12F).ramp(SHIRO).at(p(q * SPARE, 1.6, me + 2)).box(0.6F, 1.6F, 1).dir(s.scale(q * 0.5).subtract(f), 24).speed(0.6F, 1.3F).life(12, 20).streak(0.8F).burst(26);
                FxScreen.shake(1.3F, 16, p(0, 0, me), 40);
            }
            if (age >= CLOSE + 24 && age < END - 18) {
                // 海は雨になる
                float k = 1 - CoreCurve.smooth((age - 170) / 26F);
                int n = Math.round(9 * k);
                if (n > 0) {
                    c.emit(FxStyle.spark()).ramp(SHIRO).glow(0.12F).lit(0.25F).at(p(0, 17, 12)).box(20, 1.5F, 20).dir(new Vec3(-0.06, -1, 0.03), 3).speed(0.75F, 1.05F).gravity(0.02F).drag(1).life(18, 24).size(0.03F, 0.06F).streak(1.1F).dieOnHit().burst(n);
                    Vec3 o = p(0, 9, me + 2);
                    c.emit(FxStyle.spark()).ramp(SHIRO).glow(0.12F).lit(0.25F).at(o).box(6, 1, 6).dir(new Vec3(-0.06, -1, 0.03), 3).speed(0.7F, 0.95F).gravity(0.02F).drag(1).life(12, 16).size(0.022F, 0.045F).streak(1.1F).dieOnHit().burst(Math.max(1, n / 2));
                    float x = c.rand(-6, 6), z = me + c.rand(-3, 9);
                    c.emit("water_ripple").ramp(Mizu.SHIZUKU).glow(0.04F).lit(0.5F).at(p(x, soko.at(x, z) + 0.09, z)).flat().speed(0, 0).life(14, 20).size(0.18F, 0.42F).alpha(0.8F, Curve.of(0, 1, 0.6F, 0.8F, 1, 0)).burst(1);
                }
            }
            if (age == CLOSE + 20) for (int i = 0; i < 5; i++) Mizu.wet(c, p(0, soko.at(0, i * 8.5F + 2) + 0.05, i * 8.5F + 2), Mizu.UP, 5.5F, 420);
            for (int i = 0; i < 4; i++) if (age == TAI + HOP[i]) {
                Vec3 q = fish(age);
                Mizu.crown(c, new Vec3(q.x, at.y + soko.at(-1.4F, me + 3.2F) + 0.05, q.z), Mizu.UP, i == 0 ? 0.85F : i == 3 ? 0.7F : 0.4F, 4, false);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            calc(partial);
            float er = Math.max(melt(), CoreCurve.smooth(e.fade(partial)));
            hikari(d);
            soko(d);
            tai(d);
            if (a < RISE) return;
            if (er < 0.99F) {
                Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(at);
                double x = eye.x * s.x + eye.z * s.z, z = eye.x * f.x + eye.z * f.z;
                // 回廊の底から見ている間、壁の向こうの海原は見えない
                boolean below = Math.abs(x) < HALF && z > NEAR && z < FAR && eye.y < tall((float) z) - 2;
                sakana(d);
                kabe(d, er, below);
                utsuwa(d, er);
            }
            kujira(d);
            byoubu(d);
        }
    }
}
