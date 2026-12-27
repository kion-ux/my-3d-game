package dev.kiso.ninkai.mixin.world;

import dev.kiso.ninkai.world.chikei.ChikeiInit;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 忍びの国を「実験的な設定」と見なさない（作るたびに警告の画面が出るのを防ぐ） */
@Mixin(WorldDimensions.class)
abstract class WorldDimensionsMixin {
    @Inject(method = "isStableOverworld", at = @At("RETURN"), cancellable = true)
    private static void ninkai$shinobi(LevelStem stem, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && stem.generator() instanceof NoiseBasedChunkGenerator g && g.stable(ChikeiInit.SETTINGS)) cir.setReturnValue(true);
    }
}
