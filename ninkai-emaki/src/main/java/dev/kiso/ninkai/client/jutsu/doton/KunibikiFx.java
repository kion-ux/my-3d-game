package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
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
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.doton.Kunibiki;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 国来、国来。夜明けの霧の海の向こうから、灯台と松と藁屋を載せた岬が、太い綱一本で手繰り寄せられてくる。
 * 流れ: 頭上で綱が唸って回る(0〜9) → 綱の先が霧の海を越えて飛び、沖の岩に掛かる(26) → 一引きごとに岬の影が大きくなり、鴎が立ち、すやり霞が左右へ分かれる(30〜) → 背負って引き落とす → 舳先が敵の列に乗り上げ(＋16)、大地がめくれ、崖が崩れる → 大杭に綱を結ぶ(＋45〜72) → 岬は霧に還り、海が引く(＋84〜)。
 * 見せ場: 綱の先を追って海を渡るカット、膝をついて綱を担ぐ術者の背に聳える岬、舳先が乗り上げる瞬間。
 */
final class KunibikiFx {
    private static final int HOOK = Kunibiki.HOOK, HIT = Kunibiki.HIT, STOP = Kunibiki.STOP, KUI = Kunibiki.KUI, TIED = Kunibiki.TIED, LEAVE = Kunibiki.LEAVE;
    private static final int THROW = 10, TAP = 9;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 綱を掛ける岩の角と、灯台の火（模型の座標） */
    private static final float[] TSUNO = {-0.1F, 7.05F, 8.3F}, TOUMYOU = {0.895F, 10.2F, -1.1F};

    /** 夜明け前。天は深い青緑、地平は真珠の霧、日の出の側だけ薄紅 */
    private static final SkyTone AKE = SkyTone.of(0x0D2A33, 0x4E7C80, 0xE9D9C0).cloud(0.42F, 0x2C5058, 0xF3E3CC).swirl(0.04F).glow(0xFF9E6A, 0.55F).land(0xC4D2C6, 0.50F, 0.12F).dim(0.20F).haze(0.30F);
    /** 乗り上げた後: 土煙で黄ばむ */
    private static final SkyTone TUTI = SkyTone.of(0x25393A, 0x7C8570, 0xE6C79A).cloud(0.60F, 0x4A5146, 0xE8D2A8).swirl(0.05F).glow(0xFFB070, 0.45F).land(0xD0C09A, 0.50F, 0.16F).dim(0.22F).haze(0.42F);
    private static final Kage NORI = Kage.of(0xF1E4CB, 0x0B2229, 0xD8542E, 2).then(0x0B2229, 0xF1E4CB, 0xE2A858, 1);
    private static final FxRamp UMI = FxRamp.stops(0F, 0x07181D, 0.25F, 0x0E2C33, 0.5F, 0x1C4A50, 0.72F, 0x4C8482, 0.88F, 0xA7C9BC, 1F, 0xF4F0DE);
    private static final FxRamp KASUMI = FxRamp.stops(0F, 0x4B6E74, 0.3F, 0x88A8A6, 0.55F, 0xC6D3C8, 0.8F, 0xEFE9D8, 1F, 0xFFFAEC);
    private static final FxRamp AWA = FxRamp.stops(0F, 0x3E6E72, 0.35F, 0x9CC0B8, 0.65F, 0xE4E8DA, 1F, 0xFFFDF4);
    private static final FxRamp WARA = FxRamp.stops(0F, 0x24140A, 0.25F, 0x5E3E1C, 0.5F, 0xA87B3A, 0.75F, 0xDDB970, 1F, 0xF8E9BC);
    private static final FxRamp KAMOME = FxRamp.stops(0F, 0x3C4A50, 0.4F, 0xA9B7B4, 0.7F, 0xF0EEE2, 1F, 0xFFFFFF);

