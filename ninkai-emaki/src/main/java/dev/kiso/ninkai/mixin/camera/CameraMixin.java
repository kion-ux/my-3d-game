package dev.kiso.ninkai.mixin.camera;

import dev.kiso.ninkai.client.camera.CameraClient;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** バニラが決めたカメラ位置を、最後に忍のカメラで置き直す。計算はすべて {@link CameraClient#place}。 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow private float eyeHeight;
    @Shadow private float eyeHeightOld;
    @Shadow private Vec3 position;

    @Shadow protected abstract void setPosition(Vec3 pos);

    @Shadow protected abstract void setRotation(float yRot, float xRot, float roll);

    @Inject(method = "setup", at = @At("TAIL"))
    private void ninkai$place(BlockGetter level, Entity entity, boolean thirdPerson, boolean mirrored, float partial, CallbackInfo ci) {
        CameraClient.Result r = CameraClient.place((Camera) (Object) this, entity, Mth.lerp(partial, this.eyeHeightOld, this.eyeHeight), this.position, partial);
        if (r == null) return;
        if (r.turned()) this.setRotation(r.yaw(), r.pitch(), r.roll());
        this.setPosition(r.pos());
        this.detached = r.detached();
    }
}
