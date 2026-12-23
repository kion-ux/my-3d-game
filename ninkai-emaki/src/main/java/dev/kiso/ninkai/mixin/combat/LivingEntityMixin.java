package dev.kiso.ninkai.mixin.combat;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.NkDamage;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    /** 凍結・拘束・崩し・ヒットストップの間は、AIも入力も動かない */
    @Inject(method = "isImmobile", at = @At("RETURN"), cancellable = true)
    private void ninkai$held(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && CombatState.immobile((LivingEntity) (Object) this)) cir.setReturnValue(true);
    }

    /** 固まっている間は足の動きも止め、その瞬間の姿勢を保つ */
    @Inject(method = "updateWalkAnimation", at = @At("HEAD"), cancellable = true)
    private void ninkai$holdLegs(float speed, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide && CombatState.stiff(self)) ci.cancel();
    }

    /** 竜巻や毒霧のように続けて当たる術では、悲鳴を毎回は上げさせない */
    @Inject(method = "playHurtSound", at = @At("HEAD"), cancellable = true)
    private void ninkai$quietHurt(DamageSource source, CallbackInfo ci) {
        if (source instanceof NkDamage.Source s && s.quiet && !CombatState.rehit((LivingEntity) (Object) this, "voice", 16)) ci.cancel();
    }
}
