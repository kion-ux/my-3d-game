package dev.kiso.ninkai.mixin.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.fx.stage.Stage;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 奥義の空を塗った間は、四角い雲を描かない */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void ninkai$stageClouds(PoseStack pose, Matrix4f view, Matrix4f projection, float partial, double x, double y, double z, CallbackInfo ci) {
        if (Stage.hidesClouds()) ci.cancel();
    }
}
