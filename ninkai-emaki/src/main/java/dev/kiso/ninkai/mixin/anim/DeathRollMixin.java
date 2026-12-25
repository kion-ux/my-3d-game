package dev.kiso.ninkai.mixin.anim;

import dev.kiso.ninkai.client.anim.human.VanillaMobs;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 倒れる動きを持つ人型は、棒のように横へ倒さない */
@Mixin(LivingEntityRenderer.class)
abstract class DeathRollMixin<T extends LivingEntity, M extends EntityModel<T>> {
    @Shadow protected M model;

    @Inject(method = "getFlipDegrees", at = @At("HEAD"), cancellable = true)
    private void ninkai$fall(T entity, CallbackInfoReturnable<Float> cir) {
        if (VanillaMobs.falls(entity, model)) cir.setReturnValue(0F);
    }
}
