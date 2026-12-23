package dev.kiso.ninkai.mixin.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 忍者のアニメをプレイヤー模型の最後に重ねる。ほかのMODの後に掛けたいので優先度を下げる */
@Mixin(value = PlayerModel.class, priority = 1500)
public abstract class PlayerModelMixin {
    @Shadow @Final private boolean slim;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void ninkai$reset(LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        PlayerPoser.beforeSetup((PlayerModel<?>) (Object) this);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void ninkai$pose(LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        PlayerPoser.afterSetup((PlayerModel<?>) (Object) this, entity, slim);
    }

    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void ninkai$toHand(HumanoidArm arm, PoseStack pose, CallbackInfo ci) {
        PlayerPoser.toHand(pose, arm);
    }
}
