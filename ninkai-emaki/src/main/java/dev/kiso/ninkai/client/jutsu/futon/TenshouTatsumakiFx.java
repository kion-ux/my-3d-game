package dev.kiso.ninkai.client.jutsu.futon;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.futon.TenshouTatsumaki;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

import static dev.kiso.ninkai.jutsu.pack.futon.TenshouTatsumaki.*;

/**
 * 風遁・天昇大竜巻の見た目。
 * 題: 天気が一匹の生き物になる。雲の天井そのものが首を垂れ、地の砂が背伸びをして、二つが触れる。
 * 流れ: 両手が空を掴んで引く → 天井が渦を巻き、漏斗がためらいながら降りる → 地の砂が立ち上がる → 触れた瞬間に止め絵・影絵・版画 → 柱が立ち、瓦礫と敵を抱えて回る → 目の中から見上げる青空の円 → 遠景の小さな術者 → 10秒歩いて、根元から崩れ、運んだ物がすべて降る
 * 見せ場: 触れる一瞬と、内側から稲妻に照らされる雲の柱
 */
final class TenshouTatsumakiFx {
    private static final SkyTone ARE = SkyTone.of(0x0E1C26, 0x35525A, 0xE9CF86).cloud(0.93F, 0x12212A, 0xC9D6AE).swirl(1).streak(0x9DB49E, 0.26F).glow(0xFFEFAE, 0.50F).land(0xC2CFA6, 0.52F, 0.24F).dim(0.36F).haze(0.25F);
    private static final Kage SUMI = Kage.of(0xF3E9C6, 0x0B1418, 0x5D7F7C, 2).then(0x1C343A, 0xF6EDC8, 0xFFFFFF, 2);
    private static final FxRamp INAZUMA = FxRamp.stops(0F, 0x6A5A2A, 0.35F, 0xE0B85A, 0.65F, 0xFFEFB4, 1F, 0xFFFFFF);
    private static final FxRamp AO = FxRamp.stops(0F, 0x3E8CD8, 0.5F, 0x74B8F0, 1F, 0xD8F0FF);

    private TenshouTatsumakiFx() {}

    static void register() {
        FxRegistry.register("futon/tenshou_tatsumaki/yobi", TenshouTatsumakiFx::yobi);
        FxRegistry.registerEntity("futon/tenshou_tatsumaki/hashira", (JutsuZone e) -> new Hashira(e));
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    // ------------------------------------------------------------ 形の式（futon_tatsu.glsl と同じ）

    /** 回りの時計。降りる間はゆっくり、触れた瞬間に息を止め、そのあと一気に速まる */
    static float clock(float t) {
        if (t < FURE) return t * 0.55F;
        float a = Math.max(0, t - FURE - 4);
        return FURE * 0.55F + a * 1.25F;
    }

    /** 漏斗の先の高さ（天井に対する割合）。一度ためらって戻り、それから一気に降りる */
    static float tip(float t) {
        float a = 0.30F * CoreCurve.smooth((t - 6) / 11) - 0.07F * Mth.sin(Mth.PI * CoreCurve.clamp((t - 17) / 8)) + 0.42F * CoreCurve.in((t - 23) / (FURE - 23F)) * 0.98F;
        return t < FURE ? 0.98F - a : 0.27F * (1 - CoreCurve.out((t - FURE - 4) / 3));
    }

    static Vec3 sway(float h, float T, float H) {
        float k = Mth.clamp(h / 0.30F, 0, 1), q = Mth.clamp((h - 0.72F) / 0.28F, 0, 1);
        k = k * k * (3 - 2 * k) * (1 - 0.75F * q * q * (3 - 2 * q)) * H;
        return new Vec3(k * (0.105F * Mth.sin(h * 4.3F - T * 0.052F) + 0.035F * Mth.sin(h * 9.1F - T * 0.09F)), h * H, k * (0.090F * Mth.cos(h * 3.7F - T * 0.044F) + 0.030F * Mth.sin(h * 8.3F - T * 0.08F + 1)));
    }

    // ------------------------------------------------------------ 雲の柱

    static final class Hashira extends BodyFx<JutsuZone> implements KazeGl.Scene {
        /** 太さの倍率, 回る速さ, でこぼこ, 種 / 千切れ, 天井の千切れ, 暗さ */
        private static final float[][] LAYERS = {
            {0.40F, 0.250F, 0.07F, 5.1F, 0.22F, 0.30F, 0.16F},
            {0.64F, -0.105F, 0.10F, 3.7F, 0.33F, 0.36F, 0.10F},
            {0.85F, 0.150F, 0.12F, 2.3F, 0.41F, 0.42F, 0.03F},
            {1.06F, 0.112F, 0.15F, 1.0F, 0.51F, 0.50F, -0.05F}};
        private final float H, r0, r1, wide;
        private final KazeGl.Mesh maku = new KazeGl.Mesh(false), gareki = new KazeGl.Mesh(true);
        private int pieces;
        private boolean closed, started;
        private float soilR = 0.62F, soilG = 0.52F, soilB = 0.38F;
        private FxGround ground;
        private Vec3 measured = Vec3.ZERO;
        private final float[] rai = new float[12];
        private FxRamp dust;

        Hashira(JutsuZone e) {
            super(e);
            H = Math.max(6, e.fxParam());
            float k = Mth.clamp(H / TAKASA, 0.3F, 1);
            r0 = 5.2F * Math.max(0.6F, k);
            r1 = 16.5F * k;
            wide = H < TAKASA ? r1 * 1.6F : 74;
            dust = c.dustRamp(e.position());
            int rgb = dust.at(0.72F);
            soilR = (rgb >> 16 & 255) / 255F;
            soilG = (rgb >> 8 & 255) / 255F;
            soilB = (rgb & 255) / 255F;
            if (!KazeGl.usable()) return;
            int cols = 60, rows = 54;
            for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) for (int q = 0; q < 4; q++) maku.vertex((i + (q == 1 || q == 2 ? 1 : 0)) / (float) cols, (j + (q >= 2 ? 1 : 0)) / (float) rows, 0, 0, 0, 1, 0, 0, 0, 1);
            carry();
            KazeGl.add(this);
            started = true;
        }

        // ---- 運ばれる物

        private static TextureAtlasSprite sprite(String id) {
            return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.parse(id));
        }

