package dev.kiso.ninkai.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kiso.ninkai.block.WheelBlock;
import dev.kiso.ninkai.block.WheelBlockEntity;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

/** 水車の輪。facing の向きを軸に、時刻で決まる角度だけ回す */
public final class WheelRenderer implements BlockEntityRenderer<WheelBlockEntity> {
    private final ModelBlockRenderer blocks;

    public WheelRenderer(BlockEntityRendererProvider.Context c) { blocks = c.getBlockRenderDispatcher().getModelRenderer(); }

    static ModelResourceLocation model(net.minecraft.world.level.block.Block b) {
        return ModelResourceLocation.standalone(NkId.of("block/mura/" + BuiltInRegistries.BLOCK.getKey(b).getPath() + "/body"));
    }

    @Override
    public void render(WheelBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        BlockState s = be.getBlockState();
        if (be.getLevel() == null || !(s.getBlock() instanceof WheelBlock b)) {
            return;
        }
        BakedModel m = Minecraft.getInstance().getModelManager().getModel(model(b));
        // 一周ぶんに畳んでから割り増し時間を足す（長く遊んだ世界でも角度が荒れない）
        float round = 360F / b.turn, t = (be.getLevel().getGameTime() % (long) Math.max(1, Math.round(round))) + pt;
        // 輪は大きく、置かれたマスが壁ぎわで暗いことがあるので、手前のマスの明るさで照らす
        int lit = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(s.getValue(WheelBlock.FACING)));
        ps.pushPose();
        ps.translate(0.5, 0.5, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(180F - s.getValue(WheelBlock.FACING).toYRot()));
        ps.mulPose(Axis.ZP.rotationDegrees(t * 360F / Math.max(1, Math.round(round))));
        ps.translate(-0.5, -0.5, -0.5);
        for (RenderType r : m.getRenderTypes(s, be.getLevel().random, ModelData.EMPTY)) {
            blocks.renderModel(ps.last(), buf.getBuffer(r), s, m, 1F, 1F, 1F, Math.max(light, lit), overlay, ModelData.EMPTY, r);
        }
        ps.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(WheelBlockEntity be) { return true; }

    @Override
    public int getViewDistance() { return 96; }

    @Override
    public AABB getRenderBoundingBox(WheelBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(be.getBlockState().getBlock() instanceof WheelBlock b ? b.radius : 2);
    }
}
