package dev.kiso.ninkai.mixin.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 燃える体の板絵を描かない。炎は {@code client.fx.BodyFire} が立てる。 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityFlameMixin {
    @Inject(method = "renderFlame", at = @At("HEAD"), cancellable = true)
    private void ninkai$ownFlame(PoseStack pose, MultiBufferSource buffers, Entity entity, Quaternionf facing, CallbackInfo ci) {
        ci.cancel();
    }
}