    private KunibikiFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/kunibiki/misaki", (JutsuZone e) -> new Misaki(e));
        FxRegistry.register("doton/kunibiki/ochiru", c -> {
            // 崖から剥がれた岩
            Iwakumi rock = Iwakumi.of("hen_" + (1 + c.random.nextInt(3)));
            FxStyle[] skin = cliff(c.pos);
            FxRamp dust = RockMesh.dust(c, c.pos.add(0, 0.2, 0));
            float z = (0.9F + 0.6F * c.random.nextFloat()) * c.scale, r = c.rand(0, 360);
            Vec3 from = c.pos.add(c.dir.scale(4.5)).add(c.rand(-1.5F, 1.5F), 8.5 * c.scale, c.rand(-1.5F, 1.5F));
            c.draw(24, (d, t, a) -> {
                float k = Math.min(1, a / 7F), hop = a > 7 ? Mth.sin(Math.min(1, (a - 7) / 6F) * Mth.PI) * 0.7F : 0;
                Vec3 p = a < 7 ? new Vec3(Mth.lerp(k, from.x, c.pos.x), Mth.lerp(k * k, from.y, c.pos.y + 0.3), Mth.lerp(k, from.z, c.pos.z)) : c.pos.add(c.dir.scale(-0.12 * Math.min(6, a - 7))).add(0, 0.25 + hop, 0);
                d.at(p).litFrom(p.add(0, 1.5, 0)).face(c.dir).rotY(r).rotX(-a * (a < 7 ? 31 : 9) - (a < 7 ? 0 : 154)).scale(z * (1 - CoreCurve.in((a - 15) / 9F)));
                rock.draw(d, skin, 0, true);
            });
            c.after(7, () -> {
                c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(c.pos.add(0, 0.2, 0)).ring(0.5F, 0.3F).outward().speed(0.10F, 0.24F).drag(0.86F).life(10, 18).size(0.5F, 0.9F).burst(6);
                FxDebris.burst(c.level, Blocks.STONE.defaultBlockState(), c.pos.add(0, 0.3, 0), UP, 0.9F, 0.4F, 5, 0.35F, c.random);
                FxScreen.shake(0.25F, 6, c.pos, 14);
            });
        });
    }

    private static float hash(int i) {
        return RockMesh.hash(i);
    }

    /** 岬の肌。潮に洗われた岩、藁屋、灯台 */
    private static FxStyle[] cliff(Vec3 at) {
        FxStyle[] s = new FxStyle[10];
        BlockState[] b = new BlockState[10];
        b[Iwakumi.IWA] = b[Iwakumi.KUTI] = Blocks.STONE.defaultBlockState();
        b[Iwakumi.KUSA] = b[Iwakumi.HA] = Blocks.MOSS_BLOCK.defaultBlockState();
        b[Iwakumi.TUTI] = Blocks.COARSE_DIRT.defaultBlockState();
        b[Iwakumi.MIKI] = Blocks.SPRUCE_LOG.defaultBlockState();
        b[Iwakumi.SHU] = Blocks.PACKED_MUD.defaultBlockState();
        b[Iwakumi.KURO] = Blocks.DEEPSLATE_TILES.defaultBlockState();
        b[Iwakumi.NAWA] = Blocks.HAY_BLOCK.defaultBlockState();
        b[Iwakumi.KAMI] = Blocks.WHITE_WOOL.defaultBlockState();
        for (int i = 0; i < 10; i++) s[i] = RockMesh.skin(b[i], at);
        return s;
    }

    /** 沖まで続く地面の高さ。海はこれより低い所を流れ、高い山は島になって残る */
    private static final class Oki {
        private static final int STEP = 5, N = 33, M = 45;
        private final float[] y = new float[N * M];

        Oki(Level level, Vec3 at, Vec3 fwd, Vec3 side) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int j = 0; j < N; j++) for (int i = 0; i < M; i++) {
                Vec3 w = at.add(fwd.scale((j - 3) * STEP)).add(side.scale((i - M / 2) * STEP));
                int x = Mth.floor(w.x), z = Mth.floor(w.z);
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                for (int n = 0; n < 24; n++) {
                    BlockState b = level.getBlockState(p.set(x, top - 1, z));
                    if (!b.isAir() && !b.is(BlockTags.LEAVES) && !b.is(BlockTags.LOGS)) break;
                    top--;
                }
                y[j * M + i] = (float) (top - at.y);
            }
        }

        float ground(float along, float off) {
            float fj = Mth.clamp(along / STEP + 3, 0, N - 1.001F), fi = Mth.clamp(off / STEP + M / 2, 0, M - 1.001F);
            int j = (int) fj, i = (int) fi;
            return Mth.lerp(fj - j, Mth.lerp(fi - i, y[j * M + i], y[j * M + i + 1]), Mth.lerp(fi - i, y[(j + 1) * M + i], y[(j + 1) * M + i + 1]));
        }
    }

    // ------------------------------------------------------------ 岬

    private static final class Misaki extends BodyFx<JutsuZone> {
        private final Iwakumi land = Iwakumi.of("misaki"), stake = Iwakumi.of("kui");
        private final float S, k;
        private Vec3 at, fwd, side, home;
        private LivingEntity who;
        private FxStyle[] skin;
        private FxRamp dust;
        private FxStyle sea, foam, band, fog, bow, soil, shadow, ropeNear, ropeFar, coil, gull, lamp, ring;
        private FxGround near;
        private Oki oki;
        private double gap = Kunibiki.goal(0), gapO = gap, from, plow;
        private int pulls, pullAge = -99, rush = -1, endAge = -1;
        private boolean mine;

        Misaki(JutsuZone e) {
            super(e);
            S = e.fxScale();
            k = S / Kunibiki.SIZE;
        }

        private void begin() {
            who = e.owner();
            at = e.position();
            home = who == null ? at.add(0, 0, -20) : who.position();
            Vec3 f = at.subtract(home).multiply(1, 0, 1);
            fwd = f.lengthSqr() < 1 ? new Vec3(0, 0, 1) : f.normalize();
            side = new Vec3(-fwd.z, 0, fwd.x);
            plow = Kunibiki.plow(f.length(), S);
            mine = c.mine();
            skin = cliff(at);
            dust = RockMesh.dust(c, at.add(0, 0.2, 0));
            near = FxGround.around(c.level, at, 30);
            oki = new Oki(c.level, at, fwd, side);
            sea = FxStyle.tile("nami", "noise").uvA(9, 13).scrollA(0.0015F, 0.004F).uvB(7, 9).scrollB(-0.002F, 0.002F).warp(0.22F).calm(0.50F).ramp(UMI).glow(0).bloom(0).alpha(0.97F).lit(0.45F).edge(0.06F, 0.03F).edgeSoft(0.10F).soft(0.25F);
            foam = FxStyle.tile("nami").uvA(9, 13).scrollA(0.0015F, 0.004F).ramp(AWA).heat(1.3F).glow(0).bloom(0).lit(0.5F).edgeSoft(0.04F).soft(0.05F);
            band = FxStyle.sprite("suyari").ramp(KASUMI).heat(1.12F).glow(0.02F).bloom(0).lit(0.35F).soft(1.6F);
            fog = FxStyle.tile("smoke", "noise").uvA(7, 5).scrollA(0.0008F, 0.0022F).uvB(4, 3).scrollB(-0.001F, 0.0012F).warp(0.35F).calm(0.80F).ramp(KASUMI).glow(0.02F).bloom(0).lit(0.4F).alpha(0.80F).edge(0.10F, 0.10F).edgeSoft(0.45F).soft(1.4F);
            bow = FxStyle.tile("nami", "noise").uvA(5, 1.2F).scrollA(0.045F, 0.02F).uvB(4, 2).scrollB(0.03F, 0).warp(0.35F).calm(0.25F).ramp(AWA).glow(0).bloom(0).lit(0.6F).edge(0.02F, 0.04F).edgeSoft(0.08F).soft(0.3F);
            soil = FxStyle.tile("smoke", "noise").uvA(8, 1.3F).scrollA(0.002F, 0.055F).uvB(5, 2).scrollB(-0.004F, 0.08F).warp(0.45F).calm(0.55F).ramp(dust).matte().edge(0.04F, 0).edgeSoft(0.18F).soft(0.8F);
            shadow = FxStyle.tile("noise").uvA(3, 2).calm(0.92F).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).edge(0, 0.10F).edgeSoft(0.5F).soft(0);
            ropeNear = FxStyle.tile("tsuna").uvA(18, 1).ramp(WARA).heat(1.05F).glow(0).bloom(0).lit(0.85F).soft(0).edgeSoft(0).solid(true);
            ropeFar = FxStyle.tile("tsuna").uvA(60, 1).calm(0.45F).ramp(WARA).heat(1.0F).glow(0).bloom(0).lit(0.75F).soft(0).edgeSoft(0).solid(true);
            coil = FxStyle.tile("tsuna").uvA(5, 1).ramp(WARA).glow(0).bloom(0).lit(1).soft(0).edgeSoft(0).solid(true);
            gull = FxStyle.tile("noise").calm(0.85F).ramp(KAMOME).glow(0).bloom(0).lit(0.6F).soft(0).edgeSoft(0);
            lamp = FxStyle.glow().ramp(FxRamp.FIRE).glow(0.9F).bloom(0.6F).lit(0).soft(0);
            ring = FxStyle.brushRing(0.80F, 0.10F).ramp(FxRamp.stops(0F, 0x8A3A18, 0.5F, 0xE0843A, 1F, 0xFFE9C0)).glow(0.2F).bloom(0.1F).lit(0).soft(0).front();
            if (who != null) Bosom.keep(who, 260);
            Stage.sky(at.lerp(home, 0.5), 190, AKE, 9, 240, 40).glowAt(at.add(fwd.scale(150)).add(0, 10, 0));
            LoopSound.follow(e, "doton.kunibiki.nami", 2.0F, () -> !e.ending()).fade(16, 40);
            scene();
        }

        // -------------------------------------------------- 位置

        /** 舳先（水ぎわ）の、的からの隔たり */
        private double gap(float partial) {
            return rush < 0 ? Mth.lerp(partial, gapO, gap) : Kunibiki.rush(from, rush - 1 + partial, plow);
        }

        /** 前への速さ（ブロック/tick） */
        private float speed() {
            return (float) Math.min(6, gapO - gap);
        }

        /** 乗り上げの反り: 舳先が跳ね上がって据わる */
        private float rear(float r) {
            if (r < HIT) return 0;
            float q = r - HIT;
            return -7.5F * CoreCurve.out(q / 5F) * (1 - 0.62F * CoreCurve.smooth((q - 7) / 8F)) + 1.6F * Mth.sin(q * 0.75F) * (float) Math.exp(-q * 0.16F);
        }

        private double lift(float r) {
            return r < HIT ? 0 : 1.7 * k * CoreCurve.out((r - HIT) / 9F);
        }

        private float r(float partial) {
            return rush < 0 ? -1 : rush - 1 + partial;
        }

        private double level() {
            return at.y + 0.30;
        }

        private Vec3 origin(float partial) {
            float q = Math.max(0, age - 1 + partial), heave = q - pullAge;
            double bob = 0.16 * Math.sin(q * 0.11) + (heave < 8 && heave > 0 ? 0.5 * Math.sin(heave / 8 * Math.PI) : 0);
            return at.add(fwd.scale(gap(partial) + Kunibiki.PROW * S)).add(0, level() - at.y + bob * k + lift(r(partial)), 0);
        }

        /** 模型の点 → 世界の点 */
        private Vec3 world(float[] p, float partial) {
            Vec3 o = origin(partial);
            float a = rear(r(partial)) * Mth.DEG_TO_RAD;
            double y = p[1] * Mth.cos(a) - p[2] * Mth.sin(a), z = p[1] * Mth.sin(a) + p[2] * Mth.cos(a);
            return o.add(side.scale(p[0] * S)).subtract(fwd.scale(z * S)).add(0, y * S, 0);
        }

        /** 海の開き具合 0..1 と、岸の線の的からの隔たり */
        private float open(float q) {
            return CoreCurve.smooth((q - 1) / 16F) * (1 - gone(q));
        }

        private float gone(float q) {
            return endAge < 0 ? 0 : CoreCurve.smooth((q - endAge) / 46F);
        }

        private float shore(float q) {
            float s = Mth.lerp(CoreCurve.out((q - 1) / 18F), 78, 15 - 1.6F * pulls);
            return s + 90 * CoreCurve.in(gone(q));
        }

        // -------------------------------------------------- 舞台

        private Vec3 tip(float q) {
            float t = CoreCurve.clamp((q - THROW) / (HOOK - THROW)), u = t * (0.55F + 0.45F * t);
            Vec3 a = home.add(0, 2, 0), b = world(TSUNO, 1);
            return a.lerp(b, u).add(0, 9 * Math.sin(Math.PI * Math.min(1, u * 1.04)) * k, 0);
        }

        /** 術者の胸から岬の方へ、少し先の点。遠すぎる点を見ると、間の木をよけてカメラが浮く */
        private Vec3 toward(double chest, double up, double reach) {
            Vec3 a = who.position().add(0, chest, 0), b = prow(up);
            return a.add(b.subtract(a).normalize().scale(reach));
        }

        private Vec3 prow(double up) {
            return at.add(fwd.scale(gap(1))).add(0, up * k, 0);
        }

        private void scene() {
            if (who == null) return;
            if (mine) Stage.quiet(150);
            CutList l = CutList.of(who, JutsuRank.S);
            int lr = l.side(at, 26, 6, 6, at.add(0, 8, 0));
            // 一: 正面の低い所から。綱が頭上で唸る
            l.cut(THROW).from(l.me(1.5, 0.45, 3.9)).to(l.me(1.1, 0.40, 3.2)).look(l.me(0, 1.75, 0)).lookTo(l.me(0, 1.95, 0)).fov(0.16F, 0.22F).roll(-5, 1);
            // 二: 綱の先を追って、霧の海を渡る
            l.cut(HOOK + 2 - THROW).from(() -> tip(age).subtract(fwd.scale(6.5)).add(side.scale(1.6)).add(0, 1.3, 0)).to(() -> tip(age).subtract(fwd.scale(9)).add(side.scale(2.6)).add(0, 2.0, 0)).look(() -> tip(age).add(fwd.scale(12)).lerp(world(TSUNO, 1), CoreCurve.smooth((age - THROW) / 12F))).fov(0.24F, 0.06F).roll(7, -2).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 6, 0xEFE9D8);
            // 三: 術者のすぐ後ろ。背の筋と、ぴんと張った綱と、沖の影
            l.cut(29).from(l.me(1.15, 1.25, -2.5)).to(l.me(0.85, 1.05, -3.3)).look(() -> toward(1.45, 9, 4.5)).fov(0.10F, 0.0F).roll(2, -2).ease(CutList::linear).wipe(Sakuga.Wipe.KIRI, 5, 0xF8E9BC);
            // 四: 沖の横から。霧を割って進む岬と波
            l.cut(24).from(() -> prow(5).add(side.scale(lr * 40 * k)).subtract(fwd.scale(16 * k))).to(() -> prow(3).add(side.scale(lr * 34 * k)).subtract(fwd.scale(20 * k))).look(() -> prow(8).add(fwd.scale(10 * k))).fov(0.10F, 0.04F).roll(-3, 1).ease(CutList::linear).free().wipe(Sakuga.Wipe.SUMI, 8, 0x2C5058);
            // 五: 術者の足もとから。掘れていく地面と、大きくなった岬
            l.cut(30).from(l.me(-1.5, 0.35, -2.5)).to(l.me(-1.9, 0.30, -3.2)).look(() -> toward(1.35, 14, 4)).fov(0.16F, 0.24F).roll(4, 0).ease(CutList::linear).wipe(Sakuga.Wipe.HARAI, 6, 0xB98A45);
            l.out(8);
            l.gaze(THROW, 5, () -> tip(age), 0.55F, 2, 0).gaze(HOOK, 4, () -> prow(8), 0.75F, -2, -0.15F).gaze(HOOK + 8, 10, () -> prow(6), 0.6F).gaze(118, 12, null, 0);
            l.play();
        }

        /** 最後の一引きから先のカット */
        private void finale() {
            if (who == null) return;
            if (mine) Stage.quiet(LEAVE + 10);
            CutList l = CutList.of(who, JutsuRank.S);
            int lr = l.side(at, 26, 6, 6, at.add(0, 8, 0));
            // 一: 担いで振り向いた術者の顔。その背に、霧を割って岬が来る
            l.cut(8).from(l.me(-1.5, 0.50, -3.9)).to(l.me(-1.2, 0.30, -3.5)).look(() -> toward(0.95, 16, 2.0)).fov(0.16F, 0.26F).roll(-6, -3).wipe(Sakuga.Wipe.KIRI, 5, 0xF8E9BC);
            // 二: 敵の目の高さから。霧の壁から舳先が出て、のしかかる
            l.cut(HIT + 1 - 8).from(CutList.at(at.subtract(fwd.scale(7)).add(side.scale(lr * 3.2)).add(0, 1.0, 0))).to(CutList.at(at.subtract(fwd.scale(9)).add(side.scale(lr * 4.2)).add(0, 0.7, 0))).look(() -> prow(9)).lookTo(() -> prow(8)).fov(0.22F, 0.34F).roll(5, -3).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 3, 0xEFE9D8);
            // 三: 横の引き。乗り上げる岬、めくれる大地
            l.cut(19).from(l.aim(at, lr * 25 * k, 4.0 * k + 0.6, 15)).to(l.aim(at, lr * 30 * k, 6.0 * k + 0.6, 17)).look(() -> at.add(0, 7.5 * k, 0).add(fwd.scale(3))).fov(0.20F, 0.12F).roll(-4, 1).free();
            // 四: 膝をついて綱を握る術者と、背に聳える岬
            l.cut(KUI - HIT - 18).from(l.me(1.3, 0.30, -3.9)).to(l.me(1.7, 0.45, -5.2)).look(() -> toward(0.8, 14, 2.4)).fov(0.22F, 0.30F).roll(3, 0).ease(CutList::linear).wipe(Sakuga.Wipe.YABURE, 7);
            // 五: 大杭に結ぶ
            l.cut(TIED - KUI + 12).from(l.me(3.6, 1.3, -1.6)).to(l.me(4.0, 1.7, -3.0)).look(() -> who.position().add(0, 1.3, 0).lerp(at.add(0, 4 * k, 0), 0.10)).fov(0.02F, 0.08F).roll(-2, 0).wipe(Sakuga.Wipe.SUMI, 8, 0xC6D3C8);
            l.out(14);
            l.gaze(1, 4, () -> prow(8), 0.7F, 0, -0.25F).gaze(HIT - 5, 6, () -> prow(10), 0.75F, 3, 0.3F).gaze(HIT, 4, () -> prow(8), 0.6F, -4, 0.9F).gaze(KUI - 2, 10, () -> pole().add(0, 1.2, 0), 0.7F).gaze(TIED - 6, 12, () -> prow(6), 0.45F).gaze(LEAVE + 12, 16, null, 0);
            l.play();
        }

        // -------------------------------------------------- 毎 tick

        @Override
        protected void update() {
            if (age == 0) begin();
            if (e.ending() && endAge < 0) endAge = age;
            if (who != null && rush < KUI) home = who.position();
            int p = Math.round(e.fxParam());
            if (p >= 100 && rush < 0) {
                rush = 0;
                from = gap;
                finale();
            } else if (p > pulls && p < 100) {
                pulls = p;
                pullAge = age;
                heave();
            }
            gapO = gap;
            if (rush >= 0) {
                rush++;
                gap = Kunibiki.rush(from, rush, plow);
            } else if (age >= HOOK) gap += (Kunibiki.goal(pulls) - gap) * 0.24;
            if (age > 1 && age < THROW && age % 3 == 0) c.emit("dust_kick").ramp(dust).matte().soft(0.4F).at(home.add(0, 0.1, 0)).ring(1.1F, 0.4F).tangent().speed(0.08F, 0.16F).drag(0.88F).life(8, 14).size(0.25F, 0.5F).burst(3);
            if (age == THROW && mine) FxScreen.shake(0.35F, 7);
            if (age == HOOK) hooked();
            if (rush == 1) FxScreen.shake(0.5F, 14, home, 24);
            if (rush > 0 && rush < HIT && rush % 4 == 0) FxScreen.shake(0.25F + 0.05F * rush, 5, at, 60);
            if (rush == HIT - 5 && mine) Stage.hush(5);
            if (rush == HIT - 4 && mine) Sakuga.hold(3, 0.05F);
            if (rush == HIT) crash();
            if (rush > HIT && rush < STOP + 4) plough(rush - HIT);
            if (rush > HIT + 6 && rush < KUI + 12 && rush % 2 == 0) crumbs(3);
            if (rush == KUI) stakeUp();
            wake();
            if (endAge >= 0 && age - endAge < 40 && age % 2 == 0) {
                // 岬がほどけて霧になる
                Vec3 o = origin(1);
                c.emit("mist_loop").ramp(KASUMI).matte().soft(1.2F).lit(0.4F).at(o.add(fwd.scale(c.rand(-8, 14) * k)).add(0, c.rand(2, 14) * k, 0)).sphere(5 * k).dir(fwd, 40).speed(0.05F, 0.16F).drag(0.97F).life(30, 50).size(4.5F * k, 8.0F * k).alpha(Curve.of(0, 0, 0.3F, 1, 1, 0)).randomStart().burst(5);
            }
        }

        /** 沖の岩に綱が掛かる。ずしんと一度、海が沈む */
        private void hooked() {
            Vec3 h = world(TSUNO, 1);
            FxScreen.shake(0.7F, 14, home, 30);
            c.emit("water_burst").ramp(AWA).matte().soft(0.6F).at(prow(1)).sphere(3).speed(0, 0.05F).life(14, 20).size(4, 7).burst(5);
            c.draw(12, (d, t, a) -> d.warpRing(h, 14, t, 0.2F, 1.0F * (1 - t)));
            slack = 0;
        }

        private float slack = 1;

        /** 一引き */
        private void heave() {
            FxScreen.shake(0.35F + 0.07F * pulls, 9, home, 24);
            c.after(3, () -> {
                if (e.isRemoved()) return;
                Vec3 f = home.subtract(fwd.scale(0.2));
                // 踵の前で土が盛り上がり、足もとが沈む
                c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(home.add(fwd.scale(0.5)).add(0, 0.1, 0)).ring(0.5F, 0.3F).dir(fwd.add(0, 0.25, 0), 35).speed(0.10F, 0.28F).drag(0.86F).life(12, 20).size(0.35F, 0.75F).burst(9);
                FxDebris.burst(c.level, RockMesh.soil(c, home.add(0, 0.2, 0)), home.add(fwd.scale(0.6)).add(0, 0.2, 0), fwd.add(0, 1, 0).normalize(), 0.6F, 0.42F, 7, 0.36F, c.random);
                c.decal(FxStyle.sprite("rock_crack_" + (1 + pulls % 2)).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.75F).frame(11.9F), f, 1.5F + 0.75F * pulls, c.rand(0, 360), 200);
                // 綱から霧の滴が弾ける
                Vec3 a = home.add(0, 1.3, 0).add(fwd.scale(1));
                c.emit("water_droplet").ramp(AWA).matte().at(a).line(a.add(fwd.scale(16)).add(0, 0.8, 0), 0.1F).speed(0.04F, 0.112F).gravity(0.03F).life(12, 22).size(0.04F, 0.09F).streak(0.8F).burst(34);
                if (mine) FxScreen.radialBlur(0.10F + 0.03F * pulls, 6);
            });
        }

        /** 舳先の波しぶき */
        private void wake() {
            float v = speed();
            if (age < HOOK || endAge >= 0 || v < 0.12F || rush > HIT) return;
            Vec3 p = prow(0.6);
            float q = Math.min(1, v * 0.45F);
            c.emit("water_burst").ramp(AWA).matte().soft(0.6F).at(p).box(1.5F * k, 0.4F, 1.5F * k).speed(0, 0.06F).life(10, 16).size(1.8F * k, 3.4F * k).rotation(-30, 30).burst(1 + (int) (2 * q));
            for (int s = -1; s <= 1; s += 2) c.emit("water_droplet").ramp(AWA).matte().at(p.add(side.scale(s * 2 * k))).sphere(1.2F * k).dir(side.scale(s).add(0, 0.8, 0).subtract(fwd.scale(0.3)), 24).speed(0.2F, 0.55F).gravity(0.035F).life(16, 28).size(0.10F, 0.24F).streak(0.5F).burst(3 + (int) (7 * q));
            if (age % 2 == 0) c.emit("mist_loop").ramp(KASUMI).matte().lit(0.4F).soft(1.5F).at(p.add(0, 1.5, 0)).ring(6 * k, 2).outward().speed(0.15F, 0.35F).drag(0.95F).life(24, 40).size(2.4F * k, 4.4F * k).alpha(Curve.of(0, 0, 0.2F, 0.8F, 1, 0)).randomStart().burst(2);
        }

        /** 舳先が乗り上げる */
        private void crash() {
            if (mine) {
                Stage.kage(NORI, () -> prow(8));
                c.after(4, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 5, 7, 0x0B1F24, 0xEBCB92));
            }
            Stage.sky(at, 170, TUTI, 4, LEAVE - HIT + 4, 50).glowAt(at.add(fwd.scale(150)).add(0, 14, 0));
            c.draw(12, (d, t, a) -> d.warpRing(at.add(0, 2, 0), 17 * k, t, 0.2F, 1.3F * (1 - t)));
            for (int i = 0; i < 26; i++) {
                float w = c.rand(-1, 1);
                Vec3 o = heading(w), p = at.add(o.scale(4 * k));
                FxDebris.burst(c.level, RockMesh.soil(c, p.add(0, 0.2, 0)), p.add(0, 0.4, 0), o.add(0, 1.1, 0).normalize(), 0.5F, 0.85F, 3, 0.5F * k, c.random);
                c.emit("rock_pebble").ramp(dust).matte().at(p.add(0, 0.3, 0)).sphere(0.8F).dir(o.add(0, 0.9, 0), 24).speed(0.25F, 0.8F).gravity(0.045F).bounce(0.4F).life(24, 46).size(0.08F, 0.26F).playSpeed().randomStart().burst(4);
                c.emit("water_droplet").ramp(AWA).matte().at(p.add(0, 0.6, 0)).sphere(1).dir(o.add(0, 1.2, 0), 26).speed(0.3F, 0.85F).gravity(0.04F).life(22, 38).size(0.10F, 0.26F).streak(0.5F).burst(5);
            }
            c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F).frame(11.9F), at.subtract(fwd.scale(plow * 0.4)), 15 * k, c.rand(0, 360), 260);
            FxScreen.shake(1.3F, 26, at, 70);
            if (FxScreen.near(at, 60) > 0.2F) {
                FxScreen.impact(2, false);
                FxScreen.radialBlur(0.45F, 7);
            }
            c.after(6, () -> FxScreen.shake(0.7F, 24, at, 60));
        }

        /** 陸を掘って進む間の土煙 */
        private void plough(int i) {
            Vec3 p = prow(0);
            p = new Vec3(p.x, near.height(p.x, p.z) + 0.4, p.z);
            float q = 1 - i / 20F;
            for (int s = -1; s <= 1; s += 2) {
                Vec3 o = side.scale(s).subtract(fwd.scale(0.5)).normalize(), a = p.add(side.scale(s * 2.4 * k));
                c.emit("dust_kick").ramp(dust).matte().soft(0.7F).at(a).sphere(1.2F * k).dir(o.add(0, 0.3, 0), 22).speed(0.2F, 0.5F * q + 0.2F).drag(0.87F).life(18, 34).size(1.5F * k, 3.2F * k).burst(4);
                c.emit("rock_pebble").ramp(dust).matte().at(a).sphere(0.8F).dir(o.add(0, 1, 0), 28).speed(0.2F, 0.6F).gravity(0.045F).bounce(0.4F).life(20, 36).size(0.08F, 0.24F).playSpeed().randomStart().burst(3);
                if (i % 2 == 0) FxDebris.burst(c.level, RockMesh.soil(c, a), a, o.add(0, 1, 0).normalize(), 0.5F, 0.6F, 2, 0.5F * k, c.random);
            }
            if (i % 5 == 0) FxScreen.shake(0.5F * q, 8, p, 30);
        }

        /** 崖からこぼれる石と土 */
        private void crumbs(int n) {
            for (int i = 0; i < n; i++) {
                float s = c.random.nextBoolean() ? 1 : -1, z = c.rand(-6, 8);
                Vec3 p = world(new float[] {s * (z > 5 ? 1.8F : 3.6F), c.rand(1.5F, 5), z}, 1);
                c.emit("smoke_poof_small").ramp(dust).matte().soft(0.5F).at(p).sphere(0.5F).dir(side.scale(s).add(0, -0.4, 0), 30).speed(0.05F, 0.112F).drag(0.9F).life(14, 26).size(0.4F, 1.0F).rotation(-40, 40).burst(1);
                c.emit("rock_pebble").ramp(dust).matte().at(p).sphere(0.5F).dir(side.scale(s), 40).speed(0.05F, 0.18F).gravity(0.045F).bounce(0.4F).life(24, 40).size(0.08F, 0.24F).playSpeed().randomStart().burst(2);
            }
        }

        private Vec3 pole() {
            Vec3 p = home.subtract(side.scale(-1.35)).add(fwd.scale(1.05));
            return new Vec3(p.x, Iwakumi.ground(c.level, p.add(0, 1, 0), home.y), p.z);
        }

        private void stakeUp() {
            Vec3 p = pole();
            FxScreen.shake(0.4F, 8, p, 16);
            FxDebris.burst(c.level, RockMesh.soil(c, p.add(0, 0.2, 0)), p.add(0, 0.3, 0), UP, 0.7F, 0.5F, 10, 0.4F, c.random);
            c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(p.add(0, 0.1, 0)).ring(0.6F, 0.2F).outward().speed(0.10F, 0.24F).drag(0.86F).life(12, 20).size(0.4F, 0.8F).burst(8);
        }

        /** u=-1..1 → 術者の側へ開いた扇の向き */
        private Vec3 heading(float u) {
            float a = u * 2.0F;
            return fwd.scale(-Mth.cos(a)).add(side.scale(Mth.sin(a)));
        }

        // -------------------------------------------------- 描く

        @Override
        public void render(FxDraw d, float partial) {
            if (at == null) return;
            float q = Math.max(0, age - 1 + partial), r = r(partial);
            sea(d, q, partial);
            cape(d, q, r, partial);
            haze(d, q, partial);
            gulls(d, q, r, partial);
            if (rush >= HIT) wave(d, r - HIT);
            if (rush >= HIT) flip(d, r - HIT);
            if (who != null && !who.isRemoved()) {
                tie(d, q, r, partial);
                if (mine && rush < 0 && pulls > 0) beat(d, q, partial);
            }
        }

        private float swell(float x, float z, float q) {
            return 0.30F * Mth.sin(x * 0.17F + z * 0.09F - q * 0.07F) + 0.24F * Mth.sin(z * 0.23F - x * 0.11F + q * 0.06F);
        }

        /** 霧の海 */
        private void sea(FxDraw d, float q, float partial) {
            float open = open(q);
            if (open <= 0.01F) return;
            float s0 = shore(q), end = 142, er = 1 - open, front = (float) gap(partial), v0 = Math.min(1, speed() * 0.5F);
            float sunk = q - pullAge < 9 && q > HOOK ? Mth.sin((q - pullAge) / 9F * Mth.PI) : 0;
            for (int layer = 0; layer < 2; layer++) {
                boolean white = layer == 1;
                d.at(at).cloth(white ? foam : sea.erode(er * er), 40, 36, (u, v, o) -> {
                    float vv = 0.35F * v + 0.65F * v * v, a = Mth.lerp(vv, s0, end), wide = 34 + a * 0.62F, x = (u * 2 - 1) * wide;
                    // 岸の線は入り江のようにうねる
                    float bay = (1 - v) * (3.2F * Mth.sin(x * 0.16F + 1) + 1.7F * Mth.sin(x * 0.41F - q * 0.03F));
                    a += bay;
                    float s = swell(x, a, q), hull = Math.abs(x) / k - Mth.clamp((a - front) / k * 0.55F, 0, 11), by = a > front - 5 && a < front + 58 * k ? (float) Math.exp(-Math.max(0, hull) * 0.30F) : 0;
                    float g = oki.ground(a, x), y = Math.min(0.30F + s * CoreCurve.smooth(v * 5) + by * (0.5F * v0 - 0.5F * sunk), g + 1.6F);
                    y = Mth.lerp(CoreCurve.smooth(v * 9), g + 0.10F, y);
                    o.set((float) (fwd.x * a + side.x * x), y + (white ? 0.05F : 0), (float) (fwd.z * a + side.z * x));
                    if (white) o.erode = Mth.clamp(0.90F - 0.18F * s - 0.55F * by * (0.35F + v0) - 0.40F * (1 - CoreCurve.smooth(v * 12)) - 0.10F * Mth.sin(x * 0.07F + a * 0.05F), 0.2F, 1) + er;
                    else o.heat = 0.55F + 0.26F * s + 0.25F * by + 0.35F * vv;
                });
            }
        }

        /** 岬。遠い間は霧に沈んだ影、近づくほど色が出る */
        private void cape(FxDraw d, float q, float r, float partial) {
            float in = CoreCurve.smooth((q - 5) / 14F), gone = gone(q);
            if (in <= 0 || gone >= 1) return;
            Vec3 o = origin(partial);
            float far = CoreCurve.clamp((float) (gap(partial) - 14) / 100F);
            int tint = (int) (255 * Mth.lerp(far, 1, 0.34F)) << 16 | (int) (255 * Mth.lerp(far, 1, 0.50F)) << 8 | (int) (255 * Mth.lerp(far, 1, 0.52F));
            for (int m = 0; m < 10; m++) skin[m].tint(m == Iwakumi.HA ? mul(tint, 0x7FAE86) : m == Iwakumi.KUSA ? mul(tint, 0xC8D8A8) : tint).alpha(1);
            float heave = q - pullAge, jolt = heave > 2 && heave < 12 ? Mth.sin(heave * 1.9F) * (float) Math.exp(-(heave - 2) * 0.35F) : 0, rear = rear(r), nod = rear + 1.1F * jolt;
            float shake = r > HIT && r < STOP + 6 ? 0.10F * (1 - (r - HIT) / 22F) : 0;
            Vec3 base = o.add(Mth.sin(q * 2.7F) * shake, -7 * k * gone + (in - 1) * 6 * k, Mth.cos(q * 3.1F) * shake);
            d.at(base).litFrom(at.add(0, 6, 0)).face(fwd.scale(-1)).rotX(nod).rotZ(0.7F * Mth.sin(q * 0.07F)).scale(S);
            float er = Math.max(1 - in, gone);
            if (er > 0.01F) {
                // 後ろの方から、塊ごとに霧へほどける
                for (int g = 0; g < land.still; g++) {
                    float[] h = land.heart[g];
                    float own = leave(gone, h), e1 = Math.max((1 - in) * 0.9F, own);
                    if (e1 < 1) land.draw(d, thin(e1), g, false);
                }
            } else if (r > HIT) {
                for (int g = 0; g < land.still; g++) {
                    float[] h = land.heart[g];
                    float fall = fallen(g, r);
                    if (fall <= 0) land.draw(d, skin, g, r > HIT + 8 && h[1] > 1.5F);
                    else if (fall < 1) {
                        // 崖の塊が、滑って落ちる
                        float s = Math.signum(h[0]), slip = fall * fall;
                        d.push().move(h[0] + s * 2.6F * fall, h[1] - (h[1] + 0.6F) * slip, h[2] + 0.6F * fall).rotZ(-s * 95 * slip).rotX(40 * slip * (hash(g) - 0.3F)).scale(1 - 0.25F * slip).move(-h[0], -h[1], -h[2]);
                        land.draw(d, skin, g, true);
                        d.pop();
                    }
                }
            } else land.draw(d, skin);
            thin(0);
            // 松は一本ずつ、引かれた向きと逆へ倒れてから戻る
            float blow = Math.min(26, speed() * 9), slam = r > HIT ? 24 * Mth.sin((r - HIT) * 0.55F) * (float) Math.exp(-(r - HIT) * 0.10F) : 0;
            for (int g = land.still; g < land.size(); g++) {
                float[] h = land.heart[g];
                float own = leave(gone, h), e1 = Math.max((1 - in) * 0.9F, own), w = 0.7F + 0.6F * hash(g * 7);
                if (e1 >= 1) continue;
                d.push().move(h[0], h[1], h[2]).rotX(-blow * w + slam * w + 2 * Mth.sin(q * 0.13F + g)).rotZ(2.2F * Mth.sin(q * 0.10F + g * 2) + 6 * jolt * w).move(-h[0], -h[1], -h[2]);
                land.draw(d, thin(e1), g, false);
                d.pop();
            }
            thin(0);
            // 灯台の火。霧の中で最初に見える物
            Vec3 fire = world(TOUMYOU, partial).add(0, (in - 1) * 6 * k - 7 * k * gone, 0);
            float flick = 0.85F + 0.15F * Mth.sin(q * 0.9F) * Mth.sin(q * 0.37F), show = in * (1 - gone);
            d.billboard(lamp.alpha(show).heat(1.0F), fire, (1.5F + 2.2F * far) * k * flick, 0);
            d.billboard(lamp.alpha(0.35F * show).heat(0.6F), fire, (4.5F + 5 * far) * k * flick, 0);
            if (far < 0.4F) d.light(fire, 12 * k, 0xFFB060, 1.4F * show);
            bow(d, q, partial, in * (1 - gone));
        }

        /** 塊ごとの消え具合。沖の側から先に、時間をかけて */
        private static float leave(float gone, float[] h) {
            return CoreCurve.smooth(CoreCurve.clamp(gone * 1.9F - (h[2] + 15) / 24F * 0.9F));
        }

        /** 欠けながら透けていく。霧に溶ける消え方 */
        private FxStyle[] thin(float v) {
            for (FxStyle f : skin) f.erode(0.62F * v).alpha(1 - CoreCurve.smooth((v - 0.15F) / 0.85F));
            return skin;
        }

        private static int mul(int a, int b) {
            return (a >> 16 & 255) * (b >> 16 & 255) / 255 << 16 | (a >> 8 & 255) * (b >> 8 & 255) / 255 << 8 | (a & 255) * (b & 255) / 255;
        }

        /** 乗り上げた後に崩れ落ちる塊（前の両脇の崖）。0=まだ 1=落ちきった */
        private float fallen(int g, float r) {
            float[] h = land.heart[g];
            if (Math.abs(h[0]) < 1.2F || h[2] < -4 || h[1] < 2 || h[1] > 5 || hash(g * 5 + 1) > 0.62F) return 0;
            return CoreCurve.clamp((r - HIT - 9 - 12 * hash(g * 3)) / 13F);
        }

        /** 舳先が左右へ分ける波 */
        private void bow(FxDraw d, float q, float partial, float show) {
            float v = Math.min(1, speed() * 0.40F) * show * (rush > HIT ? Math.max(0, 1 - (rush - HIT) / 8F) : 1);
            if (v < 0.03F) return;
            Vec3 p = at.add(fwd.scale(gap(partial) - 1.2 * k));
            double y = level();
            for (int s = -1; s <= 1; s += 2) for (int layer = 0; layer < 2; layer++) {
                int sg = s, z = layer;
                d.at(new Vec3(p.x, y, p.z)).cloth(bow.erode(0.03F + 0.6F * (1 - v)).heat(1.15F - 0.3F * layer), 26, 6, (u, w, o) -> {
                    float back = u * 38 * k, lobe = 0.75F + 0.25F * Mth.sin(u * 21 - q * 0.5F + z * 2 + sg), tall = (5.2F - 1.6F * z) * k * v * (1 - 0.75F * u) * lobe * CoreCurve.smooth(u * 9 + 0.35F);
                    float roll = w * 2.5F, out = (1.0F + 11.5F * (float) Math.pow(u, 0.62)) * k + z * 2.2F * k + (1 - Mth.cos(roll)) * tall * 0.55F;
                    o.set((float) (fwd.x * back + side.x * sg * out), Mth.sin(roll) * tall - 0.2F, (float) (fwd.z * back + side.z * sg * out));
                    o.heat = 0.55F + 0.5F * w;
                    o.erode = 0.75F * CoreCurve.smooth((w - 0.6F) / 0.4F) + 0.8F * CoreCurve.smooth((u - 0.6F) / 0.4F);
                });
            }
        }

        /** すやり霞の帯。岬が来ると左右へ分かれる */
        private void haze(FxDraw d, float q, float partial) {
            float open = Math.max(open(q), endAge < 0 ? 0 : 1 - CoreCurve.smooth((q - endAge - 26) / 24F));
            if (open <= 0.02F) return;
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double front = gap(partial);
            for (int i = 0; i < 26; i++) {
                float a = 20 + 112 * (i / 26F) + 5 * hash(i * 3), h1 = hash(i * 7 + 1), h2 = hash(i * 11 + 2), size = (13 + 9 * h1) * (0.7F + a / 120F);
                float x = (h2 * 2 - 1) * (24 + a * 0.55F) + 5 * Mth.sin(q * 0.012F + i), y = 1.5F + (1.5F + 6.5F * hash(i * 13)) * (0.45F + a / 110F);
                // 舳先が届くと、脇へ流される
                float hit = CoreCurve.smooth((float) (a - front + 9) / 16F) * (1 - CoreCurve.smooth(gone(q) * 2.2F)), sg = x < 0 ? -1 : 1, room = 19 * k + size * 0.75F;
                if (Math.abs(x) < room) x = Mth.lerp(hit, x, sg * (room + 3 * h1));
                Vec3 p = at.add(fwd.scale(a)).add(side.scale(x)).add(0, y * (0.6F + 0.4F * k), 0), to = eye.subtract(p).multiply(1, 0, 1);
                double dist = to.length();
                if (dist < 9) continue;
                float show = open * (0.62F + 0.30F * h2) * CoreCurve.smooth((float) (dist - 9) / 14F) * (1 - 0.45F * hit);
                d.at(p).face(to.normalize()).quad(band.frame(i % 3).alpha(show), size, size * 0.40F);
            }
            // 水の上を這う霧
            float s0 = shore(q);
            for (int i = 0; i < 2; i++) {
                float hh = 1.0F + 1.7F * i, shift = i * 17;
                d.at(at).cloth(fog.erode(0.16F + 0.14F * i + 0.84F * (1 - open)), 26, 22, (u, v, o) -> {
                    float al = Mth.lerp(0.4F * v + 0.6F * v * v, s0 + 4 + 5 * Mth.sin(u * 19 + shift), 138), x = (u * 2 - 1) * (30 + al * 0.6F);
                    float hull = Math.abs(x) / k - Mth.clamp((float) (al - front) / k * 0.55F + 2, 0, 12), by = al > front - 3 ? (float) Math.exp(-Math.max(0, hull) * 0.22F) : 0;
                    o.set((float) (fwd.x * al + side.x * x), Math.min(hh, oki.ground(al, x) + 1.8F) + 0.5F * Mth.sin(x * 0.10F + q * 0.03F + shift) + 0.4F * swell(x, al, q), (float) (fwd.z * al + side.z * x));
                    o.heat = 0.60F + 0.30F * Mth.sin(x * 0.06F + al * 0.09F + shift);
                    o.erode = Mth.clamp(0.34F + 0.30F * Mth.sin(x * 0.05F + al * 0.11F + shift + q * 0.01F) + 0.6F * by, 0, 1);
                });
            }
        }

        /** 鴎。灯台のまわりを舞い、引くたびに驚いて散る */
        private void gulls(FxDraw d, float q, float r, float partial) {
            float in = CoreCurve.smooth((q - 14) / 10F) * (1 - gone(q));
            if (in <= 0) return;
            Vec3 o = origin(partial);
            float heave = q - pullAge, fright = heave > 2 && heave < 14 ? Mth.sin((heave - 2) / 12F * Mth.PI) : 0;
            if (r > HIT) fright = Math.max(fright, CoreCurve.out((r - HIT) / 20F) * 1.6F);
            for (int i = 0; i < 14; i++) {
                float h = hash(i * 5), w = (h > 0.5F ? 1 : -1) * (0.035F + 0.02F * hash(i * 9)), th = i * 2.4F + q * w, rad = (9 + 9 * hash(i * 3) + 6 * fright) * k, y = (17 + 7 * hash(i * 17) + 2 * Mth.sin(q * 0.05F + i) + 5 * fright) * k;
                Vec3 p = o.add(fwd.scale(-4 * k + Mth.cos(th) * rad)).add(side.scale(Mth.sin(th) * rad)).add(0, y, 0), v = fwd.scale(-Mth.sin(th) * w).add(side.scale(Mth.cos(th) * w)).normalize();
                float beat = q * (0.55F + 0.5F * fright) + i * 1.7F, glide = 0.35F + 0.65F * CoreCurve.clamp(Mth.sin(q * 0.06F + i) + fright), flap = Mth.sin(beat) * 0.75F * glide + 0.18F, z = (1.0F + 0.35F * h) * in;
                d.at(p).face(v).rotZ((w > 0 ? 16 : -16)).scale(z);
                d.cloth(gull, 6, 2, (u, vv, n) -> {
                    float x = u * 2 - 1, ax = Math.abs(x), up = ax < 0.45F ? ax * flap * 1.5F : 0.45F * flap * 1.5F + (ax - 0.45F) * flap * 0.3F - (ax - 0.45F) * 0.25F;
                    n.set(x * 1.25F, up, (0.5F - vv) * 0.46F * (1 - 0.75F * ax) - 0.28F * ax * ax);
                    n.heat = ax > 0.86F ? 0.05F : 0.95F - 0.25F * vv;
                });
                d.push().rotX(90).crystal(gull, 0.13F, 0.44F, 5).pop();
            }
        }

        /** 乗り上げた瞬間、めくれた大地と海が波になって左右と前へ走る */
        private void wave(FxDraw d, float i) {
            if (i > 44) return;
            float run = 1 - (float) Math.pow(1 - Math.min(1, i / 24F), 1.8), gone = CoreCurve.smooth((i - 16) / 26), up = CoreCurve.out((i + 1.5F) / 7);
            Vec3 o0 = at.subtract(fwd.scale(plow * 0.6 * CoreCurve.out(i / 14F)));
            for (int layer = 0; layer < 3; layer++) {
                float z = layer * 2.3F, rad = (4.0F + (layer == 0 ? 12.5F : 10.5F) * run - 1.9F * layer) * k, tall = (layer == 0 ? 3.6F : 8.2F - 1.6F * layer) * k;
                boolean water = layer == 0;
                d.at(o0).cloth(water ? bow.heat(1.1F).erode(0.05F + 0.95F * CoreCurve.smooth((i - 9) / 18)) : soil.heat(1 - 0.12F * layer).erode(0.03F + 0.97F * gone), 44, 7, (u, v, q) -> {
                    float w = u * 2 - 1, lobe = 0.62F + 0.28F * Mth.sin(u * 23 + z) + 0.18F * Mth.sin(u * 41 - z * 3 + i * 0.08F), end = CoreCurve.smooth((1 - Math.abs(w)) / 0.22F);
                    Vec3 o = heading(w);
                    float hh = tall * lobe * up * end * (1 - 0.5F * gone), roll = v * 2.7F, out = rad * (0.86F + 0.18F * lobe) + (Mth.sin(roll - 1.1F) * 1.15F + 0.5F) * hh * 0.62F, y = hh * Mth.sin(Math.min(roll, 2.7F)) * 0.92F;
                    double px = o0.x + o.x * out, pz = o0.z + o.z * out;
                    q.set((float) (o.x * out), (float) (near.height(px, pz) - o0.y) + y - 0.15F, (float) (o.z * out));
                    q.heat = (water ? 0.6F : 0.42F) + 0.50F * Mth.sin(Math.min(roll, 2.2F)) * (0.75F + 0.3F * lobe);
                    q.erode = 0.5F * (1 - end) + 0.35F * CoreCurve.smooth((v - 0.7F) / 0.3F);
                });
            }
        }

        /** 舳先に押されて、地の板が鱗のように起き上がる */
        private void flip(FxDraw d, float i) {
            if (i > 74) return;
            for (int n = 0; n < 22; n++) {
                float u = (n / 2 + 0.5F + 0.4F * hash(n * 3)) / 11F, own = i - 9 * u - 2 * hash(n * 7);
                if (own <= 0) continue;
                int sg = n % 2 == 0 ? 1 : -1;
                double a = 5 - (5 + plow) * u;
                float off = (3.4F + 2.6F * (1 - u) + 1.4F * hash(n * 11)) * k, up = own < 3 ? CoreCurve.out(own / 3) : 1 - 0.35F * CoreCurve.smooth((own - 3) / 12), sink = CoreCurve.in((i - 52 - 12 * hash(n)) / 18F), z = (2.1F + 1.2F * hash(n * 19)) * k;
                Vec3 o = side.scale(sg).subtract(fwd.scale(0.35)).normalize(), p = at.add(fwd.scale(a)).add(side.scale(sg * off));
                double g = near.height(p.x, p.z);
                if (Math.abs(g - at.y) > 4) continue;
                d.at(new Vec3(p.x, g + 0.05 - 1.6 * sink, p.z)).litFrom(new Vec3(p.x, g + 2.5, p.z)).face(o).rotY((hash(n * 5) - 0.5F) * 34).scale(z).move(0, 0, 1.15).rotX((38 + 26 * hash(n * 23)) * up * (1 - sink)).move(0, 0, -1.15);
                Iwakumi.of("hen_" + (1 + n % 3)).draw(d, turf(), 0, false);
            }
        }

        private FxStyle[] own;

        private FxStyle[] turf() {
            if (own == null) own = Iwakumi.skins(c, at);
            return own;
        }

        // -------------------------------------------------- 綱

        private final FxPath path = new FxPath();
        private final FxPose pose = new FxPose();

        private Vec3 bone(String name, float partial) {
            FxAnchor.bone(who, name).resolve(partial, pose);
            return new Vec3(pose.x, pose.y, pose.z);
        }

        private void tie(FxDraw d, float q, float r, float partial) {
            float gone = gone(q);
            boolean fp = FxAnchor.firstPerson(who);
            Vec3 hand, back;
            if (fp) {
                // 一人称: 綱は画面の下の真ん中から沖へ
                Vec3 look = who.getViewVector(partial), flat = Vec3.directionFromRotation(0, who.getViewYRot(partial)), up = flat.cross(new Vec3(0, 1, 0)).cross(look).normalize(), rt = look.cross(up);
                float pull = q - pullAge < 9 && rush < 0 ? Mth.sin(CoreCurve.clamp((q - pullAge) / 9F) * Mth.PI) : 0;
                hand = who.getEyePosition(partial).add(look.scale(0.85 - 0.25 * pull)).subtract(up.scale(0.52 + 0.08 * pull)).add(rt.scale(0.02));
                back = who.getEyePosition(partial).add(look.scale(0.30)).subtract(up.scale(0.75)).add(rt.scale(0.24));
            } else {
                hand = bone("hand_l", partial);
                back = bone("hand_r", partial);
            }
            Vec3 horn = world(TSUNO, partial).add(0, -7 * k * gone, 0);
            Vec3 pole = pole();
            boolean tied = rush >= KUI + 9;
            if (q < THROW) {
                whirl(d, q, fp ? who.getEyePosition(partial).add(0, 0.75, 0) : back);
                return;
            }
            float fly = CoreCurve.clamp((q - THROW) / (HOOK - THROW));
            Vec3 end = fly < 1 ? tip(q) : horn;
            if (gone > 0.6F) return;
            Vec3 start = tied ? pole.add(0, 1.15, 0).subtract(fwd.scale(-0.45)) : hand;
            boolean over = !fp && rush >= 4 && rush < KUI;
            if (over) start = bone("chest", partial).add(0, 0.30, 0).add(side.scale(0.18)).add(fwd.scale(0.05));
            double len = start.distanceTo(end);
            float heave = q - pullAge, taut = fly < 1 ? 0.25F : rush >= HIT + 8 ? 0.35F : heave > 2 && heave < 9 && rush < 0 || rush >= 0 ? 1 : 0.72F;
            float twang = fly >= 1 && rush < HIT ? (float) Math.exp(-Math.max(0, Math.min(heave < 0 ? 99 : heave - 3, q - HOOK)) * 0.22F) : 0;
            line(d, q, start, end, len, (float) (Math.min(len, 60) * 0.085 * (1 - taut)) + 0.02F * (float) Math.min(len, 40), twang, 1 - gone / 0.6F);
            if (fly < 1) loop(d, end, q);
            if (!tied) {
                // 手の間と、後ろへ送った綱。足もとに輪になって溜まる
                if (!fp) {
                    path.clear();
                    if (over) {
                        Vec3 h1 = bone("hand_r", partial), h2 = bone("hand_l", partial);
                        bend(start, start.lerp(h1, 0.5).add(fwd.scale(-0.22)).add(0, 0.10, 0), h1, 0.112F);
                        path.add(h2, 0.112F);
                        path.add(h2.add(fwd.scale(-0.2)).add(0, -0.4, 0), 0.112F);
                    } else {
                        path.add(hand.add(fwd.scale(0.2)), 0.112F);
                        path.add(hand, 0.112F);
                        Vec3 heap = heap();
                        bend(back, back.lerp(heap, 0.45).add(0, -0.45, 0).subtract(fwd.scale(0.3)), heap.add(0, 0.2, 0), 0.112F);
                    }
                    d.tube(coil, path, 8);
                } else {
                    path.clear();
                    bend(hand, hand.lerp(back, 0.5).add(0, -0.05, 0), back.add(0, -0.4, 0), 0.10F);
                    d.tube(coil, path, 8);
                }
            }
            if (q > THROW + 4 && rush < KUI + 40) heapUp(d, q);
            if (rush >= KUI - 1) pole(d, r - KUI, gone);
        }

        private Vec3 heap() {
            Vec3 p = home.subtract(fwd.scale(0.7)).add(side.scale(1.5));
            return new Vec3(p.x, Iwakumi.ground(c.level, p.add(0, 1, 0), home.y), p.z);
        }

        private void bend(Vec3 a, Vec3 m, Vec3 b, float w) {
            for (int i = 0; i <= 10; i++) {
                float t = i / 10F;
                path.add(a.scale((1 - t) * (1 - t)).add(m.scale(2 * t * (1 - t))).add(b.scale(t * t)), w);
            }
        }

        /** 沖まで張った綱。手前は撚りの見える太い綱、遠くは一本の線 */
        private void line(FxDraw d, float q, Vec3 a, Vec3 b, double len, float sag, float twang, float show) {
            double cut = Math.min(20, len);
            Vec3 dir = b.subtract(a), nrm = dir.cross(UP).normalize();
            for (int part = 0; part < 2; part++) {
                if (part == 1 && len <= 20.5) break;
                double t0 = part == 0 ? 0 : cut / len, t1 = part == 0 ? cut / len : 1;
                int n = part == 0 ? 30 : 34;
                path.clear();
                for (int i = 0; i <= n; i++) {
                    double t = Mth.lerp(i / (double) n, t0, t1), s = 4 * t * (1 - t), dist = t * len;
                    double wob = twang * Math.min(0.35, dist * 0.06) * Math.sin(dist * 0.55 - q * 2.6) + 0.012 * Math.sin(dist * 1.7 + q * 1.9);
                    path.add(a.add(dir.scale(t)).add(nrm.scale(wob)).add(0, -sag * s + wob * 0.6, 0), (float) (0.115 + 0.0045 * dist) * (0.4F + 0.6F * show));
                }
                d.tube((part == 0 ? ropeNear.uvA((float) cut * 1.05F, 1) : ropeFar.uvA((float) (len - cut) * 0.5F, 1)).erode(1 - show), path, part == 0 ? 9 : 6);
            }
        }

        /** 頭上で回す輪 */
        private void whirl(FxDraw d, float q, Vec3 hand) {
            float in = CoreCurve.smooth(q / 3F), rad = (1.2F + 1.1F * in), a = q * 1.55F, throwing = CoreCurve.in((q - 7.5F) / 2.5F);
            path.clear();
            int n = 26;
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n, th = a - t * 4.6F, rr = rad * CoreCurve.smooth(t * 3) * (1 - 0.15F * t);
                path.add(hand.add(Mth.cos(th) * rr, 0.25 + 0.30 * t + 0.12 * Math.sin(th * 2), Mth.sin(th) * rr).add(fwd.scale(-throwing * 1.2 * t)), 0.10F + 0.03F * t);
            }
            d.tube(coil.uvA(9, 1), path, 8);
            // 風を切る弧
            for (int i = 0; i < 2; i++) d.at(hand.add(0, 0.5 + 0.1 * i, 0)).rotY(-(a * Mth.RAD_TO_DEG) + 90 - i * 150).slash(FxStyle.tile("wind").uvA(1.4F, 1).ramp(KASUMI).glow(0.1F).bloom(0).lit(0.4F).alpha(0.55F * in).edge(0.3F, 0.3F).edgeSoft(0.2F).soft(0), rad * 0.8F, rad * 1.25F, -100, 0);
            path.clear();
            bend(hand, hand.lerp(heap(), 0.4).add(fwd.scale(-0.5)), heap().add(0, 0.2, 0), 0.13F);
            d.tube(coil.uvA(5, 1), path, 8);
            heapUp(d, q);
        }

        /** 飛んでいく先の輪 */
        private void loop(FxDraw d, Vec3 p, float q) {
            path.clear();
            float rad = 1.5F * k + 0.02F * (q - THROW) * (q - THROW) * k;
            for (int i = 0; i <= 18; i++) {
                float th = i / 18F * Mth.TWO_PI + q * 0.9F;
                path.add(p.add(fwd.scale(Mth.cos(th) * rad + rad)).add(side.scale(Mth.sin(th) * rad)).add(0, 0.25 * Mth.sin(th * 2 + q), 0), 0.22F * k);
            }
            d.tube(coil.uvA(8, 1), path, 7);
        }

        /** 足もとに溜まる綱の輪。引いた分だけ増える */
        private void heapUp(FxDraw d, float q) {
            Vec3 h = heap();
            float n = q < THROW ? 3 : 1 + Math.min(4, pulls * 0.8F + (rush >= 0 ? 1 : 0));
            path.clear();
            int steps = Math.round(n * 16);
            for (int i = 0; i <= steps; i++) {
                float t = i / 16F, th = t * Mth.TWO_PI, rr = 0.78F - 0.40F * Math.abs(t % 2 - 1) + 0.08F * Mth.sin(t * 7);
                path.add(h.add(Mth.cos(th) * rr + 0.12 * Mth.sin(t * 2.3F), 0.10 + 0.085 * t + 0.03 * Math.sin(th * 3), Mth.sin(th) * rr + 0.10 * Mth.cos(t * 3.1F)), 0.10F);
            }
            d.tube(coil.uvA(n * 4, 1), path, 7);
        }

        /** 大杭と、巻きつく綱 */
        private void pole(FxDraw d, float i, float gone) {
            Vec3 p = pole();
            float up = CoreCurve.back(CoreCurve.clamp((i + 1) / 5F)), sink = CoreCurve.in((gone - 0.3F) / 0.6F);
            if (sink >= 1) return;
            d.at(p.add(0, -2.6 * (1 - up) - 2.8 * sink, 0)).litFrom(p.add(0, 2.2, 0)).face(fwd.scale(-1)).rotX(-5).scale(0.62F);
            stake.draw(d, turf());
            float turns = i < 8 ? 0 : 0.4F + 1.2F * CoreCurve.out((i - 8) / 4F) + 1.3F * CoreCurve.smooth((i - 14) / 6F);
            if (turns <= 0) return;
            path.clear();
            int n = Math.round(turns * 14);
            float base = (float) Math.atan2(fwd.z, fwd.x), tight = 0.40F - 0.05F * CoreCurve.out((i - 21) / 2F);
            for (int s = 0; s <= n; s++) {
                float t = s / 14F, th = base + t * Mth.TWO_PI;
                path.add(p.add(Mth.cos(th) * tight, 1.15 - 0.22 * t - 2.8 * sink, Mth.sin(th) * tight), 0.13F);
            }
            // 余った端は手へ、結び終われば地へ垂れる
            Vec3 last = path.point(path.size() - 1);
            if (i < 27 && !FxAnchor.firstPerson(who)) path.add(bone("hand_r", d.partial()), 0.12F);
            else {
                path.add(last.add(fwd.scale(-0.25)).add(0, -0.35, 0), 0.12F);
                path.add(new Vec3(last.x - fwd.x * 0.45, p.y + 0.12 - 2.8 * sink, last.z - fwd.z * 0.45), 0.12F);
            }
            d.tube(coil.uvA(turns * 4 + 2, 1), path, 7);
        }

        /** 引く拍の目印。輪が手もとへ締まり、綱がぴんと鳴る所で消える */
        private void beat(FxDraw d, float q, float partial) {
            float i = q - pullAge;
            if (i < 3 || i > 13) return;
            float t = (i - 3) / (TAP - 3F), size = t < 1 ? Mth.lerp(CoreCurve.smooth(t), 1.25F, 0.34F) : 0.34F + 0.10F * (t - 1);
            boolean fp = FxAnchor.firstPerson(who);
            Vec3 p = fp ? who.getEyePosition(partial).add(who.getViewVector(partial).scale(1.5)).add(0, -0.42, 0) : bone("hand_l", partial).add(fwd.scale(0.35));
            d.billboard(ring.brush(1, 0.2F).alpha(t < 1 ? 0.35F + 0.65F * t : Math.max(0, 1 - (t - 1) * 1.6F)).heat(t < 0.75F ? 0.6F : 1.4F), p, size * (fp ? 0.42F : 1), 0);
        }
    }
}
