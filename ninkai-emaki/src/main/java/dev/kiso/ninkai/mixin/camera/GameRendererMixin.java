package dev.kiso.ninkai.mixin.camera;

import dev.kiso.ninkai.client.camera.ClientAim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 肩越しの間、バニラの「見ている物」を画面中央の照準に合わせる。 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow @Final Minecraft minecraft;

    @Inject(method = "pick(F)V", at = @At("RETURN"))
    private void ninkai$pickUnderCrosshair(float partial, CallbackInfo ci) {
        if (this.minecraft.player != null && this.minecraft.level != null && this.minecraft.getCameraEntity() == this.minecraft.player && ClientAim.shifted(this.minecraft.player)) {
            ClientAim.repick(this.minecraft, this.minecraft.player);
        }
    }
}
