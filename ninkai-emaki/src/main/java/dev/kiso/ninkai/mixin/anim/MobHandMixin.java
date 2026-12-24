package dev.kiso.ninkai.mixin.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.SkeletonModel;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 敵が持つ物を、曲げた肘の先の拳へ付ける */
@Mixin({HumanoidModel.class, SkeletonModel.class, IllagerModel.class})
public abstract class MobHandMixin {
    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void ninkai$toHand(HumanoidArm arm, PoseStack pose, CallbackInfo ci) {
        if (!((Object) this instanceof PlayerModel)) PlayerPoser.toHand(pose, arm);
    }
}
