package dev.kiso.ninkai.dev.mixin;

import dev.kiso.ninkai.dev.DevCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 撮影用の自由カメラ。プレイヤーの操作に影響を与えず、視点だけを差し替える。 */
@Mixin(value = Camera.class, priority = 2000)
public abstract class CameraMixin {
    @Shadow private boolean detached;

    @Shadow protected abstract void setPosition(Vec3 pos);

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    private void ninkaiDev$freeCamera(BlockGetter level, Entity entity, boolean thirdPerson, boolean mirrored, float partial, CallbackInfo ci) {
        DevCamera.View view = DevCamera.resolve(entity, partial);
        if (view != null) {
            this.setRotation(view.yaw(), view.pitch());
            this.setPosition(view.pos());
            this.detached = true;
        }
    }
}
