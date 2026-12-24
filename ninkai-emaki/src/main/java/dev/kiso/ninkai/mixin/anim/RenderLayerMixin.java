package dev.kiso.ninkai.mixin.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.VanillaMobs;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 重ね着の模型は自分で角度を計算し直すので、描く直前に本体の姿勢へ合わせる */
@Mixin(RenderLayer.class)
public abstract class RenderLayerMixin {
    @Inject(method = "coloredCutoutModelCopyLayerRender", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;renderColoredCutoutModel(Lnet/minecraft/client/model/EntityModel;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;I)V"))
    private static void ninkai$sameBody(EntityModel<?> parent, EntityModel<?> model, ResourceLocation texture, PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float a, float b, float c, float d,
        float e, float f, int color, CallbackInfo ci) {
        VanillaMobs.copy(parent, model);
    }
}
