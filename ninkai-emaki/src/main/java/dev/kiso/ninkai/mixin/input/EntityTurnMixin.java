package dev.kiso.ninkai.mixin.input;

import dev.kiso.ninkai.client.camera.LockOn;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 照準固定中のマウス操作は、視点の微調整と「払って対象を切り替える」動作に読み替える。 */
@Mixin(Entity.class)
public abstract class EntityTurnMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void ninkai$turn(double yaw, double pitch, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer p && LockOn.onMouse(p, yaw, pitch)) ci.cancel();
    }
}
