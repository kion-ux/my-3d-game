package dev.kiso.ninkai.client.jutsu.futon;

import static dev.kiso.ninkai.jutsu.pack.futon.Nagi.*;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxQuality;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.futon.Nagi;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/**
 * 風遁・凪・一太刀の見た目。
 * 題: 風が止まった一枚の絵。靡いたまま止まった芒、宙の雨粒、紅葉、入道雲。それを一本の線が横に渡る。
 * 流れ: 溜めの間に風が弱まり、雨の筋が縮んで玉になる → 雨粒ごしの術者 → 足だけ → すれ違い、版画の一線 → 鍔鳴り、何も起きない → 雲がずれる → 芒と木が同じ高さで落ちる → 風が帰り、斬り口から紅葉が噴く
 * 見せ場: 鍔鳴りのあとの静けさの中で、遠くの入道雲がゆっくり二つにずれていく引き
 */
final class NagiFx {
    private static final SkyTone SORA = SkyTone.of(0x5F7482, 0xA9B9BE, 0xEFE9D8).glow(0xFFF6DE, 0.34F).land(0xDCE4E2, 0.42F, 0.30F).dim(0.05F).haze(0.10F);
    /** 影絵: 墨の地に生成りの人と、白い一線。逆にして一こま */
    private static final Kage SUMI = Kage.of(0x0E1216, 0xEFE8D6, 0xFFFFFF, 2).flip(1);
    private static final FxRamp HA = FxRamp.stops(0F, 0x6F7F88, 0.35F, 0xC3CFD0, 0.7F, 0xF6F7F2, 1F, 0xFFFFFF);
    private static final FxRamp MOMIJI = FxRamp.stops(0F, 0x3A0610, 0.35F, 0x8E1418, 0.65F, 0xD2381E, 0.88F, 0xF08A3C, 1F, 0xFFD890);
    private static final Map<Integer, Butai> LIVE = new HashMap<>();
    /** 入道雲の塊（横, 高さ, 奥, 半径） */
    private static final float[] KUMO = {-50, 9, 2, 13, -34, 11, -3, 17, -14, 12, 3, 20, 10, 12, -4, 21, 33, 11, 2, 18, 52, 9, -2, 13, -40, 24, 0, 13, -22, 31, 2, 19, 2, 34, -3, 23, 25, 30, 2, 18, 43, 23, 0, 12,
        -14, 51, 0, 16, 7, 57, 1, 19, 24, 48, -1, 13, -4, 71, 0, 13, 13, 74, 1, 12, -30, 45, 2, 10, 6, 84, 0, 7};
    /** 雲までの遠さと、斬り口の傾き（度）と高さ */
    private static final float TOOI = 118, KATAMUKI = 8.5F, KIRIME = 37;

    private NagiFx() {}

