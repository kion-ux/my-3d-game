package dev.kiso.ninkai.mixin.input;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.kiso.ninkai.client.camera.LockOn;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 照準固定中のマウス操作は、視点の微調整と「払って対象を切り替える」動作に読み替える。 */
@Mixin(MouseHandler.class)
public abstract class MouseTurnMixin {
    @WrapWithCondition(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private boolean ninkai$turn(LocalPlayer player, double yaw, double pitch) {
        return !LockOn.onMouse(player, yaw, pitch);
    }
}
