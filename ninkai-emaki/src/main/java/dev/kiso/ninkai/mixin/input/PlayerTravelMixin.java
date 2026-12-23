package dev.kiso.ninkai.mixin.input;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 本人の移動計算の差し替え。忍の動きをしている間だけ横取りし、それ以外はバニラのまま。 */
@Mixin(Player.class)
public abstract class PlayerTravelMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void ninkai$travel(Vec3 input, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer p && MoveEngine.travel(p)) ci.cancel();
    }
}
