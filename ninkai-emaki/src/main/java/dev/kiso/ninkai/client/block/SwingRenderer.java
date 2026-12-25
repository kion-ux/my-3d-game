package dev.kiso.ninkai.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kiso.ninkai.block.StrikeBlock;
import dev.kiso.ninkai.block.SwingBlockEntity;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/** 吊った鐘と鈴緒の揺れる部分。打たれた側から向こうへ振れ、ゆっくり収まる */
public final class SwingRenderer implements BlockEntityRenderer<SwingBlockEntity> {
    private final ModelBlockRenderer blocks;

    public SwingRenderer(BlockEntityRendererProvider.Context c) { blocks = c.getBlockRenderDispatcher().getModelRenderer(); }

    static ModelResourceLocation model(net.minecraft.world.level.block.Block b) {
        return ModelResourceLocation.standalone(NkId.of("block/yashiro/" + BuiltInRegistries.BLOCK.getKey(b).getPath() + "/body"));
    }

    @Override
    public void render(SwingBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        BlockState s = be.getBlockState();
        if (be.getLevel() == null || !(s.getBlock() instanceof StrikeBlock b)) {
            return;
        }
        BakedModel m = Minecraft.getInstance().getModelManager().getModel(model(b));
        float t = be.struck == Long.MIN_VALUE ? 1E6F : be.getLevel().getGameTime() - be.struck + pt;
        // 重い鐘は小さくゆっくり、鈴緒は大きく速く
        boolean rope = !b.moves("bell");
        float period = b.height > 1 && !rope ? 34F : rope ? 22F : 16F, amp = rope ? 13F : b.height > 1 ? 4.5F : 15F, tau = rope ? 26F : 45F;
        float a = t < tau * 5 ? amp * (float) (Math.sin(Math.min(t, 1E4F) / period * Math.PI * 2) * Math.exp(-t / tau)) : 0F;
        Direction to = be.from.getOpposite();
        ps.pushPose();
        ps.translate(0.5, 1, 0.5);
        ps.mulPose(Axis.of(new org.joml.Vector3f(to.getStepZ(), 0, -to.getStepX())).rotationDegrees(-a));
        ps.mulPose(Axis.YP.rotationDegrees(180F - s.getValue(StrikeBlock.FACING).toYRot()));
        ps.translate(-0.5, -b.height, -0.5);
        for (RenderType r : m.getRenderTypes(s, be.getLevel().random, ModelData.EMPTY)) {
            blocks.renderModel(ps.last(), buf.getBuffer(r), s, m, 1F, 1F, 1F, light, overlay, ModelData.EMPTY, r);
        }
        ps.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(SwingBlockEntity be) { return be.getBlockState().getBlock() instanceof StrikeBlock b && b.height > 1; }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(SwingBlockEntity be) { return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(1).expandTowards(0, -2, 0); }
}
