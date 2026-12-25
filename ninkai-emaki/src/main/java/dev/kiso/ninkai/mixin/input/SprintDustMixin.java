package dev.kiso.ninkai.mixin.input;

import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 滑り込みや、得物の走り（足音の土煙は動きの方で出す）の速さでは、走りの土くれが四角いまま後ろのカメラへ飛んでくる。土煙は自前の物があるので出さない */
@Mixin(Entity.class)
public abstract class SprintDustMixin {
    @Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void ninkai$noCrumbs(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player p && (NinjaStatus.of(p).move == MoveState.SLIDE || HidenStyle.SUMIZOME.is(p.getMainHandItem()))) cir.setReturnValue(false);
    }
}
