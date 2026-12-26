package dev.kiso.ninkai.mixin.item;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.Bendable;
import dev.kiso.ninkai.client.model.NkViewLimbs;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 一人称の腕に、着ている袖と籠手を重ねる */
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    @Inject(method = "renderHand", at = @At("TAIL"))
    private void ninkai$sleeves(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        NkViewLimbs.arm(player, arm == ((PlayerRenderer) (Object) this).getModel().rightArm, arm, pose, buffers, light, ((Bendable) (Object) arm).ninkai$bend() != null);
    }
}