        private void carry() {
            box(gareki);
            gareki.upload(true);
            RandomSource r = RandomSource.create(e.seed());
            List<float[]> out = new ArrayList<>();
            TextureAtlasSprite turf = sprite("minecraft:block/grass_block_side"), soil = sprite("minecraft:block/dirt"), kawara = sprite("minecraft:block/deepslate_tiles"), ita = sprite("minecraft:block/spruce_planks"), maruta = sprite("minecraft:block/spruce_log"), ishi = sprite("minecraft:block/cobblestone"), tatami = sprite("ninkai:block/yuka/tatami_single_0"), shu = sprite("ninkai:block/yashiro/shu");
            // 足もとの土地の物を混ぜる
            List<TextureAtlasSprite> land = new ArrayList<>();
            BlockModelShaper shaper = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper();
            boolean grassy = false;
            for (int i = 0; i < 24; i++) {
                BlockPos p = BlockPos.containing(e.position().add(r.nextInt(17) - 8, 0, r.nextInt(17) - 8));
                for (int y = 4; y > -5; y--) {
                    BlockState b = c.level.getBlockState(p.above(y));
                    if (b.isAir() || b.getCollisionShape(c.level, p).isEmpty()) continue;
                    boolean g = b.is(Blocks.GRASS_BLOCK);
                    grassy |= g;
                    land.add(g ? turf : shaper.getParticleIcon(b));
                    break;
                }
            }
            if (land.isEmpty()) land.add(soil);
            float big = Mth.clamp(H / TAKASA, 0.35F, 1);
            for (int i = 0; i < 46; i++) {
                float seed = r.nextFloat(), ring = 0.92F + 0.75F * r.nextFloat(), y = (i + r.nextFloat()) / 46F, a = i * 2.39996F, sp = 0.078F + 0.030F * r.nextFloat(), s = (0.62F + 0.40F * r.nextFloat()) * big;
                switch (i % 6) {
                    case 0, 3 -> { // 土ごと抉れた塊。上は草、下は土と石
                        TextureAtlasSprite top = land.get(r.nextInt(land.size()));
                        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int q = -2; q <= 0; q++) {
                            float d = x * x + z * z + q * q * 2.2F + r.nextFloat() * 2.2F;
                            if (d > 4.6F) continue;
                            piece(out, ring, y, a, sp, x * s, q * s, z * s, s * (0.98F + 0.1F * r.nextFloat()), q == 0 ? top : r.nextInt(3) == 0 ? ishi : grassy ? soil : top, seed);
                        }
                    }
                    case 1 -> { // 剥がれた瓦屋根
                        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) {
                            if (r.nextInt(6) == 0) continue;
                            piece(out, ring, y, a, sp, x * s, z * s * 0.5F, z * s, s, kawara, seed);
                            if (r.nextInt(3) > 0) piece(out, ring, y, a, sp, x * s, z * s * 0.5F - s * 0.7F, z * s, s * 0.7F, ita, seed);
                        }
                    }
                    case 2 -> { // 根こそぎの丸太
                        int n = 4 + r.nextInt(3);
                        for (int x = 0; x < n; x++) piece(out, ring, y, a, sp, (x - n / 2F) * s * 0.8F, 0, 0, s * 0.8F, maruta, seed);
                    }
                    case 4 -> { // 畳
                        for (int x = 0; x < 2; x++) for (int z = 0; z < 4; z++) piece(out, ring, y, a, sp, (x - 0.5F) * s * 0.5F, 0, (z - 1.5F) * s * 0.5F, s * 0.5F, tatami, seed);
                    }
                    default -> { // 折れた鳥居の柱
                        for (int x = 0; x < 6; x++) piece(out, ring, y, a, sp, (x - 2.5F) * s * 0.6F, 0, 0, s * 0.6F, shu, seed);
                    }
                }
            }
            // こまかい欠片。根元ほど多い
            for (int i = 0; i < 620; i++) {
                float u = r.nextFloat();
                piece(out, 0.85F + 0.95F * u * u + 0.5F * r.nextFloat(), r.nextFloat(), r.nextFloat() * 6.283F, 0.07F + 0.06F * r.nextFloat(), 0, 0, 0, (0.10F + 0.30F * r.nextFloat() * r.nextFloat()) * Math.max(0.6F, big), r.nextInt(4) == 0 ? ita : land.get(r.nextInt(land.size())), r.nextFloat());
            }
            pieces = out.size();
            float[] v = new float[pieces * KazeGl.Mesh.I];
            for (int i = 0; i < pieces; i++) System.arraycopy(out.get(i), 0, v, i * KazeGl.Mesh.I, KazeGl.Mesh.I);
            gareki.instances(v, pieces, true);
        }

        private static void piece(List<float[]> out, float ring, float y, float a, float speed, float x, float py, float z, float size, TextureAtlasSprite s, float seed) {
            out.add(new float[]{ring, y, a, speed, x, py, z, size, s.getU0(), s.getV0(), s.getU1() - s.getU0(), seed});
        }

        private static void box(KazeGl.Mesh m) {
            for (int f = 0; f < 6; f++) {
                int ax = f / 2, s = f % 2 == 0 ? 1 : -1, u = (ax + 1) % 3, w = (ax + 2) % 3;
                // 横の面で、絵の上下が立つように
                if (ax == 0) { u = 2; w = 1; }
                if (ax == 2) { u = 0; w = 1; }
                float[] n = new float[3];
                n[ax] = s;
                for (int q = 0; q < 4; q++) {
                    float a = q == 1 || q == 2 ? 0.5F : -0.5F, b = q >= 2 ? 0.5F : -0.5F;
                    float[] p = new float[3];
                    p[ax] = s * 0.5F;
                    p[u] = a;
                    p[w] = b;
                    m.vertex(p[0], p[1], p[2], n[0], n[1], n[2], 0.02F + 0.96F * (a + 0.5F), 0.02F + 0.96F * (0.5F - b), 0, 1);
                }
            }
        }

        // ---- 毎tick

        @Override
        protected void update() {
            Vec3 p = e.position();
            if (ground == null || measured.distanceToSqr(p) > 6) {
                ground = FxGround.around(c.level, p, 22);
                measured = p;
            }
            if (e.ending()) {
                if (age % 3 == 0 && e.fade(0) < 0.5F) Kaze.dust(c, dust, 2.2F).at(p.add(0, 0.4, 0)).ring(9, 5).outward().speed(0.06F, 0.2F).life(22, 36).burst(3);
                return;
            }
            boolean stands = age >= FURE;
            float k = Mth.clamp(H / TAKASA, 0.4F, 1);
            if (!stands) {
                // 地の砂が背伸びをする
                if (age > 8) Kaze.dust(c, dust, 1.3F).at(p.add(0, 0.2, 0)).ring(5.5F, 2.5F).inward().speed(0.10F, 0.24F).lift(0.05F).life(14, 22).burst(3);
                return;
            }
            // 裾: 地をはって外へ流れ、柱に吸い上げられる砂
            Kaze.dust(c, dust, 2.1F * k).at(p.add(0, 0.5, 0)).ring(r0 * 1.6F, 2.5F).tangent().speed(0.35F, 0.7F).lift(0.08F).drag(0.90F).life(16, 28).burst(3);
            if (age % 2 == 0) c.emit("kusa").ramp(Kaze.leafy(c, p)).matte().at(p.add(0, 0.4, 0)).ring(12, 5).tangent().speed(0.5F, 0.9F).lift(0.12F).drag(0.96F).turbulence(0.03F, 0.5F).life(18, 32).size(0.08F, 0.16F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(3);
            for (int i = 0; i < 3; i++) rai[i * 4 + 3] *= 0.62F;
            // 内側の稲妻
            int n = age - FURE;
            if (n < 3 || (n > 8 && hash(e.seed() % 997 + n) > 0.90F)) {
                int slot = n % 3;
                float h = 0.18F + 0.66F * hash(n * 7 + 1);
                Vec3 s = sway(h, clock(age), H);
                rai[slot * 4] = (float) s.x;
                rai[slot * 4 + 1] = (float) s.y;
                rai[slot * 4 + 2] = (float) s.z;
                rai[slot * 4 + 3] = n < 3 ? 1.1F : 0.85F;
                if (n > 8) NkSounds.play(c.level, p.add(s), "futon.tenshou_tatsumaki.rai", 3.2F, 0.85F + 0.3F * hash(n));
                Vec3 a = sway(Math.max(0.05F, h - 0.22F), clock(age), H), b = sway(Math.min(0.95F, h + 0.22F), clock(age), H);
                float ra = Mth.lerp(h, r0, r1) * 0.7F;
                int seed = e.seed() + n;
                FxStyle arc = FxStyle.strip().ramp(INAZUMA).heat(1.2F).bloom(1.0F).soft(0);
                c.draw(5, (d, t, q) -> {
                    if (t > 0.35F && t < 0.5F) return;
                    Vec3 o = e.getPosition(d.partial());
                    double an = hash(seed) * 6.28;
                    d.bolt(arc.alpha(1 - t), o.add(b).add(Math.cos(an) * ra, 0, Math.sin(an) * ra), o.add(a).add(Math.cos(an + 1.4) * ra, 0, Math.sin(an + 1.4) * ra), 0.16F, 0.16F, 4, seed + (int) (q / 2));
                    d.light(o.add(s), 26, 0xFFE9A8, 1.6F * (1 - t));
                });
            }
            if (age % 5 == 0) FxScreen.shake(0.10F, 7, p, 34);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = age + partial;
            Vec3 p = e.getPosition(partial);
            float gone = e.ending() ? e.fade(partial) : 0, k = Mth.clamp(H / TAKASA, 0.4F, 1);
            if (t > FURE + 3 && ground != null) {
                // 地形をなめる砂の裾
                float in = CoreCurve.out((t - FURE - 3) / 8), out = CoreCurve.smooth(gone * 2.2F);
                if (out >= 1) return;
                FxStyle low = FxStyle.tile("smoke", "noise").uvA(9, 1.2F).scrollA(-0.022F, -0.012F).uvB(6, 1).scrollB(-0.035F, -0.02F).ramp(dust).matte().edge(0, 0.42F).edgeSoft(0.20F).soft(0.6F);
                // 裾は、丘ではなく、千切れた砂の輪が重なったもの
                for (int i = 0; i < 4; i++) {
                    float b = 1 + 0.10F * Mth.sin(t * 0.11F + i * 2), r = (r0 * (1.25F + 0.52F * i)) * in * b * (1 + 0.8F * out);
                    d.groundRing(low.erode(0.20F + 0.09F * i + 0.7F * out).alpha(0.92F), p, r * 0.62F, r, (2.9F - 0.65F * i) * k * in * (1 - out), ground);
                }
            }
            if (t > FURE + 4 && gone < 0.55F && H > 20 && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y < p.y + H) {
                // 目の中から見える、青空の円と光の筋
                float a = CoreCurve.smooth((t - FURE - 8) / 16) * (1 - CoreCurve.smooth(gone * 3));
                d.at(p.add(0, H * 1.09, 0)).rotX(90).quad(FxStyle.disc().ramp(AO).glow(0.4F).bloom(0.3F).lit(0).soft(0).alpha(a), r1 * 0.92F, r1 * 0.92F);
            }
        }

        // ---- 毎フレーム（GPU）

        @Override
        public boolean draw(KazeGl.Frame fr) {
            if (closed) return false;
            float t = age - 1 + fr.partial, T = clock(t), gone = e.ending() ? e.fade(fr.partial) : 0, since = e.ending() ? gone * NAGORI : -1;
            Vec3 at = e.getPosition(fr.partial), sun = new Vec3(0.55, 0.42, 0.35);
            LivingEntity o = e.owner();
            // 光は、術者から見て柱の向こう側・地平近く
            if (o != null) {
                Vec3 q = at.subtract(o.position()).multiply(1, 0, 1);
                if (q.lengthSqr() > 1) sun = q.normalize().scale(0.72).add(q.normalize().cross(Kaze.UP).scale(0.58));
            }
            sun = new Vec3(sun.x, 0.36, sun.z).normalize();
            Vec3 in = fr.cam.subtract(at);
            float hc = (float) in.y / H, wide0 = Mth.lerp((float) Math.pow(Mth.clamp(hc, 0, 1), 1.55), r0, r1), eye = t > FURE + 10 && hc > -0.02F && hc < 1 ? 1 - CoreCurve.smooth((float) Math.sqrt(in.x * in.x + in.z * in.z) / wide0 / 0.45F - 1) : 0;
            float w = Stage.skyWeight(), swell = CoreCurve.back((t - FURE - 4) / 8), form = CoreCurve.smooth(t / 15), brk = gone <= 0 ? 0 : 1.42F * CoreCurve.clamp(since / 46);
            FxShader s = KazeGl.shader("futon_tatsu", "futon_tatsu");
            if (s == null) return false;
            fr.use(s, at);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            float night = Mth.lerp(w, c.level.getSkyDarken() > 4 ? 0.45F : 1, 1);
            s.set("T", T).set("Katachi", H, tip(t) * H, r0, r1).set("Kumo", wide, Mth.clamp(swell, 0, 1.15F), brk, Mth.clamp((t - FURE) / 20, 0.35F, 1) * (1 - 0.85F * eye)).set("Suna", 0F).set("Eye", eye)
                .set("Names", FxShared.tileLayer("noise"), FxShared.tileLayer("smoke"), FxShared.tileLayer("fude"), FxShared.tileLayer("wind"))
                .set("SunDir", (float) sun.x, (float) sun.y, (float) sun.z).setArray4("Rai", rai).set("RaiCol", 1.0F, 0.90F, 0.62F).set("Haze", 0.60F * night, 0.64F * night, 0.50F * night, 0.0030F)
                .set("Tsuchi", soilR * 1.18F * night, soilG * 1.12F * night, soilB * 1.05F * night).set("Fuchi", 1.0F * night, 0.94F * night, 0.74F * night);
            rgb(s, "Kage0", 0x14232B, night);
            rgb(s, "Kage1", 0x2C444D, night);
            rgb(s, "Kage2", 0x5B7B7F, night);
            rgb(s, "Kage3", 0xB4C6B4, night);
            if (maku.quads() > 0) {
                maku.upload(false);
                // 地から背伸びする砂の柱。触れたら、降りてきた雲の中へ溶ける
                float up = CoreCurve.smooth((t - 12) / (FURE - 14F)), melt = CoreCurve.smooth((t - FURE - 5) / 6);
                if (up > 0.02F && melt < 1) for (int i = 0; i < 2; i++) s0(s, up, melt, i);
                for (float[] l : LAYERS) {
                    // 目の中に立つ者には、内の2枚を外して、巻かれる物と青空を見せる
                    if (eye > 0.5F && l[0] < 0.8F) continue;
                    s.set("Layer", l[0], l[1], l[2], l[3]).set("Tear", l[4], l[5], form, l[6]);
                    maku.draw();
                }
            }
            if (t > FURE - 6 && pieces > 0) {
                FxShader g = KazeGl.shader("futon_gareki", "futon_gareki");
                if (g == null) return true;
                fr.use(g, at);
                GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + 2);
                GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId());
                int light = LevelRenderer.getLightColor(c.level, BlockPos.containing(at.add(0, 3, 0)));
                g.set("Atlas", 2).set("T", T).set("Katachi", H, 0F, r0, r1).set("Kumo", wide, 1F, 0F, Mth.clamp((t - FURE) / 20, 0.35F, 1) * (1 - 0.85F * eye)).set("Now", t - FURE).set("Kuzure", since * 1.25F, 44F, 0.0042F, 0F)
                    .set("LightOne", (float) (light >> 4 & 15), (float) (light >> 20 & 15)).set("SunDir", (float) sun.x, (float) sun.y, (float) sun.z).set("SunCol", 0.62F, 0.58F, 0.44F).set("SkyCol", 0.56F, 0.62F, 0.62F).set("Haze", 0.60F, 0.64F, 0.50F, 0.0030F);
                gareki.draw(pieces);
            }
            return true;
        }

        private void s0(FxShader s, float up, float melt, int i) {
            s.set("Suna", H * (0.36F - 0.05F * i) * up).set("Layer", 0.62F + 0.40F * i, i == 0 ? 0.26F : 0.17F, 0.12F, 7.7F + i * 2).set("Tear", 0.24F + 0.20F * i + 0.75F * melt, 1F, 1F, -0.02F);
            maku.draw();
            s.set("Suna", 0F);
        }

        private static void rgb(FxShader s, String name, int c, float k) {
            s.set(name, (c >> 16 & 255) / 255F * k, (c >> 8 & 255) / 255F * k, (c & 255) / 255F * k);
        }

        @Override
        public void end() {
            closed = true;
            if (!started) close();
        }

        @Override
        public void close() {
            maku.delete();
            gareki.delete();
        }
    }

    // ------------------------------------------------------------ 放つ場面

    private static void yobi(FxContext c) {
        Vec3 foot = c.pos, at = c.target, f = at.subtract(foot).multiply(1, 0, 1).normalize(), right = new Vec3(-f.z, 0, f.x);
        float H = c.param(0, TAKASA);
        Vec3 low = at.add(f.scale(70)).add(0, 9, 0), mid = at.add(0, H * 0.45, 0);
        // 空の渦の芯は柱の真上に
        Stage.sky(at, 230, ARE, 12, KUZURE - 16, 64).glowAt(low);
        Stage.shine(() -> low, 120, 0xFFEBB0, 0.5F, 12, 110, 40);
        if (c.entity() instanceof LivingEntity e) Bosom.keep(e, ARUKU);
        wind(c, foot, at);
        c.after(4, () -> NkSounds.play(c.level, at.add(0, H * 0.6, 0), "futon.tenshou_tatsumaki.oriru", 6F, 1F));
        c.after(FURE, () -> touch(c, at, H));
        if (c.mine()) {
            Stage.quiet(ARUKU);
            c.after(FURE - 3, () -> Stage.hush(5));
            c.after(FURE - 2, () -> Sakuga.hold(4, 0.06F));
            c.after(FURE + 2, () -> Stage.kage(SUMI, () -> at.add(0, H * 0.27, 0)));
            c.after(FURE + 6, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 9, 9, 0x10232C, 0xE9E0B4));
        }
        if (c.entity() instanceof LivingEntity e) cuts(c, e, at, f, H);
    }

    /** 放った瞬間から、野の空気がすべて柱の立つ所へ流れ始める */
    private static void wind(FxContext c, Vec3 foot, Vec3 at) {
        FxPath path = new FxPath();
        FxStyle a = Kaze.brush(Kaze.AIR, 2.6F, 0.8F, 0.05F);
        c.draw(6, 60, (d, t, age) -> {
            for (int i = 0; i < 16; i++) {
                float w = hash(i * 3 + 5), late = i * 2.3F, q = age - late;
                if (q < 0 || q > 26) continue;
                float a0 = i * 2.39996F, y = 0.6F + 5 * hash(i * 7), head = 24 - 0.82F * q;
                path.clear();
                for (int k = 0; k <= 14; k++) {
                    float u = k / 14F, r = Math.max(2.4F, head + 9 * (1 - u)), an = a0 - 1.1F * (float) Math.log(r / 24);
                    path.add(at.x + Mth.cos(an) * r, at.y + y + 0.10F * (24 - r), at.z + Mth.sin(an) * r, (0.18F + 0.22F * w) * Mth.sin(u * Mth.PI), 1);
                }
                d.ribbon(a.alpha(0.7F * CoreCurve.clamp(q / 5)).erode(0.15F + 0.85F * CoreCurve.smooth((q - 16) / 10)), path);
            }
        });
        Kaze.nabiki(c, foot, at.subtract(foot).multiply(1, 0, 1).normalize(), 100, 1.5F, 17, 1.2F, 0, 90);
    }

    private static void touch(FxContext c, Vec3 at, float H) {
        FxRamp dust = c.dustRamp(at);
        FxGround g = FxGround.around(c.level, at, 24);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(14, 1).uvB(9, 1).scrollA(0, -0.03F).ramp(dust).matte().edge(0, 0.40F).edgeSoft(0.20F).soft(0.5F);
        c.draw(4, 20, (d, t, age) -> {
            float r = 24 * CoreCurve.out(t);
            d.groundRing(ring.erode(0.10F + 0.90F * CoreCurve.smooth((t - 0.3F) / 0.7F)), at, r * 0.72F, r, 4.2F * (1 - 0.6F * t), g);
            d.warpRing(at.add(0, H * 0.25, 0), 4 + r * 1.7F, 0.86F, 0.12F, 1.1F * (1 - t));
        });
        c.after(4, () -> {
            Kaze.dust(c, dust, 2.6F).at(at.add(0, 0.6, 0)).ring(4, 2).outward().speed(0.7F, 1.5F).life(20, 34).burst(24);
            c.debris(at.add(0, 0.5, 0), Kaze.UP, 60, 0.9F, 34, 0.42F);
            FxScreen.shake(1.0F, 16, at, 100);
            if (c.mine()) FxScreen.radialBlur(0.4F, 6);
        });
        if (c.entity() instanceof LivingEntity e) {
            int[] now = {0};
            c.every(KUZURE - FURE + 40, i -> now[0] = i);
            LoopSound.follow(e, "futon.tenshou_tatsumaki.loop", 2.6F, () -> now[0] < KUZURE - FURE && e.isAlive()).fade(8, 24);
        }
    }

    private static void cuts(FxContext c, LivingEntity e, Vec3 at, Vec3 f, float H) {
        CutList l = CutList.of(e, JutsuRank.S);
        boolean roof = H < 30;
        double back = at.subtract(e.position()).multiply(1, 0, 1).length();
        // 一: 両手が空を掴む。低い所から
        l.cut(12).from(l.me(1.3, 0.35, 2.7)).to(l.me(0.9, 0.28, 2.3)).look(l.me(0, 1.9, 0)).roll(-7, -3).fov(0.04F, -0.04F);
        // 二: 背中越しに見上げる。引く腕に合わせて、天井が首を垂れる
        l.cut(27 - 12).from(l.me(0.75, 0.40, -1.9)).to(l.me(1.0, 0.32, -2.5)).look(CutList.at(at.add(0, Math.min(H * 0.8, (back + 2) * 1.10), 0))).lookTo(CutList.at(at.add(0, Math.min(H * 0.6, (back + 2) * 0.88), 0))).fov(0.22F, 0.14F).roll(6, 0).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 6, 0x14242C);
        // 三: 真横の引き。天の先と地の先が、触れる
        int lr = l.side(at, 40, 8, 10, at.add(0, H * 0.5, 0));
        if (roof) l.cut(49 - 27).from(l.me(-1.2, 1.2, -3)).to(l.me(-1.6, 1.0, -3.6)).look(CutList.at(at.add(0, H * 0.4, 0)));
        else l.cut(49 - 27).from(l.aim(at, lr * 40, 6, 12)).to(l.aim(at, lr * 37, 5, 10)).look(CutList.at(at.add(0, H * 0.38, 0))).lookTo(CutList.at(at.add(0, H * 0.42, 0))).fov(0.06F, 0.0F).roll(lr * -2, 0).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 6, 0xE6DDB0);
        // 四: 巻き上げられた者の肩越しに、遠ざかる地面
        CutList.Spot prey = prey(c, e, at);
        l.cut(68 - 49).from(() -> {
            Vec3 p = prey.get(), o = at.subtract(p).multiply(1, 0, 1), n = o.lengthSqr() < 0.1 ? f : o.normalize();
            return p.add(n.scale(-4.6)).add(n.cross(Kaze.UP).scale(2.0)).add(0, 2.4, 0);
        }).look(() -> prey.get().add(0, -0.6, 0)).fov(0.16F, 0.08F).roll(-12, 8).ease(CutList::linear).free().wipe(Sakuga.Wipe.YABURE, 6, 0xD8D2AC);
        // 五: 目の中。青空の円と、回る壁
        if (!roof) l.cut(86 - 68).from(CutList.at(at.add(f.scale(-1.6)).add(0, 1.6, 0))).to(CutList.at(at.add(f.scale(-0.6)).add(0, 7.5, 0))).look(CutList.at(at.add(f.scale(3.0)).add(0, H, 0))).roll(0, 50).fov(0.14F, -0.10F).ease(CutList::linear).free().wipe(Sakuga.Wipe.HIKARI, 6, 0xE8F4FF);
        // 六: 青空の円を抜けて、雲の上。回る雲の海に、ぽっかりと目が開いている
        if (!roof) l.cut(98 - 86).from(CutList.at(at.add(f.scale(-26)).add(0, H + 24, 0))).to(CutList.at(at.add(f.scale(-40)).add(0, H + 36, 0))).look(CutList.at(at.add(f.scale(4)).add(0, H + 4, 0))).roll(10, -4).fov(0.10F, 0.04F).free();
        // 七: 遠景。小さな術者と、雲を背負って立つ柱
        int far = l.side(at, 13, 7, back + 24, e.position().add(0, 1, 0), at.add(0, 4, 0));
        l.cut(114 - (roof ? 68 : 98)).from(l.aim(at, far * 16, 9.5, back + 25)).to(l.aim(at, far * 10, 7.0, back + 19)).look(CutList.at(at.add(0, H * 0.34, 0))).fov(0.02F, 0.0F).roll(far * -2, 0).ease(CutList::linear).free().wipe(Sakuga.Wipe.KIRI, 7, 0xF2E8BC);
        // 八: 引く手に従って歩き出す
        l.cut(ARUKU - 114).from(l.me(1.5, 0.5, -2.7)).to(l.me(2.0, 0.6, -3.5)).look(CutList.at(at.add(0, Math.min(H * 0.5, 0.5 + (back + 3) * 0.56), 0))).fov(0.10F, 0.04F).roll(5, 0);
        l.out(12);
        l.gaze(3, 9, () -> at.add(0, H * 0.75, 0), 0.8F, 3, 0).gaze(20, 12, () -> at.add(0, H * 0.32, 0), 0.9F, -2, 0).gaze(FURE + 4, 4, () -> at.add(0, H * 0.35, 0), 0.85F, 4, 1.4F).gaze(56, 12, prey::get, 0.75F, -2, 0).gaze(78, 12, () -> at.add(0, H * 0.8, 0), 0.7F, 2, 0).gaze(98, 10, prey::get, 0.7F, -2, 0).gaze(112, 22, null, 0);
        l.play();
    }

    /** 巻き上げられた者を1人選んで追う。いなければ、漂う瓦礫の軌道 */
    private static CutList.Spot prey(FxContext c, LivingEntity me, Vec3 at) {
        LivingEntity[] who = {null};
        long from = c.level.getGameTime();
        return () -> {
            if (who[0] == null || !who[0].isAlive()) {
                who[0] = null;
                for (LivingEntity x : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(11, 3, 11).expandTowards(0, 22, 0))) if (x != me && !x.isSpectator() && (who[0] == null || x.getY() > who[0].getY())) who[0] = x;
            }
            if (who[0] != null) return who[0].getPosition(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)).add(0, 1, 0);
            float t = c.level.getGameTime() - from + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            return at.add(Mth.cos(t * 0.12F) * 7, 5 + t * 0.06, Mth.sin(t * 0.12F) * 7);
        };
    }
}
