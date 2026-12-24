package dev.kiso.ninkai.mixin.anim;

import dev.kiso.ninkai.client.anim.body.BodyState;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 傷を負った知らせ（クライアントだけに来る）を体の物理へ渡す */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void ninkai$bodyHit(DamageSource source, CallbackInfo ci) {
        BodyState.damaged((LivingEntity) (Object) this, source);
    }
}