    static void register() {
        ChargeFx.register("futon/nagi", NagiFx::charge);
        FxRegistry.register("futon/nagi/call", NagiFx::call);
        FxRegistry.register("futon/nagi/kizu", NagiFx::kizu);
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    // ------------------------------------------------------------ 溜め: 風が止んでいく

    private static void charge(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        if (c.entity() == null) return;
        Vec3 look = c.entity().getLookAngle().multiply(1, 0, 1);
        Butai b = open(c, look.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : look.normalize());
        b.level = level;
        nodes.add(new FxNode(-1) {
            @Override
            public void kill() {
                b.level = null;
                b.loose = FxEngine.ticks();
                super.kill();
            }
        });
        NkSounds.play(c.level, c.pos.add(0, 1, 0), "futon.nagi.yamu", 1.6F, 1F);
    }

    private static Butai open(FxContext c, Vec3 f) {
        Butai old = LIVE.get(c.entity() == null ? -1 : c.entity().getId());
        if (old != null) old.dead = true;
        Butai b = new Butai(c, f);
        LIVE.put(b.id, b);
        return b;
    }

    // ------------------------------------------------------------ 放つ

    private static void call(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Butai b = LIVE.get(e.getId());
        if (b == null || b.dead || b.t0 >= 0 || b.from.distanceToSqr(c.pos) > 36) b = open(c, c.dir);
        b.release(c, e);
    }

    /** 止まった舞台のすべて。溜めで生まれ、奥義が終わるまで一つ */
    private static final class Butai implements KazeGl.Scene {
        final FxContext c;
        final int id;
        final Vec3 from;
        Vec3 f, right;
        final long born = FxEngine.ticks();
        long t0 = -1, loose = -1;
        boolean dead;
        @Nullable ChargeFx.Level level;
        final KazeGl.Mesh kusa = new KazeGl.Mesh(true), ame = new KazeGl.Mesh(true), hero = new KazeGl.Mesh(true), ha = new KazeGl.Mesh(true), haHero = new KazeGl.Mesh(true);
        final Kumo kumo;
        int nKusa, nAme, nHero, nHa, nHaHero;
        final FxGround ground;
        final double foot;
        final Sky sky;
        /** 時計。前の tick と今の tick */
        float wind0, wind1, fall0, fall1, calm0, calm1, iro0 = 1, iro1 = 1;
        final List<Ki> trees = new ArrayList<>();

        Butai(FxContext c, Vec3 f) {
            this.c = c;
            this.f = f;
            id = c.entity() == null ? -1 : c.entity().getId();
            ground = FxGround.around(c.level, c.pos, HABA + 4);
            foot = ground.height(c.pos.x, c.pos.z);
            from = new Vec3(c.pos.x, foot, c.pos.z);
            right = new Vec3(-f.z, 0, f.x);
            sky = Stage.sky(from, 190, SORA, 26, -1, 70).glowAt(from.add(f.scale(90)).add(right.scale(46)).add(0, 62, 0));
            boolean open = c.level.canSeeSky(BlockPos.containing(from.add(0, 2.2, 0))) || c.level.canSeeSky(BlockPos.containing(from.add(f.scale(5)).add(0, 3, 0)));
            kumo = open ? new Kumo(this) : null;
            if (KazeGl.usable()) {
                no();
                shizuku();
                KazeGl.add(this);
                if (kumo != null) KazeGl.addClear(kumo);
            }
            c.every(100000, i -> tick()).age = 0;
        }

        /** 放ってからの tick。まだなら負 */
        float t(float partial) {
            return t0 < 0 ? -1 : FxEngine.ticks() - t0 + partial;
        }

        boolean over() {
            long now = FxEngine.ticks();
            return dead || t0 >= 0 && now - t0 > OWARI + 96 || t0 < 0 && loose >= 0 && now - loose > 46 || now - born > 6000;
        }

        void tick() {
            if (over()) return;
            float t = t(0);
            wind0 = wind1;
            fall0 = fall1;
            calm0 = calm1;
            iro0 = iro1;
            if (t0 >= 0) calm1 = t >= HIRAKU ? 0 : Math.min(1, calm1 + 0.03F + (1 - calm1) * 0.30F);
            else if (level != null) calm1 = Math.max(calm1, CoreCurve.smooth(level.at(1) * 1.04F));
            else if (FxEngine.ticks() - loose > 8) calm1 = Math.max(0, calm1 - 0.12F); // 崩された
            if (calm1 > 0.985F) calm1 = 1;
            float a = t - HIRAKU, blow = t >= HIRAKU ? 3.6F * (float) Math.exp(-a * 0.035F) + 0.55F : 1.7F * (1 - calm1);
            wind1 += blow;
            fall1 += 0.62F * (1 - calm1) * (t >= HIRAKU ? 0 : 1);
            iro1 = t >= HIRAKU ? Math.min(1, iro1 + 0.05F) : Mth.lerp(calm1, 1, 0.30F);
        }

        void release(FxContext c, LivingEntity e) {
            t0 = FxEngine.ticks();
            f = c.dir;
            right = new Vec3(-f.z, 0, f.x);
            Vec3 foe = c.target;
            boolean ki = c.param(0, 0) > 0.5F;
            Entity target = Nagi.foe(c.level, (int) c.param(1, -1));
            Bosom.keep(e, OWARI + 20);
            if (c.mine()) {
                Stage.quiet(OWARI);
                // 踏み込みのたびに途切れる守りを、カットがまだ流れている時だけ結び直す
                for (int k : new int[]{MAAI + 2, HITOTACHI + 2}) c.after(k, () -> {
                    if (CameraCinematic.cutting()) PacketDistributor.sendToServer(new CutGuard.CutPayload(true));
                });
                c.after(HITOTACHI - 3, () -> Sakuga.hold(3, 0.05F));
                c.after(HITOTACHI, () -> Stage.kage(SUMI, () -> e.position().add(0, 1, 0)));
                c.after(HITOTACHI + 3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 8, 6, 0x15191D, 0xF1EBDA));
                for (int k : new int[]{2, 19, 42, 53, 72}) c.after(k, () -> NkSounds.play(c.level, e.position(), "futon.nagi.kodou", 1.1F, 1F));
            }
            // 主役の雨粒と紅葉: 一枚目のカメラのすぐ前
            RandomSource r = RandomSource.create(7);
            List<float[]> drops = new ArrayList<>(), leaf = new ArrayList<>();
            drops.add(drop(from, 0.44, 1.52, 2.62, 0.125F));
            drops.add(drop(from, 1.16, 1.18, 2.70, 0.070F));
            drops.add(drop(from, 0.10, 1.96, 2.40, 0.055F));
            drops.add(drop(from, 0.80, 0.92, 2.35, 0.040F));
            for (int i = 0; i < 26; i++) drops.add(drop(from, r.nextDouble() * 3.4 - 1.2, 0.5 + r.nextDouble() * 1.9, 0.9 + r.nextDouble() * 2.2, 0.018F + 0.030F * r.nextFloat()));
            // 二枚目: 足もとに止まった紅葉
            leaf.add(leaf(from, 0.62, 0.34, 1.75, 0.15F, 0.4F));
            leaf.add(leaf(from, -0.40, 0.62, 2.6, 0.12F, -0.7F));
            leaf.add(leaf(from, 1.02, 1.96, 1.9, 0.10F, 0.9F));
            hero(drops, leaf);
            FxNode[] once = {null};
            // 四枚目: 納める術者の前に止まっている一枚
            c.after(HITOTACHI + 2, () -> {
                Vec3 p = new Vec3(e.getX(), ground.height(e.getX(), e.getZ()), e.getZ());
                List<float[]> d = new ArrayList<>(drops), l = new ArrayList<>(leaf);
                l.add(leaf(p, -0.62, 1.10, 1.62, 0.135F, 0.25F));
                l.add(leaf(p, 1.55, 1.02, 0.4, 0.11F, -0.5F));
                d.add(drop(p, 0.10, 1.06, 1.95, 0.075F));
                d.add(drop(p, 0.86, 1.00, 1.75, 0.055F));
                d.add(drop(p, -1.02, 0.98, 1.80, 0.060F));
                for (int i = 0; i < 22; i++) d.add(drop(p, r.nextDouble() * 4 - 2, 0.75 + r.nextDouble() * 0.6, 0.6 + r.nextDouble() * 2.0, 0.018F + 0.026F * r.nextFloat()));
                hero(d, l);
            });
            c.after(HITOTACHI, () -> kiru(c, e));
            c.after(TSUBA, () -> tsuba(c, e));
            c.after(ZURE, () -> NkSounds.play(c.level, from.add(f.scale(40)).add(0, 14, 0), "futon.nagi.zure", 5F, 1F));
            c.after(KUSA - 1, () -> {
                for (Nagi.Ki k : ki ? Nagi.kigi(c.level, from) : List.<Nagi.Ki>of()) trees.add(new Ki(this, k, trees.size()));
            });
            c.after(KUSA, () -> NkSounds.play(c.level, e.position().add(0, 1, 0), "futon.nagi.kusa", 2.2F, 1F));
            c.after(HIRAKU, () -> kaeru(c, e));
            c.after(OWARI + 8, sky::end);
            cuts(c, e, foe, target);
        }

        // ---- 芒の野

        private void no() {
            for (int b = 0; b < 8; b++) {
                float an = b * 2.39996F, dx = Mth.cos(an), dz = Mth.sin(an), len = 0.70F + 0.30F * hash(b + 3), off = 0.05F + 0.10F * hash(b + 11);
                int segs = b == 7 ? 5 : 4;
                if (b == 7) len = 1.16F;
                strip(b, dx, dz, len, off, 0, 0, 1, segs);
            }
            // 穂。軸の先から垂れる
            strip(7, Mth.cos(7 * 2.39996F), Mth.sin(7 * 2.39996F), 1.16F, 0.05F + 0.10F * hash(18), 1, 0.80F, 1.20F, 6);
            kusa.upload(true);
            RandomSource r = RandomSource.create(BlockPos.containing(from).asLong());
            List<float[]> out = new ArrayList<>();
            float step = FxQuality.current().ordinal() == 0 ? 0.92F : 0.66F;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (float x = -HABA - 1; x <= HABA + 1; x += step) for (float z = -HABA - 1; z <= HABA + 1; z += step) {
                float px = x + (r.nextFloat() - 0.5F) * step * 1.3F, pz = z + (r.nextFloat() - 0.5F) * step * 1.3F, d = Mth.sqrt(px * px + pz * pz), seed = r.nextFloat();
                if (d > HABA + 1 || d < 0.55F || d > 11 && r.nextFloat() < 0.34F || r.nextFloat() < CoreCurve.smooth((d - HABA + 4) / 5) * 0.8F) continue;
                double wx = from.x + px, wz = from.z + pz, y = ground.height(wx, wz);
                m.set(Mth.floor(wx), Mth.floor(y - 0.05), Mth.floor(wz));
                if (!c.level.getBlockState(m).is(BlockTags.DIRT)) continue;
                int rgb = BiomeColors.getAverageGrassColor(c.level, m);
                m.move(0, 1, 0);
                BlockState over = c.level.getBlockState(m);
                if (!over.getCollisionShape(c.level, m).isEmpty() || !over.getFluidState().isEmpty()) continue;
                int l = LevelRenderer.getLightColor(c.level, m);
                float dry = 0.46F + 0.30F * r.nextFloat();
                out.add(new float[]{(float) (wx - from.x), (float) (y - from.y), (float) (wz - from.z), 1.06F + 0.42F * r.nextFloat(),
                    r.nextFloat() * Mth.TWO_PI, seed * 6.283F, (l >> 4 & 15) + (l >> 20 & 15) * 16, r.nextFloat() < 0.46F ? 1 : 0,
                    Mth.lerp(dry, (rgb >> 16 & 255) / 255F, 0.80F), Mth.lerp(dry, (rgb >> 8 & 255) / 255F, 0.76F), Mth.lerp(dry, (rgb & 255) / 255F, 0.52F), d * 0.30F + 5 * r.nextFloat()});
            }
            nKusa = send(kusa, out, true);
        }

        private void strip(int blade, float dx, float dz, float len, float off, float kind, float v0, float v1, int segs) {
            for (int i = 0; i < segs; i++) {
                float a = Mth.lerp(i / (float) segs, v0, v1), b = Mth.lerp((i + 1) / (float) segs, v0, v1), ua = i / (float) segs, ub = (i + 1) / (float) segs;
                kusa.vertex(-1, a, blade, dx, len, dz, 0, ua, kind, off);
                kusa.vertex(1, a, blade, dx, len, dz, 1, ua, kind, off);
                kusa.vertex(1, b, blade, dx, len, dz, 1, ub, kind, off);
                kusa.vertex(-1, b, blade, dx, len, dz, 0, ub, kind, off);
            }
        }

        private static int send(KazeGl.Mesh m, List<float[]> list, boolean stays) {
            float[] v = new float[Math.max(1, list.size()) * KazeGl.Mesh.I];
            for (int i = 0; i < list.size(); i++) System.arraycopy(list.get(i), 0, v, i * KazeGl.Mesh.I, KazeGl.Mesh.I);
            if (!list.isEmpty()) m.instances(v, list.size(), stays);
            return list.size();
        }

        // ---- 雨粒と紅葉

        private void shizuku() {
            for (KazeGl.Mesh m : new KazeGl.Mesh[]{ame, hero, ha, haHero}) {
                for (int q = 0; q < 4; q++) m.vertex(q == 1 || q == 2 ? 0.5F : -0.5F, q >= 2 ? 0.5F : -0.5F, 0, 0, 0, 1, 0, 0, 0, 1);
                m.upload(true);
            }
            RandomSource r = RandomSource.create(41);
            List<float[]> a = new ArrayList<>(), b = new ArrayList<>();
            int n = FxQuality.current().ordinal() == 0 ? 600 : 1500;
            for (int i = 0; i < n; i++) {
                double an = r.nextDouble() * Math.PI * 2, d = 17 * Math.sqrt(r.nextDouble()), x = Math.cos(an) * d + f.x * 4, z = Math.sin(an) * d + f.z * 4;
                float y = (float) (ground.height(from.x + x, from.z + z) - from.y) + 0.06F;
                a.add(new float[]{(float) x, y + 8 * r.nextFloat(), (float) z, 0.012F + 0.026F * r.nextFloat() * r.nextFloat() + 0.006F, r.nextFloat(), 0.85F + 0.3F * r.nextFloat(), y, 8, 240, 14 * r.nextFloat(), 0, 0});
            }
            for (int i = 0; i < 64; i++) {
                double an = r.nextDouble() * Math.PI * 2, d = 1.8 + 12 * Math.sqrt(r.nextDouble()), x = Math.cos(an) * d + f.x * 4, z = Math.sin(an) * d + f.z * 4;
                float y = (float) (ground.height(from.x + x, from.z + z) - from.y) + 0.25F;
                b.add(new float[]{(float) x, y + 6 * r.nextFloat(), (float) z, 0.075F + 0.055F * r.nextFloat(), r.nextFloat(), 0.10F + 0.06F * r.nextFloat(), y, 6, 240, 6 + 22 * r.nextFloat(), 0, 0});
            }
            nAme = send(ame, a, true);
            nHa = send(ha, b, true);
        }

        private void hero(List<float[]> drops, List<float[]> leaf) {
            if (!KazeGl.usable()) return;
            nHero = send(hero, drops, false);
            nHaHero = send(haHero, leaf, false);
        }

        /** base から見て 右 上 前 に浮く、落ちない主役の雨粒 */
        private float[] drop(Vec3 base, double r, double u, double w, float size) {
            Vec3 p = base.add(right.scale(r)).add(f.scale(w)).subtract(from);
            return new float[]{(float) p.x, (float) (p.y + u), (float) p.z, size, hash((int) (r * 1000 + w * 77)), 0, (float) p.y, 0, 240, -9, 0, 0};
        }

        /** 主役の紅葉。turn=正面から何ラジアン振って止まるか */
        private float[] leaf(Vec3 base, double r, double u, double w, float size, float turn) {
            float[] d = drop(base, r, u, w, size);
            d[10] = (float) Math.atan2(f.x, f.z) + turn;
            return d;
        }

        // ---- 描く

        @Override
        public boolean draw(KazeGl.Frame fr) {
            if (over()) return false;
            float t = t(fr.partial), age = FxEngine.ticks() - born + fr.partial, p = fr.partial, wind = Mth.lerp(p, wind0, wind1), fall = Mth.lerp(p, fall0, fall1), calm = Mth.lerp(p, calm0, calm1), iro = Mth.lerp(p, iro0, iro1);
            float back = t >= HIRAKU ? t - HIRAKU : -1, cut = t >= KUSA ? t - KUSA : -1;
            float lost = t0 < 0 && loose >= 0 ? CoreCurve.smooth((FxEngine.ticks() + p - loose - 8) / 34F) : 0, wither = Math.max(lost, t >= 0 ? CoreCurve.smooth((t - OWARI - 14) / 60) : 0);
            Vec3 sun = f.scale(0.86).add(right.scale(0.34)).add(0, 0.40, 0).normalize();
            float amp = back >= 0 ? 0.45F + 1.5F * (float) Math.exp(-back * 0.045F) * CoreCurve.smooth(back / 3) : 0.55F, gust = back >= 0 ? 0.55F : 0.95F;
            FxShader s = KazeGl.shader("futon_nagi_kusa", "futon_nagi_kusa");
            if (s != null && nKusa > 0 && wither < 1) {
                for (int up = 0; up < 2; up++) {
                    if (up == 1 && (cut < 0 || back > 80)) break;
                    FxShader g = up == 0 ? s : KazeGl.shader("futon_nagi_kusa", "futon_nagi_kusa", "UE");
                    if (g == null) break;
                    fr.use(g, from);
                    GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
                    g.set("WindT", wind).set("Wind", (float) f.x, (float) f.z, amp, gust).set("Kiri", TAKA, cut, back, wither).set("Birth", age).set("Yoke", CameraCinematic.cutting() && t >= MAAI && t < HITOTACHI + 9 ? 7.6F : 0.9F).set("NoiseLayer", (float) FxShared.tileLayer("noise"))
                        .set("SunDir", (float) sun.x, (float) sun.y, (float) sun.z).set("Iro", 0.35F + 0.65F * iro);
                    kusa.draw(nKusa);
                }
            }
            for (Ki k : trees) k.draw(fr, t, iro);
            // 止まった粒は、いま描いた野と人を映す
            boolean rain = back < 24 && lost < 0.6F;
            if (rain || back < 62) {
                int scene = KazeGl.scene();
                float gap = t < TSUBA ? 0 : 0.42F * CoreCurve.out((t - TSUBA - 1) / 9) + 0.45F * CoreCurve.smooth((t - TSUBA - 8) / 24), nobi = back >= 0 ? 0 : CoreCurve.clamp(1.15F - 1.2F * calm);
                for (int kind = 0; kind < 2; kind++) {
                    if (kind == 0 && !rain) continue;
                    FxShader g = kind == 0 ? KazeGl.shader("futon_nagi_ame", "futon_nagi_ame") : KazeGl.shader("futon_nagi_ame", "futon_nagi_ame", "HA");
                    if (g == null) continue;
                    fr.use(g, from);
                    GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
                    GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, scene);
                    g.set("Scene", 0).set("NoiseLayer", (float) FxShared.tileLayer("noise")).set("Fall", fall).set("Nobi", nobi).set("Kiri", TAKA, t > TSUBA ? t - TSUBA : -1, back, gap).set("Wind", (float) f.x, (float) f.z, 0, 0)
                        .set("Birth", age * (1 - lost)).set("Iro", iro).set("SunDir", (float) sun.x, (float) sun.y, (float) sun.z);
                    if (kind == 0) {
                        ame.draw(nAme);
                        if (nHero > 0) hero.draw(nHero);
                    } else {
                        ha.draw(nHa);
                        if (nHaHero > 0) haHero.draw(nHaHero);
                    }
                }
            }
            return true;
        }

