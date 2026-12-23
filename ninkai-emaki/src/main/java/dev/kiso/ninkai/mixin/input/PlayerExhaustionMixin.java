package dev.kiso.ninkai.mixin.input;

import dev.kiso.ninkai.mobility.MobilityConfig;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 忍者走りはバニラの倍近く速く、そのままでは数十秒で空腹になる。移動の疲れはスタミナ側で払う。 */
@Mixin(ServerPlayer.class)
public abstract class PlayerExhaustionMixin {
    @ModifyArg(method = {"checkMovementStatistics", "jumpFromGround"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"), require = 0)
    private float ninkai$lighterSteps(float amount) {
        return NinjaStatus.of((ServerPlayer) (Object) this).ninjaMode ? amount * MobilityConfig.runExhaustion() : amount;
    }
}
