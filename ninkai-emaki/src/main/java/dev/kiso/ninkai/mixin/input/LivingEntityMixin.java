package dev.kiso.ninkai.mixin.input;

import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 忍の動きの物理的な特典。先読みと検証の結果を揃えるため、両サイドで同じ条件にする。 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /** 走り・瞬身の間は1ブロックの段差を駆け上がる */
    @Inject(method = "maxUpStep", at = @At("RETURN"), cancellable = true)
    private void ninkai$stepUp(CallbackInfoReturnable<Float> cir) {
        if (cir.getReturnValueF() < 1F && (Object) this instanceof Player p) {
            MoveState s = NinjaStatus.of(p).move;
            if (s == MoveState.NINJA_RUN || s == MoveState.DASH || s == MoveState.WATER_RUN || s == MoveState.FLOW_AIR) cir.setReturnValue(1F);
        }
    }

    /** 瞬身の間は、ほかの生き物と押し合わずにすり抜ける */
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void ninkai$slipThrough(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player p && NinjaStatus.of(p).move == MoveState.DASH) cir.setReturnValue(false);
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void ninkai$noShove(CallbackInfo ci) {
        if ((Object) this instanceof Player p && NinjaStatus.of(p).move == MoveState.DASH) ci.cancel();
    }
}
