package dev.kiso.ninkai.mixin.fx;

import dev.kiso.ninkai.client.fx.stage.Stage;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 奥義の間、雲も空と同じ色へ染める */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
    private void ninkai$stageCloud(CallbackInfoReturnable<Vec3> cir) {
        if (Stage.skyWeight() > 0.002F) cir.setReturnValue(Stage.cloudColor(cir.getReturnValue()));
    }
}