        @Override
        public void close() {
            dead = true;
            for (KazeGl.Mesh m : new KazeGl.Mesh[]{kusa, ame, hero, ha, haHero}) m.delete();
            trees.forEach(k -> k.mesh.delete());
            sky.end();
            LIVE.remove(id, this);
        }
    }

    // ------------------------------------------------------------ 入道雲

    private static final class Kumo implements KazeGl.Scene {
        private final Butai b;
        private final KazeGl.Mesh box = new KazeGl.Mesh(false);
        private final float[] lobe = new float[72];
        private boolean sent;

        Kumo(Butai b) {
            this.b = b;
            for (int i = 0; i < 18; i++) for (int k = 0; k < 4; k++) lobe[i * 4 + k] = KUMO[i * 4 + k];
            for (int f = 0; f < 6; f++) for (int q = 0; q < 4; q++) {
                int ax = f / 2;
                float[] p = new float[3], n = new float[3];
                p[ax] = f % 2 == 0 ? 0.5F : -0.5F;
                n[ax] = 1;
                // どの面も、箱の内側から見て表になる順に並べる（雲の座標は左手系）
                int w = f % 2 == 0 ? q : 3 - q;
                p[(ax + 1) % 3] = w == 1 || w == 2 ? 0.5F : -0.5F;
                p[(ax + 2) % 3] = w >= 2 ? 0.5F : -0.5F;
                box.vertex(p[0], p[1], p[2], n[0], n[1], n[2], 0, 0, 0, 1);
            }
        }

        @Override
        public boolean draw(KazeGl.Frame fr) {
            if (b.over()) return false;
            FxShader g = KazeGl.shader("futon_nagi_kumo", "futon_nagi_kumo");
            if (g == null) return false;
            float t = b.t(fr.partial), age = FxEngine.ticks() - b.born + fr.partial, in = CoreCurve.smooth((age - 4) / 26);
            if (b.t0 < 0 && b.loose >= 0) in *= 1 - CoreCurve.smooth((FxEngine.ticks() + fr.partial - b.loose - 8) / 30F);
            if (in <= 0.01F) return true;
            // ためらうように動き出し、だんだん重く滑る
            float a = Math.max(0, t - ZURE), slip = 17 * CoreCurve.smooth((a - 3) / 30) + 8 * CoreCurve.smooth((a - 28) / 40), gap = 0.8F * CoreCurve.out(a / 3) + 2.6F * CoreCurve.smooth((a - 3) / 24) + (t > HIRAKU ? 3.5F * CoreCurve.out((t - HIRAKU) / 34) : 0);
            float gone = t > OWARI - 8 ? CoreCurve.smooth((t - OWARI + 8) / 62) * 1.7F : 0, an = KATAMUKI * Mth.DEG_TO_RAD, slope = (KIRIME + 5 - 2) / TOOI, lean = Mth.sqrt(1 + Mth.cos(an) * Mth.cos(an) * slope * slope);
            Vec3 half = new Vec3(92, 50, 31), at = b.from.add(b.f.scale(TOOI)).add(0, half.y + 5, 0);
            fr.use(g, at);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            float w = Math.max(0.25F, Stage.skyWeight());
            g.set("Migi", (float) b.right.x, 0, (float) b.right.z).set("Oku", (float) b.f.x, 0, (float) b.f.z).set("Hako", (float) half.x, (float) half.y, (float) half.z).setArray4("Lobe", lobe)
                .set("Men", -Mth.sin(an) / lean, Mth.cos(an) / lean, -Mth.cos(an) * slope / lean, t >= ZURE ? 1 : 0).set("Taka", KIRIME).set("Zure", -slip, gap, gone, in).set("Sun", 0.62F, 0.66F, 0.10F)
                .set("Layers", (float) FxShared.tileLayer("noise"), (float) FxShared.tileLayer("smoke"), (float) FxShared.tileLayer("fude"), 0F);
            iro(g, "Iro0", 0x51626F, w);
            iro(g, "Iro1", 0x8B9FAA, w);
            iro(g, "Iro2", 0xCBD6D6, w);
            iro(g, "Iro3", 0xFFFCF1, w);
            iro(g, "Sora", 0xE4E2D6, w);
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager._depthMask(false);
            GlStateManager._enableCull();
            // 箱の裏の面だけを描く（中に入っても消えない。二重にも描かれない）
            if (!sent) box.upload(true);
            sent = true;
            box.draw();
            GlStateManager._disableCull();
            GlStateManager._depthMask(true);
            GlStateManager._disableBlend();
            return true;
        }

        private static void iro(FxShader g, String name, int rgb, float w) {
            g.set(name, (rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
        }

        @Override
        public void close() {
            box.delete();
        }
    }

    // ------------------------------------------------------------ 斬られた木

    private static final class Ki {
        final KazeGl.Mesh mesh = new KazeGl.Mesh(false);
        final Butai b;
        final Vec3 root;
        final int n;
        final float high, bl, sky;
        final Vec3 fall;
        private final Matrix4f m = new Matrix4f();
        private boolean sent, landed;
        private float tr = 1, tg = 1, tb = 1;

        Ki(Butai b, Nagi.Ki k, int n) {
            this.b = b;
            this.n = n;
            root = Vec3.atBottomCenterOf(k.kiri());
            float an = (hash(n * 7 + 1) - 0.5F) * 1.1F;
            Vec3 d = b.f.scale(Mth.cos(an)).add(b.right.scale(Mth.sin(an)));
            fall = d;
            int top = 1;
            var level = b.c.level;
            var shaper = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper();
            RandomSource r = RandomSource.create();
            Set<BlockPos> all = new HashSet<>(k.ue());
            int light = LevelRenderer.getLightColor(level, k.ue().get(k.ue().size() - 1));
            bl = light >> 4 & 15;
            sky = Math.max(light >> 20 & 15, 10);
            for (BlockPos p : k.ue()) {
                BlockState s = level.getBlockState(p);
                if (s.isAir()) continue;
                boolean leaf = s.is(BlockTags.LEAVES);
                top = Math.max(top, p.getY() - k.kiri().getY() + 1);
                if (leaf) {
                    int rgb = Minecraft.getInstance().getBlockColors().getColor(s, level, p, 0);
                    if (rgb != -1) {
                        tr = (rgb >> 16 & 255) / 255F;
                        tg = (rgb >> 8 & 255) / 255F;
                        tb = (rgb & 255) / 255F;
                    }
                }
                BakedModel model = shaper.getBlockModel(s);
                float ox = p.getX() - k.kiri().getX() - 0.5F, oy = p.getY() - k.kiri().getY(), oz = p.getZ() - k.kiri().getZ() - 0.5F;
                for (Direction dir : Direction.values()) {
                    BlockPos q = p.relative(dir);
                    boolean inside = all.contains(q);
                    if (inside && (!leaf || level.getBlockState(q).is(BlockTags.LOGS))) {
                        if (!level.getBlockState(q).is(BlockTags.LEAVES)) continue;
                    }
                    r.setSeed(s.getSeed(p));
                    int open = 0;
                    for (Direction o : Direction.values()) if (!all.contains(p.relative(o))) open++;
                    float ao = leaf ? 0.72F + 0.07F * open : 0.94F;
                    boolean cut = dir == Direction.DOWN && p.getY() == k.kiri().getY() && !leaf;
                    for (BakedQuad quad : model.getQuads(s, dir, r)) put(quad, ox, oy, oz, cut ? 2 : quad.isTinted() ? 1 : 0, ao);
                }
                r.setSeed(s.getSeed(p));
                for (BakedQuad quad : model.getQuads(s, null, r)) put(quad, ox, oy, oz, quad.isTinted() ? 1 : 0, 0.9F);
            }
            high = top;
        }

        private void put(BakedQuad quad, float ox, float oy, float oz, int mat, float ao) {
            int[] v = quad.getVertices();
            var n = quad.getDirection().getNormal();
            for (int i = 0; i < 4; i++) {
                int o = i * v.length / 4;
                mesh.vertex(ox + Float.intBitsToFloat(v[o]), oy + Float.intBitsToFloat(v[o + 1]), oz + Float.intBitsToFloat(v[o + 2]), n.getX(), n.getY(), n.getZ(), Float.intBitsToFloat(v[o + 4]), Float.intBitsToFloat(v[o + 5]), mat, ao);
            }
        }

        void draw(KazeGl.Frame fr, float t, float iro) {
            float a = t - KUSA, start = 7 + 5 * hash(n * 3 + 2), dur = 17 + 1.1F * high, q = CoreCurve.clamp((a - start) / dur), land = start + dur;
            float gone = CoreCurve.smooth((a - land - 26 - 10 * hash(n)) / 34);
            if (gone >= 1 || mesh.n == 0) return;
            FxShader g = KazeGl.shader("futon_nagi_ki", "futon_nagi_ki");
            if (g == null) return;
            // 一. 斬り口に沿ってずれる  二. 縁を越えて、風の向きへ倒れる  三. 枝で一度はずむ
            float slip = 0.34F * CoreCurve.smooth(a / 9), max = Mth.clamp(86 - 160 / (high + 6), 58, 84), th = max * (float) Math.pow(q, 2.3) + (a > land ? -5.5F * Math.abs(Mth.sin((a - land) * 0.42F)) * (float) Math.exp(-(a - land) * 0.16F) : 0);
            Vec3 axis = new Vec3(fall.z, 0, -fall.x), side = b.right.scale(-slip);
            float px = (float) fall.x * 0.45F, pz = (float) fall.z * 0.45F;
            m.identity().translate((float) side.x, -0.02F * Math.min(a, 6) * 0.3F, (float) side.z).translate(px, 0, pz).rotate(th * Mth.DEG_TO_RAD, (float) axis.x, 0, (float) axis.z).translate(-px, 0, -pz);
            // 切り株を越えて地へ落ちる分
            if (q > 0.35F) m.translateLocal((float) fall.x * 0.9F * CoreCurve.smooth((q - 0.35F) / 0.65F), -0.72F * CoreCurve.in((q - 0.35F) / 0.65F), (float) fall.z * 0.9F * CoreCurve.smooth((q - 0.35F) / 0.65F));
            fr.use(g, root);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).bind();
            g.set("Atlas", 0).set("Mawari", m).set("LightOne", bl, sky).set("Ha", tr, tg, tb).set("Iro", 0.4F + 0.6F * iro).set("Kie", gone);
            if (!sent) mesh.upload(true);
            sent = true;
            mesh.draw();
            if (a > land && !landed) {
                landed = true;
                Vec3 mid = root.add(fall.scale(high * 0.62));
                FxContext c = b.c;
                NkSounds.play(c.level, mid, "futon.nagi.ki", 2.6F, 0.9F + 0.2F * hash(n + 5));
                FxScreen.shake(0.16F, 8, mid, 22);
                Kaze.dust(c, c.dustRamp(root), 1.7F).at(mid).line(mid.add(fall.scale(high * 0.45)), 0.4F).upward(80).speed(0.10F, 0.24F).burst(7);
                FxRamp green = FxRamp.stops(0F, 0x182410, 0.45F, FxRamp.mix(rgb(), 0x203014, 0.35F), 1F, FxRamp.mix(rgb(), 0xF0FFD0, 0.25F));
                c.emit("leaf_2").ramp(green).matte().at(mid.add(0, 0.6, 0)).sphere(1.8F).upward(60).speed(0.10F, 0.34F).gravity(0.012F).drag(0.95F).turbulence(0.02F, 0.6F).life(26, 50).size(0.06F, 0.12F).tumble().alpha(Curve.HOLD_FADE).burst(16);
            }
        }

        private int rgb() {
            return (int) (tr * 200) << 16 | (int) (tg * 200) << 8 | (int) (tb * 200);
        }
    }

    // ------------------------------------------------------------ 抜く・納める・帰る

    /** 一本の線。野を横に渡り、二こまで消える。刃そのものは見えない */
    private static void kiru(FxContext c, LivingEntity e) {
        Vec3 f = c.dir, right = new Vec3(-f.z, 0, f.x), at = e.position().add(0, TAKA, 0), mid = at.subtract(f.scale(2.4));
        float yaw = (float) Math.toDegrees(Math.atan2(f.x, f.z));
        FxStyle line = FxStyle.strip().ramp(HA).heat(1.2F).glow(0.75F).bloom(0.4F).soft(0), ha = Kaze.brush(HA, 1.1F, 0.7F, -0.10F).glow(0.12F).lit(0).soft(0), sheet = FxStyle.disc().ramp(HA).glow(0.10F).lit(0).soft(0);
        c.draw(7, (d, t, age) -> {
            // 刃の届いた面。紙より薄い、円い一枚
            float reach = HABA * CoreCurve.out(age / 2.4F), out = CoreCurve.smooth((age - 2.5F) / 4.5F);
            d.at(mid).discFlat(sheet.alpha(0.20F * (1 - out)), reach);
            for (int i = -1; i <= 1; i += 2) d.beam(line.alpha(1 - out), mid, mid.add(right.scale(i * (6 + reach * 1.5))), 0.10F * (1 - 0.85F * out));
        });
        // 体の脇を抜けた、薄い三日月
        c.draw(9, (d, t, age) -> Kaze.crescent(d.at(at.subtract(f.scale(1.1))).rotY(yaw).rotZ(-4), ha.erode(0.10F + 0.9F * CoreCurve.smooth(t * 1.1F)).alpha(0.9F), 3.3F + 0.5F * t, 0.24F, -118, 96));
        c.draw(6, (d, t, age) -> d.warpRing(at.subtract(f.scale(1)), 5, CoreCurve.out(t), 0.10F, 0.05F * (1 - t)));
    }

    /** 鍔鳴り。腰もとの小さな星が一つ */
    private static void tsuba(FxContext c, LivingEntity e) {
        NkSounds.play(c.level, e.position().add(0, 1, 0), "futon.nagi.tsuba", 1.5F, 1F);
        FxAnchor hand = FxAnchor.bone(e, "hand_l");
        FxPose pose = new FxPose();
        FxStyle star = FxStyle.flare().ramp(HA).glow(1).bloom(0.7F).soft(0).front(), ring = FxStyle.ring(0.94F, 0.03F).ramp(HA).glow(0.5F).soft(0);
        c.draw(9, (d, t, age) -> {
            if (!hand.resolve(d.partial(), pose)) return;
            float k = CoreCurve.out(age / 2) * (1 - CoreCurve.smooth((age - 2) / 7));
            var h = d.anchor(pose);
            h.billboard(star.alpha(k), h.hand ? 0.10F * k : 0.42F * k, 45 * 0 + age * 2);
            if (!h.hand) h.billboard(ring.alpha(0.5F * (1 - t)), 0.10F + 0.42F * CoreCurve.out(t), 0);
        });
        if (c.mine()) FxScreen.vignette(0x0A0E12, 0.35F, 2, 16);
    }

    /** 風が帰ってくる。術者の背から、野を越えて前へ */
    private static void kaeru(FxContext c, LivingEntity e) {
        Vec3 f = c.dir, right = new Vec3(-f.z, 0, f.x), p = e.position();
        FxRamp dust = c.dustRamp(p);
        FxScreen.shake(0.42F, 22, p, 50);
        if (c.mine()) {
            FxScreen.radialBlur(0.35F, 10);
            FxScreen.speedLines(0.35F, 16, 0xF4F6F0);
        }
        c.every(26, i -> {
            Vec3 o = e.position().subtract(f.scale(9));
            float k = 1 - i / 26F;
            c.emit("wind_streak").ramp(Kaze.AIR).heat(1.15F).at(o.add(0, 1.6, 0)).box(1.5F, 1.8F, 1.5F).at(o.add(right.scale(c.rand(-11, 11))).add(0, c.rand(0.3F, 5), 0)).dir(f, 5).speed(1.0F, 1.7F).drag(0.98F).life(9, 15).size(0.7F, 1.6F).alpha(0.75F, Curve.FADE).burst(1 + (int) (4 * k));
            if (i % 2 == 0 && i < 18) Kaze.dust(c, dust, 1.8F).at(e.position().add(right.scale((i % 4 == 0 ? 1 : -1) * c.rand(2.6F, 10))).subtract(f.scale(c.rand(-3, 4))).add(0, 0.3, 0)).dir(f.add(0, 0.12, 0), 12).speed(0.35F, 0.7F).burst(1);
        });
        FxStyle bow = Kaze.brush(Kaze.AIR, 3, 1, -0.16F);
        float start = c.mine() && Minecraft.getInstance().options.getCameraType().isFirstPerson() ? 4 : -10;
        // 風の先頭。扇ではなく、低く長い弓なりの面が三枚、野をなめて走る
        for (int n = 0; n < 3; n++) {
            int k = n;
            c.draw(k * 3, 20, (d, t, age) -> {
                float go = start + (30 - start) * CoreCurve.out(t * 0.9F), wide = 9 + 13 * t;
                Vec3 at = p.add(f.scale(go));
                d.cloth(bow.erode(0.22F + 0.12F * k + 0.75F * CoreCurve.smooth((t - 0.35F) / 0.65F)).alpha(0.85F), 26, 6, (u, v, o) -> {
                    float s = (u - 0.5F) * 2, h = (0.5F + 1.5F * v * v) * (1 - 0.6F * s * s) + 0.35F * Mth.sin(u * 9 + k + age * 0.4F) * v;
                    Vec3 q = right.scale(s * wide).add(f.scale(-3.4 * s * s * (1 + 0.4 * k) - 2.2 * (1 - v) + 1.5 * v));
                    o.set((float) (at.x + q.x), (float) (at.y + 0.12 + h * v * (1.4F - 0.3F * k)), (float) (at.z + q.z));
                    o.heat = 0.55F + 0.45F * v;
                    o.erode = 0.35F * (1 - v) + 0.4F * s * s;
                });
            });
        }
    }

    /** 斬り口が開く。血ではなく、紅葉が噴く */
    private static void kizu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 f = c.dir, at = e.position().add(0, Math.min(TAKA + 0.05, e.getBbHeight() * 0.62), 0);
        float w = 0.75F + e.getBbWidth() * 0.9F, yaw = (float) Math.toDegrees(Math.atan2(f.x, f.z));
        FxStyle line = FxStyle.strip().ramp(HA).heat(1.3F).glow(0.9F).bloom(0.6F).soft(0).front(), red = FxStyle.sprite("nagi_momiji").ramp(MOMIJI).glow(0.05F).lit(0.6F).soft(0);
        Vec3 r = new Vec3(-f.z, 0, f.x);
        c.draw(8, (d, t, age) -> {
            Vec3 o = e.getPosition(d.partial()).add(0, at.y - e.getY() > 3 ? 1 : Math.min(TAKA + 0.05, e.getBbHeight() * 0.62), 0);
            float open = CoreCurve.out(age / 1.6F), out = CoreCurve.smooth((age - 2) / 6);
            d.beam(line.alpha(1 - out), o.subtract(r.scale(w * 2.6 * open)), o.add(r.scale(w * 2.6 * open)), 0.09F * (1 - out) + 0.01F);
            Kaze.crescent(d.at(o).rotY(yaw), Kaze.brush(HA, 1, 0.6F, -0.1F).lit(0).erode(0.15F + 0.85F * out), w * (1.5F + 0.9F * open), 0.20F, -86, 86);
        });
        c.emit(red).at(at).ring(0.35F, 0.1F).dir(f.add(0, 0.30, 0), 46).speed(0.16F, 0.72F).drag(0.93F).gravity(0.006F).turbulence(0.03F, 0.5F).life(30, 64).size(0.07F, 0.15F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(30);
        c.emit(red).at(at).ring(0.35F, 0.1F).dir(r, 24).speed(0.12F, 0.4F).drag(0.92F).gravity(0.008F).turbulence(0.03F, 0.5F).life(30, 60).size(0.06F, 0.12F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(9);
        c.emit(red).at(at).ring(0.35F, 0.1F).dir(r.scale(-1), 24).speed(0.12F, 0.4F).drag(0.92F).gravity(0.008F).turbulence(0.03F, 0.5F).life(30, 60).size(0.06F, 0.12F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(9);
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(FxContext c, LivingEntity e, Vec3 foe, @Nullable Entity target) {
        Vec3 f = c.dir, right = new Vec3(-f.z, 0, f.x), start = c.pos, cloud = start.add(f.scale(TOOI)).add(0, 40, 0);
        CutList l = CutList.of(e, JutsuRank.S);
        // 一: 止まった雨粒ごしの術者
        l.cut(ARUKU).from(l.me(1.02, 1.34, 3.55)).to(l.me(0.72, 1.44, 3.22)).look(l.me(0.10, 1.40, 0)).fov(-0.16F, -0.22F);
        // 二: 足だけ。草は揺れない
        l.cut(MAAI - ARUKU).from(l.me(1.25, 0.24, 0.95)).to(l.me(1.15, 0.20, 0.62)).look(l.me(-0.1, 0.30, 0.12)).fov(-0.24F, -0.28F).roll(2, 2).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 6, 0xE9E4D4);
        // 三: 真横。二人のあいだに、線を一本引く余白
        Vec3 mid = target != null ? foe.subtract(f.scale(0.4)) : start.add(f.scale(5.4));
        int lr = l.side(mid, 6.4, 1.5, 0, mid.add(0, 1, 0));
        // 手前に敵が立ちはだからない側から撮る（どちらも見通せる時）
        double crowd = 0;
        for (LivingEntity o : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(mid, mid).inflate(7), o -> o != e && o != target)) {
            double s = o.position().subtract(mid).dot(right);
            if (Math.abs(s) > 0.8) crowd += Math.signum(s);
        }
        if (crowd > 0.5 && lr == 1 && l.side(mid, -6.4, 1.5, 0, mid.add(0, 1, 0)) == 1) lr = -1;
        l.cut(HITOTACHI + 8 - MAAI).from(l.aim(mid, lr * 5.9, 1.42, 0.5)).to(l.aim(mid, lr * 5.3, 1.36, 0)).look(CutList.at(mid.add(0, 1.12, 0))).fov(-0.20F, -0.28F).ease(CutList::linear).free();
        // 四: 納める術者。後ろに、まだ立っている相手
        l.cut(ZURE + 2 - HITOTACHI - 8).from(l.me(-0.9, 1.02, 2.85)).to(l.me(-0.62, 1.08, 2.45)).look(l.me(0.22, 1.12, -1.6)).fov(-0.14F, -0.18F);
        // 五: 引き。遠くの雲が、ゆっくり二つにずれていく
        l.cut(KUSA - ZURE - 2).from(l.me(-2.6, 2.3, -6.6)).to(l.me(-3.0, 2.7, -8.0)).look(CutList.at(cloud.add(0, -17, 0))).lookTo(CutList.at(cloud.add(0, -14, 0))).fov(0.10F, 0.03F).ease(CutList::linear).wipe(Sakuga.Wipe.KIRI, 7, 0xFFFFFF);
        // 六: 草の目の高さ。同じ高さで、いっせいに落ちる
        l.cut(HIRAKU - KUSA).from(l.me(4.4, 1.36, 3.4)).to(l.me(4.2, 1.26, 3.0)).look(l.me(-1.6, 1.02, -1.4)).fov(-0.06F, -0.10F);
        // 七: 風が帰る。術者は振り向かない
        l.cut(18).from(l.me(1.15, 0.72, 3.0)).to(l.me(1.5, 0.85, 4.1)).look(l.me(-0.35, 1.30, -1.2)).roll(-5, -2).fov(-0.02F, 0.08F).wipe(Sakuga.Wipe.HARAI, 6, 0xF2EEDF);
        // 八: 残心の背と、割れた雲。舞う紅葉
        l.cut(25).from(l.me(1.3, 0.75, -3.4)).to(l.me(1.7, 1.0, -4.6)).look(() -> e.position().add(0, 2.3, 0).lerp(cloud, 0.10)).fov(0.04F, 0.10F);
        l.out(12);
        // 一人称: 目の前の雨粒 → 相手 → 抜く → 手もと → 雲 → 草 → 背から来る風
        l.gaze(1, 8, () -> start.add(f.scale(2.6)).add(right.scale(0.40)).add(0, 1.52, 0), 0.75F).gaze(ARUKU, 9, () -> target != null && target.isAlive() && FxEngine.ticks() > 0 ? target.position().add(0, target.getBbHeight() * 0.72, 0) : start.add(f.scale(14)).add(0, 1.5, 0), 0.85F, 0, 0)
            .gaze(HITOTACHI, 3, () -> e.position().add(f.scale(10)).add(0, 1.2, 0), 0.9F, -7, 0).gaze(HITOTACHI + 7, 7, () -> e.getEyePosition().add(f.scale(1.0)).subtract(right.scale(0.22)).add(0, -0.62, 0), 0.7F, 0, 0)
            .gaze(ZURE, 10, () -> cloud.add(0, -8, 0), 0.92F, 0, 0).gaze(KUSA - 1, 5, () -> e.position().add(f.scale(9)).add(0, 0.9, 0), 0.75F).gaze(HIRAKU, 3, () -> e.position().add(f.scale(12)).add(0, 3, 0), 0.8F, 4, -0.7F).gaze(HIRAKU + 16, 14, () -> cloud.add(0, -10, 0), 0.6F).gaze(OWARI - 16, 16, null, 0);
        l.play();
    }
}
