package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 自作モデルのブロックエンティティ描画。モデルの原点(0,0,0)がブロック底面の中央、正面(-Z)がブロックの向きになる。
 * {@code HORIZONTAL_FACING} があれば自動で回す。吊り提灯や旗の揺れ骨には、空の見える場所でだけ強い風が当たる。
 */
public class NkBlockEntityRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {
    protected final ResourceLocation defaultModel;
    private final Matrix4f root = new Matrix4f();

    public NkBlockEntityRenderer(BlockEntityRendererProvider.Context context, String model) {
        this.defaultModel = NkId.of(model);
    }

    protected ResourceLocation modelId(T be) {
        return defaultModel;
    }

    /** 1回だけ。ループの待機クリップなど */
    protected void setup(T be, NkModelInstance m) {}

    protected void animate(T be, NkModelInstance m, float partial) {}

    /** モデル座標(px) → ブロックの北西下の角を原点とする座標(ブロック) */
    protected void root(T be, Matrix4f out) {
        BlockState s = be.getBlockState();
        Direction d = s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? s.getValue(BlockStateProperties.HORIZONTAL_FACING)
            : s.hasProperty(BlockStateProperties.FACING) && s.getValue(BlockStateProperties.FACING).getAxis().isHorizontal() ? s.getValue(BlockStateProperties.FACING) : Direction.NORTH;
        out.translation(0.5F, 0F, 0.5F).rotateY((float) Math.toRadians(180F - d.toYRot())).scale(1F / 16F);
    }

    public final NkModelInstance instance(T be) {
        return NkInstances.of(be, modelId(be), m -> setup(be, m));
    }

    @Override
    public void render(T be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        NkModelInstance m = instance(be);
        root(be, root);
        boolean world = be.getLevel() != null && NkClock.inWorld();
        animate(be, m, partial);
        Vec3 origin = Vec3.atLowerCornerOf(be.getBlockPos()).add(root.m30(), root.m31(), root.m32());
        m.springsEnabled = world && ModelConfig.springs(origin.distanceToSqr(NkClock.camera()));
        float wind = !world ? 0F : be.getLevel().canSeeSky(be.getBlockPos().above()) ? 1F + be.getLevel().getRainLevel(1F) : 0.2F;
        m.update(NkClock.now(), world ? origin : null, new Matrix4f(root).setTranslation(0F, 0F, 0F), wind);
        NkDraw.model(m, pose.last().pose(), root, buffers, light, overlay, NkDraw.Visibility.NORMAL);
    }

    @Override
    public AABB getRenderBoundingBox(T be) {
        NkModel m = NkModelLibrary.get(modelId(be));
        double r = m == null ? 1 : m.radius() / 16 * 1.1;
        Vec3 c = Vec3.atBottomCenterOf(be.getBlockPos());
        return new AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r);
    }
}
