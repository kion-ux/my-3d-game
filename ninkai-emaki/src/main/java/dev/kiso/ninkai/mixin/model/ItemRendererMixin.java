package dev.kiso.ninkai.mixin.model;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3D忍具の描画に「誰が持っているか」を伝える（構えている間だけ扇を開く、など）。描画内容には触れない。 */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {
    private static final String RENDER = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Z"
        + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V";

    @Inject(method = RENDER, at = @At("HEAD"))
    private void ninkai$holder(@Nullable LivingEntity holder, ItemStack stack, ItemDisplayContext ctx, boolean left, PoseStack pose, MultiBufferSource buffers, @Nullable Level level,
                               int light, int overlay, int seed, CallbackInfo ci) {
        NkItemRenderer.holder(holder);
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void ninkai$clearHolder(CallbackInfo ci) {
        NkItemRenderer.holder(null);
    }
}
