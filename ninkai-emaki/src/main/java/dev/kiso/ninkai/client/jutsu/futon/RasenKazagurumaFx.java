package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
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
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.futon.RasenKazaguruma;
import dev.kiso.ninkai.sound.NkSounds;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static dev.kiso.ninkai.jutsu.pack.futon.RasenKazaguruma.*;

/**
 * 風遁・千本風車の見た目。
 * 題: 縁日の風車。懐かしさが、数が増えるほど怖さに変わる。すべてが一つの時計で回り、指一本で止まる。
 * 流れ: 顔の前の一本に息を吹く → 野に千本が芽吹いて走る → 竹が地を割り、夕日を背に大風車が一枚ずつ開く → 敵が木の葉のように回る → 指が羽根を止める(無音・版画) → 離すと逆回りに爆ぜ、紙が裂けて舞う → 手の中の一本だけが、からからと回り続ける
 * 見せ場: 夕焼けに透ける差し渡し44ブロックの紙の羽根と、止まった世界
 */
final class RasenKazagurumaFx {
    private static final SkyTone YUUYAKE = SkyTone.of(0x27356A, 0xD9785A, 0xFFCF8E).cloud(0.42F, 0x7C4460, 0xFFE0AE).swirl(0.35F).streak(0xFFE9BE, 0.22F).glow(0xFFDF9E, 0.72F).land(0xFFC48E, 0.46F, 0.24F).dim(0.16F);
    private static final Kage SHU = Kage.of(0xC93A24, 0x16101C, 0xFFF0CC, 2);
    private static final FxRamp HI = FxRamp.stops(0F, 0xF07A3C, 0.45F, 0xFFA658, 0.8F, 0xFFD890, 1F, 0xFFF2CC);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x1A1222, 0.6F, 0x33233A, 1F, 0x4C3850);
    /** 紙の柄（表の層）。赤が主役、藍と金が続く */
    private static final int[] GARA = {0, 0, 0, 2, 2, 4, 4, 6, 8, 10};

    private RasenKazagurumaFx() {}

    static void register() {
        KazeGl.init();
        ChargeFx.register("futon/rasen_kazaguruma", RasenKazagurumaFx::charge);
        FxRegistry.register("futon/rasen_kazaguruma/senbon", c -> new Butai(c).start());
    }

    // ------------------------------------------------------------ 時計

    /** すべての風車と風に共通の時計。止まる・逆回りになる、はここだけで決める */
    private static final int LONG = 420;
    private static final float[] KO = new float[LONG], OO = new float[LONG], KAZE = new float[LONG], TE = new float[LONG];

    static {
        float ko = 0, oo = 0, kaze = 0, te = 0;
        for (int t = 0; t < LONG; t++) {
            KO[t] = ko;
            OO[t] = oo;
            KAZE[t] = kaze;
            TE[t] = te;
            boolean stop = t >= TOME && t < HANATSU;
            float after = t - HANATSU;
            ko += stop ? 0 : after >= 0 ? -0.62F * (float) Math.exp(-after * 0.03F) : 0.50F * CoreCurve.smooth((t - ME) / 26F);
            oo += stop ? 0 : after >= 0 ? -20F * (float) Math.exp(-after * 0.045F) - 0.5F : 11.5F * CoreCurve.smooth((t - HANE - 6) / 16F);
            kaze += stop ? 0 : after >= 0 ? 1.4F * (float) Math.exp(-after * 0.02F) + 0.3F : 0.4F + 0.9F * CoreCurve.smooth((t - ME) / 30F);
            // 手の中の一本: 息で回り始め、最後は からから と、息をつくように回る
            te += stop ? 0 : after >= 0 ? -34F * (float) Math.exp(-after * 0.06F) - 5.5F * (0.55F + 0.45F * Mth.sin(after * 0.13F)) : t < IBUKI ? 0 : 32F * CoreCurve.smooth((t - IBUKI) / 9F);
        }
    }

    private static float clock(float[] of, float t) {
        int i = Mth.clamp((int) t, 0, LONG - 2);
        return Mth.lerp(Mth.clamp(t - i, 0, 1), of[i], of[i + 1]);
    }

    /** 突風で外れて野へ落ちる大羽根（0-3=表の赤, 4-7=裏の藍）と、落ちる所 {正面からの角度, 遠さ, 1=立つ 0=伏せる -1=先から刺さる, 面の振り} */
    private static final int[] OCHI = {0, 4, 2, 7};
    private static final float[][] CHI = {{34, 17, 1, 22}, {-52, 16, 1, -26}, {-104, 18, 0, 10}, {98, 17, -1, -18}};

    /** n枚目が外れる時（突風から） */
    private static float hazure(int n) {
        return 2 + 2 * n;
    }

    /** n枚目が落ちるのにかかる時 */
    private static float nagasa(int n) {
        return 18 + 2 * n;
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    // ------------------------------------------------------------ 紙の描画の共通値

    private static FxShader washi(KazeGl.Frame f, Vec3 origin, Vec3 sun, String... kind) {
        FxShader s = KazeGl.shader("futon_washi", "futon_washi", kind);
        if (s == null) return null;
        float w = Stage.skyWeight();
        f.use(s, origin);
        s.set("Ko", 2).set("Oo", 3).set("NoiseLayer", (float) FxShared.tileLayer("noise")).set("Tear", 0F).set("Erode", 0F)
            .set("SunDir", (float) sun.x, (float) sun.y, (float) sun.z)
            .set("SunCol", 0.62F + 0.34F * w, 0.60F + 0.18F * w, 0.54F - 0.02F * w)
            .set("SkyCol", 0.60F - 0.02F * w, 0.62F - 0.08F * w, 0.68F - 0.02F * w);
        KazeGl.array(2, KazeGl.sheet("textures/jutsu/washi/ko.png", 4, 16));
        KazeGl.array(3, KazeGl.sheet("textures/jutsu/washi/oo.png", 2, 4));
        return s;
    }

    // ------------------------------------------------------------ 手の中の一本

    /** 手に持った風車。三人称は世界の中に、一人称は手元の層に描く */
    private static final class Tekaza implements KazeGl.Scene {
        static final float R = 0.31F;
        final FxContext c;
        final Entity e;
        final FxAnchor hand;
        final FxPose pose = new FxPose();
        final Kazaguruma k = new Kazaguruma();
        final KazeGl.Mesh mesh = new KazeGl.Mesh(false);
        final DoubleUnaryOperator turn;
        final long from = FxEngine.ticks();
        /** 芯の場所（ワールド）。カメラが見る */
        Vec3 hub;
        int life = Integer.MAX_VALUE;
        boolean dead;
        /** この tick から、風に押されて羽根がこちら（術者の後ろ）を向く */
        int turned = Integer.MAX_VALUE;

        Tekaza(FxContext c, DoubleUnaryOperator turn) {
            this.c = c;
            this.turn = turn;
            e = c.entity();
            hand = c.bone("hand_r");
            hub = c.pos.add(0, 1.5, 0);
            k.r = R;
            k.cols = 12;
            k.rows = 7;
            k.flutter = 0.10F;
            k.sheet = 1;
        }

        void build(Matrix4f at, float t, float size) {
            k.at(at.scale(size));
            k.angle = (float) turn.applyAsDouble(t);
            k.time = t;
            mesh.clear();
            k.blades(mesh, 0, null, 0);
            k.pin(mesh, 0.062F, 10);
            k.tube(mesh, 0, 0.05F, -0.030F, 0, -0.78F, -0.030F, 0.013F, 0.016F, 6, Kazaguruma.BAMBOO, 1);
        }

        private float size(float t) {
            return CoreCurve.back(t / 5) * (1 - CoreCurve.smooth((t - life + 14) / 14));
        }

        @Override
        public boolean draw(KazeGl.Frame f) {
            float t = f.age(from);
            if (dead || t > life || e == null || !e.isAlive()) return false;
            if (!hand.resolve(f.partial, pose)) return true;
            if (pose.view || e.isInvisible()) return true;
            float body = e instanceof LivingEntity l ? Mth.rotLerp(f.partial, l.yBodyRotO, l.yBodyRot) : e.getYRot(), yaw = -(body + (t >= turned ? 150 : 34)) * Mth.DEG_TO_RAD;
            Vec3 p = pose.pos();
            hub = p.add(0, 0.42, 0);
            build(new Matrix4f().rotateY(yaw).translate(0, 0.42F, 0.03F).rotateX(-0.10F), t, Math.max(0.01F, size(t)));
            Vec3 sun = new Vec3(Mth.sin(yaw + 0.7F), 0.75, Mth.cos(yaw + 0.7F)).normalize();
            FxShader s = washi(f, p, sun);
            if (s == null) return false;
            int light = LevelRenderer.getLightColor(c.level, BlockPos.containing(hub));
            s.set("LightOne", (float) (light >> 4 & 15), (float) (light >> 20 & 15));
            mesh.upload(false);
            mesh.draw();
            return true;
        }

        /** 一人称: 手元の層 */
        void hand(FxDraw d) {
            float t = FxEngine.ticks() - from + d.partial();
            if (dead || t > life || e == null || !hand.resolve(d.partial(), pose) || !pose.view) return;
            Vec3 p = pose.pos();
            hub = e.getEyePosition(d.partial());
            build(new Matrix4f().translate(0.02F, 0.36F, 0).rotateY(-0.26F).rotateX(0.04F), t, Math.max(0.01F, size(t)) * 0.74F);
            Vector3f sun = new Vector3f(-0.5F, 0.75F, 0.55F).normalize(), eye = new Vector3f((float) -p.x, (float) -p.y, (float) -p.z);
            Kazaguruma.draw(d.anchor(pose).at(p), mesh, k, sun, eye, FxRamp.mix(0xFFFFFF, 0xFFE2BC, Stage.skyWeight()), 1);
        }

        @Override
        public void close() {
            mesh.delete();
        }
    }

    // ------------------------------------------------------------ 溜め: 掲げた一本が、風を呼ぶ

    private static void charge(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        float[] deg = {0, 0};
        Tekaza te = new Tekaza(c, t -> Mth.lerp(Mth.frac(t), deg[0], deg[1]));
        KazeGl.add(te);
        FxNode n = c.draw(-1, (d, t, age) -> te.hand(d));
        nodes.add(new Tie(n, te));
        nodes.add(n);
        nodes.add(c.every(100000, i -> {
            float k = level.at(1);
            deg[0] = deg[1];
            deg[1] += 3 + 27 * k;
            Vec3 o = c.entity() == null ? c.pos : c.entity().position(), f = c.entity() == null ? c.dir : c.entity().getLookAngle().multiply(1, 0, 1).normalize();
            if (i % 3 == 0) c.emit("wind_streak").ramp(Kaze.AIR).heat(1.1F).at(o.add(0, 1.2 + c.rand(0, 1.8F), 0).subtract(f.scale(2.5))).sphere(1.4F).dir(f, 8).speed(0.18F + 0.2F * k, 0.32F + 0.3F * k).life(8, 13).size(0.3F, 0.6F).alpha(0.55F, Curve.FADE).burst(1 + (int) (2 * k));
            if (i % 5 == 0) c.emit("kusa").ramp(Kaze.leafy(c, o)).matte().at(o.add(0, 0.1, 0)).ring(2.2F, 1.4F).dir(f.add(0, 0.8, 0), 20).speed(0.08F, 0.2F).drag(0.96F).turbulence(0.02F, 0.6F).gravity(0.004F).life(18, 30).size(0.04F, 0.08F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(1 + (int) (3 * k));
        }));
    }

    /** 溜めが終わったら、GPU 側の風車も片付ける */
    private static final class Tie extends FxNode {
        private final Tekaza te;

        Tie(FxNode n, Tekaza te) {
            super(-1);
            this.te = te;
        }

        @Override
        public void kill() {
            te.dead = true;
            super.kill();
        }
    }

    // ------------------------------------------------------------ 舞台

    private static final class Butai implements KazeGl.Scene {
        final FxContext c;
        final Vec3 foot, at, f, right, hub, root, sun;
        final float s, R;
        final long from = FxEngine.ticks();
        final RandomSource rnd;
        final Long2FloatOpenHashMap heights = new Long2FloatOpenHashMap();
        final Matrix4f wheel = new Matrix4f();
        final KazeGl.Mesh near = new KazeGl.Mesh(true), far = new KazeGl.Mesh(true), big = new KazeGl.Mesh(false), bone = new KazeGl.Mesh(false), ochi = new KazeGl.Mesh(false), uzu = new KazeGl.Mesh(true), kami = new KazeGl.Mesh(true);
        final Kazaguruma k = new Kazaguruma();
        float[] field, nearNow, farNow;
        int fields, uzus, kamis;
        float hubLight = 240;

        Butai(FxContext c) {
            this.c = c;
            foot = c.pos;
            at = c.target;
            s = c.scale;
            Vec3 d = c.dir.multiply(1, 0, 1);
            f = d.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : d.normalize();
            right = new Vec3(-f.z, 0, f.x);
            rnd = RandomSource.create(c.raw.seed());
            // 天井があれば、そこに収まる大きさで開く
            Vec3 g = at.add(f.scale(10 * s));
            float want = 22 * s;
            R = Mth.clamp((float) (room(g.add(0, 1, 0), want * 2.3) - 0.5) / 2.25F, 2.2F, want);
            root = new Vec3(g.x, height(g.x, g.z), g.z);
            hub = root.add(0, R * 1.23, 0);
            sun = f.scale(0.86).add(0, 0.42, 0).add(right.scale(0.18)).normalize();
            Vec3 z = f.scale(-Math.cos(0.17)).add(0, -Math.sin(0.17), 0), x = new Vec3(0, 1, 0).cross(z).normalize(), y = z.cross(x);
            wheel.set((float) x.x, (float) x.y, (float) x.z, 0, (float) y.x, (float) y.y, (float) y.z, 0, (float) z.x, (float) z.y, (float) z.z, 0, 0, 0, 0, 1);
        }

        private double room(Vec3 p, double max) {
            HitResult r = c.level.clip(new ClipContext(p, p.add(0, max, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
            return r.getType() == HitResult.Type.MISS || c.level.getBlockState(BlockPos.containing(r.getLocation().add(0, 0.1, 0))).is(BlockTags.LEAVES) ? max : r.getLocation().y - p.y;
        }

        /** その柱の、足もとに近い地面の高さ。無ければ NaN。葉は通り抜け、水は水面に立つ */
        float height(double x, double z) {
            int bx = Mth.floor(x), bz = Mth.floor(z);
            long key = BlockPos.asLong(bx, 0, bz);
            if (heights.containsKey(key)) return heights.get(key);
            float out = Float.NaN;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            int base = Mth.floor(at.y), lo = Math.min(base, Mth.floor(foot.y)) - 9;
            boolean open = false;
            for (int y = Math.max(base, Mth.floor(foot.y)) + 7; y >= lo; y--) {
                BlockState b = c.level.getBlockState(p.set(bx, y, bz));
                if (!b.getFluidState().isEmpty() && open) {
                    out = y + b.getFluidState().getHeight(c.level, p);
                    break;
                }
                boolean solid = !b.is(BlockTags.LEAVES) && !b.getCollisionShape(c.level, p).isEmpty();
                if (solid && open) {
                    if (!b.is(BlockTags.LOGS)) out = y + (float) b.getCollisionShape(c.level, p).max(net.minecraft.core.Direction.Axis.Y);
                    break;
                }
                open = !solid;
            }
            heights.put(key, out);
            return out;
        }

        private float light(double x, double y, double z) {
            int l = LevelRenderer.getLightColor(c.level, BlockPos.containing(x, y + 0.5, z));
            return (l >> 4 & 15) + (l >> 20 & 15) * 16;
        }

        // ---- 仕込み

        private void plant() {
            Vec3 mid = foot.add(at.subtract(foot).scale(0.62));
            float reach = 27, gap = 1.28F;
            int n = 0, side = (int) (reach / gap) + 1;
            field = new float[(side * 2 + 1) * (side * 2 + 3) * KazeGl.Mesh.I];
            for (int j = -side; j <= side; j++) for (int i = -side; i <= side; i++) {
                double x = mid.x + (i + (j & 1) * 0.5 + (rnd.nextFloat() - 0.5) * 0.72) * gap, z = mid.z + (j + (rnd.nextFloat() - 0.5) * 0.72) * gap * 0.9;
                double dx = x - foot.x, dz = z - foot.z, dist = Math.sqrt(dx * dx + dz * dz), edge = Math.hypot(x - mid.x, z - mid.z) / reach;
                if (edge > 1 || rnd.nextFloat() < 0.75F * Math.pow(edge, 5) || dist < 1.5 || Math.hypot(x - root.x, z - root.z) < 3.2) continue;
                // 術者の目の前は、見通しのために低く疎らに
                boolean front = dx * f.x + dz * f.z > 0 && dist < 5;
                if (front && rnd.nextFloat() < 0.4F) continue;
                // 見上げる構図のカメラが立つ所は空けておく
                double back = -(dx * f.x + dz * f.z), across = dx * right.x + dz * right.z;
                if (back > -1.5 && back < 6 && across > -0.6 && across < 5.5) continue;
                float y = height(x, z);
                if (Float.isNaN(y)) continue;
                float seed = rnd.nextFloat(), tall = 0.55F + 0.95F * seed * seed + 0.25F * rnd.nextFloat();
                if (dist < 5) tall *= 0.62F;
                int o = n * KazeGl.Mesh.I;
                field[o] = (float) (x - at.x);
                field[o + 1] = (float) (y - at.y);
                field[o + 2] = (float) (z - at.z);
                field[o + 3] = 0.30F + 0.17F * rnd.nextFloat() + 0.08F * tall;
                field[o + 4] = (float) Mth.atan2(-f.x, -f.z) + (rnd.nextFloat() - 0.5F) * 1.5F;
                field[o + 5] = tall;
                field[o + 6] = rnd.nextFloat() * 6.28F;
                field[o + 7] = ME + (float) dist / NAMI + rnd.nextFloat() * 2;
                field[o + 8] = GARA[rnd.nextInt(GARA.length)];
                field[o + 9] = light(x, y, z);
                field[o + 10] = 0.72F + 0.5F * rnd.nextFloat();
                field[o + 11] = seed;
                n++;
            }
            fields = n;
            nearNow = new float[n * KazeGl.Mesh.I];
            farNow = new float[n * KazeGl.Mesh.I];
            mould(near, 7, 5, 6);
            mould(far, 4, 2, 3);
        }

        private static void mould(KazeGl.Mesh m, int cols, int rows, int sides) {
            Kazaguruma k = new Kazaguruma();
            k.mould = true;
            k.cols = cols;
            k.rows = rows;
            k.at(new Matrix4f().translate(0, 0, 0.10F));
            k.blades(m, 0, null, 0);
            k.pin(m, 0.19F, sides + 2);
            k.at(new Matrix4f());
            k.tube(m, 0, -0.1F, 0, 0, 1, 0, 0.060F, 0.045F, sides, Kazaguruma.BAMBOO, 1);
            m.upload(true);
        }

        private static void leaf(KazeGl.Mesh m) {
            for (int i = 0; i < 2; i++) for (int q = 0; q < 4; q++) {
                float x = -1 + i + (q == 1 || q == 2 ? 1 : 0), y = q >= 2 ? 1 : -1;
                m.vertex(x, y, 0, 0, 0, 1, (x + 1) / 2, (y + 1) / 2, 0, 1);
            }
            m.upload(true);
        }

        /** 敵と一緒に巻かれる紙と葉 */
        private void vortex() {
            int n = 520;
            float[] v = new float[n * KazeGl.Mesh.I];
            for (int i = 0; i < n; i++) {
                float a = rnd.nextFloat(), h = rnd.nextFloat();
                // 三本の腕に寄せる。真上から見ても渦に読める
                float r = 2.4F + 11 * (float) Math.sqrt(a), arm = i % 3 * 2.0944F - 1.15F * (float) Math.log(r) + (rnd.nextFloat() - 0.5F) * (0.5F + 1.1F * rnd.nextFloat());
                put(v, i, r, 0.6F + 15 * h * s, arm, 0.10F + 0.26F * rnd.nextFloat() * rnd.nextFloat(), 0.118F + 0.008F * rnd.nextFloat(), 0.5F + rnd.nextFloat(), MAU - 6 + 22 * rnd.nextFloat(), 0, GARA[rnd.nextInt(GARA.length)] + (rnd.nextBoolean() ? 1 : 0), light(at.x, at.y + 2, at.z), rnd.nextFloat(), 0);
            }
            uzus = n;
            leaf(uzu);
            uzu.instances(v, n, true);
        }

        /** 爆ぜて舞う紙片。大風車の羽根と、野の千本から千切れる */
        private void petals() {
            int a = 2600, b = Math.min(fields * 3, 3000), n = 0;
            float[] v = new float[(a + b) * KazeGl.Mesh.I];
            Vector3f p = new Vector3f(), w = new Vector3f();
            float hl = light(hub.x, hub.y, hub.z);
            for (int i = 0; i < a; i++) {
                float q = 0.10F + 0.92F * (float) Math.sqrt(rnd.nextFloat()), an = rnd.nextFloat() * 6.283F, sp = 0.5F + rnd.nextFloat();
                boolean red = rnd.nextFloat() < 0.6F;
                wheel.transformDirection(p.set(Mth.cos(an) * q * R, Mth.sin(an) * q * R, R * (red ? 0.30F : 0.08F)));
                // 外へ、手前へ
                wheel.transformDirection(w.set(Mth.cos(an) * q * 1.9F * sp + Mth.sin(an) * 0.9F, Mth.sin(an) * q * 1.3F * sp + 0.25F, 1.1F * (0.2F + rnd.nextFloat() * 1.8F))).mul(R / 22);
                boolean bigOne = rnd.nextFloat() < 0.22F;
                n = petal(v, n, hub.x + p.x, hub.y + p.y, hub.z + p.z, w.x, w.y, w.z, (bigOne ? 0.42F + 0.75F * rnd.nextFloat() : 0.12F + 0.20F * rnd.nextFloat()) * Math.max(0.5F, R / 22), rnd.nextFloat() * 5, (red ? 16 : 18) + (rnd.nextFloat() < 0.35F ? 1 : 0), hl);
            }
            for (int i = 0; i < b; i++) {
                int o = (int) (i / (float) b * fields) * KazeGl.Mesh.I;
                float x = field[o], z = field[o + 2], l = Math.max(1, Mth.sqrt(x * x + z * z)), sp = 0.5F + rnd.nextFloat(), k = sp * (1.3F - 0.022F * l);
                n = petal(v, n, at.x + x, at.y + field[o + 1] + field[o + 5], at.z + z, x / l * k * 1.2F + (rnd.nextFloat() - 0.5F) * 0.5F, 0.35F + 1.0F * rnd.nextFloat(), z / l * k * 1.2F + (rnd.nextFloat() - 0.5F) * 0.5F, 0.08F + 0.10F * rnd.nextFloat(), l / 2.2F, (int) field[o + 8] + (rnd.nextFloat() < 0.35F ? 1 : 0), field[o + 9]);
            }
            kamis = n;
            leaf(kami);
            kami.instances(v, n, true);
        }

        private int petal(float[] v, int i, double x, double y, double z, float vx, float vy, float vz, float size, float delay, int layer, float light) {
            // 落ちる先の地面を、だいたいの軌道から先に測る
            double px = x - at.x + vx * 9, pz = z - at.z + vz * 9, cs = Math.cos(-0.8), sn = Math.sin(-0.8);
            float g = height(at.x + cs * px - sn * pz, at.z + sn * px + cs * pz);
            put(v, i, (float) (x - at.x), (float) (y - at.y), (float) (z - at.z), size, vx, vy, vz, delay, layer, light, rnd.nextFloat(), Float.isNaN(g) ? -30 : (float) (g - at.y));
            return i + 1;
        }

        private static void put(float[] v, int i, float... x) {
            System.arraycopy(x, 0, v, i * KazeGl.Mesh.I, KazeGl.Mesh.I);
        }

        // ---- 毎フレーム

        @Override
        public boolean draw(KazeGl.Frame fr) {
            float t = fr.age(from);
            if (t > HANATSU + 165) return false;
            float ang = clock(KO, t), wind = clock(KAZE, t), shock = t - HANATSU;
            if (t > ME - 1 && t < HANATSU + 105) {
                // 近い物だけ細かい型紙で
                int a = 0, b = 0, I = KazeGl.Mesh.I;
                double cx = fr.cam.x - at.x, cy = fr.cam.y - at.y, cz = fr.cam.z - at.z;
                for (int i = 0; i < fields; i++) {
                    int o = i * I;
                    if (field[o + 7] > t) continue;
                    double dx = field[o] - cx, dy = field[o + 1] - cy, dz = field[o + 2] - cz;
                    if (dx * dx + dy * dy + dz * dz < 15 * 15) System.arraycopy(field, o, nearNow, a++ * I, I);
                    else System.arraycopy(field, o, farNow, b++ * I, I);
                }
                FxShader sh = common(fr, t, ang, wind, shock, "FIELD");
                if (sh == null) return false;
                near.instances(nearNow, a, false);
                near.draw(a);
                far.instances(farNow, b, false);
                far.draw(b);
            }
            if (t > TATSU - 1 && t < HANATSU + 98) great(fr, t, wind, shock);
            if (t > MAU - 7 && shock < 0.2F) {
                FxShader sh = common(fr, t, ang, wind, shock, "PETAL");
                if (sh == null) return false;
                sh.set("Spin", 0F, 0F, 0F, 1F);
                uzu.draw(uzus);
            }
            if (shock > 0) {
                FxShader sh = common(fr, t, ang, wind, shock, "PETAL");
                if (sh == null) return false;
                sh.set("Spin", 0F, 0F, 0F, 0F);
                kami.draw(kamis);
            }
            return true;
        }

        private FxShader common(KazeGl.Frame fr, float t, float ang, float wind, float shock, String kind) {
            FxShader sh = washi(fr, at, sun, kind);
            if (sh == null) return null;
            float strong = 0.10F + 0.20F * CoreCurve.smooth((t - HANE) / 14);
            return sh.set("Age", t).set("Angle", ang).set("WindT", wind).set("Wind", (float) f.x, (float) f.z, strong, 0.55F).set("Shock", 0F, 0F, shock, 2.2F);
        }

        /** 大風車。竹の柱、赤の四枚と藍の四枚が、逆向きに回る */
        private void great(KazeGl.Frame fr, float t, float wind, float shock) {
            float turn = clock(OO, t), rise = CoreCurve.back((t - TATSU) / 8), gone = CoreCurve.smooth((shock - 34) / 36);
            float[] open = new float[8];
            for (int i = 0; i < 8; i++) {
                float at = i < 4 ? HANE + i * 3 : HANE + 11 + (i - 4) * 1.3F;
                open[i] = CoreCurve.back((t - at) / 5.5F);
            }
            // 突風の瞬間、しなる
            float whip = shock > 0 ? 0.09F * Mth.sin(shock * 0.55F) * (float) Math.exp(-shock * 0.06F) : 0.012F * Mth.sin(wind * 0.10F);
            bone.clear();
            big.clear();
            // 柱: 節のある竹
            k.at(new Matrix4f());
            Vector3f z = wheel.transformDirection(new Vector3f(0, 0, 1));
            float hx = -z.x * R * 0.07F, hy = -z.y * R * 0.07F, hz = -z.z * R * 0.07F, len = R * 1.23F, thick = R * 0.036F;
            int joints = 11;
            for (int i = 0; i < joints; i++) {
                float a = i / (float) joints, b = (i + 1F) / joints;
                if (a > rise) break;
                float ya = (a - 1) * len * rise, yb = (b - 1) * len * rise, down = -len * (1 - rise), qa = whip * a * a * len, qb = whip * b * b * len, wa = thick * (1.25F - 0.35F * a), wb = thick * (1.25F - 0.35F * b);
                float xa = hx + (float) f.x * qa, za = hz + (float) f.z * qa, xb = hx + (float) f.x * qb, zb = hz + (float) f.z * qb, m = 0.965F;
                k.tube(bone, xa, hy + ya + down, za, Mth.lerp(m, xa, xb), hy + Mth.lerp(m, ya, yb) + down, Mth.lerp(m, za, zb), wa, wa * 0.94F, 12, Kazaguruma.BAMBOO, 1);
                k.tube(bone, Mth.lerp(m, xa, xb), hy + Mth.lerp(m, ya, yb) + down, Mth.lerp(m, za, zb), xb, hy + yb + down, zb, wb * 1.13F, wb * 1.13F, 12, Kazaguruma.BAMBOO, 0.06F);
            }
            Matrix4f lean = new Matrix4f(wheel).rotateX(-whip * 2.2F);
            k.r = R;
            k.curlZ = 0.62F;
            k.cols = 16;
            k.rows = 9;
            k.flutter = 0.16F + (shock > 0 ? 0.6F * CoreCurve.smooth(shock / 5) : 0);
            k.time = wind;
            float zf = R * 0.24F;
            if (rise > 0.8F) {
                // 軸
                k.angle = 0;
                k.at(lean).tube(bone, 0, 0, -R * 0.10F, 0, 0, zf + R * 0.03F, R * 0.028F, R * 0.028F, 10, Kazaguruma.BAMBOO, 1);
                // 四枚は竹ごと外れて野へ。残りは裂けたまま骨に下がる
                ochi.clear();
                for (int n = 0; n < OCHI.length; n++) if (shock > hazure(n)) {
                    open[OCHI[n]] = 0;
                    fall(n, shock, wind, lean, zf);
                }
                k.r = R;
                k.flutter = 0.16F + (shock > 0 ? 0.45F * CoreCurve.smooth(shock / 5) : 0);
                k.angle = -turn * 0.8F;
                k.at(new Matrix4f(lean).translate(0, 0, R * 0.01F));
                k.sheet = Kazaguruma.OO + 2;
                k.blades(big, 45, open, 4);
                k.ribs(bone, 45, open, 4, R * 0.0085F);
                k.angle = turn;
                k.at(new Matrix4f(lean).translate(0, 0, zf));
                k.sheet = Kazaguruma.OO;
                k.blades(big, 0, open, 0);
                k.ribs(bone, 0, open, 0, R * 0.0085F);
                k.pin(bone, R * 0.115F, 24);
                if (shock < 9) for (int i = 0; i < 4; i++) streamer(turn + i * 90, open[i] * (1 - CoreCurve.smooth(shock / 9)), wind, i);
            }
            Vec3 o = hub;
            FxShader sh = washi(fr, o, sun);
            if (sh == null) return;
            sh.set("LightOne", 0F, hubLight / 16).set("Erode", gone);
            if (bone.n > 0) {
                bone.upload(false);
                bone.draw();
            }
            if (big.n > 0) {
                sh.set("Tear", 0.45F * CoreCurve.clamp(shock / 10));
                big.upload(false);
                big.draw();
            }
            if (ochi.n > 0) {
                sh.set("Tear", 0.41F * CoreCurve.clamp(shock / 8)).set("Erode", CoreCurve.smooth((shock - 62) / 34));
                ochi.upload(false);
                ochi.draw();
            }
        }

        /** 外れた羽根の落ちる所。大風車の下の野を囲む */
        private Vec3 spot(int n) {
            float an = CHI[n][0] * Mth.DEG_TO_RAD, far = CHI[n][1] * R / 22;
            Vec3 p = at.add(f.scale(Mth.cos(an) * far)).add(right.scale(Mth.sin(an) * far));
            float y = height(p.x, p.z);
            return new Vec3(p.x, Float.isNaN(y) ? at.y : y, p.z);
        }

        /** 外れた大羽根。竹と千代紙の一枚が、翻りながら落ちて、帆のように野へ刺さる */
        private void fall(int n, float shock, float wind, Matrix4f lean, float zf) {
            int i = OCHI[n];
            boolean front = i < 4;
            float q = shock - hazure(n), len = nagasa(n), u = CoreCurve.clamp(q / len), turn = clock(OO, HANATSU + hazure(n)), deg = front ? 0 : 45;
            k.angle = front ? turn : -turn * 0.8F;
            float th = (k.angle + deg + i % 4 * 90) * Mth.DEG_TO_RAD, cx = Mth.cos(th), cy = Mth.sin(th);
            // 羽根の真ん中を軸に翻す
            Vector3f mid = new Vector3f((cx * 0.5F - cy * 0.18F) * R, (cy * 0.5F + cx * 0.18F) * R, 0);
            Matrix4f m0 = new Matrix4f(lean).translate(0, 0, front ? zf : R * 0.01F);
            Vector3f c0 = m0.transformPosition(new Vector3f(mid));
            // 落ちた姿: 立つ帆か、伏せた一枚か
            Vec3 p = spot(n), face = foot.subtract(p).multiply(1, 0, 1).normalize().yRot(CHI[n][3] * Mth.DEG_TO_RAD), up = new Vec3(0, 1, 0);
            boolean stand = CHI[n][2] != 0;
            Vec3 nz = stand ? face.add(0, 0.24, 0).normalize() : up.add(face.scale(0.42)).normalize(), side = up.cross(face);
            Vec3 ax = stand ? up.scale(CHI[n][2] * 0.86).add(side.scale(0.5)) : side;
            ax = ax.subtract(nz.scale(ax.dot(nz))).normalize();
            Vec3 ay = nz.cross(ax);
            Matrix4f m1 = new Matrix4f((float) ax.x, (float) ax.y, (float) ax.z, 0, (float) ay.x, (float) ay.y, (float) ay.z, 0, (float) nz.x, (float) nz.y, (float) nz.z, 0, 0, 0, 0, 1).rotateZ(-th);
            Quaternionf turnTo = m0.getNormalizedRotation(new Quaternionf()).slerp(m1.getNormalizedRotation(new Quaternionf()), CoreCurve.smooth(u));
            float late = Math.max(0, q - len), tip = 1.1F * (n % 2 == 0 ? 1 : -1) * Mth.sin(u * Mth.PI) + 0.09F * (float) Math.exp(-late * 0.16F) * Mth.sin(late * 0.8F) + 0.012F * Mth.sin(wind * 0.22F + n * 2);
            turnTo.premul(new Quaternionf().rotationAxis(tip, (float) side.x, (float) side.y, (float) side.z));
            float go = 1 - (float) Math.pow(1 - u, 1.5), down = (float) Math.pow(u, 1.8), ly = (float) (p.y - hub.y) + R * (stand ? 0.5F * Math.abs((float) ax.y) - 0.06F : 0.06F);
            Vector3f to = new Vector3f(Mth.lerp(go, c0.x, (float) (p.x - hub.x)), Mth.lerp(down, c0.y, ly) + R * 0.14F * Mth.sin(u * Mth.PI), Mth.lerp(go, c0.z, (float) (p.z - hub.z)));
            k.at(new Matrix4f().translation(to).rotate(turnTo).translate(-mid.x, -mid.y, -mid.z));
            k.flutter = 0.42F - 0.24F * CoreCurve.smooth(late / 14);
            k.sheet = front ? Kazaguruma.OO : Kazaguruma.OO + 2;
            float[] solo = new float[8];
            solo[i] = 1;
            k.blades(ochi, deg, solo, front ? 0 : 4);
            k.ribs(ochi, deg, solo, front ? 0 : 4, R * 0.0085F);
        }

        /** 羽根の先から、回った跡へ長く引く紅白の吹き流し */
        private void streamer(float deg, float open, float wind, int seed) {
            if (open < 0.9F) return;
            float r0 = R * 1.0F, wide = R * 0.030F, zf = R * 0.02F;
            int n = 18;
            float[] p = new float[(n + 1) * 6];
            for (int i = 0; i <= n; i++) {
                float u = i / (float) n, a = (deg - 58 * u) * Mth.DEG_TO_RAD, wave = Mth.sin(u * 11 - wind * 0.8F + seed), r = r0 * (1 - 0.05F * u) + R * 0.035F * u * wave, z = zf - R * 0.10F * u + R * 0.03F * u * Mth.cos(u * 9 - wind * 0.7F + seed), w = wide * (1 - 0.55F * u), tw = 0.9F * Mth.sin(u * 6 - wind * 0.5F + seed);
                for (int q = 0; q < 2; q++) {
                    float k = (q == 0 ? -1 : 1) * w;
                    p[i * 6 + q * 3] = Mth.cos(a) * (r + k * Mth.cos(tw));
                    p[i * 6 + q * 3 + 1] = Mth.sin(a) * (r + k * Mth.cos(tw));
                    p[i * 6 + q * 3 + 2] = z + k * Mth.sin(tw);
                }
            }
            for (int i = 0; i < n; i++) for (int q = 0; q < 4; q++) {
                int e = i + (q == 1 || q == 2 ? 1 : 0), side = q >= 2 ? 3 : 0, b = e * 6 + side;
                k.raw(big, p[b], p[b + 1], p[b + 2], 0, 0, 1, e / (float) n * 5 % 1.0001F, q >= 2 ? 1 : 0, Kazaguruma.ROPE, 1);
            }
        }

        @Override
        public void close() {
            for (KazeGl.Mesh m : new KazeGl.Mesh[]{near, far, big, bone, ochi, uzu, kami}) m.delete();
        }

        // ---- 術の層と演出

        void start() {
            if (!KazeGl.usable()) return;
            plant();
            vortex();
            petals();
            hubLight = light(hub.x, hub.y, hub.z);
            KazeGl.add(this);
            Tekaza te = new Tekaza(c, t -> clock(TE, (float) t));
            te.life = OWARI + 14;
            te.turned = 163;
            KazeGl.add(te);
            c.draw(OWARI + 14, (d, t, age) -> te.hand(d));
            if (c.entity() instanceof LivingEntity e) Bosom.keep(e, OWARI + 14);

            Vec3 far = hub.add(f.scale(R * 1.7)).add(0, -R * 0.12, 0), ring = at.add(f.scale(1.5)).add(0, TAKASA * s, 0);
            c.after(IBUKI, () -> Stage.sky(at, 170, YUUYAKE, 16, OWARI - IBUKI - 26, 46).glowAt(far));
            c.after(HANE - 2, () -> Stage.shine(() -> far, 90, 0xFFC880, 0.55F, 8, HANATSU - HANE + 20, 40));
            sunDisc(far);
            shadow();
            breath(te);
            sprout();
            lines(ring);
            c.after(TATSU, () -> erupt());
            for (int i = 0; i < 4; i++) {
                int n = i;
                c.after(HANE + i * 3, () -> {
                    NkSounds.play(c.level, at.add(0, 6, 0), "futon.rasen_kazaguruma.hiraku", 3.4F, 0.80F + n * 0.09F);
                    FxScreen.shake(0.12F + 0.05F * n, 5, at, 60);
                });
            }
            c.after(HANE + 12, () -> {
                NkSounds.play(c.level, at.add(0, 6, 0), "futon.rasen_kazaguruma.hiraku", 4F, 0.62F);
                FxScreen.shake(0.4F, 9, at, 70);
            });
            c.after(TOME, () -> NkSounds.play(c.level, foot.add(0, 1.5, 0), "futon.rasen_kazaguruma.tome", 2F, 1F));
            c.after(HANATSU, this::burst);
            if (c.entity() != null) {
                Entity e = c.entity();
                int[] now = {0};
                c.every(OWARI + 14, i -> now[0] = i);
                c.after(IBUKI + 2, () -> LoopSound.follow(e, "futon.rasen_kazaguruma.karakara", 1.1F, () -> now[0] < TOME && e.isAlive()).fade(6, 0).pitch(() -> 0.8 + 0.4 * CoreCurve.smooth((now[0] - IBUKI) / 30F)));
                c.after(MAU - 6, () -> LoopSound.follow(e, "futon.rasen_kazaguruma.unari", 2.2F, () -> now[0] < TOME && e.isAlive()).fade(16, 0));
                c.after(HANATSU + 26, () -> LoopSound.follow(e, "futon.rasen_kazaguruma.nagori", 0.9F, () -> now[0] < OWARI && e.isAlive()).fade(14, 16));
            }
            if (c.mine()) {
                Stage.quiet(OWARI + 6);
                c.after(TOME - 1, () -> Stage.hush(HANATSU - TOME));
                c.after(TOME, () -> Stage.kage(SHU, () -> te.hub));
                c.after(TOME + 3, () -> Sakuga.look(Sakuga.Look.HANGA, 1, HANATSU - TOME - 3, 1, 0x1C2A58, 0xF6E4BE));
                c.after(HANATSU - 8, () -> Sakuga.arm(12));
                c.after(HANATSU, () -> Sakuga.wipe(Sakuga.Wipe.HARAI, 6, 0xFFF4DC));
            }
            if (c.entity() instanceof LivingEntity e) cuts(e, te);
        }

        /** 羽根の後ろの大きな夕日と、横にたなびく霞 */
        private void sunDisc(Vec3 far) {
            FxStyle disc = FxStyle.disc().ramp(HI).glow(0.35F).bloom(0.35F).lit(0).soft(0), halo = FxStyle.glow().ramp(HI).heat(0.7F).glow(1).bloom(0.2F).soft(0);
            FxStyle haze = FxStyle.tile("smoke", "noise").uvA(1.4F, 1).uvB(2.2F, 1).scrollA(0.0006F, 0).ramp(FxRamp.stops(0F, 0xC46A5A, 0.5F, 0xF0A878, 1F, 0xFFDCA8)).glow(0).bloom(0).lit(0).edge(0.35F, 0.42F).edgeSoft(0.4F).soft(0);
            c.draw(ME, HANATSU + 46 - ME, (d, t, age) -> {
                float in = CoreCurve.smooth(age / 18) * (1 - CoreCurve.smooth((age + ME - HANATSU - 16) / 30));
                d.billboard(halo.alpha(0.55F * in), far, R * 2.1F, 0);
                d.billboard(disc.alpha(in), far, R * 0.80F, 0);
                for (int i = 0; i < 4; i++) d.at(far.add(right.scale(R * (hash(i * 7) - 0.5) * 1.1)).add(0, R * (-0.42 + 0.23 * i), 0).subtract(f.scale(0.6 + i * 0.3))).face(f.scale(-1)).quad(haze.alpha(0.8F * in), R * (0.75F + 0.35F * hash(i)), R * 0.055F);
            });
        }

        /** 野を掃く、大風車の影 */
        private void shadow() {
            FxStyle kage = FxStyle.sprite("kaza_kage").ramp(SUMI).glow(0).bloom(0).lit(0.2F);
            Vec3 on = at.subtract(f.scale(R * 0.12));
            c.draw(HANE, HANATSU - HANE + 12, (d, t, age) -> {
                float a = age + HANE, in = CoreCurve.smooth((a - HANE - 2) / 12), out = CoreCurve.smooth((a - HANATSU) / 8);
                d.decal(kage.alpha(0.42F * in * (1 - out)).erode(out), on, R * (0.35F + 0.65F * CoreCurve.out((a - HANE) / 13)), clock(OO, a), 9);
            });
        }

        /** 息 */
        private void breath(Tekaza te) {
            c.every(IBUKI + 6, i -> {
                if (i < IBUKI || c.entity() == null) return;
                FxPose m = new FxPose();
                if (!c.bone("mouth").resolve(1, m) || m.view) return;
                Vec3 from = m.pos(), to = te.hub.subtract(from).normalize();
                c.emit("wind_streak").ramp(Kaze.AIR).heat(1.35F).at(from).sphere(0.03F).dir(to, 10).speed(0.10F, 0.17F).drag(0.92F).life(5, 8).size(0.07F, 0.13F).alpha(0.85F, Curve.FADE).burst(2);
                c.emit("smoke_poof").ramp(Kaze.AIR).heat(1.2F).glow(0.05F).lit(0.4F).soft(0.05F).at(from).dir(to, 14).speed(0.05F, 0.10F).drag(0.88F).life(6, 9).size(0.03F, 0.06F).sizeCurve(Curve.of(0, 0.4F, 1, 1.6F)).alpha(0.35F, Curve.FADE).burst(1);
                        });
        }

        /** 芽吹きの波。風が草を伏せて走り、地面が小さく弾ける */
        private void sprout() {
            c.after(ME - 2, () -> {
                NkSounds.play(c.level, foot, "futon.rasen_kazaguruma.mebuki", 2.4F, 1F);
                Kaze.nabiki(c, foot, f, 80, 2, 21, NAMI, 0, 70);
            });
            FxRamp dust = c.dustRamp(foot), leaf = Kaze.leafy(c, foot);
            c.every(ME + 22, i -> {
                int q = i - ME;
                if (q < 0) return;
                float r = 1 + q * NAMI;
                for (int j = 0; j < 4 + q / 3; j++) {
                    float a = c.rand(-1.5F, 1.5F);
                    Vec3 p = foot.add(f.scale(Mth.cos(a) * r)).add(right.scale(Mth.sin(a) * r));
                    float y = height(p.x, p.z);
                    if (Float.isNaN(y)) continue;
                    Vec3 g = new Vec3(p.x, y + 0.1, p.z);
                    c.emit("kusa").ramp(leaf).matte().at(g).sphere(0.3F).dir(f.add(0, 1.4, 0), 30).speed(0.14F, 0.34F).drag(0.94F).gravity(0.012F).life(12, 22).size(0.05F, 0.10F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(2);
                    if (j % 2 == 0) Kaze.dust(c, dust, 0.55F).at(g).sphere(0.3F).upward(40).speed(0.04F, 0.12F).burst(1);
                }
            });
            // 野を走る風の筆
            FxStyle brush = Kaze.brush(Kaze.AIR, 2.2F, 0.8F, 0.05F);
            for (int i = 0; i < 9; i++) {
                float side = (i - 4) * 2.7F + c.rand(-1, 1), y = c.rand(0.5F, 2.4F), late = c.rand(0, 5), sway = c.rand(0, 6);
                FxPath path = new FxPath();
                c.draw(ME - 1, 26, (d, t, age) -> {
                    float head = (age - late) * 1.75F;
                    path.clear();
                    for (int q = 0; q <= 16; q++) {
                        float u = q / 16F, x = head - 11 * (1 - u);
                        Vec3 p = foot.add(f.scale(x)).add(right.scale(side * (0.35F + 0.05F * x) + 0.5F * Mth.sin(x * 0.4F + sway))).add(0, y + 0.35F * Mth.sin(x * 0.3F + sway), 0);
                        path.add(p.x, p.y, p.z, 0.22F * Mth.sin(u * Mth.PI) * (0.4F + 0.6F * u), x < 0.5F ? 0 : 1);
                    }
                    d.ribbon(brush.alpha(0.75F * CoreCurve.clamp((age - late) / 3)).erode(0.15F + 0.85F * CoreCurve.smooth((t - 0.6F) / 0.4F)), path);
                });
            }
        }

        /** 敵を巻く風の筋。時計が止まれば、宙に掛かったまま動かない */
        private void lines(Vec3 ring) {
            int n = 15;
            FxPath path = new FxPath();
            FxStyle a = Kaze.brush(Kaze.AIR, 3, 0.9F, 0).heat(1.15F), b = Kaze.brush(FxRamp.stops(0F, 0x8A4A3A, 0.4F, 0xE09A66, 0.75F, 0xFFDFA6, 1F, 0xFFF8E4), 3, 0.9F, 0);
            c.draw(MAU - 4, HANATSU - MAU + 22, (d, t, age) -> {
                float now = age + MAU - 4, wind = clock(KAZE, now), out = now - HANATSU, burst = CoreCurve.out(out / 16), gone = CoreCurve.smooth(out / 15);
                for (int i = 0; i < n; i++) {
                    float w = hash(i * 5 + 2), h = (i + 0.5F) / n, r = (3.6F + 9 * hash(i * 3 + 1) * (0.5F + 0.5F * h)) * (1 + 2.4F * burst), a0 = i * 2.4F + wind * (0.105F + 0.05F * w), y = 0.8F + 17 * h * s, span = 1.0F + 1.1F * hash(i + 40), in = CoreCurve.clamp((age - i * 1.1F) / 8);
                    if (in <= 0) continue;
                    path.clear();
                    for (int q = 0; q <= 20; q++) {
                        float u = q / 20F, an = a0 - span * (1 - u), rr = r * (1 + 0.10F * (1 - u));
                        path.add(at.x + Mth.cos(an) * rr, at.y + y + 1.8F * (u - 0.5F) + 0.4F * Mth.sin(an * 2 + i), at.z + Mth.sin(an) * rr, (0.16F + 0.26F * w) * Mth.sin(u * Mth.PI) * (0.35F + 0.65F * u) * (1 + burst), 1);
                    }
                    d.ribbon((i % 3 == 0 ? b : a).heat(now >= TOME && now < HANATSU ? 0.42F : 1.15F).alpha(0.85F * in).erode(0.12F + 0.88F * gone), path);
                }
            });
        }

        private void erupt() {
            Vec3 g = root;
            FxRamp dust = c.dustRamp(g);
            Kaze.dust(c, dust, 2.4F).at(g).sphere(2).upward(38).speed(0.3F, 0.8F).life(20, 34).burst(22);
            Kaze.dust(c, dust, 1.8F).at(g.add(0, 0.4, 0)).ring(2.5F, 1).outward().speed(0.35F, 0.7F).life(18, 30).burst(18);
            FxScreen.shake(0.55F, 9, g, 60);
        }

        /** 離した瞬間。逆回りの突風が、輪になって野を走る */
        private void burst() {
            FxGround g = FxGround.around(c.level, at, 24);
            FxRamp dust = c.dustRamp(at);
            for (int n = 0; n < OCHI.length; n++) {
                Vec3 p = spot(n);
                float k = n;
                c.after(Math.round(hazure(n) + nagasa(n)), () -> {
                    NkSounds.play(c.level, p, "futon.rasen_kazaguruma.take", 2.2F, 0.62F + 0.05F * k);
                    FxScreen.shake(0.30F, 6, p, 45);
                    Kaze.dust(c, dust, 1.1F).at(p.add(0, 0.3, 0)).ring(3 * R / 22, 2).outward().speed(0.3F, 0.7F).life(12, 20).burst(9);
                });
            }
            FxStyle low = FxStyle.tile("smoke", "noise").uvA(16, 1).uvB(10, 1).scrollA(0, -0.03F).ramp(dust).matte().edge(0, 0.45F).edgeSoft(0.22F).soft(0.5F);
            FxScreen.shake(1.1F, 16, at, 90);
            if (c.mine()) {
                FxScreen.radialBlur(0.5F, 7);
                FxScreen.speedLines(0.5F, 7, 0xFFF4DC);
            }
            c.draw(16, (d, t, age) -> {
                float r = 2 + 2.2F * age, w = CoreCurve.smooth((t - 0.35F) / 0.65F);
                d.groundRing(low.erode(0.15F + 0.85F * w), at, r * 0.70F, r, 2.6F * (1 - 0.6F * t), g);
                d.warpRing(at.add(0, 6, 0), 3 + r * 1.5F, 0.86F, 0.12F, 0.9F * (1 - t));
            });
            // 溜まっていた風が、逆回りの筆になって四方へ抜ける
            FxStyle haku = Kaze.brush(Kaze.AIR, 3, 0.9F, 0.06F).heat(1.2F), hi = Kaze.brush(FxRamp.stops(0F, 0xB0603A, 0.4F, 0xF0A868, 0.75F, 0xFFE6B4, 1F, 0xFFFAEA), 3, 0.9F, 0.06F);
            FxPath path = new FxPath();
            c.draw(20, (d, t, age) -> {
                for (int i = 0; i < 26; i++) {
                    float w = hash(i * 9 + 4), h = hash(i * 5 + 11), late = 3 * w, q = age - late;
                    if (q <= 0) continue;
                    float a0 = i * 2.39996F, reach = 3 + (1.9F + 0.8F * w) * q, y = 0.6F + 15 * h * h * s;
                    path.clear();
                    for (int k = 0; k <= 16; k++) {
                        float u = k / 16F, r = Math.max(1.5F, reach - 9 * (1 - u)), an = a0 - 0.95F * (float) Math.log(r);
                        path.add(at.x + Mth.cos(an) * r, at.y + y + 0.10F * r * (h - 0.3F), at.z + Mth.sin(an) * r, (0.28F + 0.45F * w) * Mth.sin(u * Mth.PI) * (0.3F + 0.7F * u), 1);
                    }
                    d.ribbon((i % 3 == 0 ? hi : haku).erode(0.10F + 0.90F * CoreCurve.smooth((q - 7) / 9)), path);
                }
            });
            Kaze.dust(c, dust, 2.0F).at(at.add(0, 0.5, 0)).ring(4, 2).outward().speed(0.7F, 1.5F).life(18, 32).burst(26);
            c.light(26, 0xFFE0B0, 1.6F, 12);
        }

        private void cuts(LivingEntity e, Tekaza te) {
            CutList l = CutList.of(e, JutsuRank.S);
            Vec3 ring = at.add(f.scale(1.5)).add(0, TAKASA * s, 0);
            boolean roof = R < 12;
            CutList.Spot hand = () -> te.hub;
            // 一: 一本の風車。その向こうに息を吸う顔
            l.cut(ME).from(l.me(0.98, 1.74, 1.86)).to(l.me(0.74, 1.66, 1.62)).look(() -> te.hub.add(0, 0.02, 0)).lookTo(() -> te.hub.add(0, -0.02, 0)).fov(-0.30F, -0.38F).roll(3, -1).ease(CutList::linear);
            // 二: 草の高さで、足もとから走り去る芽吹きの波を見送る
            l.cut(TATSU + 4 - ME).from(l.me(-1.5, 0.42, -2.3)).to(l.me(-2.0, 1.15, -3.0)).look(l.me(0.8, 0.9, 6)).lookTo(CutList.at(at.add(0, 2.2, 0))).fov(0.10F, 0.02F).roll(-3, 1).wipe(Sakuga.Wipe.HARAI, 7, 0xFFF0D2);
            // 三: 見上げる。夕日を背に、一枚ずつ開く
            l.cut(76 - TATSU - 4).from(l.me(1.5, 0.35, -2.6)).to(l.me(2.1, 0.28, -3.6)).look(() -> e.position().add(0, 2.4, 0).lerp(hub, roof ? 0.5 : 0.66)).lookTo(() -> e.position().add(0, 2.4, 0).lerp(hub, roof ? 0.5 : 0.72)).fov(0.02F, 0.10F).roll(5, 0).ease(CutList::linear).wipe(Sakuga.Wipe.HIKARI, 6, 0xFFE9BE);
            // 四: 渦の真上から。影の羽根が野を掃き、敵が木の葉のように回る
            if (roof) l.cut(98 - 76).from(l.aim(at, -9, 3, 8)).to(l.aim(at, -7, 2.4, 9)).look(CutList.at(ring)).wipe(Sakuga.Wipe.SUMI, 7, 0x2A2038);
            else l.cut(98 - 76).from(l.aim(at, 3.5, TAKASA * s + 12.5, 5.5)).to(l.aim(at, -1.5, TAKASA * s + 9.5, 4.5)).look(CutList.at(at.add(f.scale(1.5)).add(0, 1, 0))).roll(-22, 14).fov(0.06F, 0.0F).ease(CutList::linear).free().wipe(Sakuga.Wipe.SUMI, 7, 0x2A2038);
            // 五: 指が、羽根を止める
            l.cut(112 - 98).from(l.me(0.62, 1.74, 2.35)).to(l.me(0.42, 1.66, 1.80)).look(l.me(0.10, 1.50, 0.30)).lookTo(l.me(0.10, 1.56, 0.30)).fov(-0.10F, -0.28F).roll(-4, -2).ease(CutList::in);
            // 六: 止まった世界を、ゆっくり横切る。離した瞬間、版画が掃き払われる
            int lr = l.side(at, 6, 2, 21, hub.add(0, -R * 0.5, 0), ring);
            l.cut(138 - 112).from(l.me(lr * 4.2, 0.9, -5.6)).to(l.me(lr * 6.6, 1.5, -6.4)).look(CutList.at(at.add(f.scale(3)).add(0, roof ? 4 : 11.5, 0))).fov(0.12F, 0.18F).roll(lr * 2, 0).ease(CutList::linear);
            // 七: 両腕を開いた姿を正面の足もとから。紙の嵐がカメラを追い越していく
            l.cut(148 - 138).from(l.me(-0.55, 0.45, 2.1)).to(l.me(-1.0, 0.36, 3.3)).look(() -> e.position().add(0, 1.62, 0)).fov(0.04F, 0.10F).roll(-9, -2);
            // 八: 引き。羽根を失った竹の野に刻まれた渦と、降る紙。小さな術者
            if (roof) l.cut(163 - 148).from(l.me(1.6, 1.8, -3.2)).to(l.me(2.2, 1.9, -4.0)).look(CutList.at(ring));
            else l.cut(163 - 148).from(l.aim(at, lr * 8, 25, 11)).to(l.aim(at, lr * 12, 19, 13)).look(CutList.at(at.add(f.scale(-3.5)))).lookTo(CutList.at(at.add(f.scale(-4)).add(0, 1, 0))).fov(0.10F, 0.06F).roll(lr * 3, 0).ease(CutList::linear).free();
            // 九: 手の中の一本と、骨だけになって薄れていく大風車
            l.cut(OWARI - 163).from(l.me(1.75, 1.20, -1.15)).to(l.me(1.35, 1.34, -0.80)).look(() -> te.hub.add(f.scale(0.3)).add(0, 0.16, 0)).lookTo(() -> te.hub.add(0, 0.10, 0)).fov(0.02F, -0.14F).roll(2, 0).wipe(Sakuga.Wipe.YABURE, 8, 0xF4E6C8);
            l.out(10);
            // 一人称: 手元の一本 → 野 → 大風車 → 敵 → 指先 → 突風に押される → 舞う紙 → 戻る
            l.gaze(ME, 8, () -> at.add(0, 0.6, 0), 0.75F, -2, 0).gaze(TATSU + 4, 9, () -> hub.add(0, -R * 0.1, 0), 0.86F, 3, 0).gaze(76, 10, () -> ring, 0.85F, -2, 0).gaze(98, 7, () -> at.add(0, 5, 0), 0.7F).gaze(HANATSU, 4, () -> hub.add(0, -R * 0.35, 0), 0.7F, 4, 1.5F).gaze(HANATSU + 22, 14, () -> hub.add(0, -R * 0.2, 0), 0.55F).gaze(OWARI - 26, 20, null, 0);
            l.play();
        }
    }
}
