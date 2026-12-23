package dev.kiso.ninkai.mixin.input;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 忍者走りは段差をそのまま駆け上がるので、バニラの自動ジャンプが割り込まないようにする。 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "canAutoJump", at = @At("HEAD"), cancellable = true)
    private void ninkai$noAutoJump(CallbackInfoReturnable<Boolean> cir) {
        if (NinjaStatus.of((LocalPlayer) (Object) this).ninjaMode && MoveEngine.inFlow()) cir.setReturnValue(false);
    }
}
