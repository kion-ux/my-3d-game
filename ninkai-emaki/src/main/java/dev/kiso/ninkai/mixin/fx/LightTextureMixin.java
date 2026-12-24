package dev.kiso.ninkai.mixin.fx;

import com.mojang.blaze3d.platform.NativeImage;
import dev.kiso.ninkai.client.fx.stage.Stage;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 奥義の空の色を、地面と生き物に当たる光へ回す。出来上がった明るさの表に色を重ねるだけ */
@Mixin(LightTexture.class)
abstract class LightTextureMixin {
    @Shadow @Final private NativeImage lightPixels;

    @Inject(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
    private void ninkai$stageLight(float partial, CallbackInfo ci) {
        Stage.light(lightPixels);
    }
}
