package dev.kiso.ninkai.client.jutsu.saton;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.pack.saton.KuroganeOotachi;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * 斬り離された物の上半分。切り口に沿って滑り、傾き、落ちて砕ける。
 * 本物のブロックは同じ計算でサーバーが 1 tick 後に消し、あとで元へ戻す。
 */
final class Zureru extends FxNode {
    private static final int MATSU = 5, LIFE = 58;

    private record Mass(BlockPos pos, BlockState state) {}

    private final FxContext c;
    private final List<Mass> blocks = new ArrayList<>();
    private final Vec3 pivot, slide, axis;
    private final double drop;
    private final float lag, lean;
    private boolean down;

    private Zureru(FxContext c, Vec3 at, Vec3 f, List<BlockPos> part, int n) {
        super(LIFE);
        this.c = c;
        Set<BlockPos> in = new HashSet<>(part);
        for (BlockPos p : part) {
            BlockState s = c.level.getBlockState(p);
            if (s.getRenderShape() != RenderShape.MODEL) continue;
            // 中に埋もれて見えない物は描かない
            boolean seen = false;
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (!in.contains(q) || !c.level.getBlockState(q).canOcclude()) seen = true;
            }
            if (seen) blocks.add(new Mass(p.immutable(), s));
        }
        AABB b = KuroganeOotachi.box(part);
        Vec3 r = new Vec3(-f.z, 0, f.x), m = b.getCenter();
        double tan = Math.tan(KuroganeOotachi.KATAMUKI * Mth.DEG_TO_RAD);
        // 切り口は右下がり。右へ滑り、右の縁を軸に倒れる
        slide = r.add(0, -tan, 0);
        double half = Math.abs(r.x) * b.getXsize() / 2 + Math.abs(r.z) * b.getZsize() / 2;
        pivot = new Vec3(m.x, b.minY, m.z).add(r.scale(half * 0.7));
        axis = f;
        double g = Targets.groundY(c.level, pivot.x + r.x * (half + 1), pivot.y, pivot.z + r.z * (half + 1), 2, 12);
        drop = Double.isNaN(g) ? 3 : Math.max(0, pivot.y - g);
        lag = 0.8F * (n % 4) + (float) (pivot.subtract(at).horizontalDistance() * 0.12);
        lean = (float) Mth.clamp(150 / (3 + b.getYsize()), 9, 34);
    }

    static void start(FxContext c, Vec3 at, Vec3 f, List<List<BlockPos>> parts) {
        int n = 0;
        for (List<BlockPos> p : parts) {
            if (n > 24) break;
            Zureru z = new Zureru(c, at, f, p, n++);
            if (!z.blocks.isEmpty()) FxEngine.add(z);
        }
        // 切り口は一瞬だけ白く光る
        FxStyle line = FxStyle.strip().ramp(FxRamp.WHITE).heat(1.5F).glow(1).bloom(1).edgeSoft(0.1F);
        for (List<BlockPos> p : parts) {
            AABB b = KuroganeOotachi.box(p);
            Vec3 m = b.getCenter(), r = new Vec3(-f.z, 0, f.x);
            double w = Math.min(4.5, Math.abs(r.x) * b.getXsize() / 2 + Math.abs(r.z) * b.getZsize() / 2 + 0.4), dz = Math.min(4, Math.abs(f.x) * b.getXsize() / 2 + Math.abs(f.z) * b.getZsize() / 2 + 0.05);
            Vec3 q = new Vec3(m.x, 0, m.z).subtract(f.scale(dz)), i = q.subtract(r.scale(w)), o = q.add(r.scale(w));
            Vec3 a = new Vec3(i.x, KuroganeOotachi.plane(at, f, i.x, i.z), i.z), e = new Vec3(o.x, KuroganeOotachi.plane(at, f, o.x, o.z), o.z);
            c.draw(9, (d, t, age) -> d.beam(line.alpha(1 - t).erode(t * 0.8F), a, e, 0.09F * (1 - t)));
        }
    }

    /** 滑った量 / 倒れた角度 / 落ちた量 */
    private float run(float age) {
        float a = Math.max(0, age - MATSU - lag);
        return a;
    }

    private Vec3 off(float a) {
        double s = Math.min(1.5, 0.006 * a * a + 0.02 * a), y = Math.max(0, a - 13);
        return slide.scale(s).add(0, -Math.min(drop, 0.032 * y * y), 0);
    }

    private float turn(float a) {
        float k = Math.max(0, a - 9);
        return Math.min(96, 0.0028F * lean * k * k);
    }

    /** 砕けて減っていく割合 */
    private float gone(float a) {
        return CoreCurve.clamp((a - ochiru()) / 9F);
    }

    /** 地面に着く時 */
    private float ochiru() {
        return 13 + (float) Math.sqrt(Math.max(0.5, drop) / 0.032) + 2;
    }

    @Override
    protected void tick() {
        float a = run(age);
        if (a > 0 && a < 12 && age % 2 == 0) {
            // 切り口から零れる粉
            for (int i = 0; i < 2; i++) {
                Mass m = blocks.get(c.random.nextInt(blocks.size()));
                Vec3 p = new Vec3(m.pos.getX() + 0.5, KuroganeOotachi.plane(c.pos, c.dir.multiply(1, 0, 1).normalize(), m.pos.getX() + 0.5, m.pos.getZ() + 0.5), m.pos.getZ() + 0.5);
                c.emit("smoke_poof_small").ramp(c.dustRamp(p)).matte().at(p).box(0.4F, 0.05F, 0.4F).upward(170).speed(0.02F, 0.08F).gravity(0.01F).life(8, 16).size(0.25F, 0.55F).alpha(0.7F, Curve.BELL).burst(2);
            }
        }
        if (!down && a >= ochiru()) {
            down = true;
            Vec3 p = pivot.add(slide.scale(1.5)).add(0, -drop, 0);
            dev.kiso.ninkai.client.fx.FxScreen.shake(0.35F, 6, p, 30);
            for (int i = 0; i < 7; i++) c.emit("smoke_billow").ramp(c.dustRamp(p.add(0, -0.5, 0))).matte().at(p).box(2, 0.4F, 2).outward().lift(0.03F).speed(0.08F, 0.3F).drag(0.88F).life(16, 30).size(0.8F, 1.8F).sizeCurve(Curve.POP).alpha(0.75F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.35F, 0.1F, 1, 1)).burst(2);
        }
        float was = gone(run(age - 1)), now = gone(a);
        if (now > was) {
            for (int i = 0; i < blocks.size(); i++) {
                float h = SunaNami.hash(i);
                if (h < was || h >= now || i % 3 != 0) continue;
                Mass m = blocks.get(i);
                Vec3 p = move(new Vec3(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5), a);
                for (int k = 0; k < 5; k++) {
                    c.level.addParticle(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, m.state), p.x + c.rand(-0.5F, 0.5F), p.y + c.rand(-0.5F, 0.5F), p.z + c.rand(-0.5F, 0.5F), c.rand(-0.15F, 0.15F), c.rand(0.05F, 0.3F), c.rand(-0.15F, 0.15F));
                }
            }
        }
        if (now >= 1) kill();
    }

    private Vec3 move(Vec3 p, float a) {
        Vec3 v = p.subtract(pivot);
        double t = -turn(a) * Mth.DEG_TO_RAD, cs = Math.cos(t), sn = Math.sin(t);
        // axis のまわりの回転
        Vec3 w = v.scale(cs).add(axis.cross(v).scale(sn)).add(axis.scale(axis.dot(v) * (1 - cs)));
        return pivot.add(w).add(off(a));
    }

    @Override
    protected void render(FxDraw d, float age) {}

    @Override
    protected void solid(PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {
        float a = run(age + partial), gone = gone(a);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), o = off(a);
        BlockRenderDispatcher br = Minecraft.getInstance().getBlockRenderer();
        RandomSource rnd = RandomSource.create();
        ps.pushPose();
        ps.translate(pivot.x + o.x - cam.x, pivot.y + o.y - cam.y, pivot.z + o.z - cam.z);
        ps.mulPose(Axis.of(axis.toVector3f()).rotationDegrees(-turn(a)));
        for (int i = 0; i < blocks.size(); i++) {
            if (SunaNami.hash(i) < gone) continue;
            Mass m = blocks.get(i);
            ps.pushPose();
            ps.translate(m.pos.getX() - pivot.x, m.pos.getY() - pivot.y, m.pos.getZ() - pivot.z);
            br.renderBatched(m.state, m.pos, c.level, ps, buffers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(m.state)), false, rnd, ModelData.EMPTY, null);
            ps.popPose();
        }
        ps.popPose();
    }
}
