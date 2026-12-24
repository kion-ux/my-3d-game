package dev.kiso.ninkai.mixin.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 印を結ぶ間と術を放つ間は、手の物をしまって腕の動きを見せる */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void ninkai$stow(LivingEntity entity, ItemStack stack, ItemDisplayContext where, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (dev.kiso.ninkai.client.combat.melee.Bosom.hides(entity, stack)) {
            ci.cancel();
            return;
        }
        HumanAnimator a = stack.isEmpty() ? null : HumanAnimator.peek(entity);
        if (a != null && a.stowed(arm == HumanoidArm.RIGHT ? 0 : 1)) ci.cancel();
    }
}
